package com.photogallery.backend.v2notifications;

import com.photogallery.backend.social.SocialService;
import java.util.ArrayList;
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
 * Owner-scoped persistent notifications. Target visibility is rechecked on every read
 * so private, deleted, or moderated targets are never leaked through notification links.
 */
@Service
public class NotificationService {
    private static final int PAGE_SIZE = 50;
    private final JdbcTemplate jdbc;
    private final SocialService visibility;

    public NotificationService(JdbcTemplate jdbc, SocialService visibility) {
        this.jdbc = jdbc;
        this.visibility = visibility;
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }

    private long userId(String username) {
        if (username == null) throw error(HttpStatus.UNAUTHORIZED, "Login required");
        try {
            Long id = jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username);
            if (id == null) throw error(HttpStatus.UNAUTHORIZED, "Login required");
            return id;
        } catch (EmptyResultDataAccessException ex) {
            throw error(HttpStatus.UNAUTHORIZED, "Login required");
        }
    }

    private int offset(int page) {
        if (page < 0 || page > 100000) throw error(HttpStatus.BAD_REQUEST, "Invalid page");
        return page * PAGE_SIZE;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(String username, int page) {
        long recipientId = userId(username);
        int off = offset(page);
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT n.id, u.username AS actor, n.event_type AS eventType, n.target_type AS targetType, " +
            "n.target_id AS targetId, n.created_at AS createdAt, n.read_at AS readAt " +
            "FROM notifications n JOIN users u ON u.id = n.actor_id " +
            "WHERE n.recipient_id = ? ORDER BY n.created_at DESC, n.id DESC LIMIT 50 OFFSET ?",
            recipientId, off);

        List<Map<String, Object>> safe = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            safe.add(sanitize(row, username));
        }
        return safe;
    }

    private Map<String, Object> sanitize(Map<String, Object> row, String username) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", row.get("id"));
        item.put("actor", row.get("actor"));
        item.put("eventType", row.get("eventType"));
        item.put("targetType", row.get("targetType"));
        item.put("createdAt", row.get("createdAt"));
        item.put("readAt", row.get("readAt"));
        item.put("read", row.get("readAt") != null);

        String targetType = row.get("targetType") == null ? "" : row.get("targetType").toString();
        Long targetId = row.get("targetId") instanceof Number n ? n.longValue() : null;
        String actor = row.get("actor") == null ? null : row.get("actor").toString();

        if ("PHOTO".equals(targetType) && targetId != null) {
            if (isPhotoVisible(targetId, username)) {
                item.put("targetId", targetId);
                item.put("url", "/photos/" + targetId);
                item.put("available", true);
            } else {
                item.put("available", false);
            }
        } else if ("COMMENT".equals(targetType) && targetId != null) {
            Long photoId = resolveVisibleCommentPhoto(targetId, username);
            if (photoId != null) {
                item.put("targetId", targetId);
                item.put("url", "/photos/" + photoId);
                item.put("available", true);
            } else {
                item.put("available", false);
            }
        } else if ("USER".equals(targetType) && actor != null) {
            item.put("targetId", targetId);
            item.put("url", "/users/" + actor);
            item.put("available", true);
        } else if ("CONTACT".equals(targetType)) {
            item.put("targetId", targetId);
            item.put("url", "/contacts");
            item.put("available", true);
        } else {
            item.put("available", false);
        }
        return item;
    }

    private boolean isPhotoVisible(long photoId, String username) {
        try {
            visibility.requireVisiblePhoto(photoId, username);
            return true;
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode().value() == 404) return false;
            throw ex;
        }
    }

    private Long resolveVisibleCommentPhoto(long commentId, String username) {
        List<Long> photoIds = jdbc.queryForList(
            "SELECT photo_id FROM comments WHERE id = ? AND moderation_hidden = 0",
            Long.class, commentId);
        if (photoIds.isEmpty()) return null;
        long photoId = photoIds.get(0);
        return isPhotoVisible(photoId, username) ? photoId : null;
    }

    @Transactional(readOnly = true)
    public long unreadCount(String username) {
        long recipientId = userId(username);
        Long count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND read_at IS NULL",
            Long.class, recipientId);
        return count == null ? 0 : count;
    }

    @Transactional
    public void markRead(String username, long notificationId) {
        long recipientId = userId(username);
        int updated = jdbc.update(
            "UPDATE notifications SET read_at = COALESCE(read_at, CURRENT_TIMESTAMP) WHERE id = ? AND recipient_id = ?",
            notificationId, recipientId);
        if (updated == 0) throw error(HttpStatus.NOT_FOUND, "Notification not found");
    }

    @Transactional
    public void markAllRead(String username) {
        long recipientId = userId(username);
        jdbc.update(
            "UPDATE notifications SET read_at = CURRENT_TIMESTAMP WHERE recipient_id = ? AND read_at IS NULL",
            recipientId);
    }
}
