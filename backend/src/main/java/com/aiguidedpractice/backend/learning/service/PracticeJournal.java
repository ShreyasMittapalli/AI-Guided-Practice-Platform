package com.aiguidedpractice.backend.learning.service;

import com.aiguidedpractice.backend.learning.domain.Question;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import static com.aiguidedpractice.backend.learning.service.TaskException.Kind.INVALID;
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
                       String studentText, String tutorText, Boolean correct, Instant createdAt) {}

    private final MongoTemplate mongo;

    public PracticeJournal(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public List<Turn> history(String student, String task, int attempt) {
        return mongo.find(Query.query(where("studentId").is(student).and("taskId").is(task)
                .and("attemptNumber").is(attempt)).with(Sort.by("questionId", "sequence")), Turn.class);
    }

    // Each insert stores the input and reply together. A sequence collision cannot overwrite a turn.
    public Turn append(String student, String task, int attempt, Question q, String requestId,
                       String text, Boolean correct) {
        boolean chat = correct == null;
        if (text == null || text.isBlank() || text.length() > (chat ? 1000 : 10000))
            throw new TaskException(INVALID, "Enter a message or answer within the length limit");
        if (requestId == null && !chat) requestId = UUID.randomUUID().toString();
        if (requestId == null || requestId.isBlank() || requestId.length() > 80)
            throw new TaskException(INVALID, "A request ID is required");
        var previous = mongo.findOne(Query.query(where("studentId").is(student).and("taskId").is(task)
                .and("attemptNumber").is(attempt).and("questionId").is(q.id()))
                .with(Sort.by(Sort.Direction.DESC, "sequence")), Turn.class);
        var replayQuery = Query.query(where("studentId").is(student).and("taskId").is(task)
                .and("requestId").is(requestId));
        Turn replay = mongo.findOne(replayQuery, Turn.class);
        if (replay != null) return verify(replay, attempt, q, text, chat);
        if (chat && (previous == null || Boolean.TRUE.equals(previous.correct())))
            throw new TaskException(INVALID, "Check an incorrect answer before asking for help");
        int sequence = previous == null ? 1 : previous.sequence() + 1;
        boolean firstHint = previous == null || Boolean.TRUE.equals(previous.correct());
        String reply = Boolean.TRUE.equals(correct) ? null : hint(q, text.strip(), firstHint ? 1 : sequence, chat);
        try {
            return mongo.insert(new Turn(UUID.randomUUID().toString(), student, task, attempt, q.id(),
                    sequence, requestId, chat ? "CHAT" : "CHECK", text.strip(), reply, correct, Instant.now()));
        } catch (DuplicateKeyException race) {
            Turn concurrent = mongo.findOne(replayQuery, Turn.class);
            if (concurrent != null) return verify(concurrent, attempt, q, text, chat);
            throw new TaskException(INVALID, "The conversation changed. Reopen the practice set.");
        }
    }

    private Turn verify(Turn turn, int attempt, Question q, String text, boolean chat) {
        if (turn.attemptNumber() != attempt || !turn.questionId().equals(q.id())
                || !turn.studentText().equals(text.strip()) || chat != turn.kind().equals("CHAT"))
            throw new TaskException(INVALID, "Request ID already used");
        return turn;
    }

    // Offline coaching only. Never use the explanation as a hint.
    private String hint(Question q, String text, int step, boolean chat) {
        String clue = q.hint();
        boolean hasHint = clue != null && !clue.isBlank()
                && !clue.toLowerCase(java.util.Locale.ROOT).contains(q.correctAnswer().strip().toLowerCase(java.util.Locale.ROOT));
        if (hasHint && (step == 1 || (chat && text.equalsIgnoreCase("Repeat hint")))) return clue;
        if (chat && text.equalsIgnoreCase(q.correctAnswer().strip()))
            return "That matches. Try it in the answer field and choose Check again to finish.";
        if (chat && text.equalsIgnoreCase("I'm ready"))
            return "Enter your answer in the question and choose Check again. I'll keep our conversation here.";
        if (chat && text.matches("(?is).*(give me|tell me|show me).*answer.*"))
            return "Let's work it out together. Which part of the question are you unsure about?";
        if (chat && text.matches("(?is).*(stuck|confused|don.t know|help).*"))
            return hasHint ? "Let's break down this clue: " + clue + " Which word or step is unclear?"
                    : "Start small. Can you restate the question in your own words?";
        if (chat && q.options().stream().anyMatch(text::equalsIgnoreCase))
            return "Try ruling out that choice. Which other option fits the clue better?";
        if (!q.options().isEmpty()) {
            return switch ((step - 1) % 3) {
                case 0 -> "Which choice can you rule out first? Look for a detail that contradicts the question.";
                case 1 -> "Compare the two most likely choices. What makes them different?";
                default -> "Try reading your choice as part of the question. Does it satisfy every condition?";
            };
        }
        return switch ((step - 1) % 3) {
            case 0 -> "What is the question asking you to find? Write down one fact it gives you.";
            case 1 -> "What rule or definition connects that fact to the missing answer?";
            default -> "Test your idea against the original question. Which step might need changing?";
        };
    }
}
