package com.photogallery.backend.service;

import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.Photo;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.PhotoRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TrashService {
    private final AlbumRepository albums;
    private final PhotoRepository photos;
    public TrashService(AlbumRepository albums, PhotoRepository photos) { this.albums=albums; this.photos=photos; }
    public record Item(Long id, String title, LocalDateTime deletedAt) {}
    public record Contents(List<Item> albums, List<Item> photos) {}
    private ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND,"Deleted item not found"); }
    private boolean owns(Album album, String username) { return username!=null && album.getOwner().getUsername().equalsIgnoreCase(username); }
    @Transactional(readOnly=true) public Contents list(String username) {
        return new Contents(albums.findByOwnerUsernameIgnoreCaseAndDeletedAtIsNotNull(username).stream()
                .map(a -> new Item(a.getId(),a.getTitle(),a.getDeletedAt())).toList(),
            photos.findByAlbumOwnerUsernameIgnoreCaseAndDeletedAtIsNotNull(username).stream()
                .map(p -> new Item(p.getId(),p.getTitle(),p.getDeletedAt())).toList());
    }
    @Transactional public void restoreAlbum(Long id, String username) {
        Album album=albums.findById(id).orElseThrow(this::notFound);
        if (!owns(album,username) || album.getDeletedAt()==null || album.isMaster()) throw notFound();
        if (album.getParent()==null || !AlbumAccess.isVisible(album.getParent()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Restore the parent album first");
        album.setDeletedAt(null);
        refreshTree(album,false);
    }
    private void refreshTree(Album album, boolean inheritedDeleted) {
        boolean deleted=inheritedDeleted || album.getDeletedAt()!=null;
        album.setEffectiveDeleted(deleted);
        for (Album child:albums.findByParentId(album.getId())) refreshTree(child,deleted);
    }
    @Transactional public void restorePhoto(Long id, String username, Long destinationAlbumId) {
        Photo photo=photos.findById(id).orElseThrow(this::notFound);
        if (!owns(photo.getAlbum(),username) || photo.getDeletedAt()==null) throw notFound();
        Album destination=destinationAlbumId==null ? photo.getAlbum() : albums.findById(destinationAlbumId).orElseThrow(this::notFound);
        if (!owns(destination,username) || !AlbumAccess.isVisible(destination))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Choose an active album you own");
        photo.setAlbum(destination); photo.setDeletedAt(null);
    }
}
