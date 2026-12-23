package com.aiguidedpractice.backend.auth.repo;

import java.util.Optional;
import com.aiguidedpractice.backend.auth.domain.RefreshToken;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RefreshTokenRepository extends MongoRepository<RefreshToken, String> {
    Optional<RefreshToken> findByTokenHash(String tokenHash);
}
