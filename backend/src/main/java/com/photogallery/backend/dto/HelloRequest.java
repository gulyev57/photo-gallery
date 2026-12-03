package com.photogallery.backend.dto;

public class HelloRequest {
    private String name;

    public HelloRequest() {}

    public String getName(){
        return name;
    }

    public void setName(String name){
        this.name = name;
    }
}
