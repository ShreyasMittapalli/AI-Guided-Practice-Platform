package com.aiguidedpractice.backend.auth.service;

public record VerifiedGoogleAccount(String email, boolean emailVerified, String subject) {
}
