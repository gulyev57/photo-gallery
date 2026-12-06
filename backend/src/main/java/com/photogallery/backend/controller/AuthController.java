package com.photogallery.backend.controller;

import com.photogallery.backend.admin.AccountStatusService;
import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.UserRepository;
import com.photogallery.backend.service.RegistrationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class AuthController {
    private final RegistrationService registration;
    private final UserRepository users;
    private final AuthenticationManager authenticationManager;
    private final AccountStatusService accountStatus;

    public AuthController(RegistrationService registration, UserRepository users,
                          AuthenticationManager authenticationManager,
                          ObjectProvider<AccountStatusService> accountStatusProvider) {
        this.registration = registration;
        this.users = users;
        this.authenticationManager = authenticationManager;
        this.accountStatus = accountStatusProvider.getIfAvailable();
    }

    public record Registration(@NotBlank @Size(min=3,max=30) @Pattern(regexp="[a-zA-Z0-9_]+") String username,
        @NotBlank @Email @Size(max=255) String email, @NotBlank @Size(min=8,max=72) String password) {}
    public record Login(@NotBlank String username, @NotBlank String password) {}
    public record CurrentUser(Long id, String username, String email, String bio, String profileImageUrl, String role) {}

    @GetMapping("/csrf")
    public Map<String,String> csrf(CsrfToken token) { return Map.of("token",token.getToken(),"headerName",token.getHeaderName()); }

    @PostMapping("/auth/register")
    public ResponseEntity<CurrentUser> register(@Valid @RequestBody Registration r) {
        return ResponseEntity.status(HttpStatus.CREATED).body(current(registration.register(r.username(),r.email(),r.password())));
    }

    @PostMapping("/auth/login")
    public CurrentUser login(@Valid @RequestBody Login input, HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(input.username(), input.password()));
        } catch (DisabledException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account suspended");
        } catch (org.springframework.security.core.AuthenticationException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        if (request.getSession(false) != null) request.changeSessionId();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        new HttpSessionSecurityContextRepository().saveContext(context, request, response);
        return current(users.findByUsernameIgnoreCase(authentication.getName()).orElseThrow());
    }

    @GetMapping("/auth/me")
    public CurrentUser me(Principal principal) {
        return current(users.findByUsernameIgnoreCase(principal.getName()).orElseThrow());
    }

    private CurrentUser current(User user) {
        String role = accountStatus == null ? "USER" : accountStatus.role(user.getUsername());
        return new CurrentUser(user.getId(), user.getUsername(), user.getEmail(), user.getBio(), user.getProfileImageUrl(), role);
    }
}
