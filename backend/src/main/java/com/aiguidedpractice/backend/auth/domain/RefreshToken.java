package com.aiguidedpractice.backend.auth.domain;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("refreshTokens")
public record RefreshToken(@Id String id, @Indexed(unique = true) String tokenHash,
                           @Indexed String userId, @Indexed String familyId,
                           @Indexed(expireAfterSeconds = 0) Instant expiresAt,
                           Instant revokedAt, Instant createdAt, boolean googleLogin) {
    public RefreshToken(String id, String tokenHash, String userId, String familyId,
                        Instant expiresAt, Instant revokedAt, Instant createdAt) {
        this(id, tokenHash, userId, familyId, expiresAt, revokedAt, createdAt, false);
    }
}
