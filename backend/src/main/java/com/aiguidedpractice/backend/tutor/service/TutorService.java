package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.analytics.LearningOutbox;
import java.util.function.Consumer;
import com.aiguidedpractice.backend.learning.domain.Question;
import com.aiguidedpractice.backend.learning.service.PracticeJournal;
import com.aiguidedpractice.backend.learning.service.PracticeJournal.Turn;
import com.aiguidedpractice.backend.learning.service.TaskException;
import com.aiguidedpractice.backend.tutor.domain.TutorSession;
import com.aiguidedpractice.backend.tutor.repo.TutorSessionRepository;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.beans.factory.annotation.Value;
import java.util.ArrayList;
import java.util.Collections;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.data.mongodb.MongoTransactionManager;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.aiguidedpractice.backend.learning.service.TaskException.Kind.*;
import static com.aiguidedpractice.backend.tutor.domain.TutorSession.Status.*;

@Service
public class TutorService {
    private final LearningOutbox outbox;
    private final PracticeJournal journal;
    private final TutorSessionRepository sessions;
    private final TutorClient client;

    private final TransactionTemplate transactions;
    private final DailyBudget budgets;
    private final TutorRequests requests;
    private final LocalTutorClient local;
    private final int maxTurns;
    private final int historyLimit;

    public TutorService(PracticeJournal journal, TutorSessionRepository sessions, TutorClient client,
                        MongoTransactionManager manager, DailyBudget budgets, LocalTutorClient local, TutorRequests requests,
                        LearningOutbox outbox,
                        @Value("${TUTOR_MAX_TURNS:15}") int maxTurns,
                        @Value("${TUTOR_HISTORY_LIMIT:10}") int historyLimit) {
        if (maxTurns < 0 || historyLimit < 1 || historyLimit > 10)
            throw new IllegalArgumentException("Invalid tutor turn or history limit");
        this.outbox = outbox;
        this.budgets = budgets;
        this.requests = requests;
        this.local = local;
        this.maxTurns = maxTurns;
        this.historyLimit = historyLimit;
        transactions = new TransactionTemplate(manager);
        this.journal = journal;
        this.sessions = sessions;
        this.client = client;
    }

    public record Conversation(TutorSession session, List<Turn> turns) {}

    public TutorSession owned(String student, String id) {
        return sessions.findByIdAndStudentId(id, student)
                .orElseThrow(() -> new TaskException(NOT_FOUND, "Session not found"));
    }

    public Conversation history(TutorSession session) {
        // The compound scope also includes turns written before session IDs existed.
        return new Conversation(session, journal.conversation(session.studentId(), session.taskId(),
                session.attemptNumber(), session.questionId()));
    }

    private TutorSession find(String student, String task, int attempt, String question) {
        return sessions.findByStudentIdAndTaskIdAndAttemptNumberAndQuestionId(
                student, task, attempt, question).orElse(null);
    }

    @Transactional
    public TutorSession resume(String student, String task, int attempt, String question) {
        var existing = find(student, task, attempt, question);
        if (existing != null) return existing;
        Turn last = journal.latest(student, task, attempt, question);
        if (last == null || Boolean.TRUE.equals(last.correct()))
            throw new TaskException(INVALID, "Check an incorrect answer first");
        return create(student, task, attempt, question, last.createdAt());
    }

    private TutorSession create(String student, String task, int attempt, String question, Instant now) {
        return sessions.insert(new TutorSession(UUID.randomUUID().toString(), student, task, attempt,
                question, ACTIVE, now, now));
    }

    public void closeAttempt(String student, String task, int attempt) {
        for (var session : sessions.findByStudentIdAndTaskIdAndAttemptNumberAndStatus(
                student, task, attempt, ACTIVE)) {
            sessions.save(session.transition(CLOSED, Instant.now()));
        }
    }

    public Turn append(String student, String task, int attempt, Question q, String requestId,
                       String text, Boolean correct) {
        return append(student, task, attempt, q, requestId, text, correct, ignored -> {});
    }

