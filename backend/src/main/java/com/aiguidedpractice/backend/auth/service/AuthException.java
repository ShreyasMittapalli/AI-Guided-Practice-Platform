package com.aiguidedpractice.backend.auth.service;

public class AuthException extends RuntimeException {
    public enum Kind { INVALID, UNAUTHORIZED }

    private final Kind kind;

    public AuthException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    public static AuthException invalid(String message) {
        return new AuthException(Kind.INVALID, message);
    }

    public static AuthException unauthorized(String message) {
        return new AuthException(Kind.UNAUTHORIZED, message);
    }
}
