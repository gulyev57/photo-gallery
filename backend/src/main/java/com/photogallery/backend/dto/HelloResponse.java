package com.photogallery.backend.dto;

public class HelloResponse {
    private String message;
    private boolean success;

    public HelloResponse(String message, boolean success) {
        this.message = message;
        this.success = success;
    }

    public String getMessage() {
        return message;
    }

    public boolean isSuccess() {
        return success;
    }



}
