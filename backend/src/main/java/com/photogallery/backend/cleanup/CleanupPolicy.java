package com.photogallery.backend.cleanup;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** Pure policy rules for retention windows, restore-vs-purge transitions, and remote deletion confirmation. */
public final class CleanupPolicy {
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_RETRY = "RETRY";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    private CleanupPolicy() {}

    public static boolean expired(Instant deletedAt, Instant now, Duration retention) {
        if (deletedAt == null || now == null || retention == null) return false;
        return !now.isBefore(deletedAt.plus(retention));
    }

    public static boolean mayRestore(String jobStatus) {
        return jobStatus == null || STATUS_PENDING.equals(jobStatus) || STATUS_CANCELLED.equals(jobStatus);
    }

    public static boolean confirmed(String destroyResult) {
        if (destroyResult == null) return false;
        String normalized = destroyResult.trim().toLowerCase();
        return "ok".equals(normalized) || "not found".equals(normalized);
    }

    public static LocalDateTime expectedPermanentDeletion(LocalDateTime deletedAt, Duration retention) {
        if (deletedAt == null || retention == null) return null;
        return deletedAt.plus(retention);
    }

    public static long daysRemaining(LocalDateTime deletedAt, LocalDateTime now, Duration retention) {
        if (deletedAt == null || now == null || retention == null) return 0;
        LocalDateTime expiry = expectedPermanentDeletion(deletedAt, retention);
        if (!expiry.isAfter(now)) return 0;
        long hours = ChronoUnit.HOURS.between(now, expiry);
        return Math.max(1, (hours + 23) / 24);
    }

    public static Duration retryDelay(int attemptCount) {
        int exponent = Math.max(0, Math.min(attemptCount - 1, 5));
        long minutes = Math.min(360L, 5L * (1L << exponent));
        return Duration.ofMinutes(minutes);
    }
}
