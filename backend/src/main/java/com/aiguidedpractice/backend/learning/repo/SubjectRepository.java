package com.aiguidedpractice.backend.learning.repo;

import java.util.Optional;
import com.aiguidedpractice.backend.learning.domain.Subject;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SubjectRepository extends MongoRepository<Subject, String> {
    Optional<Subject> findByNameIgnoreCase(String name);
}
