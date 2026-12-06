package com.photogallery.backend.map;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MapServiceTest {
    @Test void rejectsInvalidLimitAndCoordinateBounds() {
        var service = new MapService(mock(JdbcTemplate.class));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> service.publishedPhotos(null, null, null, null, null, null, 201)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> service.publishedPhotos(new BigDecimal("50"), new BigDecimal("40"), null, null, null, null, 50)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
            () -> service.publishedPhotos(null, null, new BigDecimal("-181"), null, null, null, 50)).getStatusCode());
    }

    @Test void queriesOnlyExplicitlyPublishedNonPrivateNonDeletedPhotos() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), any(Object[].class)))
            .thenReturn(List.of(Map.of("id", 5L, "title", "Bosphorus", "latitude", new BigDecimal("41.008200"),
                "longitude", new BigDecimal("28.978400"), "ownerUsername", "alice")));

        var results = new MapService(jdbc).publishedPhotos(null, null, null, null, null, null, 100);
        assertEquals(1, results.size());
        assertEquals("/api/photos/5/image?size=thumb", results.get(0).get("thumbnailUrl"));
        verify(jdbc).queryForList(argThat((String sql) ->
            sql.contains("p.location_published = 1")
            && sql.contains("p.deleted_at IS NULL")
            && sql.contains("p.moderation_hidden = 0")
            && sql.contains("hidden_albums")), any(Object[].class));
    }
}
