package com.photogallery.backend.config;

import com.photogallery.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers=SecurityBoundaryTest.Endpoints.class)
@Import(SecurityConfig.class)
class SecurityBoundaryTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserRepository users;
    @RestController static class Endpoints {
        @GetMapping("/api/admin/probe") String admin() { return "admin"; }
        @GetMapping("/api/trash/probe") String trash() { return "trash"; }
    }
    @Test void anonymousCannotAccessTrashOrAdmin() throws Exception {
        mvc.perform(get("/api/trash/probe")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/probe")).andExpect(status().isUnauthorized());
    }
    @Test @WithMockUser void ordinaryUserCannotAccessAdmin() throws Exception {
        mvc.perform(get("/api/admin/probe")).andExpect(status().isForbidden());
    }
}
