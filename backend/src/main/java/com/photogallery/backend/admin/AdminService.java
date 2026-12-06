package com.photogallery.backend.admin;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Server-side checks use current database state, never a role supplied by the client. */
@Service
public class AdminService {
    private static final String PUBLIC_ALBUMS = "WITH RECURSIVE hidden_albums AS (" +
        "SELECT id FROM albums WHERE privacy=1 OR deleted_at IS NOT NULL OR effective_deleted=1 " +
        "UNION DISTINCT SELECT a.id FROM albums a JOIN hidden_albums h ON a.parent_album_id=h.id) ";
    private final JdbcTemplate jdbc;
    public AdminService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    private ResponseStatusException error(HttpStatus status,String message) { return new ResponseStatusException(status,message); }
    private long number(Object x) { return x instanceof Boolean b ? (b ? 1 : 0) : ((Number)x).longValue(); }
    private Map<String,Object> actor(String username) {
        if (username==null) throw error(HttpStatus.UNAUTHORIZED,"Login required");
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT u.id, COALESCE(s.role,'USER') AS role, COALESCE(s.suspended,0) AS suspended FROM users u LEFT JOIN user_security s ON s.user_id=u.id WHERE u.username=?",username);
        if(rows.isEmpty()) throw error(HttpStatus.UNAUTHORIZED,"Login required");
        Map<String,Object> row=rows.get(0);
        if(!"ADMIN".equals(row.get("role")) || number(row.get("suspended"))!=0) throw error(HttpStatus.FORBIDDEN,"Administrator access required");
        return row;
    }
    private int limit(int n) { if(n<1||n>100) throw error(HttpStatus.BAD_REQUEST,"Invalid page size"); return n; }
    private int offset(int page,int size) { if(page<0 || (long)page*size>Integer.MAX_VALUE) throw error(HttpStatus.BAD_REQUEST,"Invalid page"); return page*size; }
    private String query(String q) { if(q!=null && q.length()>100) throw error(HttpStatus.BAD_REQUEST,"Search is too long"); return "%"+(q==null?"":q.trim())+"%"; }
    private String reason(String value) {
        if(value==null || value.isBlank() || value.trim().length()>500) throw error(HttpStatus.BAD_REQUEST,"Reason must contain 1 to 500 characters");
        return value.trim();
    }
    private void audit(long admin,String action,String type,long target,String why) {
        jdbc.update("INSERT INTO moderation_actions(administrator_id,action_type,target_type,target_id,reason) VALUES (?,?,?,?,?)",admin,action,type,target,why);
    }
    @Transactional(readOnly=true) public Map<String,Object> dashboard(String username) {
        actor(username);
        return jdbc.queryForMap(
            "SELECT (SELECT COUNT(*) FROM users) AS users, " +
            "(SELECT COUNT(*) FROM user_security WHERE suspended=1) AS suspendedUsers, " +
            "(SELECT COUNT(*) FROM photos WHERE deleted_at IS NULL) AS photos, " +
            "(SELECT COUNT(*) FROM photos WHERE deleted_at IS NULL AND moderation_hidden=1) AS hiddenPhotos, " +
            "(SELECT COUNT(*) FROM comments WHERE moderation_hidden=0) AS comments, " +
            "(SELECT COUNT(*) FROM categories) AS categories");
    }
    @Transactional(readOnly=true) public List<Map<String,Object>> users(String username,String q,int page,int size) {
        actor(username); limit(size);
        return jdbc.queryForList("SELECT u.id,u.username,COALESCE(s.role,'USER') AS role,COALESCE(s.suspended,0) AS suspended FROM users u LEFT JOIN user_security s ON s.user_id=u.id WHERE u.username LIKE ? ORDER BY u.id LIMIT ? OFFSET ?",query(q),size,offset(page,size));
    }
    @Transactional(readOnly=true) public List<Map<String,Object>> photos(String username,String q,int page,int size) {
        actor(username); limit(size);
        return jdbc.queryForList(PUBLIC_ALBUMS+"SELECT p.id,p.title,u.username AS ownerUsername,p.moderation_hidden AS hidden FROM photos p JOIN albums a ON a.id=p.album_id JOIN users u ON u.id=a.user_id WHERE p.deleted_at IS NULL AND p.album_id NOT IN (SELECT id FROM hidden_albums) AND p.title LIKE ? ORDER BY p.id DESC LIMIT ? OFFSET ?",query(q),size,offset(page,size));
    }
    @Transactional(readOnly=true) public List<Map<String,Object>> comments(String username,int page,int size) {
        actor(username); limit(size);
        return jdbc.queryForList(PUBLIC_ALBUMS+"SELECT c.id,c.content,c.photo_id AS photoId,u.username,c.moderation_hidden AS hidden FROM comments c JOIN photos p ON p.id=c.photo_id JOIN users u ON u.id=c.user_id WHERE p.deleted_at IS NULL AND p.album_id NOT IN (SELECT id FROM hidden_albums) ORDER BY c.id DESC LIMIT ? OFFSET ?",size,offset(page,size));
    }
    @Transactional(readOnly=true) public List<Map<String,Object>> auditLog(String username,int page,int size) {
        actor(username); limit(size);
        return jdbc.queryForList("SELECT m.id,u.username AS administrator,m.action_type AS action,m.target_type AS targetType,m.target_id AS targetId,m.reason,m.created_at AS createdAt FROM moderation_actions m JOIN users u ON u.id=m.administrator_id ORDER BY m.id DESC LIMIT ? OFFSET ?",size,offset(page,size));
    }
    @Transactional public void suspend(String username,long target,boolean suspended,String why) {
        long admin=number(actor(username).get("id")); why=reason(why);
        if(admin==target) throw error(HttpStatus.BAD_REQUEST,"Cannot suspend yourself");
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT u.id,COALESCE(s.role,'USER') AS role FROM users u LEFT JOIN user_security s ON s.user_id=u.id WHERE u.id=? FOR UPDATE",target);
        if(rows.isEmpty()) throw error(HttpStatus.NOT_FOUND,"User not found");
        if("ADMIN".equals(rows.get(0).get("role"))) throw error(HttpStatus.FORBIDDEN,"Administrators cannot suspend administrators");
        jdbc.update("INSERT INTO user_security(user_id,role,suspended) VALUES (?,'USER',?) ON DUPLICATE KEY UPDATE suspended=VALUES(suspended)",target,suspended);
        audit(admin,suspended?"SUSPEND_USER":"REACTIVATE_USER","USER",target,why);
    }
    @Transactional public void hidePhoto(String username,long id,boolean hidden,String why) {
        long admin=number(actor(username).get("id")); why=reason(why);
        // Moderation is restricted to public album trees; this does not expose private metadata.
        List<Map<String,Object>> visible=jdbc.queryForList(PUBLIC_ALBUMS+"SELECT p.id FROM photos p WHERE p.id=? AND p.deleted_at IS NULL AND p.album_id NOT IN (SELECT id FROM hidden_albums)",id);
        if(visible.isEmpty()) throw error(HttpStatus.NOT_FOUND,"Photo not found");
        jdbc.update("UPDATE photos SET moderation_hidden=? WHERE id=?",hidden,id);
        audit(admin,hidden?"HIDE_PHOTO":"UNHIDE_PHOTO","PHOTO",id,why);
    }
    @Transactional public void hideComment(String username,long id,boolean hidden,String why) {
        long admin=number(actor(username).get("id")); why=reason(why);
        List<Map<String,Object>> visible=jdbc.queryForList(PUBLIC_ALBUMS+"SELECT c.id FROM comments c JOIN photos p ON p.id=c.photo_id WHERE c.id=? AND p.deleted_at IS NULL AND p.album_id NOT IN (SELECT id FROM hidden_albums)",id);
        if(visible.isEmpty()) throw error(HttpStatus.NOT_FOUND,"Comment not found");
        jdbc.update("UPDATE comments SET moderation_hidden=? WHERE id=?",hidden,id);
        audit(admin,hidden?"HIDE_COMMENT":"UNHIDE_COMMENT","COMMENT",id,why);
    }
    @Transactional public void createCategory(String username,String name,String why) {
        long admin=number(actor(username).get("id")); why=reason(why);
        if(name==null || name.isBlank() || name.trim().length()>250) throw error(HttpStatus.BAD_REQUEST,"Invalid category name");
        try { jdbc.update("INSERT INTO categories(name) VALUES (?)",name.trim()); }
        catch(org.springframework.dao.DuplicateKeyException e) { throw error(HttpStatus.CONFLICT,"Category already exists"); }
        Long id=jdbc.queryForObject("SELECT id FROM categories WHERE name=?",Long.class,name.trim());
        audit(admin,"CREATE_CATEGORY","CATEGORY",id,why);
    }
    @Transactional public void renameCategory(String username,long id,String name,String why) {
        long admin=number(actor(username).get("id")); why=reason(why);
        if(name==null || name.isBlank() || name.trim().length()>250) throw error(HttpStatus.BAD_REQUEST,"Invalid category name");
        try { if(jdbc.update("UPDATE categories SET name=? WHERE id=?",name.trim(),id)==0) throw error(HttpStatus.NOT_FOUND,"Category not found"); }
        catch(org.springframework.dao.DuplicateKeyException e) { throw error(HttpStatus.CONFLICT,"Category already exists"); }
        audit(admin,"RENAME_CATEGORY","CATEGORY",id,why);
    }
    @Transactional public void deleteCategory(String username,long id,String why) {
        long admin=number(actor(username).get("id")); why=reason(why);
        if(jdbc.update("DELETE FROM categories WHERE id=?",id)==0) throw error(HttpStatus.NOT_FOUND,"Category not found");
        audit(admin,"DELETE_CATEGORY","CATEGORY",id,why);
    }
}
