package com.photogallery.backend.cleanup;

import com.photogallery.backend.service.CloudinaryService;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MediaCleanupServiceTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-06-15T12:00:00Z"), ZoneOffset.UTC);

    private TransactionTemplate immediateTx() {
        return new TransactionTemplate() {
            @Override public <T> T execute(TransactionCallback<T> action) { return action.doInTransaction(mock(TransactionStatus.class)); }
        };
    }

    @Test void confirmedDestroyDeletesPhotoAndMarksCompleted() throws Exception {
        var jdbc = mock(JdbcTemplate.class);
        var cloud = mock(CloudinaryService.class);
        var props = new CleanupProperties();
        when(jdbc.queryForList(contains("FROM photos p JOIN albums a"), eq(10L)))
            .thenReturn(List.of(Map.of("deleted_at", "2026-06-01", "effective_deleted", 0)));
        when(cloud.destroyWithResult("photogallery/abc")).thenReturn("ok");

        var service = new MediaCleanupService(jdbc, cloud, immediateTx(), props, FIXED_CLOCK);
        String outcome = service.processClaimedJob(new MediaCleanupService.ClaimedJob(1L, 10L, "photogallery/abc", 1));

        assertEquals(CleanupPolicy.STATUS_COMPLETED, outcome);
        verify(jdbc).update("DELETE FROM photos WHERE id = ?", 10L);
        verify(jdbc).update(contains("SET status = ?"), eq(CleanupPolicy.STATUS_COMPLETED), eq(1L));
    }

    @Test void unavailableCloudinaryNeverDeletesPhotoAndSchedulesRetry() throws Exception {
        var jdbc = mock(JdbcTemplate.class);
        var cloud = mock(CloudinaryService.class);
        var props = new CleanupProperties();
        props.setMaxAttempts(5);
        when(jdbc.queryForList(contains("FROM photos p JOIN albums a"), eq(10L)))
            .thenReturn(List.of(Map.of("deleted_at", "2026-06-01", "effective_deleted", 0)));
        when(cloud.destroyWithResult("photogallery/abc"))
            .thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Cloudinary is not configured"));

        var service = new MediaCleanupService(jdbc, cloud, immediateTx(), props, FIXED_CLOCK);
        String outcome = service.processClaimedJob(new MediaCleanupService.ClaimedJob(1L, 10L, "photogallery/abc", 1));

        assertEquals(CleanupPolicy.STATUS_RETRY, outcome);
        verify(jdbc, never()).update(eq("DELETE FROM photos WHERE id = ?"), anyLong());
        verify(jdbc).update(contains("SET status = ?"), eq(CleanupPolicy.STATUS_RETRY), any(), contains("Cloudinary is not configured"), eq(1L));
    }

    @Test void exhaustedAttemptsMarkJobPermanentlyFailed() throws Exception {
        var jdbc = mock(JdbcTemplate.class);
        var cloud = mock(CloudinaryService.class);
        var props = new CleanupProperties();
        props.setMaxAttempts(3);
        when(jdbc.queryForList(contains("FROM photos p JOIN albums a"), eq(10L)))
            .thenReturn(List.of(Map.of("deleted_at", "2026-06-01", "effective_deleted", 0)));
        when(cloud.destroyWithResult("photogallery/abc")).thenThrow(new IOException("network timeout"));

        var service = new MediaCleanupService(jdbc, cloud, immediateTx(), props, FIXED_CLOCK);
        String outcome = service.processClaimedJob(new MediaCleanupService.ClaimedJob(1L, 10L, "photogallery/abc", 3));

        assertEquals(CleanupPolicy.STATUS_FAILED, outcome);
        verify(jdbc, never()).update(eq("DELETE FROM photos WHERE id = ?"), anyLong());
    }

    @Test void restoredPhotoSkipsRemoteDeletionAndCancelsJob() throws Exception {
        var jdbc = mock(JdbcTemplate.class);
        var cloud = mock(CloudinaryService.class);
        var props = new CleanupProperties();
        Map<String, Object> restoredRow = new java.util.HashMap<>();
        restoredRow.put("deleted_at", null);
        restoredRow.put("album_deleted_at", null);
        restoredRow.put("effective_deleted", 0);
        when(jdbc.queryForList(contains("FROM photos p JOIN albums a"), eq(10L))).thenReturn(List.of(restoredRow));

        var service = new MediaCleanupService(jdbc, cloud, immediateTx(), props, FIXED_CLOCK);
        String outcome = service.processClaimedJob(new MediaCleanupService.ClaimedJob(1L, 10L, "photogallery/abc", 1));

        assertEquals(CleanupPolicy.STATUS_CANCELLED, outcome);
        verify(cloud, never()).destroyWithResult(anyString());
        verify(jdbc, never()).update(eq("DELETE FROM photos WHERE id = ?"), anyLong());
    }

    @Test void staleClaimsAreRecoveredOnRestart() {
        var jdbc = mock(JdbcTemplate.class);
        var props = new CleanupProperties();
        when(jdbc.update(contains("SET status = CASE"), any(), any(), any(), any(), any(), any())).thenReturn(2);

        var service = new MediaCleanupService(jdbc, mock(CloudinaryService.class), immediateTx(), props, FIXED_CLOCK);
        assertEquals(2, service.recoverStaleClaims());
    }
}
