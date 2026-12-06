package com.photogallery.backend.cleanup;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "photogallery.cleanup")
public class CleanupProperties {
    private boolean enabled = true;
    private int retentionDays = 10;
    private int batchSize = 25;
    private int maxAttempts = 5;
    private int staleClaimMinutes = 15;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public int getRetentionDays() { return retentionDays; }
    public void setRetentionDays(int retentionDays) { this.retentionDays = Math.max(1, retentionDays); }
    public int getBatchSize() { return batchSize; }
    public void setBatchSize(int batchSize) { this.batchSize = Math.max(1, Math.min(batchSize, 200)); }
    public int getMaxAttempts() { return maxAttempts; }
    public void setMaxAttempts(int maxAttempts) { this.maxAttempts = Math.max(1, Math.min(maxAttempts, 20)); }
    public int getStaleClaimMinutes() { return staleClaimMinutes; }
    public void setStaleClaimMinutes(int staleClaimMinutes) { this.staleClaimMinutes = Math.max(1, staleClaimMinutes); }
    public Duration retentionDuration() { return Duration.ofDays(retentionDays); }
}
