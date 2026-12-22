package com.aiguidedpractice.backend.people.domain;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("users")
public record User(@Id String id, @Indexed(unique = true) String username,
                   String fullName, Role role, String createdBy, Instant createdAt) {
}