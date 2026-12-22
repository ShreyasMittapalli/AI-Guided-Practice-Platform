package com.aiguidedpractice.backend.people.repo;

import java.util.Optional;
import com.aiguidedpractice.backend.people.domain.ParentContact;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ParentContactRepository extends MongoRepository<ParentContact, String> {
    Optional<ParentContact> findByPhone(String phone);
    Optional<ParentContact> findByEmail(String email);
}