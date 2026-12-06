package com.photogallery.backend.repository;
import com.photogallery.backend.entity.Photo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PhotoRepository extends JpaRepository<Photo, Long> {
    List<Photo> findByDeletedAtIsNullOrderByIdDesc();
    List<Photo> findByAlbumOwnerUsernameIgnoreCaseAndDeletedAtIsNotNull(String username);
}
