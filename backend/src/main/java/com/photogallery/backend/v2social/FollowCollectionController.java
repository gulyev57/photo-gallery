package com.photogallery.backend.v2social;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class FollowCollectionController {
    private final FollowCollectionService service;
    public FollowCollectionController(FollowCollectionService service) { this.service=service; }
    private String username(Principal principal) { return principal==null?null:principal.getName(); }
    public record CollectionInput(@NotBlank @Size(max=100) String name) {}
    @GetMapping("/follows/feed") public Map<String,Object> feed(Principal principal,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return service.followingFeed(username(principal),page,size); }
    @GetMapping("/follows/{username}") public Map<String,Object> counts(@PathVariable String username,Principal principal) { return service.counts(username,username(principal)); }
    @GetMapping("/follows/{username}/followers") public List<Map<String,Object>> followers(@PathVariable String username,@RequestParam(defaultValue="0") int page) { return service.people(username,true,page); }
    @GetMapping("/follows/{username}/following") public List<Map<String,Object>> following(@PathVariable String username,@RequestParam(defaultValue="0") int page) { return service.people(username,false,page); }
    @PostMapping("/follows/{username}") @ResponseStatus(HttpStatus.NO_CONTENT) public void follow(@PathVariable String username,Principal principal) { service.follow(username(principal),username); }
    @DeleteMapping("/follows/{username}") @ResponseStatus(HttpStatus.NO_CONTENT) public void unfollow(@PathVariable String username,Principal principal) { service.unfollow(username(principal),username); }
    @GetMapping("/collections") public List<Map<String,Object>> collections(Principal principal) { return service.collections(username(principal)); }
    @PostMapping("/collections") @ResponseStatus(HttpStatus.CREATED) public Map<String,Long> create(Principal principal,@Valid @RequestBody CollectionInput body) { return Map.of("id",service.create(username(principal),body.name())); }
    @PostMapping("/collections/favorites") public Map<String,Long> favorites(Principal principal) { return Map.of("id",service.favorites(username(principal))); }
    @PutMapping("/collections/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void rename(Principal principal,@PathVariable long id,@Valid @RequestBody CollectionInput body) { service.rename(username(principal),id,body.name()); }
    @DeleteMapping("/collections/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void delete(Principal principal,@PathVariable long id) { service.delete(username(principal),id); }
    @GetMapping("/collections/{id}/photos") public List<Long> photos(Principal principal,@PathVariable long id,@RequestParam(defaultValue="0") int page) { return service.photos(username(principal),id,page); }
    @GetMapping("/collections/{id}/items") public List<Map<String,Object>> items(Principal principal,@PathVariable long id,@RequestParam(defaultValue="0") int page) { return service.collectionPhotoItems(username(principal),id,page); }
    @GetMapping("/collections/photo/{photoId}") public List<Long> photoCollections(Principal principal,@PathVariable long photoId) { return service.collectionsContainingPhoto(username(principal),photoId); }
    @PostMapping("/collections/{id}/photos/{photoId}") @ResponseStatus(HttpStatus.NO_CONTENT) public void add(Principal principal,@PathVariable long id,@PathVariable long photoId) { service.addPhoto(username(principal),id,photoId); }
    @DeleteMapping("/collections/{id}/photos/{photoId}") @ResponseStatus(HttpStatus.NO_CONTENT) public void remove(Principal principal,@PathVariable long id,@PathVariable long photoId) { service.removePhoto(username(principal),id,photoId); }
}
