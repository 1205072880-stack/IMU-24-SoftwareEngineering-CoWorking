package com.java_project.reggie.forum;

import org.springframework.http.HttpStatus;

class ForumException extends RuntimeException {
    private final HttpStatus status;

    private ForumException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    HttpStatus getStatus() {
        return status;
    }

    static ForumException unauthorized() {
        return new ForumException(HttpStatus.UNAUTHORIZED, "NOTLOGIN");
    }

    static ForumException forbidden(String message) {
        return new ForumException(HttpStatus.FORBIDDEN, message);
    }

    static ForumException invalid(String message) {
        return new ForumException(HttpStatus.BAD_REQUEST, message);
    }

    static ForumException missing(String message) {
        return new ForumException(HttpStatus.NOT_FOUND, message);
    }

    static ForumException conflict(String message) {
        return new ForumException(HttpStatus.CONFLICT, message);
    }
}
