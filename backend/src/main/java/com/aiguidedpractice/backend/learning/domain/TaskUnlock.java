package com.aiguidedpractice.backend.learning.domain;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("taskUnlocks")
@CompoundIndex(name = "classroom_task_unlock_unique", def = "{'classroomId': 1, 'taskId': 1}", unique = true)
public record TaskUnlock(@Id String id, String classroomId, String taskId,
                         String unlockedBy, Instant unlockedAt) {
}
