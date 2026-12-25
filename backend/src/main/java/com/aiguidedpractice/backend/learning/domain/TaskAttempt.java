package com.aiguidedpractice.backend.learning.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("taskAttempts")
@CompoundIndex(name = "attempt_student_task_completed", def = "{'studentId': 1, 'taskId': 1, 'completedAt': -1}")
public record TaskAttempt(@Id String id,
                          @Indexed String studentId,
                          @Indexed String taskId,
                          int attemptNumber,
                          String taskTitle,
                          String subjectId,
                          String subjectName,
                          List<AttemptAnswer> answers,
                          int correctCount,
                          int totalQuestions,
                          int percent,
                          Instant completedAt) {
    public TaskAttempt {
        answers = answers == null ? List.of() : List.copyOf(answers);
    }
}
