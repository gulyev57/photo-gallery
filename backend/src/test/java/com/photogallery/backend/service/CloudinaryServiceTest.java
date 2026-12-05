package com.photogallery.backend.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class CloudinaryServiceTest {
    @Test void rejectsSpoofedImageType() {
        MockMultipartFile file = new MockMultipartFile("file", "fake.jpg", "image/jpeg", "not an image".getBytes());
        assertThrows(ResponseStatusException.class, () -> CloudinaryService.validateImage(file));
    }
}
