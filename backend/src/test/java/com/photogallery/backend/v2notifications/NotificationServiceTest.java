package com.photogallery.backend.v2notifications;

import com.photogallery.backend.social.SocialService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationServiceTest {
    @Test void unauthorizedReadIsRejected() {
        var service = new NotificationService(mock(JdbcTemplate.class), mock(SocialService.class));
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class, () -> service.list(null, 0)).getStatusCode());
    }

    @Test void inaccessiblePhotoTargetIsNotExposed() {
        var jdbc = mock(JdbcTemplate.class); var visibility = mock(SocialService.class);
        when(jdbc.queryForObject(anyString(), eq(Long.class), eq("alice"))).thenReturn(1L);
        when(jdbc.queryForList(contains("FROM notifications"), eq(1L), eq(0)))
            .thenReturn(List.of(Map.of("id", 7L, "actor", "bob", "eventType", "LIKE", "targetType", "PHOTO", "targetId", 42L)));
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND)).when(visibility).requireVisiblePhoto(42L, "alice");
        var row = new NotificationService(jdbc, visibility).list("alice", 0).getFirst();
        assertFalse(row.containsKey("targetId"));
        assertFalse(row.containsKey("url"));
        assertEquals(false, row.get("available"));
    }

    @Test void markReadEnforcesOwnership() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Long.class), eq("alice"))).thenReturn(1L);
        when(jdbc.update(contains("UPDATE notifications SET read_at"), eq(99L), eq(1L))).thenReturn(0);
        var service = new NotificationService(jdbc, mock(SocialService.class));
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(ResponseStatusException.class, () -> service.markRead("alice", 99L)).getStatusCode());
    }

    @Test void unreadCountAndMarkAllReadScopeToRecipient() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(contains("SELECT id FROM users"), eq(Long.class), eq("alice"))).thenReturn(1L);
        when(jdbc.queryForObject(contains("SELECT COUNT(*) FROM notifications"), eq(Long.class), eq(1L))).thenReturn(4L);
        var service = new NotificationService(jdbc, mock(SocialService.class));
        assertEquals(4L, service.unreadCount("alice"));
        service.markAllRead("alice");
        verify(jdbc).update(contains("WHERE recipient_id = ? AND read_at IS NULL"), eq(1L));
    }
}
