package com.photogallery.backend.controller;
import com.photogallery.backend.service.AlbumService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.util.List;

@RestController @RequestMapping("/api/albums")
public class AlbumController {
    private final AlbumService service;
    public AlbumController(AlbumService service) { this.service=service; }
    public record Input(@NotBlank @Size(max=150) String name, String description, Long parentId,
                        @com.fasterxml.jackson.annotation.JsonProperty("private") boolean privateAlbum) {}
    private String name(Principal p) { return p==null ? null : p.getName(); }
    @GetMapping public List<AlbumService.View> list(@RequestParam(required=false) String username, @RequestParam(required=false) Long parentId, Principal p) { return service.list(username,parentId,name(p)); }
    @GetMapping("/{id}") public AlbumService.View get(@PathVariable Long id, Principal p) { return service.get(id,name(p)); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) public AlbumService.View create(@Valid @RequestBody Input input, Principal p) { return service.create(name(p),input.name(),input.description(),input.parentId(),input.privateAlbum()); }
    @PutMapping("/{id}") public AlbumService.View update(@PathVariable Long id,@Valid @RequestBody Input input,Principal p) { return service.update(id,name(p),input.name(),input.description(),input.parentId(),input.privateAlbum()); }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(@PathVariable Long id,@RequestParam String mode,Principal p) { service.delete(id,name(p),mode); }
}
