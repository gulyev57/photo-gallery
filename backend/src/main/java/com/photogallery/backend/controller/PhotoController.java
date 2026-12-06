package com.photogallery.backend.controller;

import com.photogallery.backend.service.CloudinaryService;
import com.photogallery.backend.service.PhotoService;
import java.math.BigDecimal;
import java.security.Principal;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/photos")
public class PhotoController {
    private final PhotoService photos;
    private final CloudinaryService cloud;

    public PhotoController(PhotoService photos, CloudinaryService cloud) {
        this.photos = photos;
        this.cloud = cloud;
    }

    private String username(Principal principal) { return principal == null ? null : principal.getName(); }

    @GetMapping
    public PhotoService.Page list(Principal principal, @RequestParam(required = false) String search,
                                  @RequestParam(required = false) Long category, @RequestParam(required = false) String tag,
                                  @RequestParam(required = false) Long albumId, @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size) {
        return photos.list(username(principal), search, category, tag, albumId, page, size);
    }

    @GetMapping("/{id}")
    public PhotoService.View get(@PathVariable long id, Principal principal) {
        return photos.get(id, username(principal));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public PhotoService.View create(Principal principal, @RequestParam MultipartFile file, @RequestParam String title,
                                    @RequestParam(required = false) String description, @RequestParam(required = false) String location,
                                    @RequestParam Long albumId, @RequestParam(required = false) Long categoryId,
                                    @RequestParam(required = false) String tags,
                                    @RequestParam(required = false) BigDecimal latitude,
                                    @RequestParam(required = false) BigDecimal longitude,
                                    @RequestParam(required = false) Boolean locationPublished) {
        return photos.create(username(principal),
            new PhotoService.Input(title, description, location, albumId, categoryId, tags, latitude, longitude, locationPublished),
            file);
    }

    @PutMapping("/{id}")
    public PhotoService.View update(@PathVariable long id, Principal principal, @RequestBody PhotoService.Input input) {
        return photos.update(id, username(principal), input);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id, Principal principal) {
        photos.delete(id, username(principal));
    }

    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> image(@PathVariable long id, Principal principal, @RequestParam(defaultValue = "full") String size) {
        if (!size.equals("full") && !size.equals("thumb")) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image size");
        }
        CloudinaryService.Image image = cloud.image(photos.publicId(id, username(principal)), size.equals("thumb"));
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType(image.contentType()))
            .body(image.bytes());
    }
}
