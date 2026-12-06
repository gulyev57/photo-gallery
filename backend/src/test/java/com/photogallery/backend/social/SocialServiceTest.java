package com.photogallery.backend.social;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import com.photogallery.backend.v2notifications.NotificationWriter;

class SocialServiceTest {
    @Test
    void rejectsContactRequestToSelf() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.<Class<Long>>any(), any())).thenReturn(7L);
        SocialService service = new SocialService(jdbc, mock(NotificationWriter.class));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.sendContact("photographer", 7L, "Hello"));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void privateAncestorHidesPhotoFromAnonymousViewer() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(eq("SELECT album_id FROM photos WHERE id = ? AND deleted_at IS NULL AND moderation_hidden = 0"), eq(10L)))
                .thenReturn(List.of(Map.of("album_id", 20L)));
        when(jdbc.queryForList(startsWith("SELECT user_id, parent_album_id"), eq(20L)))
                .thenReturn(List.of(album(3L, 21L, false, false)));
        when(jdbc.queryForList(startsWith("SELECT user_id, parent_album_id"), eq(21L)))
                .thenReturn(List.of(album(3L, null, true, false)));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new SocialService(jdbc, mock(NotificationWriter.class)).requireVisiblePhoto(10L, null));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void deletedAncestorHidesPhotoEvenFromOwner() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.<Class<Long>>any(), any())).thenReturn(3L);
        when(jdbc.queryForList(eq("SELECT album_id FROM photos WHERE id = ? AND deleted_at IS NULL AND moderation_hidden = 0"), eq(10L)))
                .thenReturn(List.of(Map.of("album_id", 20L)));
        when(jdbc.queryForList(startsWith("SELECT user_id, parent_album_id"), eq(20L)))
                .thenReturn(List.of(album(3L, null, false, true)));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new SocialService(jdbc, mock(NotificationWriter.class)).requireVisiblePhoto(10L, "owner"));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    private Map<String,Object> album(long user, Long parent, boolean privacy, boolean deleted) {
        Map<String,Object> row = new HashMap<>();
        row.put("user_id", user); row.put("parent_album_id", parent); row.put("privacy", privacy);
        row.put("deleted_at", null); row.put("effective_deleted", deleted ? 1 : 0);
        return row;
    }
}
