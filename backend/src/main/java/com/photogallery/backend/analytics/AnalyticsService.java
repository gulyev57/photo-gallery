package com.photogallery.backend.analytics;

import com.photogallery.backend.social.SocialService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Aggregate database-backed statistics distinguishing public profile summaries from owner-only analytics.
 * Photo views are deduplicated once per viewer/session per UTC day without storing IP addresses.
 */
@Service
public class AnalyticsService {
    private static final String HIDDEN_ALBUMS_CTE =
        "WITH RECURSIVE hidden_albums AS (" +
        "  SELECT id FROM albums WHERE privacy = 1 OR deleted_at IS NOT NULL OR effective_deleted = 1 " +
        "  UNION DISTINCT " +
        "  SELECT a.id FROM albums a JOIN hidden_albums h ON a.parent_album_id = h.id" +
        ") ";

    private static final String DELETED_ALBUMS_CTE =
        "WITH RECURSIVE deleted_albums AS (" +
        "  SELECT id FROM albums WHERE deleted_at IS NOT NULL OR effective_deleted = 1 " +
        "  UNION DISTINCT " +
        "  SELECT a.id FROM albums a JOIN deleted_albums d ON a.parent_album_id = d.id" +
        ") ";

    private final JdbcTemplate jdbc;
    private final SocialService visibility;
    private final Clock clock;

    public AnalyticsService(JdbcTemplate jdbc, SocialService visibility, Clock clock) {
        this.jdbc = jdbc;
        this.visibility = visibility;
        this.clock = clock;
    }

    private long userId(String username, HttpStatus missingStatus) {
        if (username == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        try {
            Long id = jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
            if (id == null) throw new ResponseStatusException(missingStatus, "User not found");
            return id;
        } catch (EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(missingStatus, "User not found");
        }
    }

    @Transactional
    public void recordView(long photoId, String username, String sessionId) {
        visibility.requireVisiblePhoto(photoId, username);
        String viewerKey = buildViewerKey(username, sessionId);
        if (viewerKey == null) return;
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        jdbc.update(
            "INSERT IGNORE INTO photo_views(photo_id, viewer_key, view_date) VALUES (?, ?, ?)",
            photoId, viewerKey, Date.valueOf(today));
    }

    String buildViewerKey(String username, String sessionId) {
        if (username != null && !username.isBlank()) {
            long uid = userId(username, HttpStatus.UNAUTHORIZED);
            return "u:" + uid;
        }
        if (sessionId == null || sessionId.isBlank()) return null;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(sessionId.getBytes(StandardCharsets.UTF_8));
            return "s:" + HexFormat.of().formatHex(hash).substring(0, 32);
        } catch (Exception ex) {
            return null;
        }
    }

