package com.photogallery.backend.v2notifications;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    private String username(Principal principal) {
        return principal == null ? null : principal.getName();
    }

    @GetMapping
    public List<Map<String, Object>> list(Principal principal, @RequestParam(defaultValue = "0") int page) {
        return notifications.list(username(principal), page);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(Principal principal) {
        return Map.of("unread", notifications.unreadCount(username(principal)));
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markRead(Principal principal, @PathVariable long id) {
        notifications.markRead(username(principal), id);
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(Principal principal) {
        notifications.markAllRead(username(principal));
    }
}
