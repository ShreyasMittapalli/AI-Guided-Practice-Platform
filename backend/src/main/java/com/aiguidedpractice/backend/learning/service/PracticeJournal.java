package com.aiguidedpractice.backend.learning.service;

import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import static org.springframework.data.mongodb.core.query.Criteria.where;

@Service
public class PracticeJournal {
    @Document("tutorTurns")
    @CompoundIndex(name = "practice_sequence",
            def = "{'studentId':1,'taskId':1,'attemptNumber':1,'questionId':1,'sequence':1}", unique = true)
    @CompoundIndex(name = "practice_request",
            def = "{'studentId':1,'taskId':1,'requestId':1}", unique = true)
    public record Turn(@Id String id, String studentId, String taskId, int attemptNumber,
                       String questionId, int sequence, String requestId, String kind,
                       String studentText, String tutorText, Boolean correct, Instant createdAt, String sessionId,
                       Boolean usedSolver, String model, Integer inputTokens, Integer outputTokens,
                       Long latencyMs, String budgetDay, Integer reservedTokens) {}

    private final MongoTemplate mongo;

    public PracticeJournal(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public List<Turn> history(String student, String task, int attempt) {
        return mongo.find(Query.query(where("studentId").is(student).and("taskId").is(task)
                .and("attemptNumber").is(attempt)).with(Sort.by("questionId", "sequence")), Turn.class);
    }

    public List<Turn> conversation(String student, String task, int attempt, String question) {
        return mongo.find(scope(student, task, attempt, question).with(Sort.by("sequence")), Turn.class);
    }

    public List<Turn> recent(String student, String task, int attempt, String question, int limit) {
        return mongo.find(scope(student, task, attempt, question)
                .with(Sort.by(Sort.Direction.DESC, "sequence")).limit(limit), Turn.class);
    }

    public long replyCount(String student, String task, int attempt, String question) {
        return mongo.count(scope(student, task, attempt, question)
                .addCriteria(where("tutorText").ne(null)), Turn.class);
    }

    public Turn lastMiss(String student, String task, int attempt, String question) {
        return mongo.findOne(scope(student, task, attempt, question).addCriteria(where("correct").is(false))
                .with(Sort.by(Sort.Direction.DESC, "sequence")), Turn.class);
    }

    public Turn latest(String student, String task, int attempt, String question) {
        return mongo.findOne(scope(student, task, attempt, question)
                .with(Sort.by(Sort.Direction.DESC, "sequence")), Turn.class);
    }

    private Query scope(String student, String task, int attempt, String question) {
        return Query.query(where("studentId").is(student).and("taskId").is(task)
                .and("attemptNumber").is(attempt).and("questionId").is(question));
    }

    public Turn byRequest(String student, String task, String requestId) {
        return mongo.findOne(Query.query(where("studentId").is(student).and("taskId").is(task)
                .and("requestId").is(requestId)), Turn.class);
    }

    public Turn insert(Turn turn) {
        return mongo.insert(turn);
    }
}
