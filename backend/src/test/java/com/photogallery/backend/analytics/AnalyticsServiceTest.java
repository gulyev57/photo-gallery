package com.photogallery.backend.analytics;

import com.photogallery.backend.social.SocialService;
import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AnalyticsServiceTest {
    private static final Clock FIXED = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);

    @Test void ownerAnalyticsRequiresAuthentication() {
        var service = new AnalyticsService(mock(JdbcTemplate.class), mock(SocialService.class), FIXED);
        assertEquals(HttpStatus.UNAUTHORIZED,
            assertThrows(ResponseStatusException.class, () -> service.ownerAnalytics(null)).getStatusCode());
    }

    @Test void recordViewChecksVisibilityAndUsesHashedSessionWithoutIp() {
        var jdbc = mock(JdbcTemplate.class);
        var visibility = mock(SocialService.class);
        var service = new AnalyticsService(jdbc, visibility, FIXED);

        service.recordView(42L, null, "JSESSIONID-SECRET-VALUE");
        verify(visibility).requireVisiblePhoto(42L, null);
        verify(jdbc).update(contains("INSERT IGNORE INTO photo_views"),
            eq(42L), argThat((String key) -> key.startsWith("s:") && !key.contains("JSESSIONID")),
            eq(Date.valueOf("2026-06-15")));
    }

    @Test void privatePhotoViewIsRejected() {
        var jdbc = mock(JdbcTemplate.class);
        var visibility = mock(SocialService.class);
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND)).when(visibility).requireVisiblePhoto(42L, null);
        var service = new AnalyticsService(jdbc, visibility, FIXED);

        assertEquals(HttpStatus.NOT_FOUND,
            assertThrows(ResponseStatusException.class, () -> service.recordView(42L, null, "sess1")).getStatusCode());
        verifyNoInteractions(jdbc);
    }

    @Test void publicStatsUsesHiddenAlbumsExclusion() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(contains("SELECT id FROM users"), eq(Long.class), eq("alice"))).thenReturn(1L);
        when(jdbc.queryForMap(contains("hidden_albums"), any(Object[].class)))
            .thenReturn(Map.of("activeAlbums", 2L, "activePhotos", 5L, "followers", 3L, "following", 1L,
                "likesReceived", 9L, "commentsReceived", 4L, "viewsReceived", 20L));

        var stats = new AnalyticsService(jdbc, mock(SocialService.class), FIXED).publicStats("alice");
        assertEquals(5L, stats.get("activePhotos"));
        assertEquals(9L, stats.get("likesReceived"));
        assertEquals(20L, stats.get("viewsReceived"));
    }

    @Test void ownerAnalyticsComputesPrivateBreakdownAndTopPhotos() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(contains("SELECT id FROM users"), eq(Long.class), eq("alice"))).thenReturn(1L);
        when(jdbc.queryForMap(contains("deleted_albums"), any(Object[].class)))
            .thenReturn(Map.of("totalActiveAlbums", 4L, "totalActivePhotos", 8L, "followers", 3L, "following", 2L,
                "totalLikesReceived", 11L, "totalCommentsReceived", 5L, "totalViewsReceived", 40L));
        when(jdbc.queryForMap(contains("hidden_albums"), any(Object[].class)))
            .thenReturn(Map.of("publicActiveAlbums", 2L, "publicActivePhotos", 5L));
        when(jdbc.queryForList(contains("ORDER BY likeCount DESC"), eq(1L)))
            .thenReturn(List.of(Map.of("id", 7L, "title", "Dawn", "albumId", 1L, "likeCount", 6L, "commentCount", 2L, "viewCount", 15L)));
        when(jdbc.queryForList(contains("GROUP BY DATE(p.created_at)"), eq(1L), any(Date.class)))
            .thenReturn(List.of(Map.of("date", Date.valueOf("2026-06-14"), "uploads", 3L)));

        var dashboard = new AnalyticsService(jdbc, mock(SocialService.class), FIXED).ownerAnalytics("alice");
        assertEquals(8L, dashboard.get("totalActivePhotos"));
        assertEquals(5L, dashboard.get("publicActivePhotos"));
        assertEquals(3L, dashboard.get("privateActivePhotos"));
        assertEquals(2L, dashboard.get("privateActiveAlbums"));
        assertEquals(1, ((List<?>) dashboard.get("topLikedPhotos")).size());
    }
}
