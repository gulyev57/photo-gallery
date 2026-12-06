package com.photogallery.backend.service;

import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.User;
import com.photogallery.backend.entity.Photo;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.PhotoRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TrashServiceTest {
    @Test void otherUserCannotRestorePhoto() {
        var albums=mock(AlbumRepository.class); var photos=mock(PhotoRepository.class);
        var owner=new User(); owner.setUsername("alice"); var album=new Album(); album.setOwner(owner);
        var photo=new Photo(); photo.setAlbum(album); photo.setDeletedAt(LocalDateTime.now());
        when(photos.findById(10L)).thenReturn(Optional.of(photo));
        assertThrows(ResponseStatusException.class,() -> new TrashService(albums,photos).restorePhoto(10L,"bob",null));
        assertNotNull(photo.getDeletedAt());
    }
    @Test void photoCannotBeRestoredIntoDeletedAlbum() {
        var albums=mock(AlbumRepository.class); var photos=mock(PhotoRepository.class);
        var owner=new User(); owner.setUsername("alice"); var album=new Album(); album.setOwner(owner); album.setEffectiveDeleted(true);
        var photo=new Photo(); photo.setAlbum(album); photo.setDeletedAt(LocalDateTime.now());
        when(photos.findById(10L)).thenReturn(Optional.of(photo));
        assertEquals(409,assertThrows(ResponseStatusException.class,() -> new TrashService(albums,photos).restorePhoto(10L,"alice",null)).getStatusCode().value());
        assertNotNull(photo.getDeletedAt());
    }
    @Test void restoringParentKeepsIndependentlyDeletedChildHidden() {
        var albums=mock(AlbumRepository.class); var photos=mock(PhotoRepository.class);
        var owner=new User(); owner.setUsername("alice");
        var root=new Album(); root.setOwner(owner); ReflectionTestUtils.setField(root,"id",1L);
        var deleted=new Album(); deleted.setOwner(owner); deleted.setParent(root); deleted.setDeletedAt(LocalDateTime.of(2026,1,1,0,0)); deleted.setEffectiveDeleted(true); ReflectionTestUtils.setField(deleted,"id",2L);
        var independent=new Album(); independent.setOwner(owner); independent.setParent(deleted); independent.setDeletedAt(LocalDateTime.of(2025,12,1,0,0)); independent.setEffectiveDeleted(true); ReflectionTestUtils.setField(independent,"id",3L);
        when(albums.findById(2L)).thenReturn(Optional.of(deleted));
        when(albums.findByParentId(2L)).thenReturn(List.of(independent));
        when(albums.findByParentId(3L)).thenReturn(List.of());
        new TrashService(albums,photos).restoreAlbum(2L,"alice");
        assertNull(deleted.getDeletedAt()); assertFalse(deleted.isEffectiveDeleted());
        assertNotNull(independent.getDeletedAt()); assertTrue(independent.isEffectiveDeleted());
    }
}
