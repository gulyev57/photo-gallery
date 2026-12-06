package com.photogallery.backend.service;

import com.photogallery.backend.cleanup.CleanupPolicy;
import com.photogallery.backend.cleanup.CleanupProperties;
import com.photogallery.backend.entity.Album;
import com.photogallery.backend.entity.Photo;
import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.PhotoRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TrashService {
    private final AlbumRepository albums;
    private final PhotoRepository photos;
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final CleanupProperties cleanupProperties;

    @Autowired
    public TrashService(AlbumRepository albums, PhotoRepository photos, JdbcTemplate jdbc,
                        Clock clock, CleanupProperties cleanupProperties) {
        this.albums = albums;
        this.photos = photos;
        this.jdbc = jdbc;
        this.clock = clock;
        this.cleanupProperties = cleanupProperties;
    }

    public TrashService(AlbumRepository albums, PhotoRepository photos) {
        this(albums, photos, null, Clock.systemUTC(), new CleanupProperties());
    }

    public record Item(Long id, String title, LocalDateTime deletedAt, LocalDateTime expectedPermanentDeletionAt,
                       long daysRemaining, Long albumId, String thumbnailUrl, boolean purgeLocked) {}
    public record Contents(List<Item> albums, List<Item> photos, int retentionDays) {}

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Deleted item not found");
    }

    private boolean owns(Album album, String username) {
        return username != null && album != null && album.getOwner() != null
            && album.getOwner().getUsername().equalsIgnoreCase(username);
    }

    private LocalDateTime nowUtc() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }

    @Transactional(readOnly = true)
    public Contents list(String username) {
        if (username == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        Duration retention = cleanupProperties.retentionDuration();
        LocalDateTime now = nowUtc();
        Map<Long, String> photoJobStatuses = loadJobStatusesForOwner(username);

        List<Item> deletedAlbums = albums.findByOwnerUsernameIgnoreCaseAndDeletedAtIsNotNull(username).stream()
            .filter(a -> !a.isMaster())
            .map(a -> {
                LocalDateTime expiry = CleanupPolicy.expectedPermanentDeletion(a.getDeletedAt(), retention);
                long remaining = CleanupPolicy.daysRemaining(a.getDeletedAt(), now, retention);
                boolean locked = isAlbumPurgeLocked(a, photoJobStatuses);
                Long parentId = a.getParent() == null ? null : a.getParent().getId();
                return new Item(a.getId(), a.getTitle(), a.getDeletedAt(), expiry, remaining, parentId, null, locked);
            }).toList();

        List<Item> deletedPhotos = photos.findByAlbumOwnerUsernameIgnoreCaseAndDeletedAtIsNotNull(username).stream()
            .map(p -> {
                LocalDateTime expiry = CleanupPolicy.expectedPermanentDeletion(p.getDeletedAt(), retention);
                long remaining = CleanupPolicy.daysRemaining(p.getDeletedAt(), now, retention);
                boolean locked = !CleanupPolicy.mayRestore(photoJobStatuses.get(p.getId()));
                Long albumId = p.getAlbum() == null ? null : p.getAlbum().getId();
                return new Item(p.getId(), p.getTitle(), p.getDeletedAt(), expiry, remaining, albumId,
                    "/api/trash/photos/" + p.getId() + "/image?size=thumb", locked);
            }).toList();

        return new Contents(deletedAlbums, deletedPhotos, cleanupProperties.getRetentionDays());
    }

    @Transactional(readOnly = true)
    public String trashPhotoPublicId(long id, String username) {
        if (username == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        Photo photo = photos.findById(id).orElseThrow(this::notFound);
        if (!owns(photo.getAlbum(), username)) throw notFound();
        boolean isDeleted = photo.getDeletedAt() != null || !AlbumAccess.isVisible(photo.getAlbum());
        if (!isDeleted) throw notFound();
        return photo.getPublicId();
    }

    @Transactional
    public void restoreAlbum(Long id, String username) {
        if (username == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        Album album = albums.findById(id).orElseThrow(this::notFound);
        if (!owns(album, username) || album.getDeletedAt() == null || album.isMaster()) throw notFound();
        if (album.getParent() == null || !AlbumAccess.isVisible(album.getParent())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Restore the parent album first");
        }

        List<Long> restoringAlbumIds = new ArrayList<>();
        collectRestorableSubtreeIds(album, restoringAlbumIds);
        lockAndCancelCleanupJobsForAlbums(restoringAlbumIds);

        album.setDeletedAt(null);
        refreshTree(album, false);
    }

    private void collectRestorableSubtreeIds(Album album, List<Long> target) {
        if (album.getId() != null) target.add(album.getId());
        for (Album child : albums.findByParentId(album.getId())) {
            // Independently deleted child albums remain deleted and keep their own cleanup lifecycle.
            if (child.getDeletedAt() == null) {
                collectRestorableSubtreeIds(child, target);
            }
        }
    }

    private void refreshTree(Album album, boolean inheritedDeleted) {
        boolean deleted = inheritedDeleted || album.getDeletedAt() != null;
        album.setEffectiveDeleted(deleted);
        for (Album child : albums.findByParentId(album.getId())) {
            refreshTree(child, deleted);
        }
    }

    @Transactional
    public void restorePhoto(Long id, String username, Long destinationAlbumId) {
        if (username == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        Photo photo = photos.findById(id).orElseThrow(this::notFound);
        if (!owns(photo.getAlbum(), username) || photo.getDeletedAt() == null) throw notFound();

        Album destination = destinationAlbumId == null
            ? photo.getAlbum()
            : albums.findById(destinationAlbumId).orElseThrow(this::notFound);
        if (!owns(destination, username) || !AlbumAccess.isVisible(destination)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Choose an active album you own");
        }

        lockAndCancelCleanupJobForPhoto(id);
        photo.setAlbum(destination);
        photo.setDeletedAt(null);
    }

    private void lockAndCancelCleanupJobForPhoto(long photoId) {
        if (jdbc == null) return;
        List<Map<String, Object>> jobs = jdbc.queryForList(
            "SELECT id, status FROM media_cleanup_jobs WHERE photo_id = ? FOR UPDATE", photoId);
        for (Map<String, Object> job : jobs) {
            String status = (String) job.get("status");
            if (!CleanupPolicy.mayRestore(status)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Permanent deletion has already started for this photo");
            }
        }
        jdbc.update(
            "UPDATE media_cleanup_jobs SET status = ?, last_error = 'Cancelled due to user restore' " +
            "WHERE photo_id = ? AND status = ?",
            CleanupPolicy.STATUS_CANCELLED, photoId, CleanupPolicy.STATUS_PENDING);
    }

    private void lockAndCancelCleanupJobsForAlbums(List<Long> albumIds) {
        if (jdbc == null || albumIds.isEmpty()) return;
        String placeholders = String.join(",", albumIds.stream().map(id -> "?").toList());
        Object[] args = albumIds.toArray();
        List<Map<String, Object>> jobs = jdbc.queryForList(
            "SELECT j.id, j.status FROM media_cleanup_jobs j " +
            "JOIN photos p ON p.id = j.photo_id " +
            "WHERE p.deleted_at IS NULL AND p.album_id IN (" + placeholders + ") FOR UPDATE",
            args);
        for (Map<String, Object> job : jobs) {
            String status = (String) job.get("status");
            if (!CleanupPolicy.mayRestore(status)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Permanent deletion has already started for photos in this album");
            }
        }
        Object[] updateArgs = new Object[albumIds.size() + 2];
        updateArgs[0] = CleanupPolicy.STATUS_CANCELLED;
        for (int i = 0; i < albumIds.size(); i++) updateArgs[i + 1] = albumIds.get(i);
        updateArgs[albumIds.size() + 1] = CleanupPolicy.STATUS_PENDING;
        jdbc.update(
            "UPDATE media_cleanup_jobs j JOIN photos p ON p.id = j.photo_id " +
            "SET j.status = ?, j.last_error = 'Cancelled due to album restore' " +
            "WHERE p.deleted_at IS NULL AND p.album_id IN (" + placeholders + ") AND j.status = ?",
            updateArgs);
    }

    private Map<Long, String> loadJobStatusesForOwner(String username) {
        Map<Long, String> map = new HashMap<>();
        if (jdbc == null) return map;
        List<Map<String, Object>> rows = jdbc.queryForList(
            "SELECT j.photo_id, j.status FROM media_cleanup_jobs j " +
            "JOIN photos p ON p.id = j.photo_id " +
            "JOIN albums a ON a.id = p.album_id " +
            "JOIN users u ON u.id = a.user_id " +
            "WHERE u.username = ?", username);
        for (Map<String, Object> row : rows) {
            if (row.get("photo_id") != null && row.get("status") != null) {
                map.put(((Number) row.get("photo_id")).longValue(), row.get("status").toString());
            }
        }
        return map;
    }

    private boolean isAlbumPurgeLocked(Album album, Map<Long, String> photoJobStatuses) {
        if (jdbc == null || album.getId() == null || photoJobStatuses.isEmpty()) return false;
        List<Long> subtree = new ArrayList<>();
        collectRestorableSubtreeIds(album, subtree);
        if (subtree.isEmpty()) return false;
        String placeholders = String.join(",", subtree.stream().map(id -> "?").toList());
        List<Long> photoIds = jdbc.queryForList(
            "SELECT id FROM photos WHERE deleted_at IS NULL AND album_id IN (" + placeholders + ")",
            Long.class, subtree.toArray());
        for (Long photoId : photoIds) {
            if (!CleanupPolicy.mayRestore(photoJobStatuses.get(photoId))) return true;
        }
        return false;
    }
}
