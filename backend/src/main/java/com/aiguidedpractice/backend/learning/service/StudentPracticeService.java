package com.aiguidedpractice.backend.learning.service;

import com.aiguidedpractice.backend.analytics.LearningOutbox;
import java.util.function.Consumer;
import com.aiguidedpractice.backend.tutor.service.TutorService;
import com.aiguidedpractice.backend.tutor.domain.TutorSession;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.learning.domain.AttemptAnswer;
import com.aiguidedpractice.backend.learning.domain.PracticeTask;
import com.aiguidedpractice.backend.learning.domain.Question;
import com.aiguidedpractice.backend.learning.domain.QuestionType;
import com.aiguidedpractice.backend.learning.domain.Subject;
import com.aiguidedpractice.backend.learning.domain.TaskAttempt;
import com.aiguidedpractice.backend.learning.domain.TaskUnlock;
import com.aiguidedpractice.backend.learning.repo.PracticeTaskRepository;
import com.aiguidedpractice.backend.learning.repo.SubjectRepository;
import com.aiguidedpractice.backend.learning.repo.TaskAttemptRepository;
import com.aiguidedpractice.backend.learning.repo.TaskUnlockRepository;
import com.aiguidedpractice.backend.people.service.PeopleService;
import org.springframework.stereotype.Service;

import static com.aiguidedpractice.backend.learning.service.TaskException.Kind.INVALID;
import static com.aiguidedpractice.backend.learning.service.TaskException.Kind.NOT_FOUND;

@Service
public class StudentPracticeService {
    private static final Comparator<TaskAttempt> NEWEST_FIRST =
            Comparator.comparing(TaskAttempt::completedAt,
                            Comparator.nullsLast(Comparator.<Instant>reverseOrder()))
                    .thenComparing(Comparator.comparingInt(TaskAttempt::attemptNumber).reversed());

    private final EnrollmentRepository enrollments;
    private final ClassroomRepository classrooms;
    private final PracticeTaskRepository tasks;
    private final SubjectRepository subjects;
    private final TaskUnlockRepository taskUnlocks;
    private final TaskAttemptRepository attempts;
    private final PeopleService people;
    private final PracticeJournal journal;
    private final TutorService tutor;
    private final LearningOutbox outbox;

    public record StudentTaskSummary(String id, String subjectId, String subjectName,
                                     String title, String description, int questionCount,
                                     int attemptCount, Integer bestPercent, Integer lastPercent,
                                     Instant lastAttemptAt) {
    }

    public record StudentQuestion(String id, QuestionType type, String prompt,
                                  List<String> options, String hint) {
    }

    public record StudentTaskDetail(String id, String subjectId, String subjectName,
                                    String title, String description, List<StudentQuestion> questions,
                                    int attemptNumber, List<PracticeJournal.Turn> turns) {
    }

    public record AnswerCheck(String questionId, boolean correct, String correctAnswer,
                              String explanation, PracticeJournal.Turn turn) {
    }

    public record AttemptAnswerInput(String questionId, String answer) {
    }

    public record SubmitAttemptRequest(List<AttemptAnswerInput> answers) {
    }

    public record StudentAttemptSummary(String id, String taskId, String taskTitle,
                                        String subjectId, String subjectName, int attemptNumber,
                                        int correctCount, int totalQuestions, int percent,
                                        Instant completedAt) {
    }

    public record StudentAttemptDetail(String id, String taskId, String taskTitle,
                                       String subjectId, String subjectName, int attemptNumber,
                                       int correctCount, int totalQuestions, int percent,
                                       Instant completedAt, List<AttemptAnswer> answers) {
    }

    public StudentPracticeService(EnrollmentRepository enrollments, ClassroomRepository classrooms,
                                  PracticeTaskRepository tasks, SubjectRepository subjects,
                                  TaskUnlockRepository taskUnlocks, TaskAttemptRepository attempts,
                                  PeopleService people, PracticeJournal journal, TutorService tutor,
                                  LearningOutbox outbox) {
        this.outbox = outbox;
        this.tutor = tutor;
        this.journal = journal;
        this.enrollments = enrollments;
        this.classrooms = classrooms;
        this.tasks = tasks;
        this.subjects = subjects;
        this.taskUnlocks = taskUnlocks;
        this.attempts = attempts;
        this.people = people;
    }

