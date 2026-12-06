package com.photogallery.backend.analytics;

import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class AnalyticsController {
    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    private String username(Principal p) { return p == null ? null : p.getName(); }

    @PostMapping("/photos/{id}/view")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void recordView(@PathVariable long id, Principal principal, HttpServletRequest request) {
        String sessionId = request.getSession(true).getId();
        analytics.recordView(id, username(principal), sessionId);
    }

    @GetMapping("/users/{username}/stats")
    public Map<String, Object> publicStats(@PathVariable String username) {
        return analytics.publicStats(username);
    }

    @GetMapping("/analytics/me")
    public Map<String, Object> ownerAnalytics(Principal principal) {
        return analytics.ownerAnalytics(username(principal));
    }
}
