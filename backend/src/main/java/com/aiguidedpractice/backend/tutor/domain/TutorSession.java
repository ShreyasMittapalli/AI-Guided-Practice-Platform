package com.aiguidedpractice.backend.tutor.domain;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("tutorSessions")
@CompoundIndex(name = "question_session",
        def = "{'studentId':1,'taskId':1,'attemptNumber':1,'questionId':1}", unique = true)
public record TutorSession(@Id String id, String studentId, String taskId, int attemptNumber,
                           String questionId, Status status, Instant createdAt, Instant updatedAt) {
    public enum Status { ACTIVE, SOLVED, CLOSED }

    public TutorSession transition(Status next, Instant now) {
        return new TutorSession(id, studentId, taskId, attemptNumber, questionId, next, createdAt, now);
    }
}
