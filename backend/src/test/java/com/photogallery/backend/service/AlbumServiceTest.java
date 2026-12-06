package com.photogallery.backend.service;
import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.springframework.test.util.ReflectionTestUtils;

class AlbumServiceTest {
    @Test void recursiveDeleteKeepsPreviouslyDeletedDescendantTimestamp() {
        var albums=mock(AlbumRepository.class);
        var user=new User(); user.setUsername("alice");
        var parent=new Album(); parent.setOwner(user); ReflectionTestUtils.setField(parent,"id",1L);
        var child=new Album(); child.setOwner(user); child.setParent(parent); ReflectionTestUtils.setField(child,"id",2L);
        var earlier=LocalDateTime.of(2026,1,1,12,0); child.setDeletedAt(earlier); child.setEffectiveDeleted(true);
        when(albums.findById(1L)).thenReturn(Optional.of(parent));
        when(albums.findByParentId(1L)).thenReturn(List.of(child));
        when(albums.findByParentId(2L)).thenReturn(List.of());
        var service=new AlbumService(albums,mock(UserRepository.class),mock(JdbcTemplate.class));
        service.delete(1L,"alice","recursive");
        assertEquals(earlier,child.getDeletedAt());
    }
    @Test void recursiveDeleteDoesNotMarkActiveDescendantAsDirectlyDeleted() {
        var albums=mock(AlbumRepository.class);
        var user=new User(); user.setUsername("alice");
        var parent=new Album(); parent.setOwner(user); ReflectionTestUtils.setField(parent,"id",1L);
        var child=new Album(); child.setOwner(user); child.setParent(parent); ReflectionTestUtils.setField(child,"id",2L);
        when(albums.findById(1L)).thenReturn(Optional.of(parent));
        when(albums.findByParentId(1L)).thenReturn(List.of(child));
        var service=new AlbumService(albums,mock(UserRepository.class),mock(JdbcTemplate.class));
        service.delete(1L,"alice","recursive");
        assertNotNull(parent.getDeletedAt());
        assertNull(child.getDeletedAt());
        assertTrue(child.isEffectiveDeleted());
    }
    @Test void masterAlbumCannotBeDeleted() {
        var albums=mock(AlbumRepository.class);
        var user=new User(); user.setUsername("alice");
        var master=new Album(); master.setOwner(user); master.setMaster(true);
        when(albums.findById(1L)).thenReturn(Optional.of(master));
        var service=new AlbumService(albums,mock(UserRepository.class),mock(JdbcTemplate.class));
        assertThrows(ResponseStatusException.class, () -> service.delete(1L,"alice","recursive"));
        assertNull(master.getDeletedAt());
    }
    @Test void movingPrivateAlbumPhotosToPublicParentIsRejected() {
        var albums=mock(AlbumRepository.class);
        var jdbc=mock(JdbcTemplate.class);
        var user=new User(); user.setUsername("alice");
        var parent=new Album(); parent.setOwner(user); ReflectionTestUtils.setField(parent,"id",1L);
        var child=new Album(); child.setOwner(user); child.setParent(parent); child.setPrivacy(true);
        ReflectionTestUtils.setField(child,"id",2L);
        when(albums.findById(2L)).thenReturn(Optional.of(child));
        when(jdbc.queryForObject("SELECT COUNT(*) FROM photos WHERE album_id = ?",Long.class,2L)).thenReturn(1L);
        var service=new AlbumService(albums,mock(UserRepository.class),jdbc);
        assertEquals(409,assertThrows(ResponseStatusException.class, () -> service.delete(2L,"alice","move")).getStatusCode().value());
        assertNull(child.getDeletedAt());
    }
}
