package com.photogallery.backend.controller;

import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.UserRepository;
import com.photogallery.backend.service.AlbumAccess;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class PortfolioPageController {
    private final UserRepository users;
    private final AlbumRepository albums;
    public PortfolioPageController(UserRepository users, AlbumRepository albums) { this.users = users; this.albums = albums; }

    @GetMapping("/portfolio/{username}")
    @Transactional(readOnly=true)
    public String portfolio(@PathVariable String username, Model model) {
        User user = users.findByUsernameIgnoreCase(username)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        model.addAttribute("profile", new UserProfileController.PublicProfile(user.getId(), user.getUsername(), user.getBio(), user.getProfileImageUrl()));
        model.addAttribute("albums", albums.findByOwnerId(user.getId()).stream().filter(AlbumAccess::isPublic).toList());
        return "portfolio";
    }
}
