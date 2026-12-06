package com.photogallery.backend.admin;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/admin")
public class AdminController {
    private final AdminService service;
    public AdminController(AdminService service) { this.service=service; }
    private String username(Principal principal) { return principal==null?null:principal.getName(); }
    public record Moderation(@NotNull Boolean hidden,String reason) {}
    public record Suspension(@NotNull Boolean suspended,String reason) {}
    public record Category(String name,String reason) {}
    @GetMapping("/dashboard") public Map<String,Object> dashboard(Principal principal) { return service.dashboard(username(principal)); }
    @GetMapping("/users") public List<Map<String,Object>> users(Principal p,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size) { return service.users(username(p),q,page,size); }
    @GetMapping("/photos") public List<Map<String,Object>> photos(Principal p,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size) { return service.photos(username(p),q,page,size); }
    @GetMapping("/comments") public List<Map<String,Object>> comments(Principal p,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size) { return service.comments(username(p),page,size); }
    @GetMapping("/audit") public List<Map<String,Object>> audit(Principal p,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size) { return service.auditLog(username(p),page,size); }
    @PatchMapping("/users/{id}/suspension") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void suspend(@PathVariable long id,Principal p,@Valid @RequestBody Suspension in) { service.suspend(username(p),id,in.suspended(),in.reason()); }
    @PatchMapping("/photos/{id}/moderation") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void photo(@PathVariable long id,Principal p,@Valid @RequestBody Moderation in) { service.hidePhoto(username(p),id,in.hidden(),in.reason()); }
    @PatchMapping("/comments/{id}/moderation") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void comment(@PathVariable long id,Principal p,@Valid @RequestBody Moderation in) { service.hideComment(username(p),id,in.hidden(),in.reason()); }
    @PostMapping("/categories") @ResponseStatus(HttpStatus.CREATED)
    public void category(Principal p,@RequestBody Category in) { service.createCategory(username(p),in.name(),in.reason()); }
    @PutMapping("/categories/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void rename(@PathVariable long id,Principal p,@RequestBody Category in) { service.renameCategory(username(p),id,in.name(),in.reason()); }
    @DeleteMapping("/categories/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable long id,Principal p,@RequestParam String reason) { service.deleteCategory(username(p),id,reason); }
}