    public List<StudentTaskSummary> listTasks(String studentId) {
        people.requireStudent(studentId);
        return availableTasks(studentId, attempts.summariesFor(List.of(studentId)));
    }

    public record PracticeSummary(List<StudentTaskSummary> assignments, List<StudentAttemptSummary> history) {}

    public PracticeSummary summary(String studentId) {
        people.requireStudent(studentId);
        List<TaskAttempt> records = attempts.summariesFor(List.of(studentId));
        return new PracticeSummary(availableTasks(studentId, records), records.stream()
                .sorted(NEWEST_FIRST).map(StudentPracticeService::attemptSummary).toList());
    }

    private List<StudentTaskSummary> availableTasks(String studentId, List<TaskAttempt> records) {
        Map<String, PracticeTask> accessible = accessibleTasks(studentId);
        if (accessible.isEmpty()) return List.of();
        Map<String, Subject> subjectById = subjects.findAllById(accessible.values().stream()
                        .map(PracticeTask::subjectId).distinct().toList()).stream()
                .collect(Collectors.toMap(Subject::id, subject -> subject));
        Map<String, List<TaskAttempt>> attemptsByTask = records.stream()
                .collect(Collectors.groupingBy(TaskAttempt::taskId));
        return accessible.values().stream()
                .map(task -> {
                    List<TaskAttempt> taskAttempts = attemptsByTask.getOrDefault(task.id(), List.of());
                    TaskAttempt latest = taskAttempts.stream()
                            .max(Comparator.comparing(TaskAttempt::completedAt,
                                    Comparator.nullsFirst(Comparator.naturalOrder())))
                            .orElse(null);
                    Integer bestPercent = taskAttempts.isEmpty() ? null
                            : taskAttempts.stream().mapToInt(TaskAttempt::percent).max().orElse(0);
                    Integer lastPercent = latest == null ? null : latest.percent();
                    Instant lastAttemptAt = latest == null ? null : latest.completedAt();
                    return new StudentTaskSummary(task.id(), task.subjectId(),
                            subjectName(task.subjectId(), subjectById), task.title(),
                            task.description(), task.questions().size(), taskAttempts.size(),
                            bestPercent, lastPercent, lastAttemptAt);
                })
                .sorted(Comparator.comparing((StudentTaskSummary task) -> lower(task.subjectName()))
                        .thenComparing(task -> lower(task.title()))
                        .thenComparing(StudentTaskSummary::id))
                .toList();
    }

    public StudentTaskDetail detail(String studentId, String taskId) {
        people.requireStudent(studentId);
        PracticeTask task = requireAccessibleTask(studentId, taskId);
        String subjectName = subjectName(task.subjectId());
        List<StudentQuestion> questions = task.questions().stream()
                .map(question -> new StudentQuestion(question.id(), question.type(),
                        question.prompt(), question.options(), null))
                .toList();
        int run = nextAttempt(studentId, taskId);
        return new StudentTaskDetail(task.id(), task.subjectId(), subjectName, task.title(),
                task.description(), questions, run, journal.history(studentId, taskId, run));
    }

    public AnswerCheck checkAnswer(String studentId, String taskId,
                                   String questionId, String answer, String requestId, Integer attemptNumber) {
        people.requireStudent(studentId);
        PracticeTask task = requireAccessibleTask(studentId, taskId);
        if (questionId == null || questionId.isBlank()) {
            throw new TaskException(INVALID, "Question ID is required");
        }
        if (answer == null || answer.isBlank()) {
            throw new TaskException(INVALID, "Answer is required");
        }
        Question question = task.questions().stream()
                .filter(item -> item.id().equals(questionId.strip()))
                .findFirst()
                .orElseThrow(() -> new TaskException(NOT_FOUND, "Question not found"));
        String submitted = answer.strip();
        boolean correct = isCorrect(question, submitted);
        var turn = tutor.append(studentId, taskId, currentRun(studentId, taskId, attemptNumber),
                question, requestId, submitted, correct);
        return new AnswerCheck(question.id(), correct, correct ? question.correctAnswer() : null,
                correct ? question.explanation() : null, turn);
    }

    public PracticeJournal.Turn chat(String student, String taskId, String questionId,
                                     String requestId, String text, Integer attemptNumber) {
        return chat(student, taskId, questionId, requestId, text, attemptNumber, ignored -> {});
    }

