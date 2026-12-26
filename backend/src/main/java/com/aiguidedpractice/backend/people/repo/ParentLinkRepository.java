package com.aiguidedpractice.backend.people.repo;

import java.util.Collection;
import java.util.List;
import com.aiguidedpractice.backend.people.domain.ParentLink;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ParentLinkRepository extends MongoRepository<ParentLink, String> {
    List<ParentLink> findByParentId(String parentId);
    boolean existsByParentIdAndStudentId(String parentId, String studentId);
    List<ParentLink> findByStudentIdIn(Collection<String> studentIds);
}
