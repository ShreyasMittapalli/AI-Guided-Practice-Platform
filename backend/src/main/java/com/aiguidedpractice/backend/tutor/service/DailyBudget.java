package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.learning.service.TaskException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.UUID;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import static com.aiguidedpractice.backend.learning.service.TaskException.Kind.INVALID;
import static org.springframework.data.mongodb.core.query.Criteria.where;

@Service
public class DailyBudget {
    static final String COLLECTION = "dailyBudgets";
    private final MongoTemplate mongo;
    private final Clock clock;
    private final int cap;

    @Autowired
    public DailyBudget(MongoTemplate mongo,
                       @Value("${TUTOR_DAILY_TOKENS:20000}") int cap,
                       @Value("${TUTOR_BUDGET_ZONE:Asia/Kolkata}") String zone) {
        this(mongo, cap, Clock.system(ZoneId.of(zone)));
    }

    DailyBudget(MongoTemplate mongo, int cap, Clock clock) {
        if (cap < 0) throw new IllegalArgumentException("Daily tutor budget cannot be negative");
        this.mongo = mongo;
        this.cap = cap;
        this.clock = clock;
    }

    record Reservation(String id, String day, String lease, int tokens) {}

    // One outstanding generation per student/day. Reserve all remaining capacity
    // because a tool call can trigger a second prompt of unpredictable size.
    Reservation reserve(String student) {
        var now = clock.instant();
        String day = LocalDate.ofInstant(now, clock.getZone()).toString();
        String id = student + ":" + day;
        String lease = UUID.randomUUID().toString();
        var available = where("_id").is(id).orOperator(where("lease").exists(false),
                where("expiresAt").lte(Date.from(now)));
        var update = new Update().setOnInsert("used", 0).setOnInsert("studentId", student)
                .setOnInsert("day", day).set("cap", cap).set("lease", lease)
                .set("expiresAt", Date.from(now.plusSeconds(90)));
        try {
            var doc = mongo.findAndModify(Query.query(available), update,
                    org.springframework.data.mongodb.core.FindAndModifyOptions.options()
                            .upsert(true).returnNew(true), Document.class, COLLECTION);
            int remaining = (int) Math.max(0L, cap - ((Number) doc.get("used")).longValue());
            return new Reservation(id, day, lease, remaining);
        } catch (DuplicateKeyException busy) {
            // A competing upsert cannot replace the active owner's lease.
            throw new TaskException(INVALID, "A tutor reply is in progress. Please retry shortly.");
        }
    }

    boolean settle(Reservation hold, long tokens) {
        if (tokens < 0) throw new IllegalArgumentException("Negative token usage");
        var owner = where("_id").is(hold.id()).and("lease").is(hold.lease());
        var update = new Update().inc("used", tokens).unset("lease").unset("expiresAt");
        return mongo.updateFirst(Query.query(owner), update, COLLECTION).getMatchedCount() == 1;
    }
}
