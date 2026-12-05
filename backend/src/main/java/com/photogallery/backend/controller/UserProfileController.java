package com.photogallery.backend.controller;

import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/users")
public class UserProfileController {
    private final UserRepository users;
    public UserProfileController(UserRepository users) { this.users = users; }

    public record PublicProfile(Long id, String username, String bio, String profileImageUrl) { }
    public record OwnProfile(Long id, String username, String email, String bio, String profileImageUrl) { }
    public record ProfileUpdate(
        @NotBlank @Size(min=3,max=30) @Pattern(regexp="[a-zA-Z0-9_]+") String username,
        @NotBlank @Email @Size(max=255) String email,
        @Size(max=5000) String bio,
        @Size(max=2048) @Pattern(regexp="^$|https?://[^\\s]+", message="Profile image must be an HTTP or HTTPS URL") String profileImageUrl) { }

    private PublicProfile publicProfile(User user) {
        return new PublicProfile(user.getId(), user.getUsername(), user.getBio(), user.getProfileImageUrl());
    }
    @GetMapping
    @Transactional(readOnly=true)
    public List<PublicProfile> list() { return users.findAll().stream().map(this::publicProfile).toList(); }

    @GetMapping("/{username}")
    @Transactional(readOnly=true)
    public PublicProfile profile(@PathVariable String username) {
        return publicProfile(users.findByUsernameIgnoreCase(username)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found")));
    }

    @PutMapping("/me")
    @Transactional
    public OwnProfile update(@Valid @RequestBody ProfileUpdate input, Principal principal, HttpServletRequest request) {
        if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        User user = users.findByUsernameIgnoreCase(principal.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required"));
        boolean usernameChanged = !user.getUsername().equals(input.username());
        if (!user.getUsername().equalsIgnoreCase(input.username()) && users.existsByUsernameIgnoreCase(input.username()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already in use");
        if (!user.getEmail().equalsIgnoreCase(input.email()) && users.existsByEmailIgnoreCase(input.email()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already in use");
        user.setUsername(input.username()); user.setEmail(input.email()); user.setBio(input.bio());
        user.setProfileImageUrl(input.profileImageUrl() == null || input.profileImageUrl().isBlank() ? null : input.profileImageUrl());
        try { users.saveAndFlush(user); }
        catch (DataIntegrityViolationException ex) { throw new ResponseStatusException(HttpStatus.CONFLICT, "Username or email already in use"); }
        OwnProfile result = new OwnProfile(user.getId(), user.getUsername(), user.getEmail(), user.getBio(), user.getProfileImageUrl());
        // The principal is the username; discard the old session after renaming to avoid stale identity.
        if (usernameChanged) {
            if (request.getSession(false) != null) request.getSession(false).invalidate();
            SecurityContextHolder.clearContext();
        }
        return result;
    }
}
