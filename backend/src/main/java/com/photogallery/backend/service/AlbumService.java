package com.photogallery.backend.service;

import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AlbumService {
    private final AlbumRepository albums; private final UserRepository users; private final JdbcTemplate jdbc;
    public AlbumService(AlbumRepository albums, UserRepository users, JdbcTemplate jdbc) { this.albums=albums; this.users=users; this.jdbc=jdbc; }
    public record View(Long id, String name, String description, Long parentId, boolean master,
                       @com.fasterxml.jackson.annotation.JsonProperty("private") boolean privateAlbum, String ownerUsername) {}
    private User user(String username) { return users.findByUsernameIgnoreCase(username).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "User not found")); }
    private ResponseStatusException error(HttpStatus status, String message) { return new ResponseStatusException(status, message); }
    private Album find(Long id) { return albums.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Album not found")); }
    private boolean owner(Album a, String username) { return username != null && a.getOwner().getUsername().equalsIgnoreCase(username); }
    private Album visible(Long id, String username) {
        Album a=find(id);
        if (!AlbumAccess.isVisible(a) || (!owner(a,username) && !AlbumAccess.isPublic(a))) throw error(HttpStatus.NOT_FOUND,"Album not found");
        return a;
    }
    private Album owned(Long id, String username) {
        Album a=visible(id,username);
        if (!owner(a,username)) throw error(HttpStatus.FORBIDDEN,"Not the album owner");
        return a;
    }
    private View view(Album a) { return new View(a.getId(),a.getTitle(),a.getDescription(),a.getParent()==null?null:a.getParent().getId(),a.isMaster(),a.isPrivacy(),a.getOwner().getUsername()); }
    @Transactional(readOnly=true) public View get(Long id, String username) { return view(visible(id,username)); }
    @Transactional(readOnly=true) public List<View> list(String ownerUsername, Long parentId, String viewer) {
        if (ownerUsername == null && viewer == null) throw error(HttpStatus.BAD_REQUEST,"username is required");
        User owner=user(ownerUsername != null ? ownerUsername : viewer);
        return albums.findByOwnerId(owner.getId()).stream().filter(AlbumAccess::isVisible)
            .filter(a -> viewer != null && owner.getUsername().equalsIgnoreCase(viewer) || AlbumAccess.isPublic(a))
            .filter(a -> parentId == null || (a.getParent()!=null && parentId.equals(a.getParent().getId())))
            .map(this::view).toList();
    }
    @Transactional public View create(String username, String name, String description, Long parentId, boolean privacy) {
        User owner=user(username);
        Album parent=parentId == null ? albums.findByOwnerIdAndMasterTrue(owner.getId()).orElseThrow() : owned(parentId,username);
        Album a=new Album(); a.setOwner(owner); a.setParent(parent); a.setTitle(name); a.setDescription(description); a.setPrivacy(privacy);
        return view(albums.save(a));
    }
    @Transactional public View update(Long id, String username, String name, String description, Long parentId, boolean privacy) {
        Album a=owned(id,username);
        if (a.isMaster() && parentId != null) throw error(HttpStatus.BAD_REQUEST,"Master album cannot be moved");
        if (!a.isMaster() && parentId != null) {
            Album parent=owned(parentId,username);
            for (Album p=parent;p!=null;p=p.getParent()) if (p.getId().equals(id)) throw error(HttpStatus.BAD_REQUEST,"Album hierarchy cannot contain a cycle");
            a.setParent(parent);
        }
        a.setTitle(name); a.setDescription(description); a.setPrivacy(privacy);
        return view(a);
    }
    @Transactional public void delete(Long id, String username, String mode) {
        Album a=owned(id,username);
        if (a.isMaster()) throw error(HttpStatus.BAD_REQUEST,"Master album cannot be deleted");
        if ("move".equals(mode)) {
            boolean wouldReveal = a.isPrivacy() && AlbumAccess.isPublic(a.getParent());
            if (wouldReveal) {
                Long count = jdbc.queryForObject("SELECT COUNT(*) FROM photos WHERE album_id = ?", Long.class, id);
                if (count != null && count > 0) throw error(HttpStatus.CONFLICT, "Move would expose private photos; move them to a private album first");
            }
            for (Album child: albums.findByParentId(id)) {
                if (wouldReveal) child.setPrivacy(true);
                child.setParent(a.getParent());
            }
            jdbc.update("UPDATE photos SET album_id = ? WHERE album_id = ?", a.getParent().getId(), id);
            a.setDeletedAt(LocalDateTime.now()); a.setEffectiveDeleted(true);
        } else if ("recursive".equals(mode)) {
            a.setDeletedAt(LocalDateTime.now());
            markEffectivelyDeleted(a);
        } else throw error(HttpStatus.BAD_REQUEST,"Use move or recursive deletion mode");
    }
    private void markEffectivelyDeleted(Album a) {
        a.setEffectiveDeleted(true);
        for (Album child: albums.findByParentId(a.getId())) markEffectivelyDeleted(child);
    }
}
