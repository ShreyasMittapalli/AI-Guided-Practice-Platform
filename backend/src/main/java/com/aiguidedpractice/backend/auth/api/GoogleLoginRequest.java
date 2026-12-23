package com.aiguidedpractice.backend.auth.api;

import com.aiguidedpractice.backend.people.domain.Role;

public record GoogleLoginRequest(String idToken, Role role) {
}
