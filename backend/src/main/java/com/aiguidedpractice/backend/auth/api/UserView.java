package com.aiguidedpractice.backend.auth.api;

import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.domain.User;

public record UserView(String id, String username, String fullName, Role role,
                       boolean mustChangePassword) {
    public static UserView from(User user) {
        return from(user, user.mustChangePassword());
    }

    public static UserView from(User user, boolean mustChangePassword) {
        return new UserView(user.id(), user.username(), user.fullName(), user.role(),
                mustChangePassword);
    }
}
