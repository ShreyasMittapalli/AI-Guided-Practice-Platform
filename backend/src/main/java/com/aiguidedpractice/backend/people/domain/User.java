package com.aiguidedpractice.backend.people.domain;

import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("users")
public record User(@Id String id, @Indexed(unique = true) String username,
                   String fullName, Role role, @JsonIgnore String passwordHash,
                   boolean mustChangePassword, String createdBy, Instant createdAt) {
    public User(String id, String username, String fullName, Role role,
                String createdBy, Instant createdAt) {
        this(id, username, fullName, role, null, false, createdBy, createdAt);
    }

    public User(String id, String username, String fullName, Role role, String passwordHash,
                String createdBy, Instant createdAt) {
        this(id, username, fullName, role, passwordHash, false, createdBy, createdAt);
    }
}
