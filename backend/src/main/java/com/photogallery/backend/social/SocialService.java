package com.photogallery.backend.social;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Operations on the schema's social tables. Every photo operation checks its album ancestry. */
@Service
public class SocialService {
    private final JdbcTemplate jdbc;
    public SocialService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private ResponseStatusException error(HttpStatus status, String message) { return new ResponseStatusException(status, message); }
    private long userId(String username) {
        if (username == null) throw error(HttpStatus.UNAUTHORIZED, "Login required");
        try { return jdbc.queryForObject("SELECT id FROM users WHERE username = ?", Long.class, username); }
        catch (EmptyResultDataAccessException ex) { throw error(HttpStatus.UNAUTHORIZED, "Login required"); }
    }
    private String valid(String value, int max, String field) {
        if (value == null || value.isBlank() || value.trim().length() > max)
            throw error(HttpStatus.BAD_REQUEST, field + " must contain 1 to " + max + " characters");
        return value.trim();
    }
    private Map<String,Object> one(String sql, Object... args) {
        List<Map<String,Object>> rows = jdbc.queryForList(sql, args);
        if (rows.isEmpty()) throw error(HttpStatus.NOT_FOUND, "Resource not found");
        return rows.get(0);
    }
    private long number(Object value) {
        if (value instanceof Boolean flag) return flag ? 1 : 0;
        return ((Number)value).longValue();
    }

    /** Reject deleted photos and albums, including hidden or deleted ancestors. */
    public void requireVisiblePhoto(long photoId, String username) {
        Map<String,Object> photo = one("SELECT album_id FROM photos WHERE id = ? AND deleted_at IS NULL", photoId);
        Long albumId = number(photo.get("album_id"));
        Long viewer = username == null ? null : userId(username);
        Set<Long> seen = new HashSet<>();
        while (albumId != null) {
            if (!seen.add(albumId)) throw error(HttpStatus.NOT_FOUND, "Resource not found");
            Map<String,Object> album = one("SELECT user_id, parent_album_id, privacy, deleted_at, effective_deleted FROM albums WHERE id = ?", albumId);
            if (album.get("deleted_at") != null || number(album.get("effective_deleted")) != 0)
                throw error(HttpStatus.NOT_FOUND, "Resource not found");
            boolean owner = viewer != null && viewer.longValue() == number(album.get("user_id"));
            if (number(album.get("privacy")) != 0 && !owner) throw error(HttpStatus.NOT_FOUND, "Resource not found");
            Object parent = album.get("parent_album_id");
            albumId = parent == null ? null : number(parent);
        }
    }

    @Transactional
    public void like(long photoId, String username) {
        requireVisiblePhoto(photoId, username);
        long user = userId(username);
        try { jdbc.update("INSERT INTO likes(photo_id,user_id) VALUES (?,?)", photoId, user); }
        catch (DuplicateKeyException ex) { throw error(HttpStatus.CONFLICT, "Photo already liked"); }
    }
    @Transactional
    public void unlike(long photoId, String username) {
        requireVisiblePhoto(photoId, username);
        jdbc.update("DELETE FROM likes WHERE photo_id = ? AND user_id = ?", photoId, userId(username));
    }
    public List<Map<String,Object>> comments(long photoId, String username) {
        requireVisiblePhoto(photoId, username);
        return jdbc.queryForList("SELECT c.id, c.photo_id AS photoId, c.user_id AS userId, u.username, c.content, c.created_at AS createdAt, c.updated_at AS updatedAt FROM comments c JOIN users u ON u.id = c.user_id WHERE c.photo_id = ? ORDER BY c.created_at, c.id", photoId);
    }
    @Transactional
    public void addComment(long photoId, String username, String content) {
        requireVisiblePhoto(photoId, username);
        jdbc.update("INSERT INTO comments(user_id,photo_id,content) VALUES (?,?,?)", userId(username), photoId, valid(content, 250, "Comment"));
    }
    @Transactional
    public void updateComment(long id, String username, String content) {
        Map<String,Object> comment = one("SELECT user_id, photo_id FROM comments WHERE id = ?", id);
        requireVisiblePhoto(number(comment.get("photo_id")), username);
        if (number(comment.get("user_id")) != userId(username)) throw error(HttpStatus.FORBIDDEN, "Not your comment");
        jdbc.update("UPDATE comments SET content = ? WHERE id = ?", valid(content, 250, "Comment"), id);
    }
    @Transactional
    public void deleteComment(long id, String username) {
        Map<String,Object> comment = one("SELECT user_id, photo_id FROM comments WHERE id = ?", id);
        requireVisiblePhoto(number(comment.get("photo_id")), username);
        if (number(comment.get("user_id")) != userId(username)) throw error(HttpStatus.FORBIDDEN, "Not your comment");
        jdbc.update("DELETE FROM comments WHERE id = ?", id);
    }
    @Transactional
    public void sendContact(String username, long requesteeId, String message) {
        long requester = userId(username);
        if (requester == requesteeId) throw error(HttpStatus.BAD_REQUEST, "Cannot contact yourself");
        one("SELECT id FROM users WHERE id = ?", requesteeId);
        jdbc.update("INSERT INTO contact_requests(requester_id,requestee_id,message,status) VALUES (?,?,?,0)", requester, requesteeId, valid(message, 5000, "Message"));
    }
    public List<Map<String,Object>> contacts(String username, boolean incoming) {
        String side = incoming ? "requestee_id" : "requester_id";
        return jdbc.queryForList("SELECT c.id, c.requester_id AS requesterId, sender.username AS requesterUsername, c.requestee_id AS requesteeId, receiver.username AS requesteeUsername, c.message, c.status, c.created_at AS createdAt, c.updated_at AS updatedAt FROM contact_requests c JOIN users sender ON sender.id=c.requester_id JOIN users receiver ON receiver.id=c.requestee_id WHERE c." + side + " = ? ORDER BY c.created_at DESC, c.id DESC", userId(username));
    }
    @Transactional
    public void respond(long id, String username, int status) {
        if (status != 1 && status != 2) throw error(HttpStatus.BAD_REQUEST, "Status must be 1 (accepted) or 2 (rejected)");
        Map<String,Object> request = one("SELECT requestee_id, status FROM contact_requests WHERE id = ?", id);
        if (number(request.get("requestee_id")) != userId(username)) throw error(HttpStatus.FORBIDDEN, "Not your request");
        if (number(request.get("status")) != 0) throw error(HttpStatus.CONFLICT, "Request has already been answered");
        int updated = jdbc.update("UPDATE contact_requests SET status = ? WHERE id = ? AND status = 0", status, id);
        if (updated == 0) throw error(HttpStatus.CONFLICT, "Request has already been answered");
    }
    public List<Map<String,Object>> categories() { return jdbc.queryForList("SELECT id, name FROM categories ORDER BY name"); }
    public List<Map<String,Object>> tags() { return jdbc.queryForList("SELECT id, tag FROM tags ORDER BY tag"); }
}
