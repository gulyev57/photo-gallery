package com.photogallery.backend.cleanup;

import com.photogallery.backend.service.CloudinaryService;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Persistent, crash-recoverable cleanup service for expired soft-deleted photos/albums
 * and failed upload compensations.
 *
 * State transitions:
 *   PENDING -> IN_PROGRESS -> COMPLETED (after confirmed Cloudinary destroy + DB delete)
 *                          -> RETRY     (transient/config/network error, exponential backoff)
 *                          -> FAILED    (after maxAttempts exhausted)
 *                          -> CANCELLED (if restored before purge started)
 *   IN_PROGRESS (stale after crash) -> RETRY or FAILED via recoverStaleClaims()
 */
@Service
public class MediaCleanupService {
    private static final Logger log = LoggerFactory.getLogger(MediaCleanupService.class);
    private final JdbcTemplate jdbc;
    private final CloudinaryService cloudinary;
    private final TransactionTemplate transactions;
    private final CleanupProperties properties;
    private final Clock clock;
    private final String workerId = "worker-" + UUID.randomUUID().toString().substring(0, 12);

    public MediaCleanupService(JdbcTemplate jdbc, CloudinaryService cloudinary, TransactionTemplate transactions,
                               CleanupProperties properties, Clock clock) {
        this.jdbc = jdbc;
        this.cloudinary = cloudinary;
        this.transactions = transactions;
        this.properties = properties;
        this.clock = clock;
    }

    public record Summary(int recovered, int enqueued, int completed, int retried, int failed, int cancelled, int albumsPurged) {}
    public record ClaimedJob(long id, Long photoId, String publicId, int attemptCount) {}

