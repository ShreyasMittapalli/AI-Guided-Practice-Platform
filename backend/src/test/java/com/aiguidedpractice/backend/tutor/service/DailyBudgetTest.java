package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.learning.domain.Question;
import com.aiguidedpractice.backend.learning.service.PracticeJournal;
import com.aiguidedpractice.backend.learning.service.TaskException;
import com.aiguidedpractice.backend.tutor.repo.TutorSessionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class DailyBudgetTest {
    private static final String DB = "practice_budget_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final Question QUESTION = new Question("q", null, "2 + 2", List.of(), "4", null, null);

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
    @Autowired PracticeJournal journal;
    @Autowired TutorSessionRepository sessions;
    @Autowired MongoTransactionManager manager;
    @Autowired DailyBudget budgets;

    private DailyBudget at(String instant) {
        return new DailyBudget(mongo, 20000, Clock.fixed(Instant.parse(instant), ZoneId.of("Asia/Kolkata")));
    }

    @Test
    void midnightUsesOriginalDayForSettlement() {
        var before = at("2026-12-21T18:29:59Z");
        var after = at("2026-12-21T18:30:00Z");
        var first = before.reserve("midnight");
        var next = after.reserve("midnight");
        assertEquals("2026-12-21", first.day());
        assertEquals("2026-12-22", next.day());
        assertTrue(before.settle(first, 123));
        assertTrue(after.settle(next, 0));
        assertEquals(19877, before.reserve("midnight").tokens());
        assertEquals(20000, after.reserve("midnight").tokens());
    }

    @Test
    void expiredLeaseCannotChargeNewOwner() {
        var old = at("2026-12-21T10:00:00Z").reserve("expired");
        var later = at("2026-12-21T10:02:00Z");
        var active = later.reserve("expired");
        assertFalse(later.settle(old, 100));
        assertTrue(later.settle(active, 20));
        assertFalse(later.settle(active, 20));
        assertEquals(19980, later.reserve("expired").tokens());
    }

    @Test
    void concurrentReservationsHaveOneWinner() {
        var attempts = java.util.stream.IntStream.range(0, 8).mapToObj(i ->
                CompletableFuture.supplyAsync(() -> {
                    try {
                        return budgets.reserve("same") != null;
                    } catch (TaskException busy) {
                        return false;
                    }
                })).toList();
        assertEquals(1, attempts.stream().filter(CompletableFuture::join).count());
        assertEquals(20000, budgets.reserve("different").tokens());
    }

    private TutorService service(TutorClient client, DailyBudget budget) {
        return new TutorService(journal, sessions, client, manager, budget, new LocalTutorClient(), 15, 10);
    }

    @Test
    void chargesActualUsageOnceAndFallsBackAcrossQuestions() {
        var calls = new AtomicInteger();
        TutorClient client = (q, text, step, chat, context) -> {
            calls.incrementAndGet();
            assertEquals(900, context.tokenBudget());
            context.report().accept(new TutorClient.Usage("fake", 820, 80));
            return "Try counting.";
        };
        var service = service(client, new DailyBudget(mongo, 900, "Asia/Kolkata"));
        var first = service.append("paid", "task", 1, QUESTION, "r1", "3", false);
        var replay = service.append("paid", "task", 1, QUESTION, "r1", "3", false);
        assertEquals(first.id(), replay.id());
        assertEquals(820, replay.inputTokens());
        assertEquals(80, replay.outputTokens());
        assertEquals(900, replay.reservedTokens());
        assertNotNull(replay.latencyMs());
        assertEquals("fake", replay.model());
        var local = service.append("paid", "other", 1, QUESTION, "r2", "3", false);
        assertEquals("local", local.model());
        assertEquals(0, local.inputTokens());
        assertEquals(1, calls.get());
    }

    @Test
    void failedStreamReleasesLeaseAndChargesOnlyReportedUsage() {
        TutorClient failure = (q, text, step, chat, context) -> {
            context.report().accept(new TutorClient.Usage("fake", 90, 10));
            throw new IllegalStateException("Interrupted");
        };
        assertThrows(IllegalStateException.class, () ->
                service(failure, budgets).append("failed", "t", 1, QUESTION, "r", "3", false));
        assertNull(journal.byRequest("failed", "t", "r"));
        assertEquals(19900, budgets.reserve("failed").tokens());
    }

    @Test
    void initialHintCountsAndCorrectChecksStillWorkAfterLimit() {
        var calls = new AtomicInteger();
        TutorClient client = (q, text, step, chat, context) -> {
            assertEquals(Math.min(10, calls.getAndIncrement()), context.history().size());
            context.report().accept(new TutorClient.Usage("fake", 20, 5));
            return "Try again.";
        };
        var service = service(client, budgets);
        service.append("turns", "t", 1, QUESTION, "start", "3", false);
        for (int i = 1; i < 15; i++)
            service.append("turns", "t", 1, QUESTION, "chat" + i, "Help", null);
        var local = service.append("turns", "t", 1, QUESTION, "extra", "Help", null);
        assertEquals("local", local.model());
        assertEquals(15, calls.get());
        var solved = service.append("turns", "t", 1, QUESTION, "solve", "4", true);
        assertNull(solved.tutorText());
        assertEquals(19625, budgets.reserve("turns").tokens());
    }
}
