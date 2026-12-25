package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.learning.domain.Question;
import com.aiguidedpractice.backend.learning.service.PracticeJournal;
import com.aiguidedpractice.backend.learning.service.PracticeJournal.Turn;
import com.aiguidedpractice.backend.learning.service.TaskException;
import com.aiguidedpractice.backend.tutor.domain.TutorSession;
import com.aiguidedpractice.backend.tutor.repo.TutorSessionRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.aiguidedpractice.backend.learning.service.TaskException.Kind.*;
import static com.aiguidedpractice.backend.tutor.domain.TutorSession.Status.*;

@Service
public class TutorService {
    private final PracticeJournal journal;
    private final TutorSessionRepository sessions;
    private final TutorClient client;

    public TutorService(PracticeJournal journal, TutorSessionRepository sessions, TutorClient client) {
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

    @Transactional
    public Turn append(String student, String task, int attempt, Question q, String requestId,
                       String text, Boolean correct) {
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
            return replay;
        }

        Turn last = journal.latest(student, task, attempt, q.id());
        boolean first = last == null || Boolean.TRUE.equals(last.correct());
        var session = find(student, task, attempt, q.id());
        if (chat && (first || (session != null && session.status() != ACTIVE)))
            throw new TaskException(INVALID, "Check an incorrect answer before asking for help");
        boolean solved = Boolean.TRUE.equals(correct);
        Instant now = Instant.now();
        if (session == null && (!solved || !first)) {
            session = create(student, task, attempt, q.id(), first ? now : last.createdAt());
        }
        if (session != null) {
            if (session.status() != ACTIVE)
                throw new TaskException(INVALID, "This conversation has ended");
            sessions.save(session.transition(solved ? SOLVED : ACTIVE, now));
        }
        int sequence = last == null ? 1 : last.sequence() + 1;
        String reply = solved ? null : client.reply(q, text.strip(), first ? 1 : sequence, chat);
        return journal.insert(new Turn(UUID.randomUUID().toString(), student, task, attempt, q.id(),
                sequence, requestId, chat ? "CHAT" : "CHECK", text.strip(), reply, correct, now,
                session == null ? null : session.id()));
    }
}
