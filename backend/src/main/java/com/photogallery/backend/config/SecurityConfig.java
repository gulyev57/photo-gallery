package com.photogallery.backend.config;

import com.photogallery.backend.admin.AccountStatusService;
import com.photogallery.backend.admin.SuspensionFilter;
import com.photogallery.backend.repository.UserRepository;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean UserDetailsService userDetailsService(UserRepository users, ObjectProvider<AccountStatusService> accountStatusProvider) {
        return username -> users.findByUsernameIgnoreCase(username)
            .map(u -> {
                AccountStatusService accountStatus = accountStatusProvider.getIfAvailable();
                AccountStatusService.SecurityStatus status = accountStatus == null
                    ? new AccountStatusService.SecurityStatus("USER", false)
                    : accountStatus.status(u.getUsername());
                return org.springframework.security.core.userdetails.User.withUsername(u.getUsername())
                    .password(u.getPasswordHash())
                    .roles(status.role())
                    .disabled(status.suspended())
                    .build();
            })
            .orElseThrow(() -> new org.springframework.security.core.userdetails.UsernameNotFoundException("User not found"));
    }

    @Bean AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectProvider<AccountStatusService> accountStatusProvider) throws Exception {
        http.authorizeHttpRequests(auth -> auth
            .requestMatchers("/api/admin/**").hasRole("ADMIN")
            .requestMatchers("/api/trash/**", "/api/notifications/**", "/api/collections/**", "/api/analytics/**", "/api/follows/feed").authenticated()
            .requestMatchers("/api/auth/me", "/api/contacts/**").authenticated()
            .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/photos/*/view").permitAll()
            .requestMatchers(HttpMethod.GET, "/**").permitAll()
            .anyRequest().authenticated())
            .exceptionHandling(ex -> ex.authenticationEntryPoint((req, res, error) -> res.sendError(HttpServletResponse.SC_UNAUTHORIZED)))
            .logout(logout -> logout.logoutUrl("/api/auth/logout").logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
            .csrf(Customizer.withDefaults());

        AccountStatusService accountStatus = accountStatusProvider.getIfAvailable();
        if (accountStatus != null) {
            http.addFilterAfter(new SuspensionFilter(accountStatus), AnonymousAuthenticationFilter.class);
        }
        return http.build();
    }
}