    public Turn append(String student, String task, int attempt, Question q, String requestId,
                       String text, Boolean correct, Consumer<String> onDelta) {
        boolean chat = correct == null;
        if (text == null || text.isBlank() || text.length() > (chat ? 1000 : 10000))
            throw new TaskException(INVALID, "Enter a message or answer within the length limit");
        if (requestId == null && !chat) requestId = UUID.randomUUID().toString();
        if (requestId == null || requestId.isBlank() || requestId.length() > 80)
            throw new TaskException(INVALID, "A request ID is required");
        Turn replay = journal.byRequest(student, task, requestId);
        if (replay != null) {
            if (replay.attemptNumber() != attempt || !replay.questionId().equals(q.id())
                    || !replay.studentText().equals(text.strip()) || chat != "CHAT".equals(replay.kind()))
                throw new TaskException(INVALID, "Request ID already used");
            if (replay.tutorText() != null) onDelta.accept(replay.tutorText());
            return replay;
        }

        Turn last = journal.latest(student, task, attempt, q.id());
        boolean first = last == null || Boolean.TRUE.equals(last.correct());
        var session = find(student, task, attempt, q.id());
        if (chat && (first || (session != null && session.status() != ACTIVE)))
            throw new TaskException(INVALID, "Check an incorrect answer before asking for help");
        boolean solved = Boolean.TRUE.equals(correct);
        if (session != null && session.status() != ACTIVE)
            throw new TaskException(INVALID, "This conversation has ended");
        int sequence = last == null ? 1 : last.sequence() + 1;
        if (solved) {
            var pending = new Turn(UUID.randomUUID().toString(), student, task, attempt, q.id(),
                    sequence, requestId, "CHECK", text.strip(), null, true, Instant.now(), null,
                    false, null, 0, 0, 0L, null, 0);
            return transactions.execute(status -> persist(pending, last));
        }

        var history = new ArrayList<TutorClient.Exchange>();
        if (!first) {
            for (Turn turn : journal.recent(student, task, attempt, q.id(), historyLimit)) {
                if (turn.tutorText() != null && !TutorGuard.redirect(turn.studentText())
                        && !("CHAT".equals(turn.kind()) && TutorGuard.guess(q, turn.studentText()))
                        && TutorGuard.safe(q, turn.tutorText()))
                    history.add(new TutorClient.Exchange(turn.studentText(), turn.tutorText()));
            }
            Collections.reverse(history);
        }
        String wrong = chat ? journal.lastMiss(student, task, attempt, q.id()).studentText() : text.strip();
        boolean atLimit = sequence > maxTurns &&
                journal.replyCount(student, task, attempt, q.id()) >= maxTurns;
        var usage = new AtomicReference<>(new TutorClient.Usage("local", 0, 0));
        boolean redirect = TutorGuard.redirect(text) || TutorGuard.redirect(wrong)
                || TutorGuard.redirect(q.prompt()) || q.options().stream().anyMatch(TutorGuard::redirect)
                || (q.hint() != null && TutorGuard.redirect(q.hint()));
        boolean guess = chat && TutorGuard.guess(q, text);
        var hold = atLimit || redirect || guess ? null : budgets.reserve(student);
        boolean committed = false;
        TutorRequests.Claim claim = null;
        try {
            // Another request could have finished between the replay check and acquiring the lease.
            if (!java.util.Objects.equals(last, journal.latest(student, task, attempt, q.id()))
                    || journal.byRequest(student, task, requestId) != null)
                throw new TaskException(INVALID, "The conversation changed. Please retry.");
            claim = requests.begin(student, task, attempt, q.id(), requestId, text.strip(), chat, sequence);
            int reserved = hold == null ? 0 : hold.tokens();
            // An earlier worker may have reached Gemini even if its stream never completed.
            TutorClient tutor = reserved == 0 || claim.retry() ? local : client;
            long start = System.nanoTime();
            var context = new TutorClient.Context(wrong, history, reserved, usage::set);
            TutorClient.Reply reply;
            if (redirect) {
                reply = new TutorClient.Reply(TutorGuard.redirectHint(q), false);
            } else if (guess) {
                reply = new TutorClient.Reply("Try your idea in the answer field and choose Check again.", false);
            } else {
                reply = tutor.stream(q, text.strip(), first ? 1 : sequence, chat, context, ignored -> {});
            }
            // A key or option label may span multiple provider chunks.
            String approved = TutorGuard.safe(q, reply.text()) ? reply.text() : TutorGuard.redirectHint(q);
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            onDelta.accept(approved);
            var cost = usage.get();
            var pending = new Turn(UUID.randomUUID().toString(), student, task, attempt, q.id(),
                    sequence, requestId, chat ? "CHAT" : "CHECK", text.strip(), approved, correct,
                    Instant.now(), null, reply.usedSolver(), cost.model(), cost.inputTokens(),
                    cost.outputTokens(), elapsed, hold == null ? null : hold.day(), reserved);
            // Keep the remote call outside the transaction. Commit the turn and charge together.
            var owner = claim;
            Turn saved = transactions.execute(status -> {
                requests.complete(owner, pending.id());
                if (hold != null && !budgets.settle(hold, cost.total()))
                    throw new TaskException(INVALID, "Tutor reservation expired. Please retry.");
                return persist(pending, last);
            });
            committed = true;
            return saved;
        } finally {
            // Rollbacks and interrupted streams still owe any usage reported by the provider.
            // Matching the lease makes this safe even after an ambiguous commit.
            if (!committed) {
                try {
                    if (hold != null) budgets.settle(hold, usage.get().total());
                } finally {
                    if (claim != null) requests.fail(claim);
                }
            }
        }
    }

    private Turn persist(Turn pending, Turn last) {
        String student = pending.studentId();
        String task = pending.taskId();
        int attempt = pending.attemptNumber();
        String question = pending.questionId();
        Turn current = journal.latest(student, task, attempt, question);
        if (!java.util.Objects.equals(current, last))
            throw new TaskException(INVALID, "The conversation changed. Reopen the practice set.");
        var session = find(student, task, attempt, question);
        boolean solved = Boolean.TRUE.equals(pending.correct());
        boolean first = last == null || Boolean.TRUE.equals(last.correct());
        Instant now = pending.createdAt();
        if (session == null && (!solved || !first)) {
            session = create(student, task, attempt, question, first ? now : last.createdAt());
        }
        if (session != null) {
            if (session.status() != ACTIVE)
                throw new TaskException(INVALID, "This conversation has ended");
            sessions.save(session.transition(solved ? SOLVED : ACTIVE, now));
        }
        var saved = journal.insert(new Turn(pending.id(), student, task, attempt, question, pending.sequence(),
                pending.requestId(), pending.kind(), pending.studentText(), pending.tutorText(),
                pending.correct(), now, session == null ? null : session.id(), pending.usedSolver(),
                pending.model(), pending.inputTokens(), pending.outputTokens(), pending.latencyMs(),
                pending.budgetDay(), pending.reservedTokens()));
        outbox.turn(saved);
        return saved;
    }
}
