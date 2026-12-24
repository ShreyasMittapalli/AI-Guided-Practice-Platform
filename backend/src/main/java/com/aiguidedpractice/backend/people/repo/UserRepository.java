package com.aiguidedpractice.backend.people.repo;

import java.util.List;
import java.util.Optional;
import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.domain.User;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByUsername(String username);
    List<User> findByCreatedByAndRole(String createdBy, Role role);
}