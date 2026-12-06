package com.photogallery.backend.config;

import com.photogallery.backend.admin.AccountStatusService;
import com.photogallery.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SecurityBoundaryTest.Endpoints.class)
@Import({SecurityConfig.class, SecurityBoundaryTest.Endpoints.class})
class SecurityBoundaryTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserRepository users;
    @MockitoBean AccountStatusService accountStatus;

    @RestController
    static class Endpoints {
        @GetMapping("/api/admin/probe") String admin() { return "admin"; }
        @GetMapping("/api/trash/probe") String trash() { return "trash"; }
        @GetMapping("/api/notifications/probe") String notifications() { return "notifications"; }
        @GetMapping("/api/collections/probe") String collections() { return "collections"; }
        @GetMapping("/api/analytics/probe") String analytics() { return "analytics"; }
        @GetMapping("/api/follows/feed") String feed() { return "feed"; }
    }

    @Test void anonymousCannotAccessProtectedV2Routes() throws Exception {
        mvc.perform(get("/api/trash/probe")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/probe")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/notifications/probe")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/collections/probe")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/analytics/probe")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/follows/feed")).andExpect(status().isUnauthorized());
    }

    @Test @WithMockUser(username = "alice", roles = "USER")
    void ordinaryUserCannotAccessAdminButCanAccessOwnProtectedRoutes() throws Exception {
        when(accountStatus.suspended("alice")).thenReturn(false);
        mvc.perform(get("/api/admin/probe")).andExpect(status().isForbidden());
        mvc.perform(get("/api/trash/probe")).andExpect(status().isOk());
        mvc.perform(get("/api/follows/feed")).andExpect(status().isOk());
    }

    @Test @WithMockUser(username = "rootadmin", roles = "ADMIN")
    void administratorCanAccessAdminRoutes() throws Exception {
        when(accountStatus.suspended("rootadmin")).thenReturn(false);
        mvc.perform(get("/api/admin/probe")).andExpect(status().isOk());
    }

    @Test @WithMockUser(username = "banned", roles = "USER")
    void suspendedUserSessionIsBlockedByFilter() throws Exception {
        when(accountStatus.suspended("banned")).thenReturn(true);
        mvc.perform(get("/api/trash/probe")).andExpect(status().isForbidden());
    }
}
