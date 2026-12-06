package com.photogallery.backend.service;

import com.photogallery.backend.cleanup.CleanupPolicy;
import com.photogallery.backend.cleanup.CleanupProperties;
import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.Photo;
import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.PhotoRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TrashServiceTest {
    @Test void otherUserCannotRestorePhoto() {
        var albums = mock(AlbumRepository.class); var photos = mock(PhotoRepository.class);
        var owner = new User(); owner.setUsername("alice"); var album = new Album(); album.setOwner(owner);
        var photo = new Photo(); photo.setAlbum(album); photo.setDeletedAt(LocalDateTime.now());
        when(photos.findById(10L)).thenReturn(Optional.of(photo));
        assertThrows(ResponseStatusException.class, () -> new TrashService(albums, photos).restorePhoto(10L, "bob", null));
        assertNotNull(photo.getDeletedAt());
    }

    @Test void photoCannotBeRestoredIntoDeletedAlbum() {
        var albums = mock(AlbumRepository.class); var photos = mock(PhotoRepository.class);
        var owner = new User(); owner.setUsername("alice"); var album = new Album(); album.setOwner(owner); album.setEffectiveDeleted(true);
        var photo = new Photo(); photo.setAlbum(album); photo.setDeletedAt(LocalDateTime.now());
        when(photos.findById(10L)).thenReturn(Optional.of(photo));
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> new TrashService(albums, photos).restorePhoto(10L, "alice", null)).getStatusCode().value());
        assertNotNull(photo.getDeletedAt());
    }

    @Test void restoringParentKeepsIndependentlyDeletedChildHidden() {
        var albums = mock(AlbumRepository.class); var photos = mock(PhotoRepository.class);
        var owner = new User(); owner.setUsername("alice");
        var root = new Album(); root.setOwner(owner); ReflectionTestUtils.setField(root, "id", 1L);
        var deleted = new Album(); deleted.setOwner(owner); deleted.setParent(root); deleted.setDeletedAt(LocalDateTime.of(2026, 1, 1, 0, 0)); deleted.setEffectiveDeleted(true); ReflectionTestUtils.setField(deleted, "id", 2L);
        var independent = new Album(); independent.setOwner(owner); independent.setParent(deleted); independent.setDeletedAt(LocalDateTime.of(2025, 12, 1, 0, 0)); independent.setEffectiveDeleted(true); ReflectionTestUtils.setField(independent, "id", 3L);
        when(albums.findById(2L)).thenReturn(Optional.of(deleted));
        when(albums.findByParentId(2L)).thenReturn(List.of(independent));
        when(albums.findByParentId(3L)).thenReturn(List.of());
        new TrashService(albums, photos).restoreAlbum(2L, "alice");
        assertNull(deleted.getDeletedAt()); assertFalse(deleted.isEffectiveDeleted());
        assertNotNull(independent.getDeletedAt()); assertTrue(independent.isEffectiveDeleted());
    }

    @Test void restoreBlockedWhenCleanupAlreadyInProgress() {
        var albums = mock(AlbumRepository.class); var photos = mock(PhotoRepository.class); var jdbc = mock(JdbcTemplate.class);
        var owner = new User(); owner.setUsername("alice");
        var album = new Album(); album.setOwner(owner); ReflectionTestUtils.setField(album, "id", 1L);
        var photo = new Photo(); photo.setAlbum(album); photo.setDeletedAt(LocalDateTime.of(2026, 1, 1, 0, 0)); ReflectionTestUtils.setField(photo, "id", 10L);
        when(photos.findById(10L)).thenReturn(Optional.of(photo));
        when(jdbc.queryForList(contains("FROM media_cleanup_jobs"), eq(10L)))
            .thenReturn(List.of(Map.of("id", 5L, "status", CleanupPolicy.STATUS_IN_PROGRESS)));

        var service = new TrashService(albums, photos, jdbc, Clock.systemUTC(), new CleanupProperties());
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> service.restorePhoto(10L, "alice", null)).getStatusCode().value());
        assertNotNull(photo.getDeletedAt());
    }

    @Test void restoreCancelsPendingCleanupJob() {
        var albums = mock(AlbumRepository.class); var photos = mock(PhotoRepository.class); var jdbc = mock(JdbcTemplate.class);
        var owner = new User(); owner.setUsername("alice");
        var album = new Album(); album.setOwner(owner); ReflectionTestUtils.setField(album, "id", 1L);
        var photo = new Photo(); photo.setAlbum(album); photo.setDeletedAt(LocalDateTime.of(2026, 1, 1, 0, 0)); ReflectionTestUtils.setField(photo, "id", 10L);
        when(photos.findById(10L)).thenReturn(Optional.of(photo));
        when(jdbc.queryForList(contains("FROM media_cleanup_jobs"), eq(10L)))
            .thenReturn(List.of(Map.of("id", 5L, "status", CleanupPolicy.STATUS_PENDING)));

        var service = new TrashService(albums, photos, jdbc, Clock.systemUTC(), new CleanupProperties());
        service.restorePhoto(10L, "alice", null);
        assertNull(photo.getDeletedAt());
        verify(jdbc).update(contains("UPDATE media_cleanup_jobs SET status = ?"), eq(CleanupPolicy.STATUS_CANCELLED), eq(10L), eq(CleanupPolicy.STATUS_PENDING));
    }

    @Test void listCalculatesExpectedPermanentDeletionAndEnforcesTrashPreviewOwnership() {
        var albums = mock(AlbumRepository.class); var photos = mock(PhotoRepository.class);
        var clock = Clock.fixed(Instant.parse("2026-01-04T00:00:00Z"), ZoneOffset.UTC);
        var owner = new User(); owner.setUsername("alice");
        var album = new Album(); album.setOwner(owner); ReflectionTestUtils.setField(album, "id", 1L);
        var photo = new Photo(); photo.setAlbum(album); photo.setTitle("Sunset"); photo.setPublicId("photogallery/p1");
        photo.setDeletedAt(LocalDateTime.of(2026, 1, 1, 0, 0)); ReflectionTestUtils.setField(photo, "id", 10L);

        when(albums.findByOwnerUsernameIgnoreCaseAndDeletedAtIsNotNull("alice")).thenReturn(List.of());
        when(photos.findByAlbumOwnerUsernameIgnoreCaseAndDeletedAtIsNotNull("alice")).thenReturn(List.of(photo));
        when(photos.findById(10L)).thenReturn(Optional.of(photo));

        var service = new TrashService(albums, photos, null, clock, new CleanupProperties());
        var contents = service.list("alice");
        assertEquals(1, contents.photos().size());
        assertEquals(LocalDateTime.of(2026, 1, 11, 0, 0), contents.photos().get(0).expectedPermanentDeletionAt());
        assertEquals(7L, contents.photos().get(0).daysRemaining());
        assertEquals("photogallery/p1", service.trashPhotoPublicId(10L, "alice"));
        assertThrows(ResponseStatusException.class, () -> service.trashPhotoPublicId(10L, "bob"));
    }
}
