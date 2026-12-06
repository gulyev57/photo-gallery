package com.photogallery.backend.v2social;

import com.photogallery.backend.social.SocialService;
import com.photogallery.backend.v2notifications.NotificationWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Private collections reference existing photos. Visibility is checked again when reading them. */
@Service
public class FollowCollectionService {
    private static final String HIDDEN_ALBUMS_CTE = "WITH RECURSIVE hidden_albums AS (" +
        "SELECT id FROM albums WHERE privacy=1 OR deleted_at IS NOT NULL OR effective_deleted=1 " +
        "UNION DISTINCT SELECT a.id FROM albums a JOIN hidden_albums h ON a.parent_album_id=h.id) ";
    private final JdbcTemplate jdbc;
    private final SocialService visibility;
    private final NotificationWriter notifications;
    public FollowCollectionService(JdbcTemplate jdbc, SocialService visibility, NotificationWriter notifications) { this.jdbc=jdbc; this.visibility=visibility; this.notifications=notifications; }
    private ResponseStatusException error(HttpStatus status,String message) { return new ResponseStatusException(status,message); }
    private long id(String username) {
        if (username==null) throw error(HttpStatus.UNAUTHORIZED,"Login required");
        try { return jdbc.queryForObject("SELECT id FROM users WHERE username = ?",Long.class,username); }
        catch (EmptyResultDataAccessException ex) { throw error(HttpStatus.NOT_FOUND,"User not found"); }
    }
    private long collection(String username,long collectionId) {
        try { return jdbc.queryForObject("SELECT id FROM collections WHERE id = ? AND owner_id = ?",Long.class,collectionId,id(username)); }
        catch (EmptyResultDataAccessException ex) { throw error(HttpStatus.NOT_FOUND,"Collection not found"); }
    }
    private String name(String value) {
        if (value==null || value.isBlank() || value.trim().length()>100) throw error(HttpStatus.BAD_REQUEST,"Name must contain 1 to 100 characters");
        return value.trim();
    }
    private int page(int value) { if(value<0 || value>100000) throw error(HttpStatus.BAD_REQUEST,"Invalid page"); return value; }

