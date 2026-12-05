package com.photogallery.backend.controller;

import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.util.List;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

class ProfileControllerTest {
    @Test void publicProfileDoesNotExposePrivateEmail() throws Exception {
        UserRepository users = mock(UserRepository.class);
        User user = new User(); user.setId(1L); user.setUsername("ada"); user.setEmail("private@example.test"); user.setBio("Merhaba");
        when(users.findByUsernameIgnoreCase("ada")).thenReturn(Optional.of(user));
        var mvc = MockMvcBuilders.standaloneSetup(new UserProfileController(users)).build();
        mvc.perform(get("/api/users/ada"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("ada"))
                .andExpect(jsonPath("$.email").doesNotExist());
    }
    @Test void serverPortfolioExcludesAlbumsWithPrivateAncestor() throws Exception {
        UserRepository users = mock(UserRepository.class);
        AlbumRepository albums = mock(AlbumRepository.class);
        User user = new User(); user.setId(1L); user.setUsername("ada");
        Album hidden = new Album(); hidden.setTitle("Hidden"); hidden.setPrivacy(true);
        Album child = new Album(); child.setTitle("Child"); child.setParent(hidden);
        Album visible = new Album(); visible.setTitle("Visible");
        when(users.findByUsernameIgnoreCase("ada")).thenReturn(Optional.of(user));
        when(albums.findByOwnerId(1L)).thenReturn(List.of(hidden, child, visible));
        var mvc = MockMvcBuilders.standaloneSetup(new PortfolioPageController(users, albums)).build();
        mvc.perform(get("/portfolio/ada"))
                .andExpect(status().isOk()).andExpect(view().name("portfolio"))
                .andExpect(model().attribute("albums", List.of(visible)));
    }
    @Test void thymeleafActuallyRendersEscapedDatabaseBackedProfile() throws Exception {
        UserRepository users = mock(UserRepository.class);
        AlbumRepository albums = mock(AlbumRepository.class);
        User user = new User(); user.setId(1L); user.setUsername("ada"); user.setBio("<script>alert(1)</script>");
        when(users.findByUsernameIgnoreCase("ada")).thenReturn(Optional.of(user));
        when(albums.findByOwnerId(1L)).thenReturn(List.of());
        var resolver = new org.thymeleaf.templateresolver.ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/"); resolver.setSuffix(".html"); resolver.setTemplateMode("HTML");
        var engine = new org.thymeleaf.spring6.SpringTemplateEngine(); engine.setTemplateResolver(resolver);
        var viewResolver = new org.thymeleaf.spring6.view.ThymeleafViewResolver(); viewResolver.setTemplateEngine(engine);
        var mvc = MockMvcBuilders.standaloneSetup(new PortfolioPageController(users, albums)).setViewResolvers(viewResolver).build();
        mvc.perform(get("/portfolio/ada")).andExpect(status().isOk())
            .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
            .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
    }
}
