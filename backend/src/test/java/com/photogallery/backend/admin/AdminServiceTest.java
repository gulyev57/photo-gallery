package com.photogallery.backend.admin;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AdminServiceTest {
    @Test void ordinaryUserCannotReadAdminDashboard() {
        var jdbc=mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(),eq("alice"))).thenReturn(List.of(Map.of("id",1L,"role","USER","suspended",0)));
        var service=new AdminService(jdbc);
        var ex=assertThrows(ResponseStatusException.class,()->service.dashboard("alice"));
        assertEquals(HttpStatus.FORBIDDEN,ex.getStatusCode());
    }
    @Test void suspendedAdminCannotReadAdminDashboard() {
        var jdbc=mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(),eq("admin"))).thenReturn(List.of(Map.of("id",1L,"role","ADMIN","suspended",1)));
        var service=new AdminService(jdbc);
        var ex=assertThrows(ResponseStatusException.class,()->service.dashboard("admin"));
        assertEquals(HttpStatus.FORBIDDEN,ex.getStatusCode());
    }
    @Test void anonymousRequestIsRejected() {
        var service=new AdminService(mock(JdbcTemplate.class));
        assertEquals(HttpStatus.UNAUTHORIZED,assertThrows(ResponseStatusException.class,()->service.dashboard(null)).getStatusCode());
    }
}
