package com.aiguidedpractice.backend.learning.repo;

import java.util.Collection;
import java.util.List;
import com.aiguidedpractice.backend.learning.domain.PracticeTask;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface PracticeTaskRepository extends MongoRepository<PracticeTask, String> {
    List<PracticeTask> findBySubjectId(String subjectId);
    List<PracticeTask> findBySubjectIdIn(Collection<String> subjectIds);
    List<PracticeTask> findBySubjectIdInAndPublishedTrue(Collection<String> subjectIds);
    List<PracticeTask> findByCreatedBy(String createdBy);
    List<PracticeTask> findByCreatedByAndSubjectId(String createdBy, String subjectId);
    long deleteBySubjectId(String subjectId);
}
