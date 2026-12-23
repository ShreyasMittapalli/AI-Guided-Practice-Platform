package com.aiguidedpractice.backend.auth.api;

public record LoginResponse(String accessToken, String tokenType, long expiresInSeconds, UserView user) {
}
