package com.aiguidedpractice.backend.learning.repo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import com.aiguidedpractice.backend.learning.domain.TaskUnlock;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface TaskUnlockRepository extends MongoRepository<TaskUnlock, String> {
    List<TaskUnlock> findByClassroomId(String classroomId);
    List<TaskUnlock> findByClassroomIdIn(Collection<String> classroomIds);
    Optional<TaskUnlock> findByClassroomIdAndTaskId(String classroomId, String taskId);
    long deleteByClassroomId(String classroomId);
    long deleteByClassroomIdAndTaskId(String classroomId, String taskId);
    List<TaskUnlock> findByTaskId(String taskId);
    long deleteByTaskId(String taskId);
}
