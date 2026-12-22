package com.aiguidedpractice.backend.people.repo;

import com.aiguidedpractice.backend.people.domain.ParentLink;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ParentLinkRepository extends MongoRepository<ParentLink, String> {
}