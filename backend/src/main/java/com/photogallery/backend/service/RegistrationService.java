package com.photogallery.backend.service;

import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RegistrationService {
    private final UserRepository users;
    private final AlbumRepository albums;
    private final PasswordEncoder encoder;
    public RegistrationService(UserRepository users, AlbumRepository albums, PasswordEncoder encoder) {
        this.users = users; this.albums = albums; this.encoder = encoder;
    }
    @Transactional
    public User register(String username, String email, String password) {
        if (users.existsByUsernameIgnoreCase(username) || users.existsByEmailIgnoreCase(email))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username or email already in use");
        User user = new User();
        user.setUsername(username); user.setEmail(email); user.setPasswordHash(encoder.encode(password));
        user = users.save(user);
        Album master = new Album(); master.setOwner(user); master.setMaster(true); master.setTitle("Portfolio");
        albums.save(master);
        return user;
    }
}
