package com.photogallery.backend.v2notifications;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Writes within the caller's transaction; duplicate events are idempotent. */
@Component
public class NotificationWriter {
    private final JdbcTemplate jdbc;
    public NotificationWriter(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public void create(long recipientId,long actorId,String eventType,String targetType,long targetId) {
        if (recipientId==actorId) return;
        jdbc.update("INSERT INTO notifications(recipient_id,actor_id,event_type,target_type,target_id) VALUES (?,?,?,?,?) ON DUPLICATE KEY UPDATE id=id",recipientId,actorId,eventType,targetType,targetId);
    }
}
