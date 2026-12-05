package com.photogallery.backend.service;

import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RegistrationServiceTest {
    @Test void createsMasterAlbumAndHashesPassword() {
        var users = mock(UserRepository.class);
        var albums = mock(AlbumRepository.class);
        when(users.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
        var encoder = new BCryptPasswordEncoder();
        var service = new RegistrationService(users, albums, encoder);
        User user = service.register("alice", "alice@example.com", "long-password");
        assertTrue(encoder.matches("long-password", user.getPasswordHash()));
        verify(albums).save(argThat((Album a) -> a.isMaster() && a.getOwner() == user && a.getParent() == null));
    }

    @Test void rejectsDuplicateUsername() {
        var users = mock(UserRepository.class);
        when(users.existsByUsernameIgnoreCase("alice")).thenReturn(true);
        var albums = mock(AlbumRepository.class);
        var service = new RegistrationService(users, albums, new BCryptPasswordEncoder());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.register("alice", "other@example.com", "long-password"));
        verifyNoInteractions(albums);
    }
}
