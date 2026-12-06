package com.photogallery.backend.controller;

import com.photogallery.backend.service.TrashService;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/trash")
public class TrashController {
    private final TrashService trash;
    public TrashController(TrashService trash) { this.trash=trash; }
    @GetMapping public TrashService.Contents list(Principal p) { return trash.list(p.getName()); }
    @PostMapping("/albums/{id}/restore") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void album(@PathVariable Long id, Principal p) { trash.restoreAlbum(id,p.getName()); }
    @PostMapping("/photos/{id}/restore") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void photo(@PathVariable Long id, @RequestParam(required=false) Long destinationAlbumId, Principal p) { trash.restorePhoto(id,p.getName(),destinationAlbumId); }
}
