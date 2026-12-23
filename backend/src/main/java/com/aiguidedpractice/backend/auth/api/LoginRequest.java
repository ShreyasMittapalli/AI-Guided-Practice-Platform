package com.aiguidedpractice.backend.auth.api;

import com.aiguidedpractice.backend.people.domain.Role;

public record LoginRequest(String phone, String password, Role role) {
}
