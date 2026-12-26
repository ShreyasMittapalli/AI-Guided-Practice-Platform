package com.aiguidedpractice.backend.analytics;

import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.learning.domain.AttemptAnswer;
import com.aiguidedpractice.backend.learning.domain.TaskAttempt;
import com.aiguidedpractice.backend.learning.domain.TaskUnlock;
import com.aiguidedpractice.backend.learning.service.PracticeJournal.Turn;
import com.aiguidedpractice.backend.people.domain.ParentLink;
import com.aiguidedpractice.backend.people.repo.ParentLinkRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "app.analytics.enabled=false")
class AnalyticsTest {
    static final String DB = "analytics_test_" + UUID.randomUUID().toString().replace("-", "");
    static final Instant NOW = Instant.parse("2026-01-23T01:23:45Z");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () ->
                "mongodb://localhost:27018/" + DB + "?replicaSet=rs0&directConnection=true");
    }

    @AfterAll
    static void cleanup(@Autowired MongoTemplate mongo) {
        assertEquals(DB, mongo.getDb().getName());
        mongo.getDb().drop();
    }

    @Autowired MongoTemplate mongo;
    @Autowired LearningOutbox outbox;
    @Autowired MongoTransactionManager manager;
    @Autowired ObjectMapper mapper;
    @Autowired ClassroomRepository classrooms;
    @Autowired EnrollmentRepository enrollments;
    @Autowired ParentLinkRepository links;
    @Autowired com.aiguidedpractice.backend.learning.repo.PracticeTaskRepository tasks;

    @BeforeEach
    void reset() {
        assertEquals(DB, mongo.getDb().getName());
        mongo.remove(new Query(), OutboxEvent.class);
    }

    private TaskAttempt attempt() {
        return new TaskAttempt("submitted", "learner", "task", 1, "Quiz", "math", "Math",
                List.of(new AttemptAnswer("q1", "private prompt", "private answer", false, "secret", null),
                        new AttemptAnswer("q2", "other", "private", true, "secret", null)), 1, 2, 50, NOW);
    }

    private void enqueue() {
        new TransactionTemplate(manager).executeWithoutResult(status -> outbox.attempt(attempt()));
    }

    private OutboxPublisher offline() {
        return new OutboxPublisher(mongo, new ClickHouse(mapper, "http://127.0.0.1:1", "test-only"), true);
    }

    @Test
    void domainDataAndOutboxRollBackTogether() {
        new TransactionTemplate(manager).executeWithoutResult(status -> {
            mongo.insert(attempt());
            outbox.attempt(attempt());
            assertEquals(2, mongo.count(new Query(), OutboxEvent.class));
            status.setRollbackOnly();
        });
        assertNull(mongo.findById("submitted", TaskAttempt.class));
        assertEquals(0, mongo.count(new Query(), OutboxEvent.class));
    }

    @Test
    void outageBacksOffWithoutDroppingEvents() {
        enqueue();
        var publisher = offline();
        assertThrows(IOException.class, () -> publisher.drain(NOW));
        assertTrue(publisher.claim(NOW.plusSeconds(2), "early").isEmpty());
        var batch = publisher.claim(NOW.plusSeconds(4), "retry");
        assertEquals(2, batch.size());
        assertTrue(batch.stream().allMatch(e -> e.sentAt() == null && e.deliveries() == 2));
    }

    @Test
    void workersCannotOwnTheSameEvent() {
        enqueue();
        var publisher = offline();
        var one = CompletableFuture.supplyAsync(() -> publisher.claim(NOW, "one"));
        var two = CompletableFuture.supplyAsync(() -> publisher.claim(NOW, "two"));
        var ids = java.util.stream.Stream.concat(one.join().stream(), two.join().stream())
                .map(OutboxEvent::id).sorted().toList();
        assertEquals(List.of("answer:submitted:q1", "answer:submitted:q2"), ids);
    }

    private Jwt jwt(String id, String role) {
        return Jwt.withTokenValue("test").header("alg", "none").subject(id).claim("role", role).build();
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "TEST_CLICKHOUSE_PASSWORD", matches = ".+")
    void crashAfterInsertReplaysWithoutInflatingReports() throws Exception {
        var ch = new ClickHouse(mapper, "http://127.0.0.1:18124", System.getenv("TEST_CLICKHOUSE_PASSWORD"));
        for (var room : List.of("room1", "room2")) {
            mongo.insert(new Classroom(room, "teacher", room, List.of("math")));
            mongo.insert(new Enrollment("e" + room, room, "learner"));
            mongo.insert(new TaskUnlock("u" + room, room, "task", "teacher", NOW));
        }
        mongo.insert(new ParentLink("link", "parent", "learner", "teacher", NOW));
        mongo.insert(new com.aiguidedpractice.backend.learning.domain.PracticeTask("task", "math",
                "title", "", List.of(), true, "teacher", NOW));
        enqueue();
        new TransactionTemplate(manager).executeWithoutResult(status -> outbox.turn(
                new Turn("hint", "learner", "task", 1, "q1", 1, "request", "CHECK",
                        "private", "secret", false, NOW, "session", true, "fake", 500, 30, 200L, null, 0)));
        var worker = new OutboxPublisher(mongo, ch, true);
        var first = worker.claim(NOW, "crashed");
        assertEquals(3, first.size());
        String json = mapper.writeValueAsString(first);
        assertFalse(json.contains("private") || json.contains("secret"));
        ch.insert(first);
        assertEquals(0, worker.drain(NOW.plusSeconds(30)));
        assertEquals(3, worker.drain(NOW.plusSeconds(61)));
        assertEquals(0, worker.drain(NOW.plusSeconds(130)));
        var api = new AnalyticsController(ch, classrooms, enrollments, links, tasks, true);
        var teacher = jwt("teacher", "TEACHER");
        var dashboard = api.dashboard(teacher, "room1", null);
        var student = dashboard.rows().stream().filter(row -> "student".equals(row.path("scope").asText()))
                .findFirst().orElseThrow();
        assertEquals("learner", student.path("studentId").asText());
        assertEquals(50, student.path("accuracyPercent").asInt());
        assertEquals("title", dashboard.tasks().get(0).title());
        assertEquals(2, api.dashboard(teacher, "room1", "learner").rows().get(0).path("answers").asInt());
        assertThrows(ResponseStatusException.class, () -> api.dashboard(teacher, "room1", "unknown"));
        assertThrows(ResponseStatusException.class, () -> api.dashboard(jwt("other", "TEACHER"), "room1", null));
        var report = api.progress(jwt("learner", "STUDENT"), "learner");
        var totals = report.get(0);
        assertEquals("overall", totals.get("scope").asText());
        assertEquals(1, totals.get("attempts").asInt());
        assertEquals(2, totals.get("answers").asInt());
        assertEquals(50, totals.get("accuracyPercent").asInt());
        assertEquals(1, totals.get("incorrectChecks").asInt());
        assertEquals(1, totals.get("solverCalls").asInt());
        assertEquals(500, totals.get("inputTokens").asInt());
        assertEquals(30, totals.get("outputTokens").asInt());
        assertEquals(report, api.insights(jwt("teacher", "TEACHER"), "room1"));
        assertEquals(report, api.insights(jwt("teacher", "TEACHER"), "room2"));
        assertEquals(0, ch.report("learner", List.of("unrelated")).path(0).path("answers").asInt());
        assertEquals(report, api.progress(jwt("teacher", "TEACHER"), "learner"));
        assertEquals(report, api.progress(jwt("parent", "PARENT"), "learner"));
        assertThrows(ResponseStatusException.class, () -> api.progress(jwt("other", "PARENT"), "learner"));
        assertThrows(ResponseStatusException.class, () -> api.insights(jwt("other", "TEACHER"), "room1"));
    }
}
