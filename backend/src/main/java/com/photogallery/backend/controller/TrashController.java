package com.photogallery.backend.controller;

import com.photogallery.backend.service.CloudinaryService;
import com.photogallery.backend.service.TrashService;
import java.security.Principal;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/trash")
public class TrashController {
    private final TrashService trash;
    private final CloudinaryService cloud;

    public TrashController(TrashService trash, CloudinaryService cloud) {
        this.trash = trash;
        this.cloud = cloud;
    }

    private String username(Principal p) { return p == null ? null : p.getName(); }

    @GetMapping
    public TrashService.Contents list(Principal p) { return trash.list(username(p)); }

    @PostMapping("/albums/{id}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void album(@PathVariable Long id, Principal p) { trash.restoreAlbum(id, username(p)); }

    @PostMapping("/photos/{id}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void photo(@PathVariable Long id, @RequestParam(required = false) Long destinationAlbumId, Principal p) {
        trash.restorePhoto(id, username(p), destinationAlbumId);
    }

    @GetMapping("/photos/{id}/image")
    public ResponseEntity<byte[]> preview(@PathVariable long id, Principal p,
                                          @RequestParam(defaultValue = "thumb") String size) {
        if (!size.equals("full") && !size.equals("thumb")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image size");
        }
        String publicId = trash.trashPhotoPublicId(id, username(p));
        CloudinaryService.Image image = cloud.image(publicId, size.equals("thumb"));
        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType(image.contentType()))
            .body(image.bytes());
    }
}
