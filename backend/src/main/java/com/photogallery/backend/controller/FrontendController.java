package com.photogallery.backend.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** React routes need the same entry point on direct navigation and refresh. */
@Controller
public class FrontendController {
    @GetMapping({
        "/explore", "/map", "/photographers", "/following",
        "/collections", "/collections/{id}", "/notifications",
        "/trash", "/analytics", "/admin",
        "/login", "/register", "/dashboard", "/profile/edit",
        "/upload", "/contacts", "/users/{username}",
        "/albums/{id}", "/photos/{id}", "/photos/{id}/edit"
    })
    public String index() { return "forward:/index.html"; }
}
