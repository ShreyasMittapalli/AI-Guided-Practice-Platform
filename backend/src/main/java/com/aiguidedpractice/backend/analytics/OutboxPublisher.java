package com.aiguidedpractice.backend.analytics;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import static org.springframework.data.mongodb.core.query.Criteria.where;

@Component
@EnableScheduling
public class OutboxPublisher {
    private static final org.slf4j.Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private final MongoTemplate mongo;
    private final ClickHouse clickHouse;
    private final boolean enabled;

    public OutboxPublisher(MongoTemplate mongo, ClickHouse clickHouse,
                           @Value("${app.analytics.enabled}") boolean enabled) {
        this.mongo = mongo;
        this.clickHouse = clickHouse;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${ANALYTICS_POLL_MS:3000}")
    public void publish() {
        if (!enabled) return;
        try {
            drain(Instant.now());
        } catch (InterruptedException stop) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException unavailable) {
            log.warn("Analytics delivery delayed ({}). Events remain in MongoDB.",
                    unavailable.getClass().getSimpleName());
        }
    }

    private Query ready(Instant now) {
        return Query.query(where("sentAt").is(null).and("availableAt").lte(now));
    }

    List<OutboxEvent> claim(Instant now, String owner) {
        var candidates = ready(now).with(Sort.by("availableAt", "_id")).limit(100);
        candidates.fields().include("_id");
        var ids = mongo.find(candidates, org.bson.Document.class, "outboxEvents")
                .stream().map(d -> d.getString("_id")).toList();
        if (ids.isEmpty()) return List.of();
        // Repeat the eligibility predicate on the write. Concurrent workers can only
        // publish the subset they actually acquired, even with identical candidates.
        var selected = ready(now).addCriteria(where("_id").in(ids));
        mongo.updateMulti(selected, new Update().set("owner", owner).inc("deliveries", 1)
                .set("availableAt", now.plusSeconds(60)), OutboxEvent.class);
        return mongo.find(Query.query(where("_id").in(ids).and("owner").is(owner)), OutboxEvent.class);
    }

    int drain(Instant now) throws IOException, InterruptedException {
        String owner = UUID.randomUUID().toString();
        var batch = claim(now, owner);
        if (batch.isEmpty()) return 0;
        var ids = batch.stream().map(OutboxEvent::id).toList();
        var owned = Query.query(where("_id").in(ids).and("owner").is(owner).and("sentAt").is(null));
        try {
            clickHouse.insert(batch);
        } catch (IOException | RuntimeException failure) {
            int attempts = batch.stream().mapToInt(OutboxEvent::deliveries).max().orElse(1);
            long delay = Math.min(300, 3L << Math.min(7, attempts - 1));
            mongo.updateMulti(owned, new Update().unset("owner").set("availableAt", now.plusSeconds(delay)),
                    OutboxEvent.class);
            throw failure;
        }
        var ack = new Update().currentDate("sentAt").unset("owner");
        return (int) mongo.updateMulti(owned, ack, OutboxEvent.class).getModifiedCount();
    }
}