    private LocalDateTime nowUtc() { return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC); }

    /** Persists a durable cleanup job when an upload fails DB persistence and immediate compensation also fails. */
    public void enqueueOrphanAsset(String publicId, String reason) {
        if (publicId == null || publicId.isBlank()) return;
        LocalDateTime now = nowUtc();
        String truncated = truncateError(reason);
        transactions.executeWithoutResult(status -> jdbc.update(
            "INSERT INTO media_cleanup_jobs(photo_id, cloudinary_public_id, status, attempt_count, next_attempt_at, last_error) " +
            "VALUES (NULL, ?, ?, 0, ?, ?) " +
            "ON DUPLICATE KEY UPDATE status = IF(status IN ('CANCELLED','FAILED'), 'RETRY', status), " +
            "next_attempt_at = IF(status IN ('CANCELLED','FAILED'), VALUES(next_attempt_at), next_attempt_at), " +
            "last_error = VALUES(last_error)",
            publicId, CleanupPolicy.STATUS_RETRY, Timestamp.valueOf(now), truncated));
    }

    public Summary runCleanupCycle() {
        int recovered = recoverStaleClaims();
        int enqueued = enqueueExpiredPhotos();
        int completed = 0, retried = 0, failed = 0, cancelled = 0;

        for (int i = 0; i < properties.getBatchSize(); i++) {
            ClaimedJob job = claimNextJob();
            if (job == null) break;
            String outcome = processClaimedJob(job);
            switch (outcome) {
                case CleanupPolicy.STATUS_COMPLETED -> completed++;
                case CleanupPolicy.STATUS_RETRY -> retried++;
                case CleanupPolicy.STATUS_FAILED -> failed++;
                case CleanupPolicy.STATUS_CANCELLED -> cancelled++;
                default -> {}
            }
        }

        int albumsPurged = purgeExpiredEmptyAlbums();
        if (recovered + enqueued + completed + retried + failed + cancelled + albumsPurged > 0) {
            log.info("Cleanup cycle finished: recovered={}, enqueued={}, completed={}, retried={}, failed={}, cancelled={}, albumsPurged={}",
                recovered, enqueued, completed, retried, failed, cancelled, albumsPurged);
        }
        return new Summary(recovered, enqueued, completed, retried, failed, cancelled, albumsPurged);
    }

    /** Recovers jobs stuck in IN_PROGRESS after an application crash or restart. */
    public int recoverStaleClaims() {
        LocalDateTime now = nowUtc();
        LocalDateTime staleBefore = now.minusMinutes(properties.getStaleClaimMinutes());
        Integer updated = transactions.execute(status -> jdbc.update(
            "UPDATE media_cleanup_jobs " +
            "SET status = CASE WHEN attempt_count >= ? THEN ? ELSE ? END, " +
            "    claimed_by = NULL, claimed_at = NULL, next_attempt_at = ?, " +
            "    last_error = COALESCE(last_error, 'Recovered after stale claim timeout') " +
            "WHERE status = ? AND claimed_at IS NOT NULL AND claimed_at <= ?",
            properties.getMaxAttempts(), CleanupPolicy.STATUS_FAILED, CleanupPolicy.STATUS_RETRY,
            Timestamp.valueOf(now), CleanupPolicy.STATUS_IN_PROGRESS, Timestamp.valueOf(staleBefore)));
        return updated == null ? 0 : updated;
    }

    /** Enqueues all soft-deleted photos whose direct or inherited album retention period has expired. */
    public int enqueueExpiredPhotos() {
        LocalDateTime now = nowUtc();
        LocalDateTime cutoff = now.minus(properties.retentionDuration());
        Timestamp cutoffTs = Timestamp.valueOf(cutoff);
        Timestamp nowTs = Timestamp.valueOf(now);

        Integer count = transactions.execute(status -> {
            String findExpiredSql =
                "WITH RECURSIVE expired_albums AS (" +
                "  SELECT id FROM albums WHERE is_master = 0 AND deleted_at IS NOT NULL AND deleted_at <= ? " +
                "  UNION DISTINCT " +
                "  SELECT a.id FROM albums a JOIN expired_albums ea ON a.parent_album_id = ea.id " +
                "  WHERE a.deleted_at IS NULL OR a.deleted_at <= ?" +
                ") " +
                "SELECT p.id, p.cloudinary_public_id FROM photos p " +
                "WHERE (p.deleted_at IS NOT NULL AND p.deleted_at <= ?) " +
                "   OR (p.deleted_at IS NULL AND p.album_id IN (SELECT id FROM expired_albums))";
            List<Map<String, Object>> candidates = jdbc.queryForList(findExpiredSql, cutoffTs, cutoffTs, cutoffTs);
            int inserted = 0;
            for (Map<String, Object> row : candidates) {
                long photoId = ((Number) row.get("id")).longValue();
                String publicId = (String) row.get("cloudinary_public_id");
                int affected = jdbc.update(
                    "INSERT INTO media_cleanup_jobs(photo_id, cloudinary_public_id, status, attempt_count, next_attempt_at) " +
                    "VALUES (?, ?, ?, 0, ?) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "  photo_id = IF(status = 'CANCELLED', VALUES(photo_id), photo_id), " +
                    "  status = IF(status = 'CANCELLED', 'PENDING', status), " +
                    "  attempt_count = IF(status = 'CANCELLED', 0, attempt_count), " +
                    "  next_attempt_at = IF(status = 'CANCELLED', VALUES(next_attempt_at), next_attempt_at), " +
                    "  claimed_by = IF(status = 'CANCELLED', NULL, claimed_by), " +
                    "  claimed_at = IF(status = 'CANCELLED', NULL, claimed_at), " +
                    "  last_error = IF(status = 'CANCELLED', NULL, last_error)",
                    photoId, publicId, CleanupPolicy.STATUS_PENDING, nowTs);
                if (affected > 0) inserted++;
            }
            return inserted;
        });
        return count == null ? 0 : count;
    }

    /** Atomically claims one due job using row-level locking to avoid duplicate execution across workers. */
    public ClaimedJob claimNextJob() {
        LocalDateTime now = nowUtc();
        Timestamp nowTs = Timestamp.valueOf(now);
        return transactions.execute(status -> {
            List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, photo_id, cloudinary_public_id, attempt_count " +
                "FROM media_cleanup_jobs " +
                "WHERE status IN (?, ?) AND next_attempt_at <= ? " +
                "ORDER BY next_attempt_at ASC, id ASC " +
                "LIMIT 1 FOR UPDATE SKIP LOCKED",
                CleanupPolicy.STATUS_PENDING, CleanupPolicy.STATUS_RETRY, nowTs);
            if (rows.isEmpty()) return null;
            Map<String, Object> row = rows.get(0);
            long jobId = ((Number) row.get("id")).longValue();
            Long photoId = row.get("photo_id") == null ? null : ((Number) row.get("photo_id")).longValue();
            String publicId = (String) row.get("cloudinary_public_id");
            int nextAttempt = ((Number) row.get("attempt_count")).intValue() + 1;
            jdbc.update(
                "UPDATE media_cleanup_jobs SET status = ?, attempt_count = ?, claimed_by = ?, claimed_at = ? WHERE id = ?",
                CleanupPolicy.STATUS_IN_PROGRESS, nextAttempt, workerId, nowTs, jobId);
            return new ClaimedJob(jobId, photoId, publicId, nextAttempt);
        });
    }

    /** Executes remote Cloudinary destruction outside DB transaction, then finalizes DB state safely. */
    public String processClaimedJob(ClaimedJob job) {
        if (job.photoId() != null && isPhotoCurrentlyRestored(job.photoId())) {
            transactions.executeWithoutResult(status -> jdbc.update(
                "UPDATE media_cleanup_jobs SET status = ?, claimed_by = NULL, claimed_at = NULL, last_error = 'Restored before remote purge' WHERE id = ?",
                CleanupPolicy.STATUS_CANCELLED, job.id()));
            return CleanupPolicy.STATUS_CANCELLED;
        }

        try {
            String result = cloudinary.destroyWithResult(job.publicId());
            if (CleanupPolicy.confirmed(result)) {
                finalizeCompleted(job);
                return CleanupPolicy.STATUS_COMPLETED;
            }
            return scheduleRetryOrFail(job, "Unconfirmed Cloudinary destroy result: " + result);
        } catch (Exception ex) {
            return scheduleRetryOrFail(job, ex.getClass().getSimpleName() + ": " + ex.getMessage());
        }
    }

    private boolean isPhotoCurrentlyRestored(long photoId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT p.deleted_at, a.deleted_at AS album_deleted_at, a.effective_deleted " +
            "FROM photos p JOIN albums a ON a.id = p.album_id WHERE p.id = ?", photoId);
        if (rows.isEmpty()) return false;
        Map<String, Object> row = rows.get(0);
        boolean photoDeleted = row.get("deleted_at") != null;
        boolean albumDeleted = row.get("album_deleted_at") != null || toLong(row.get("effective_deleted")) != 0;
        return !photoDeleted && !albumDeleted;
    }

    private void finalizeCompleted(ClaimedJob job) {
        transactions.executeWithoutResult(status -> {
            if (job.photoId() != null) {
                jdbc.update("DELETE FROM photos WHERE id = ?", job.photoId());
            }
            jdbc.update(
                "UPDATE media_cleanup_jobs SET status = ?, claimed_by = NULL, claimed_at = NULL, last_error = NULL WHERE id = ?",
                CleanupPolicy.STATUS_COMPLETED, job.id());
        });
    }

    private String scheduleRetryOrFail(ClaimedJob job, String error) {
        boolean exhausted = job.attemptCount() >= properties.getMaxAttempts();
        String nextStatus = exhausted ? CleanupPolicy.STATUS_FAILED : CleanupPolicy.STATUS_RETRY;
        Duration delay = CleanupPolicy.retryDelay(job.attemptCount());
        LocalDateTime nextAttempt = nowUtc().plus(delay);
        String safeError = truncateError(error);
        transactions.executeWithoutResult(status -> jdbc.update(
            "UPDATE media_cleanup_jobs SET status = ?, claimed_by = NULL, claimed_at = NULL, next_attempt_at = ?, last_error = ? WHERE id = ?",
            nextStatus, Timestamp.valueOf(nextAttempt), safeError, job.id()));
        log.warn("Cleanup job {} for asset {} transitioned to {} (attempt {}): {}",
            job.id(), job.publicId(), nextStatus, job.attemptCount(), safeError);
        return nextStatus;
    }

    /** Deletes expired, non-master, empty deleted albums leaf-first while preserving referential integrity. */
    public int purgeExpiredEmptyAlbums() {
        LocalDateTime cutoff = nowUtc().minus(properties.retentionDuration());
        Timestamp cutoffTs = Timestamp.valueOf(cutoff);
        Integer purged = transactions.execute(status -> {
            int totalDeleted = 0;
            while (true) {
                String leafSql =
                    "WITH RECURSIVE expired_albums AS (" +
                    "  SELECT id FROM albums WHERE is_master = 0 AND deleted_at IS NOT NULL AND deleted_at <= ? " +
                    "  UNION DISTINCT " +
                    "  SELECT a.id FROM albums a JOIN expired_albums ea ON a.parent_album_id = ea.id " +
                    "  WHERE a.is_master = 0 AND (a.deleted_at IS NULL OR a.deleted_at <= ?)" +
                    ") " +
                    "SELECT ea.id FROM expired_albums ea " +
                    "WHERE NOT EXISTS (SELECT 1 FROM albums child WHERE child.parent_album_id = ea.id) " +
                    "  AND NOT EXISTS (SELECT 1 FROM photos p WHERE p.album_id = ea.id)";
                List<Long> leaves = jdbc.queryForList(leafSql, Long.class, cutoffTs, cutoffTs);
                if (leaves.isEmpty()) break;
                int roundDeleted = 0;
                for (Long albumId : leaves) {
                    roundDeleted += jdbc.update("DELETE FROM albums WHERE id = ? AND is_master = 0", albumId);
                }
                if (roundDeleted == 0) break;
                totalDeleted += roundDeleted;
            }
            return totalDeleted;
        });
        return purged == null ? 0 : purged;
    }

    private static long toLong(Object value) {
        if (value instanceof Boolean b) return b ? 1 : 0;
        return value == null ? 0 : ((Number) value).longValue();
    }

    private static String truncateError(String error) {
        if (error == null) return "Unknown cleanup error";
        return error.length() <= 500 ? error : error.substring(0, 500);
    }

    public Instant now() { return clock.instant(); }
}
