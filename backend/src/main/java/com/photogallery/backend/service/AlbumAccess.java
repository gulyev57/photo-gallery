package com.photogallery.backend.service;
import com.photogallery.backend.entity.Album;
import java.util.HashSet;
import java.util.Set;

/** Applies inherited privacy and deletion rules to every ancestor. */
public final class AlbumAccess {
    private AlbumAccess() {}
    public static boolean isVisible(Album album) { return check(album, false); }
    public static boolean isPublic(Album album) { return check(album, true); }
    private static boolean check(Album album, boolean requirePublic) {
        Set<Album> visited = new HashSet<>();
        for (Album current = album; current != null; current = current.getParent()) {
            if (!visited.add(current) || current.getDeletedAt() != null || current.isEffectiveDeleted()
                    || (requirePublic && current.isPrivacy())) return false;
        }
        return true;
    }
}
