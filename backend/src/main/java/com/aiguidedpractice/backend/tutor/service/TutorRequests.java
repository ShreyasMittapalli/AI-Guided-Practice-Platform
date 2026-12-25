package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.learning.service.TaskException;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.bson.Document;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import static com.aiguidedpractice.backend.learning.service.TaskException.Kind.INVALID;
import static org.springframework.data.mongodb.core.query.Criteria.where;

/** In-flight work is separate from the immutable, student-visible transcript. */
@Service
public class TutorRequests {
    private static final String COLLECTION = "tutorRequests";
    private final MongoTemplate mongo;

    TutorRequests(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    record Claim(String id, String owner, boolean retry) {}

    Claim begin(String student, String task, int attempt, String question, String request,
                String text, boolean chat, int sequence) {
        String id = student.length() + ":" + student + task.length() + ":" + task + request;
        String owner = UUID.randomUUID().toString();
        Instant now = Instant.now();
        var match = where("_id").is(id).and("attemptNumber").is(attempt)
                .and("questionId").is(question).and("sequence").is(sequence)
                .and("kind").is(chat ? "CHAT" : "CHECK").and("studentText").is(text)
                .orOperator(where("status").is("FAILED"),
                        where("status").is("STREAMING").and("expiresAt").lte(Date.from(now)));
        var start = new Update().setOnInsert("studentId", student).setOnInsert("taskId", task)
                .setOnInsert("requestId", request).set("status", "STREAMING").set("owner", owner)
                .set("updatedAt", Date.from(now)).set("expiresAt", Date.from(now.plusSeconds(90)))
                .inc("attempts", 1);
        try {
            var doc = mongo.findAndModify(Query.query(match), start,
                    FindAndModifyOptions.options().upsert(true).returnNew(true), Document.class, COLLECTION);
            return new Claim(id, owner, doc.getInteger("attempts") > 1);
        } catch (DuplicateKeyException conflict) {
            throw new TaskException(INVALID, "Tutor request is in progress or the request ID was already used.");
        }
    }

    private Query owned(Claim claim) {
        return Query.query(where("_id").is(claim.id()).and("owner").is(claim.owner())
                .and("status").is("STREAMING"));
    }

    private Update finish(String status) {
        return new Update().set("status", status).currentDate("updatedAt")
                .unset("expiresAt").unset("owner");
    }

    void complete(Claim claim, String turnId) {
        var update = finish("COMPLETED").set("turnId", turnId).unset("studentText");
        if (mongo.updateFirst(owned(claim), update, COLLECTION).getMatchedCount() != 1)
            throw new TaskException(INVALID, "Tutor request expired. Please retry.");
    }

    void fail(Claim claim) {
        mongo.updateFirst(owned(claim), finish("FAILED"), COLLECTION);
    }
}
