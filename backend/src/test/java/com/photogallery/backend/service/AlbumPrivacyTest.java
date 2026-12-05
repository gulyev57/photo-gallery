package com.photogallery.backend.service;
import com.photogallery.backend.entity.Album;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AlbumPrivacyTest {
    @Test void privateAncestorMakesChildPrivate() {
        Album root = new Album(); root.setPrivacy(true);
        Album child = new Album(); child.setParent(root);
        assertFalse(AlbumAccess.isPublic(child));
    }
    @Test void deletedAncestorHidesChild() {
        Album root = new Album(); root.setEffectiveDeleted(true);
        Album child = new Album(); child.setParent(root);
        assertFalse(AlbumAccess.isVisible(child));
    }
}
