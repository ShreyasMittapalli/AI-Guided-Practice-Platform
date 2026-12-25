package com.aiguidedpractice.backend.learning.repo;

import java.util.List;
import com.aiguidedpractice.backend.learning.domain.TaskAttempt;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface TaskAttemptRepository extends MongoRepository<TaskAttempt, String> {
    List<TaskAttempt> findByStudentId(String studentId);
    List<TaskAttempt> findByStudentIdAndTaskId(String studentId, String taskId);
    long countByStudentIdAndTaskId(String studentId, String taskId);
}
