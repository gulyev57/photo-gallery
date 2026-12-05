package com.photogallery.backend.service;
import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.User;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AlbumServiceTest {
    @Test void masterAlbumCannotBeDeleted() {
        var albums=mock(AlbumRepository.class);
        var user=new User(); user.setUsername("alice");
        var master=new Album(); master.setOwner(user); master.setMaster(true);
        when(albums.findById(1L)).thenReturn(Optional.of(master));
        var service=new AlbumService(albums,mock(UserRepository.class),mock(JdbcTemplate.class));
        assertThrows(ResponseStatusException.class, () -> service.delete(1L,"alice","recursive"));
        assertNull(master.getDeletedAt());
    }
}
