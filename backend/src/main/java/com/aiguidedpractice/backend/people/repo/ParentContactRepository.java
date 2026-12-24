package com.aiguidedpractice.backend.people.repo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import com.aiguidedpractice.backend.people.domain.ParentContact;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ParentContactRepository extends MongoRepository<ParentContact, String> {
    Optional<ParentContact> findByPhone(String phone);
    Optional<ParentContact> findByEmail(String email);
    List<ParentContact> findByParentIdIn(Collection<String> parentIds);
}