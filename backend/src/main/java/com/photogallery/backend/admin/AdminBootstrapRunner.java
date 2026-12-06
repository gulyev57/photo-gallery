package com.photogallery.backend.admin;

import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.UserRepository;
import com.photogallery.backend.service.RegistrationService;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Explicit, opt-in administrator bootstrapper.
 * Does nothing unless PHOTOGALLERY_ADMIN_BOOTSTRAP_USERNAME is explicitly provided.
 * Never creates a default password or hardcodes credentials.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);
    private final UserRepository users;
    private final RegistrationService registration;
    private final JdbcTemplate jdbc;
    private final String bootstrapUsername;
    private final String bootstrapEmail;
    private final String bootstrapPassword;
    private final String bootstrapMode;

    public AdminBootstrapRunner(
            UserRepository users,
            RegistrationService registration,
            JdbcTemplate jdbc,
            @Value("${PHOTOGALLERY_ADMIN_BOOTSTRAP_USERNAME:}") String bootstrapUsername,
            @Value("${PHOTOGALLERY_ADMIN_BOOTSTRAP_EMAIL:}") String bootstrapEmail,
            @Value("${PHOTOGALLERY_ADMIN_BOOTSTRAP_PASSWORD:}") String bootstrapPassword,
            @Value("${PHOTOGALLERY_ADMIN_BOOTSTRAP_MODE:promote}") String bootstrapMode) {
        this.users = users;
        this.registration = registration;
        this.jdbc = jdbc;
        this.bootstrapUsername = bootstrapUsername == null ? "" : bootstrapUsername.trim();
        this.bootstrapEmail = bootstrapEmail == null ? "" : bootstrapEmail.trim();
        this.bootstrapPassword = bootstrapPassword == null ? "" : bootstrapPassword;
        this.bootstrapMode = bootstrapMode == null ? "promote" : bootstrapMode.trim().toLowerCase();
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (bootstrapUsername.isEmpty()) return;

        Optional<User> existing = users.findByUsernameIgnoreCase(bootstrapUsername);
        User target;
        if (existing.isPresent()) {
            target = existing.get();
        } else if ("create".equals(bootstrapMode)) {
            if (bootstrapEmail.isEmpty() || bootstrapPassword.length() < 12) {
                throw new IllegalStateException(
                    "Admin bootstrap in 'create' mode requires PHOTOGALLERY_ADMIN_BOOTSTRAP_EMAIL and a password of at least 12 characters.");
            }
            target = registration.register(bootstrapUsername, bootstrapEmail, bootstrapPassword);
        } else {
            throw new IllegalStateException(
                "Admin bootstrap user '" + bootstrapUsername + "' not found. Register the user first or use PHOTOGALLERY_ADMIN_BOOTSTRAP_MODE=create.");
        }

        jdbc.update(
            "INSERT INTO user_security(user_id, role, suspended) VALUES (?, 'ADMIN', FALSE) " +
            "ON DUPLICATE KEY UPDATE role = 'ADMIN', suspended = FALSE",
            target.getId());
        log.info("Administrator bootstrap applied for user '{}'", target.getUsername());
    }
}
