package com.photogallery.backend.v2social;

import com.photogallery.backend.social.SocialService;
import com.photogallery.backend.v2notifications.NotificationWriter;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FollowCollectionServiceTest {
    @Test void rejectsFollowingSelf() {
        JdbcTemplate jdbc=mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(),eq(Long.class),eq("alice"))).thenReturn(1L);
        var service=new FollowCollectionService(jdbc,mock(SocialService.class),mock(NotificationWriter.class));
        var ex=assertThrows(ResponseStatusException.class,()->service.follow("alice","alice"));
        assertEquals(HttpStatus.BAD_REQUEST,ex.getStatusCode());
        verify(jdbc,never()).update(anyString(),any(),any());
    }
    @Test void duplicateFollowIsConflict() {
        JdbcTemplate jdbc=mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(),eq(Long.class),eq("alice"))).thenReturn(1L);
        when(jdbc.queryForObject(anyString(),eq(Long.class),eq("bob"))).thenReturn(2L);
        when(jdbc.update(anyString(),eq(1L),eq(2L))).thenThrow(new DuplicateKeyException("duplicate"));
        var service=new FollowCollectionService(jdbc,mock(SocialService.class),mock(NotificationWriter.class));
        assertEquals(HttpStatus.CONFLICT,assertThrows(ResponseStatusException.class,()->service.follow("alice","bob")).getStatusCode());
    }
    @Test void cannotSavePhotoThatIsNotVisible() {
        JdbcTemplate jdbc=mock(JdbcTemplate.class); SocialService visibility=mock(SocialService.class);
        when(jdbc.queryForObject(anyString(),eq(Long.class),eq("alice"))).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM collections"),eq(Long.class),eq(12L),eq(1L))).thenReturn(12L);
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND)).when(visibility).requireVisiblePhoto(42L,"alice");
        var service=new FollowCollectionService(jdbc,visibility,mock(NotificationWriter.class));
        assertThrows(ResponseStatusException.class,()->service.addPhoto("alice",12L,42L));
        verify(jdbc,never()).update(anyString(),any(),any());
    }
    @Test void unknownOwnerCannotAccessCollection() {
        JdbcTemplate jdbc=mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(),eq(Long.class),eq("alice"))).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM collections"),eq(Long.class),eq(12L),eq(1L)))
            .thenThrow(new EmptyResultDataAccessException(1));
        var service=new FollowCollectionService(jdbc,mock(SocialService.class),mock(NotificationWriter.class));
        assertEquals(HttpStatus.NOT_FOUND,assertThrows(ResponseStatusException.class,()->service.photos("alice",12L,0)).getStatusCode());
    }
    @Test void missingAuthenticationCannotReadCollections() {
        var service=new FollowCollectionService(mock(JdbcTemplate.class),mock(SocialService.class),mock(NotificationWriter.class));
        assertEquals(HttpStatus.UNAUTHORIZED,assertThrows(ResponseStatusException.class,()->service.collections(null)).getStatusCode());
    }
    @Test void removedOrPrivatePhotoIsOmittedFromCollection() {
        JdbcTemplate jdbc=mock(JdbcTemplate.class); SocialService visibility=mock(SocialService.class);
        when(jdbc.queryForObject(anyString(),eq(Long.class),eq("alice"))).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM collections"),eq(Long.class),eq(12L),eq(1L))).thenReturn(12L);
        when(jdbc.queryForList(contains("FROM collection_photos"),eq(Long.class),eq(12L),eq(0))).thenReturn(java.util.List.of(42L,43L));
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND)).when(visibility).requireVisiblePhoto(42L,"alice");
        var service=new FollowCollectionService(jdbc,visibility,mock(NotificationWriter.class));
        assertEquals(java.util.List.of(43L),service.photos("alice",12L,0));
    }
}
