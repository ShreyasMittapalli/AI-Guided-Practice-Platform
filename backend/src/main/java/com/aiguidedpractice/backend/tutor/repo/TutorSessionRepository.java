package com.aiguidedpractice.backend.tutor.repo;

import java.util.List;
import java.util.Optional;
import com.aiguidedpractice.backend.tutor.domain.TutorSession;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface TutorSessionRepository extends MongoRepository<TutorSession, String> {
    Optional<TutorSession> findByIdAndStudentId(String id, String studentId);
    Optional<TutorSession> findByStudentIdAndTaskIdAndAttemptNumberAndQuestionId(
            String studentId, String taskId, int attemptNumber, String questionId);
    List<TutorSession> findByStudentIdAndTaskIdAndAttemptNumberAndStatus(
            String studentId, String taskId, int attemptNumber, TutorSession.Status status);
}
