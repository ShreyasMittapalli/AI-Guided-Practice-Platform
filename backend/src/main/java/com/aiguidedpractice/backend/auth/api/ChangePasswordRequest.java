package com.aiguidedpractice.backend.auth.api;

public record ChangePasswordRequest(String currentPassword, String newPassword) {
}
