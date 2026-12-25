package com.aiguidedpractice.backend.learning.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("practiceTasks")
@CompoundIndex(name = "task_subject_published", def = "{'subjectId': 1, 'published': 1}")
public record PracticeTask(@Id String id,
                           @Indexed String subjectId,
                           String title,
                           String description,
                           List<Question> questions,
                           boolean published,
                           String createdBy,
                           Instant createdAt) {
    public PracticeTask {
        questions = questions == null ? List.of() : List.copyOf(questions);
    }
}
