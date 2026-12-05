package com.photogallery.backend.social;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class SocialController {
    private final SocialService service;
    public SocialController(SocialService service) { this.service = service; }
    private String username(Principal principal) { return principal == null ? null : principal.getName(); }
    public record CommentRequest(String content) { }
    public record ContactRequest(Long requesteeId, String message) { }
    public record ContactStatus(Integer status) { }

    @GetMapping("/photos/{id}/comments")
    public List<Map<String,Object>> comments(@PathVariable long id, Principal principal) { return service.comments(id, username(principal)); }
    @PostMapping("/photos/{id}/comments") @ResponseStatus(HttpStatus.CREATED)
    public void addComment(@PathVariable long id, Principal principal, @RequestBody CommentRequest body) { service.addComment(id, username(principal), body.content()); }
    @PutMapping("/comments/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateComment(@PathVariable long id, Principal principal, @RequestBody CommentRequest body) { service.updateComment(id, username(principal), body.content()); }
    @DeleteMapping("/comments/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@PathVariable long id, Principal principal) { service.deleteComment(id, username(principal)); }
    @PostMapping("/photos/{id}/like") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void like(@PathVariable long id, Principal principal) { service.like(id, username(principal)); }
    @DeleteMapping("/photos/{id}/like") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlike(@PathVariable long id, Principal principal) { service.unlike(id, username(principal)); }
    @GetMapping("/contacts/incoming")
    public List<Map<String,Object>> incoming(Principal principal) { return service.contacts(username(principal), true); }
    @GetMapping("/contacts/outgoing")
    public List<Map<String,Object>> outgoing(Principal principal) { return service.contacts(username(principal), false); }
    @PostMapping("/contacts") @ResponseStatus(HttpStatus.CREATED)
    public void contact(Principal principal, @RequestBody ContactRequest body) {
        if (body.requesteeId() == null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "requesteeId is required");
        service.sendContact(username(principal), body.requesteeId(), body.message());
    }
    @PatchMapping("/contacts/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void respond(@PathVariable long id, Principal principal, @RequestBody ContactStatus body) {
        if (body.status() == null) throw new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, "status is required");
        service.respond(id, username(principal), body.status());
    }
    @GetMapping("/categories") public List<Map<String,Object>> categories() { return service.categories(); }
    @GetMapping("/tags") public List<Map<String,Object>> tags() { return service.tags(); }
}
