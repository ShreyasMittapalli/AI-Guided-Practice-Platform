package com.aiguidedpractice.backend.learning.domain;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("subjects")
public record Subject(@Id String id,
                      @Indexed(unique = true) String name,
                      String description,
                      Instant createdAt) {
}