    @Transactional public void follow(String username,String target) {
        long follower=id(username), followed=id(target);
        if(follower==followed) throw error(HttpStatus.BAD_REQUEST,"Cannot follow yourself");
        try { jdbc.update("INSERT INTO follows(follower_id, followed_id) VALUES (?, ?)",follower,followed); }
        catch (DuplicateKeyException ex) { throw error(HttpStatus.CONFLICT,"Already following"); }
        notifications.create(followed,follower,"FOLLOW","USER",follower);
    }
    @Transactional public void unfollow(String username,String target) {
        jdbc.update("DELETE FROM follows WHERE follower_id = ? AND followed_id = ?",id(username),id(target));
    }
    public Map<String,Object> counts(String username,String viewer) {
        long target=id(username);
        Long followers=jdbc.queryForObject("SELECT COUNT(*) FROM follows WHERE followed_id = ?",Long.class,target);
        Long following=jdbc.queryForObject("SELECT COUNT(*) FROM follows WHERE follower_id = ?",Long.class,target);
        boolean followed=viewer!=null && Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM follows WHERE follower_id = ? AND followed_id = ?)",Boolean.class,id(viewer),target));
        return Map.of("followers",followers,"following",following,"followed",followed);
    }
    public List<Map<String,Object>> people(String username,boolean followers,int page) {
        long owner=id(username); int offset=page(page)*50;
        String join=followers ? "f.follower_id" : "f.followed_id";
        String filter=followers ? "f.followed_id" : "f.follower_id";
        return jdbc.queryForList("SELECT u.id,u.username,u.bio,u.profile_image_url AS profileImageUrl FROM follows f JOIN users u ON u.id="+join+" WHERE "+filter+"=? ORDER BY u.username LIMIT 50 OFFSET ?",owner,offset);
    }
    @Transactional public long create(String username,String title) {
        long owner=id(username); String valid=name(title);
        try { jdbc.update("INSERT INTO collections(owner_id,name) VALUES (?,?)",owner,valid); }
        catch(DuplicateKeyException ex) { throw error(HttpStatus.CONFLICT,"Collection name already exists"); }
        return jdbc.queryForObject("SELECT id FROM collections WHERE owner_id = ? AND name = ?",Long.class,owner,valid);
    }
    @Transactional public long favorites(String username) {
        long owner=id(username);
        jdbc.update("INSERT INTO collections(owner_id,name) VALUES (?, 'Favorites') ON DUPLICATE KEY UPDATE id=id",owner);
        return jdbc.queryForObject("SELECT id FROM collections WHERE owner_id = ? AND name = ?",Long.class,owner,"Favorites");
    }
    public List<Map<String,Object>> collections(String username) {
        return jdbc.queryForList("SELECT id,name,created_at AS createdAt,updated_at AS updatedAt FROM collections WHERE owner_id = ? ORDER BY name LIMIT 200",id(username));
    }
    @Transactional public void rename(String username,long collectionId,String title) {
        long cid=collection(username,collectionId);
        try { jdbc.update("UPDATE collections SET name = ? WHERE id = ?",name(title),cid); }
        catch(DuplicateKeyException ex) { throw error(HttpStatus.CONFLICT,"Collection name already exists"); }
    }
    @Transactional public void delete(String username,long collectionId) {
        jdbc.update("DELETE FROM collections WHERE id = ?",collection(username,collectionId));
    }
    @Transactional public void addPhoto(String username,long collectionId,long photoId) {
        long cid=collection(username,collectionId); visibility.requireVisiblePhoto(photoId,username);
        try { jdbc.update("INSERT INTO collection_photos(collection_id,photo_id) VALUES (?,?)",cid,photoId); }
        catch(DuplicateKeyException ex) { throw error(HttpStatus.CONFLICT,"Photo already saved"); }
    }
    @Transactional public void removePhoto(String username,long collectionId,long photoId) {
        jdbc.update("DELETE FROM collection_photos WHERE collection_id = ? AND photo_id = ?",collection(username,collectionId),photoId);
    }
    public List<Long> photos(String username,long collectionId,int page) {
        long cid=collection(username,collectionId); int offset=page(page)*50;
        List<Long> ids=jdbc.queryForList("SELECT photo_id FROM collection_photos WHERE collection_id = ? ORDER BY created_at DESC, photo_id DESC LIMIT 50 OFFSET ?",Long.class,cid,offset);
        List<Long> result=new ArrayList<>();
        for (long photoId:ids) {
            try { visibility.requireVisiblePhoto(photoId,username); result.add(photoId); }
            catch (ResponseStatusException ex) { if(ex.getStatusCode().value()!=404) throw ex; }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> collectionPhotoItems(String username, long collectionId, int page) {
        List<Long> visibleIds = photos(username, collectionId, page);
        if (visibleIds.isEmpty()) return List.of();
        long viewerId = id(username);
        String placeholders = String.join(",", visibleIds.stream().map(v -> "?").toList());
        Object[] args = new Object[visibleIds.size() + 1];
        args[0] = viewerId;
        for (int i = 0; i < visibleIds.size(); i++) args[i + 1] = visibleIds.get(i);
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT p.id, p.title, p.description, p.location, p.album_id AS albumId, u.username AS ownerUsername, " +
            "p.category_id AS categoryId, " +
            "(SELECT COUNT(*) FROM likes l WHERE l.photo_id = p.id) AS likeCount, " +
            "EXISTS(SELECT 1 FROM likes l WHERE l.photo_id = p.id AND l.user_id = ?) AS liked " +
            "FROM photos p JOIN albums a ON a.id = p.album_id JOIN users u ON u.id = a.user_id " +
            "WHERE p.id IN (" + placeholders + ")", args);
        Map<Long, Map<String, Object>> byId = new java.util.HashMap<>();
        for (Map<String, Object> r : rows) {
            long pid = ((Number) r.get("id")).longValue();
            Map<String, Object> item = new java.util.LinkedHashMap<>(r);
            item.put("imageUrl", "/api/photos/" + pid + "/image?size=full");
            item.put("thumbnailUrl", "/api/photos/" + pid + "/image?size=thumb");
            item.put("liked", toBool(r.get("liked")));
            byId.put(pid, item);
        }
        List<Map<String, Object>> ordered = new ArrayList<>();
        for (Long pid : visibleIds) {
            if (byId.containsKey(pid)) ordered.add(byId.get(pid));
        }
        return ordered;
    }

    @Transactional(readOnly = true)
    public List<Long> collectionsContainingPhoto(String username, long photoId) {
        long owner = id(username);
        visibility.requireVisiblePhoto(photoId, username);
        return jdbc.queryForList(
            "SELECT c.id FROM collections c JOIN collection_photos cp ON cp.collection_id = c.id " +
            "WHERE c.owner_id = ? AND cp.photo_id = ? ORDER BY c.name",
            Long.class, owner, photoId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> followingFeed(String username, int page, int size) {
        long viewerId = id(username);
        if (page < 0 || size < 1 || size > 50) throw error(HttpStatus.BAD_REQUEST, "Invalid page or size");
        int offset = page * size;
        List<Map<String, Object>> rows = jdbc.queryForList(
            HIDDEN_ALBUMS_CTE +
            "SELECT p.id, p.title, p.description, p.location, p.album_id AS albumId, u.username AS ownerUsername, " +
            "p.category_id AS categoryId, " +
            "(SELECT COUNT(*) FROM likes l WHERE l.photo_id = p.id) AS likeCount, " +
            "EXISTS(SELECT 1 FROM likes l WHERE l.photo_id = p.id AND l.user_id = ?) AS liked " +
            "FROM photos p " +
            "JOIN albums a ON a.id = p.album_id " +
            "JOIN users u ON u.id = a.user_id " +
            "JOIN follows f ON f.followed_id = u.id AND f.follower_id = ? " +
            "LEFT JOIN user_security us ON us.user_id = u.id " +
            "WHERE p.deleted_at IS NULL AND p.moderation_hidden = 0 " +
            "AND COALESCE(us.suspended, 0) = 0 " +
            "AND p.album_id NOT IN (SELECT id FROM hidden_albums) " +
            "ORDER BY p.id DESC LIMIT ? OFFSET ?",
            viewerId, viewerId, size + 1, offset);
        boolean last = rows.size() <= size;
        List<Map<String, Object>> slice = last ? rows : rows.subList(0, size);
        List<Map<String, Object>> content = new ArrayList<>(slice.size());
        for (Map<String, Object> r : slice) {
            long pid = ((Number) r.get("id")).longValue();
            Map<String, Object> item = new java.util.LinkedHashMap<>(r);
            item.put("imageUrl", "/api/photos/" + pid + "/image?size=full");
            item.put("thumbnailUrl", "/api/photos/" + pid + "/image?size=thumb");
            item.put("liked", toBool(r.get("liked")));
            content.add(item);
        }
        return Map.of("content", content, "last", last, "number", page);
    }

    private static boolean toBool(Object value) {
        if (value instanceof Boolean b) return b;
        return value instanceof Number n && n.intValue() != 0;
    }
}
