package com.photogallery.backend.controller;

import com.photogallery.backend.dto.HelloRequest;
import com.photogallery.backend.dto.HelloResponse;
import org.springframework.web.bind.annotation.*;

@RestController
public class HelloController {

    @GetMapping("/hello")
    public HelloResponse hello(){
        return new HelloResponse("Hello, Photo Gallery!",true);
    }

    @GetMapping("/hello/{name}")
    public HelloResponse greet(@PathVariable("name") String name){
        return new HelloResponse("Hello, " + name, true);
    }

    @GetMapping("/greet")
    public HelloResponse greetWithParam(@RequestParam(value = "name", defaultValue = "Guest") String name){
        return new HelloResponse("Greetings, " + name, true);
    }

    @PostMapping("/greet")
    public HelloResponse greet(@RequestBody HelloRequest request){
        String name = request.getName();
        return new HelloResponse("Greetings, " + name +
                ". Wish to remind you that you were in a body a little while back.", true);
    }
}
