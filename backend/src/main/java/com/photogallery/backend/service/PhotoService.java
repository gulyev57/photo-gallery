package com.photogallery.backend.service;

import com.photogallery.backend.cleanup.MediaCleanupService;
import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.Photo;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.PhotoRepository;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PhotoService {
    private static final Logger log = LoggerFactory.getLogger(PhotoService.class);
    private final PhotoRepository photos; private final AlbumRepository albums; private final JdbcTemplate jdbc;
    private final CloudinaryService cloud; private final TransactionTemplate transactions;
    private final MediaCleanupService cleanupService;
    @org.springframework.beans.factory.annotation.Autowired
    public PhotoService(PhotoRepository photos, AlbumRepository albums, JdbcTemplate jdbc, CloudinaryService cloud,
                        TransactionTemplate transactions, MediaCleanupService cleanupService) {
        this.photos=photos; this.albums=albums; this.jdbc=jdbc; this.cloud=cloud;
        this.transactions=transactions; this.cleanupService=cleanupService;
    }
    public PhotoService(PhotoRepository photos, AlbumRepository albums, JdbcTemplate jdbc, CloudinaryService cloud, TransactionTemplate transactions) {
        this(photos, albums, jdbc, cloud, transactions, null);
    }
    public record Input(String title, String description, String location, Long albumId, Long categoryId, String tags) {}
    public record View(Long id, String title, String description, String location, String imageUrl, String thumbnailUrl,
                       Long albumId, String ownerUsername, Long categoryId, List<String> tags, long likeCount, boolean liked) {}
    public record Page(List<View> content, boolean last, int number) {}
    private ResponseStatusException error(HttpStatus status, String message) { return new ResponseStatusException(status, message); }
    private boolean owner(Album a, String username) { return username != null && a.getOwner().getUsername().equalsIgnoreCase(username); }
    private boolean visible(Album a, String username) { return AlbumAccess.isVisible(a) && (owner(a, username) || AlbumAccess.isPublic(a)); }
    private Album album(Long id, String username, boolean mustOwn) {
        if (id == null) throw error(HttpStatus.BAD_REQUEST, "Album is required");
        Album a=albums.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Album not found"));
        if (!visible(a,username)) throw error(HttpStatus.NOT_FOUND,"Album not found");
        if (mustOwn && !owner(a,username)) throw error(HttpStatus.FORBIDDEN,"Not the album owner");
        return a;
    }
    private Photo photo(long id, String username, boolean mustOwn) {
        Photo p=photos.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND,"Photo not found"));
        if (p.getDeletedAt()!=null || !visible(p.getAlbum(),username)) throw error(HttpStatus.NOT_FOUND,"Photo not found");
        if (p.isModerationHidden() && !owner(p.getAlbum(),username)) throw error(HttpStatus.NOT_FOUND,"Photo not found");
        if (mustOwn && !owner(p.getAlbum(),username)) throw error(HttpStatus.FORBIDDEN,"Not the photo owner");
        return p;
    }
    private List<String> tags(long id) {
        return jdbc.queryForList("SELECT t.tag FROM tags t JOIN photo_tags pt ON t.id=pt.tag_id WHERE pt.photo_id=? ORDER BY t.tag", String.class, id);
    }
    private View view(Photo p, String username) {
        Long id=p.getId();
        Long count=jdbc.queryForObject("SELECT COUNT(*) FROM likes WHERE photo_id=?",Long.class,id);
        boolean liked=username!=null && Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM likes l JOIN users u ON u.id=l.user_id WHERE l.photo_id=? AND u.username=?)",Boolean.class,id,username));
        return new View(id,p.getTitle(),p.getDescription(),p.getLocation(),"/api/photos/"+id+"/image?size=full","/api/photos/"+id+"/image?size=thumb",p.getAlbum().getId(),p.getAlbum().getOwner().getUsername(),p.getCategoryId(),tags(id),count==null?0:count,liked);
    }
    @Transactional(readOnly=true) public View get(long id, String username) { return view(photo(id,username,false),username); }
    @Transactional(readOnly=true) public String publicId(long id, String username) { return photo(id,username,false).getPublicId(); }
    @Transactional(readOnly=true) public Page list(String username, String search, Long category, String tag, Long albumId, int page, int size) {
        if (page<0 || size<1 || size>100) throw error(HttpStatus.BAD_REQUEST,"Invalid page or size");
        if (albumId!=null) album(albumId,username,false);
        String needle=search==null?"":search.trim().toLowerCase(Locale.ROOT);
        String tagNeedle=tag==null?"":tag.trim();
        List<View> matches=photos.findByDeletedAtIsNullOrderByIdDesc().stream().filter(p -> visible(p.getAlbum(),username))
            .filter(p -> !p.isModerationHidden() || (albumId!=null && owner(p.getAlbum(),username)))
            .filter(p -> albumId==null || albumId.equals(p.getAlbum().getId()))
            .filter(p -> category==null || category.equals(p.getCategoryId()))
            .filter(p -> needle.isEmpty() || (p.getTitle()+" "+(p.getDescription()==null?"":p.getDescription())+" "+(p.getLocation()==null?"":p.getLocation())).toLowerCase(Locale.ROOT).contains(needle))
            .filter(p -> tagNeedle.isEmpty() || tags(p.getId()).stream().anyMatch(t -> t.equalsIgnoreCase(tagNeedle)))
            .map(p -> view(p,username)).toList();
        long offset=(long)page*size; int from=(int)Math.min(matches.size(),offset); int to=Math.min(matches.size(),from+size);
        return new Page(matches.subList(from,to),to==matches.size(),page);
    }
    private void validate(Input in) {
        if (in==null || in.title()==null || in.title().isBlank() || in.title().trim().length()>150) throw error(HttpStatus.BAD_REQUEST,"Title must contain 1 to 150 characters");
        if (in.location()!=null && in.location().length()>255) throw error(HttpStatus.BAD_REQUEST,"Location is too long");
        if (in.description()!=null && in.description().length()>10000) throw error(HttpStatus.BAD_REQUEST,"Description is too long");
        parseTags(in.tags());
        if (in.categoryId()!=null && !Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM categories WHERE id=?)",Boolean.class,in.categoryId())))
            throw error(HttpStatus.BAD_REQUEST,"Category does not exist");
    }
    private Set<String> parseTags(String text) {
        Set<String> result=new LinkedHashSet<>();
        if (text==null || text.isBlank()) return result;
        for (String part : text.split(",")) {
            String value=part.trim().toLowerCase(Locale.ROOT);
            if (value.isEmpty()) continue;
            if (value.length()>100 || result.size()>=20) throw error(HttpStatus.BAD_REQUEST,"At most 20 tags of 100 characters are allowed");
            result.add(value);
        }
        return result;
    }
    private void apply(Photo p, Input in, String username) {
        validate(in); p.setAlbum(album(in.albumId(),username,true)); p.setTitle(in.title().trim()); p.setDescription(in.description()); p.setLocation(in.location()); p.setCategoryId(in.categoryId());
    }
    private void replaceTags(long photoId, String text) {
        jdbc.update("DELETE FROM photo_tags WHERE photo_id=?",photoId);
        for (String tag:parseTags(text)) {
            jdbc.update("INSERT INTO tags(tag) VALUES (?) ON DUPLICATE KEY UPDATE id=LAST_INSERT_ID(id)",tag);
            Long id=jdbc.queryForObject("SELECT id FROM tags WHERE tag=?",Long.class,tag);
            jdbc.update("INSERT INTO photo_tags(photo_id,tag_id) VALUES (?,?)",photoId,id);
        }
    }
    public View create(String username, Input in, MultipartFile file) {
        CloudinaryService.validateImage(file);
        transactions.executeWithoutResult(status -> { validate(in); album(in.albumId(),username,true); });
        String publicId=cloud.upload(file);
        try {
            return transactions.execute(status -> {
                Photo p=new Photo(); p.setPublicId(publicId); apply(p,in,username); photos.saveAndFlush(p); replaceTags(p.getId(),in.tags()); return view(p,username);
            });
        } catch (RuntimeException ex) {
            try { cloud.delete(publicId); }
            catch (Exception cleanup) {
                log.error("Cloudinary compensation failed for restricted asset {}", publicId);
                if (cleanupService != null) {
                    try { cleanupService.enqueueOrphanAsset(publicId, cleanup.getMessage()); }
                    catch (Exception persistEx) { log.error("Failed to persist orphan cleanup job for {}", publicId); }
                }
            }
            throw ex;
        }
    }
    @Transactional public View update(long id, String username, Input in) {
        Photo p=photo(id,username,true); apply(p,in,username); replaceTags(id,in.tags()); photos.flush(); return view(p,username);
    }
    @Transactional public void delete(long id, String username) { photo(id,username,true).setDeletedAt(LocalDateTime.now()); }
}