    private PracticeJournal.Turn chat(String student, String taskId, String questionId,
                                      String requestId, String text, Integer attemptNumber, Consumer<String> delta) {
        people.requireStudent(student);
        Question q = requireAccessibleQuestion(student, taskId, questionId);
        if (attemptNumber == null) throw new TaskException(INVALID, "Attempt number required");
        return tutor.append(student, taskId, currentRun(student, taskId, attemptNumber),
                q, requestId, text, null, delta);
    }

    private int nextAttempt(String student, String task) {
        return (int) attempts.countByStudentIdAndTaskId(student, task) + 1;
    }

    private int currentRun(String student, String task, Integer expected) {
        int run = nextAttempt(student, task);
        if (expected != null && expected != run)
            throw new TaskException(INVALID, "This attempt has ended. Reopen the set.");
        return run;
    }

    public TutorService.Conversation openTutor(String student, String task, String question, Integer attempt) {
        people.requireStudent(student);
        requireAccessibleQuestion(student, task, question);
        return tutor.history(tutor.resume(student, task, currentRun(student, task, attempt), question));
    }

    public TutorService.Conversation tutorHistory(String student, String sessionId) {
        people.requireStudent(student);
        TutorSession session = tutor.owned(student, sessionId);
        requireAccessibleQuestion(student, session.taskId(), session.questionId());
        return tutor.history(session);
    }

    public PracticeJournal.Turn sendTurn(String student, String sessionId, String requestId, String text) {
        return streamTurn(student, sessionId, requestId, text, ignored -> {});
    }

    public PracticeJournal.Turn streamTurn(String student, String sessionId, String requestId,
                                           String text, Consumer<String> delta) {
        TutorSession session = tutor.owned(student, sessionId);
        return chat(student, session.taskId(), session.questionId(), requestId, text, session.attemptNumber(), delta);
    }

    private Question requireAccessibleQuestion(String student, String taskId, String questionId) {
        return requireAccessibleTask(student, taskId).questions().stream()
                .filter(item -> item.id().equals(questionId)).findFirst()
                .orElseThrow(() -> new TaskException(NOT_FOUND, "Question not found"));
    }

    @Transactional
    public StudentAttemptDetail submitAttempt(String studentId, String taskId,
                                              SubmitAttemptRequest request) {
        people.requireStudent(studentId);
        PracticeTask task = requireAccessibleTask(studentId, taskId);
        if (task.questions().isEmpty()) {
            throw new TaskException(INVALID, "Task has no questions to attempt");
        }
        if (request == null || request.answers() == null) {
            throw new TaskException(INVALID, "Answers are required");
        }
        Map<String, String> submitted = new HashMap<>();
        for (AttemptAnswerInput input : request.answers()) {
            if (input == null) {
                throw new TaskException(INVALID, "Answer details are required");
            }
            String questionId = input.questionId() == null ? "" : input.questionId().strip();
            if (questionId.isEmpty()) {
                throw new TaskException(INVALID, "Question ID is required");
            }
            if (submitted.containsKey(questionId)) {
                throw new TaskException(INVALID, "Duplicate answer for question: " + questionId);
            }
            if (input.answer() == null || input.answer().isBlank()) {
                throw new TaskException(INVALID, "Answer is required");
            }
            submitted.put(questionId, input.answer().strip());
        }
        Set<String> questionIds = task.questions().stream()
                .map(Question::id)
                .collect(Collectors.toSet());
        for (String questionId : submitted.keySet()) {
            if (!questionIds.contains(questionId)) {
                throw new TaskException(INVALID, "Question not found: " + questionId);
            }
        }
        List<AttemptAnswer> evaluated = new ArrayList<>();
        int correctCount = 0;
        for (Question question : task.questions()) {
            String answer = submitted.get(question.id());
            if (answer == null) {
                throw new TaskException(INVALID,
                        "Answer every question before submitting the attempt");
            }
            boolean correct = isCorrect(question, answer);
            if (correct) correctCount++;
            evaluated.add(new AttemptAnswer(question.id(), question.prompt(), answer, correct,
                    question.correctAnswer(), question.explanation()));
        }
        int total = task.questions().size();
        int percent = (int) Math.round(correctCount * 100.0 / total);
        int attemptNumber = (int) attempts.countByStudentIdAndTaskId(studentId, task.id()) + 1;
        TaskAttempt saved = attempts.insert(new TaskAttempt(UUID.randomUUID().toString(),
                studentId, task.id(), attemptNumber, task.title(), task.subjectId(),
                subjectName(task.subjectId()), evaluated, correctCount, total, percent,
                Instant.now()));
        tutor.closeAttempt(studentId, task.id(), attemptNumber);
        outbox.attempt(saved);
        return attemptDetail(saved);
    }

