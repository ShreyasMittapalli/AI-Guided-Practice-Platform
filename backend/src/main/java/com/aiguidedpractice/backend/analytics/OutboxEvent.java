package com.aiguidedpractice.backend.analytics;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("outboxEvents")
@CompoundIndex(name = "outbox_ready", def = "{'sentAt':1,'availableAt':1,'_id':1}")
public record OutboxEvent(@Id String id, Fact payload, Instant createdAt, Instant availableAt,
                          String owner, int deliveries, Instant sentAt) {
    // Explicit allowlist. Never serialize domain objects containing student work.
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Fact(String eventId, String eventType, String sourceId, List<String> classroomIds,
                       String studentId, String subjectId, String taskId, String questionId, int attemptNumber,
                       int correct, int hasReply, int usedSolver, int inputTokens, int outputTokens,
                       long latencyMs, String model, long createdMs) {}

    static OutboxEvent pending(Fact fact) {
        var created = Instant.ofEpochMilli(fact.createdMs());
        return new OutboxEvent(fact.eventId(), fact, created, created, null, 0, null);
    }
}
