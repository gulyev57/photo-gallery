package com.photogallery.backend.cleanup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CleanupScheduler {
    private static final Logger log = LoggerFactory.getLogger(CleanupScheduler.class);
    private final MediaCleanupService cleanupService;
    private final CleanupProperties properties;

    public CleanupScheduler(MediaCleanupService cleanupService, CleanupProperties properties) {
        this.cleanupService = cleanupService;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${photogallery.cleanup.fixed-delay-ms:300000}",
               initialDelayString = "${photogallery.cleanup.initial-delay-ms:60000}")
    public void runScheduledCleanup() {
        if (!properties.isEnabled()) return;
        try {
            cleanupService.runCleanupCycle();
        } catch (Exception ex) {
            log.error("Scheduled media cleanup cycle failed: {}", ex.getMessage());
        }
    }
}
