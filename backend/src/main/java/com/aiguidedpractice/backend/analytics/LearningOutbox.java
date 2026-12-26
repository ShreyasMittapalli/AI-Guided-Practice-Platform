package com.aiguidedpractice.backend.analytics;

import com.aiguidedpractice.backend.analytics.OutboxEvent.Fact;
import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.learning.domain.PracticeTask;
import com.aiguidedpractice.backend.learning.domain.TaskAttempt;
import com.aiguidedpractice.backend.learning.domain.TaskUnlock;
import com.aiguidedpractice.backend.learning.repo.PracticeTaskRepository;
import com.aiguidedpractice.backend.learning.repo.TaskUnlockRepository;
import com.aiguidedpractice.backend.learning.service.PracticeJournal.Turn;
import java.util.List;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class LearningOutbox {
    private final MongoTemplate mongo;
    private final EnrollmentRepository enrollments;
    private final ClassroomRepository classrooms;
    private final TaskUnlockRepository unlocks;
    private final PracticeTaskRepository tasks;

    public LearningOutbox(MongoTemplate mongo, EnrollmentRepository enrollments,
                          ClassroomRepository classrooms, TaskUnlockRepository unlocks,
                          PracticeTaskRepository tasks) {
        this.mongo = mongo;
        this.enrollments = enrollments;
        this.classrooms = classrooms;
        this.unlocks = unlocks;
        this.tasks = tasks;
    }

    private List<String> audience(String student, String task, String subject) {
        var enrolled = enrollments.findByStudentId(student).stream().map(Enrollment::classroomId).toList();
        if (enrolled.isEmpty()) return List.of();
        var unlocked = unlocks.findByClassroomIdIn(enrolled).stream()
                .filter(u -> u.taskId().equals(task)).map(TaskUnlock::classroomId).toList();
        return classrooms.findAllById(unlocked).stream().filter(c -> c.subjectIds().contains(subject))
                .map(Classroom::id).sorted().toList();
    }

    public void attempt(TaskAttempt a) {
        var ids = audience(a.studentId(), a.taskId(), a.subjectId());
        var events = a.answers().stream().map(answer -> OutboxEvent.pending(new Fact(
                "answer:" + a.id() + ":" + answer.questionId(), "ANSWER", a.id(), ids,
                a.studentId(), a.subjectId(), a.taskId(), answer.questionId(), a.attemptNumber(),
                answer.correct() ? 1 : 0, 0, 0, 0, 0, 0, "", a.completedAt().toEpochMilli()))).toList();
        if (!events.isEmpty()) mongo.insert(events, OutboxEvent.class);
    }

    public void turn(Turn t) {
        var subject = tasks.findById(t.taskId()).map(PracticeTask::subjectId).orElse("");
        var ids = audience(t.studentId(), t.taskId(), subject);
        mongo.insert(OutboxEvent.pending(new Fact("turn:" + t.id(), t.kind(), t.id(), ids,
                t.studentId(), subject, t.taskId(), t.questionId(), t.attemptNumber(),
                Boolean.TRUE.equals(t.correct()) ? 1 : 0, t.tutorText() == null ? 0 : 1,
                Boolean.TRUE.equals(t.usedSolver()) ? 1 : 0, t.inputTokens(), t.outputTokens(),
                t.latencyMs(), t.model() == null ? "" : t.model(), t.createdAt().toEpochMilli())));
    }
}
