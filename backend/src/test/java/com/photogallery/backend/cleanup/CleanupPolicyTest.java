package com.photogallery.backend.cleanup;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CleanupPolicyTest {
    @Test void photoExpiresAtTenDayBoundary() {
        var deleted=Instant.parse("2026-01-01T00:00:00Z");
        assertFalse(CleanupPolicy.expired(deleted,deleted.plus(Duration.ofDays(10)).minusSeconds(1),Duration.ofDays(10)));
        assertTrue(CleanupPolicy.expired(deleted,deleted.plus(Duration.ofDays(10)),Duration.ofDays(10)));
    }
    @Test void pendingCanBeCancelledButStartedOrRetriedCannot() {
        assertTrue(CleanupPolicy.mayRestore("PENDING"));
        assertFalse(CleanupPolicy.mayRestore("IN_PROGRESS"));
        assertFalse(CleanupPolicy.mayRestore("RETRY"));
    }
    @Test void onlyConfirmedDestroyResultsCompleteCleanup() {
        assertTrue(CleanupPolicy.confirmed("ok"));
        assertTrue(CleanupPolicy.confirmed("not found"));
        assertFalse(CleanupPolicy.confirmed("error"));
        assertFalse(CleanupPolicy.confirmed(null));
    }
}