    /** Public profile statistics: strictly excludes private, deleted, and moderation-hidden content. */
    @Transactional(readOnly = true)
    public Map<String, Object> publicStats(String username) {
        long targetId = userId(username, HttpStatus.NOT_FOUND);
        Map<String, Object> counts = jdbc.queryForMap(
            HIDDEN_ALBUMS_CTE +
            "SELECT " +
            "(SELECT COUNT(*) FROM albums a WHERE a.user_id = ? AND a.id NOT IN (SELECT id FROM hidden_albums)) AS activeAlbums, " +
            "(SELECT COUNT(*) FROM photos p JOIN albums a ON a.id = p.album_id WHERE a.user_id = ? AND p.deleted_at IS NULL AND p.moderation_hidden = 0 AND p.album_id NOT IN (SELECT id FROM hidden_albums)) AS activePhotos, " +
            "(SELECT COUNT(*) FROM follows WHERE followed_id = ?) AS followers, " +
            "(SELECT COUNT(*) FROM follows WHERE follower_id = ?) AS following, " +
            "(SELECT COUNT(*) FROM likes l JOIN photos p ON p.id = l.photo_id JOIN albums a ON a.id = p.album_id WHERE a.user_id = ? AND p.deleted_at IS NULL AND p.moderation_hidden = 0 AND p.album_id NOT IN (SELECT id FROM hidden_albums)) AS likesReceived, " +
            "(SELECT COUNT(*) FROM comments c JOIN photos p ON p.id = c.photo_id JOIN albums a ON a.id = p.album_id WHERE a.user_id = ? AND c.moderation_hidden = 0 AND p.deleted_at IS NULL AND p.moderation_hidden = 0 AND p.album_id NOT IN (SELECT id FROM hidden_albums)) AS commentsReceived, " +
            "(SELECT COUNT(*) FROM photo_views v JOIN photos p ON p.id = v.photo_id JOIN albums a ON a.id = p.album_id WHERE a.user_id = ? AND p.deleted_at IS NULL AND p.moderation_hidden = 0 AND p.album_id NOT IN (SELECT id FROM hidden_albums)) AS viewsReceived",
            targetId, targetId, targetId, targetId, targetId, targetId, targetId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("username", username);
        result.put("activeAlbums", toLong(counts.get("activeAlbums")));
        result.put("activePhotos", toLong(counts.get("activePhotos")));
        result.put("followers", toLong(counts.get("followers")));
        result.put("following", toLong(counts.get("following")));
        result.put("likesReceived", toLong(counts.get("likesReceived")));
        result.put("commentsReceived", toLong(counts.get("commentsReceived")));
        result.put("viewsReceived", toLong(counts.get("viewsReceived")));
        return result;
    }

    /** Owner-only analytics dashboard including authorized private albums/photos, top photos, and recent upload activity. */
    @Transactional(readOnly = true)
    public Map<String, Object> ownerAnalytics(String username) {
        long ownerId = userId(username, HttpStatus.UNAUTHORIZED);

        Map<String, Object> totals = jdbc.queryForMap(
            DELETED_ALBUMS_CTE +
            "SELECT " +
            "(SELECT COUNT(*) FROM albums a WHERE a.user_id = ? AND a.id NOT IN (SELECT id FROM deleted_albums)) AS totalActiveAlbums, " +
            "(SELECT COUNT(*) FROM photos p JOIN albums a ON a.id = p.album_id WHERE a.user_id = ? AND p.deleted_at IS NULL AND p.album_id NOT IN (SELECT id FROM deleted_albums)) AS totalActivePhotos, " +
            "(SELECT COUNT(*) FROM follows WHERE followed_id = ?) AS followers, " +
            "(SELECT COUNT(*) FROM follows WHERE follower_id = ?) AS following, " +
            "(SELECT COUNT(*) FROM likes l JOIN photos p ON p.id = l.photo_id JOIN albums a ON a.id = p.album_id WHERE a.user_id = ? AND p.deleted_at IS NULL AND p.album_id NOT IN (SELECT id FROM deleted_albums)) AS totalLikesReceived, " +
            "(SELECT COUNT(*) FROM comments c JOIN photos p ON p.id = c.photo_id JOIN albums a ON a.id = p.album_id WHERE a.user_id = ? AND c.moderation_hidden = 0 AND p.deleted_at IS NULL AND p.album_id NOT IN (SELECT id FROM deleted_albums)) AS totalCommentsReceived, " +
            "(SELECT COUNT(*) FROM photo_views v JOIN photos p ON p.id = v.photo_id JOIN albums a ON a.id = p.album_id WHERE a.user_id = ? AND p.deleted_at IS NULL AND p.album_id NOT IN (SELECT id FROM deleted_albums)) AS totalViewsReceived",
            ownerId, ownerId, ownerId, ownerId, ownerId, ownerId, ownerId);

        Map<String, Object> publicPart = jdbc.queryForMap(
            HIDDEN_ALBUMS_CTE +
            "SELECT " +
            "(SELECT COUNT(*) FROM albums a WHERE a.user_id = ? AND a.id NOT IN (SELECT id FROM hidden_albums)) AS publicActiveAlbums, " +
            "(SELECT COUNT(*) FROM photos p JOIN albums a ON a.id = p.album_id WHERE a.user_id = ? AND p.deleted_at IS NULL AND p.moderation_hidden = 0 AND p.album_id NOT IN (SELECT id FROM hidden_albums)) AS publicActivePhotos",
            ownerId, ownerId);

        List<Map<String, Object>> topRows = jdbc.queryForList(
            DELETED_ALBUMS_CTE +
            "SELECT p.id, p.title, p.album_id AS albumId, " +
            "(SELECT COUNT(*) FROM likes l WHERE l.photo_id = p.id) AS likeCount, " +
            "(SELECT COUNT(*) FROM comments c WHERE c.photo_id = p.id AND c.moderation_hidden = 0) AS commentCount, " +
            "(SELECT COUNT(*) FROM photo_views v WHERE v.photo_id = p.id) AS viewCount " +
            "FROM photos p JOIN albums a ON a.id = p.album_id " +
            "WHERE a.user_id = ? AND p.deleted_at IS NULL AND p.album_id NOT IN (SELECT id FROM deleted_albums) " +
            "ORDER BY likeCount DESC, viewCount DESC, p.id DESC LIMIT 5",
            ownerId);

        List<Map<String, Object>> topLikedPhotos = new ArrayList<>(topRows.size());
        for (Map<String, Object> r : topRows) {
            long pid = toLong(r.get("id"));
            Map<String, Object> item = new LinkedHashMap<>(r);
            item.put("thumbnailUrl", "/api/photos/" + pid + "/image?size=thumb");
            topLikedPhotos.add(item);
        }

        LocalDate since = LocalDate.now(clock.withZone(ZoneOffset.UTC)).minusDays(29);
        List<Map<String, Object>> recentActivity = jdbc.queryForList(
            DELETED_ALBUMS_CTE +
            "SELECT DATE(p.created_at) AS date, COUNT(*) AS uploads " +
            "FROM photos p JOIN albums a ON a.id = p.album_id " +
            "WHERE a.user_id = ? AND p.deleted_at IS NULL AND p.album_id NOT IN (SELECT id FROM deleted_albums) " +
            "AND p.created_at >= ? " +
            "GROUP BY DATE(p.created_at) ORDER BY DATE(p.created_at) ASC",
            ownerId, Date.valueOf(since));

        long totalPhotos = toLong(totals.get("totalActivePhotos"));
        long publicPhotos = toLong(publicPart.get("publicActivePhotos"));
        long totalAlbums = toLong(totals.get("totalActiveAlbums"));
        long publicAlbums = toLong(publicPart.get("publicActiveAlbums"));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("username", username);
        result.put("totalActivePhotos", totalPhotos);
        result.put("publicActivePhotos", publicPhotos);
        result.put("privateActivePhotos", Math.max(0, totalPhotos - publicPhotos));
        result.put("totalActiveAlbums", totalAlbums);
        result.put("publicActiveAlbums", publicAlbums);
        result.put("privateActiveAlbums", Math.max(0, totalAlbums - publicAlbums));
        result.put("followers", toLong(totals.get("followers")));
        result.put("following", toLong(totals.get("following")));
        result.put("totalLikesReceived", toLong(totals.get("totalLikesReceived")));
        result.put("totalCommentsReceived", toLong(totals.get("totalCommentsReceived")));
        result.put("totalViewsReceived", toLong(totals.get("totalViewsReceived")));
        result.put("topLikedPhotos", topLikedPhotos);
        result.put("recentUploadActivity", recentActivity);
        return result;
    }

    private static long toLong(Object value) {
        return value instanceof Number n ? n.longValue() : 0L;
    }
}
