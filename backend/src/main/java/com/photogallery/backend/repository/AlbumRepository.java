package com.photogallery.backend.repository;
import com.photogallery.backend.entity.Album;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface AlbumRepository extends JpaRepository<Album, Long> {
    Optional<Album> findByOwnerIdAndMasterTrue(Long ownerId);
    List<Album> findByOwnerId(Long ownerId);
    List<Album> findByParentId(Long parentId);
    List<Album> findByOwnerUsernameIgnoreCaseAndDeletedAtIsNotNull(String username);
}
