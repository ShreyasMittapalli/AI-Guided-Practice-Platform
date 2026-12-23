package com.aiguidedpractice.backend.people.repo;

import java.util.Optional;
import com.aiguidedpractice.backend.people.domain.IdentityKind;
import com.aiguidedpractice.backend.people.domain.LoginIdentity;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface LoginIdentityRepository extends MongoRepository<LoginIdentity, String> {
    Optional<LoginIdentity> findByKindAndValue(IdentityKind kind, String value);
}