    public List<StudentAttemptSummary> listTaskAttempts(String studentId, String taskId) {
        people.requireStudent(studentId);
        PracticeTask task = requireAccessibleTask(studentId, taskId);
        return attempts.findByStudentIdAndTaskId(studentId, task.id()).stream()
                .sorted(NEWEST_FIRST)
                .map(StudentPracticeService::attemptSummary)
                .toList();
    }

    public List<StudentAttemptSummary> listAttempts(String studentId) {
        people.requireStudent(studentId);
        return attempts.findByStudentId(studentId).stream()
                .sorted(NEWEST_FIRST)
                .map(StudentPracticeService::attemptSummary)
                .toList();
    }

    private PracticeTask requireAccessibleTask(String studentId, String taskId) {
        if (taskId == null || taskId.isBlank()) {
            throw new TaskException(NOT_FOUND, "Task not available");
        }
        PracticeTask task = accessibleTasks(studentId).get(taskId);
        if (task == null) {
            throw new TaskException(NOT_FOUND, "Task not available");
        }
        return task;
    }

    private Map<String, PracticeTask> accessibleTasks(String studentId) {
        List<String> classroomIds = enrollments.findByStudentId(studentId).stream()
                .map(Enrollment::classroomId)
                .distinct()
                .toList();
        if (classroomIds.isEmpty()) return Map.of();
        Map<String, Classroom> classroomById = classrooms.findAllById(classroomIds).stream()
                .collect(Collectors.toMap(Classroom::id, classroom -> classroom));
        List<TaskUnlock> unlocks = taskUnlocks.findByClassroomIdIn(classroomIds);
        if (unlocks.isEmpty()) return Map.of();
        Set<String> unlockedTaskIds = unlocks.stream()
                .map(TaskUnlock::taskId)
                .collect(Collectors.toSet());
        Map<String, PracticeTask> taskById = tasks.findAllById(unlockedTaskIds).stream()
                .collect(Collectors.toMap(PracticeTask::id, task -> task));
        Set<String> accessibleTaskIds = unlocks.stream()
                .filter(unlock -> {
                    Classroom classroom = classroomById.get(unlock.classroomId());
                    PracticeTask task = taskById.get(unlock.taskId());
                    return classroom != null && task != null && task.published()
                            && classroom.subjectIds().contains(task.subjectId());
                })
                .map(TaskUnlock::taskId)
                .collect(Collectors.toSet());
        return accessibleTaskIds.stream()
                .map(taskById::get)
                .collect(Collectors.toMap(PracticeTask::id, task -> task));
    }

    private String subjectName(String subjectId) {
        return subjects.findById(subjectId)
                .map(Subject::name)
                .orElse(subjectId);
    }

    private static boolean isCorrect(Question question, String submitted) {
        return question.type() == QuestionType.MULTIPLE_CHOICE
                ? question.correctAnswer().equals(submitted)
                : question.correctAnswer().strip().equalsIgnoreCase(submitted);
    }

    private static StudentAttemptSummary attemptSummary(TaskAttempt attempt) {
        return new StudentAttemptSummary(attempt.id(), attempt.taskId(), attempt.taskTitle(),
                attempt.subjectId(), attempt.subjectName(), attempt.attemptNumber(),
                attempt.correctCount(), attempt.totalQuestions(), attempt.percent(),
                attempt.completedAt());
    }

    private static StudentAttemptDetail attemptDetail(TaskAttempt attempt) {
        return new StudentAttemptDetail(attempt.id(), attempt.taskId(), attempt.taskTitle(),
                attempt.subjectId(), attempt.subjectName(), attempt.attemptNumber(),
                attempt.correctCount(), attempt.totalQuestions(), attempt.percent(),
                attempt.completedAt(), attempt.answers());
    }

    private static String subjectName(String subjectId, Map<String, Subject> subjectById) {
        Subject subject = subjectById.get(subjectId);
        return subject == null ? subjectId : subject.name();
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
