package com.aiguidedpractice.backend.learning.service;

public class TaskException extends RuntimeException {
    public enum Kind { INVALID, NOT_FOUND, FORBIDDEN }

    private final Kind kind;

    public TaskException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
