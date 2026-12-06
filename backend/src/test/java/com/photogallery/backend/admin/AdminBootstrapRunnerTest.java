package com.photogallery.backend.admin;

import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.UserRepository;
import com.photogallery.backend.service.RegistrationService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminBootstrapRunnerTest {
    @Test void doesNothingWhenBootstrapUsernameIsEmpty() {
        var users = mock(UserRepository.class); var reg = mock(RegistrationService.class); var jdbc = mock(JdbcTemplate.class);
        new AdminBootstrapRunner(users, reg, jdbc, "", "", "", "promote").run(null);
        verifyNoInteractions(users, reg, jdbc);
    }

    @Test void rejectsShortPasswordInCreateMode() {
        var users = mock(UserRepository.class); var reg = mock(RegistrationService.class); var jdbc = mock(JdbcTemplate.class);
        when(users.findByUsernameIgnoreCase("sysadmin")).thenReturn(Optional.empty());
        var runner = new AdminBootstrapRunner(users, reg, jdbc, "sysadmin", "admin@example.com", "short", "create");
        assertThrows(IllegalStateException.class, () -> runner.run(null));
        verifyNoInteractions(reg, jdbc);
    }

    @Test void promotesExistingUserToAdmin() {
        var users = mock(UserRepository.class); var reg = mock(RegistrationService.class); var jdbc = mock(JdbcTemplate.class);
        var user = new User(); user.setId(5L); user.setUsername("sysadmin");
        when(users.findByUsernameIgnoreCase("sysadmin")).thenReturn(Optional.of(user));
        new AdminBootstrapRunner(users, reg, jdbc, "sysadmin", "", "", "promote").run(null);
        verify(jdbc).update(contains("INSERT INTO user_security"), eq(5L));
    }
}
