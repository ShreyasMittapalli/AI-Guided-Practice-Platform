package com.aiguidedpractice.backend.learning.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.learning.domain.PracticeTask;
import com.aiguidedpractice.backend.learning.domain.Question;
import com.aiguidedpractice.backend.learning.domain.QuestionType;
import com.aiguidedpractice.backend.learning.domain.Subject;
import com.aiguidedpractice.backend.learning.domain.TaskUnlock;
import com.aiguidedpractice.backend.learning.repo.PracticeTaskRepository;
import com.aiguidedpractice.backend.learning.repo.SubjectRepository;
import com.aiguidedpractice.backend.learning.repo.TaskUnlockRepository;
import com.aiguidedpractice.backend.people.service.PeopleService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.aiguidedpractice.backend.learning.service.TaskException.Kind.*;

@Service
public class TaskService {
    private final PracticeTaskRepository tasks;
    private final SubjectRepository subjects;
    private final PeopleService people;
    private final ClassroomRepository classrooms;
    private final TaskUnlockRepository taskUnlocks;

    public record QuestionInput(String id, QuestionType type, String prompt, List<String> options,
                                String correctAnswer, String hint, String explanation) {
    }

    public record CreateTaskRequest(String subjectId, String title, String description,
                                    List<QuestionInput> questions, Boolean published, List<String> classroomIds) {
    }

    public record UpdateTaskRequest(String subjectId, String title, String description,
                                    List<QuestionInput> questions, Boolean published, List<String> classroomIds) {
    }

    public record ClassroomTaskSet(String id, String subjectId, String subjectName,
                                   String title, String description, int questionCount,
                                   boolean published, boolean unlocked, Instant unlockedAt) {
    }

    public record ClassroomTaskUnlock(String classroomId, String taskId,
                                      boolean unlocked, Instant unlockedAt) {
    }

    public TaskService(PracticeTaskRepository tasks, SubjectRepository subjects, PeopleService people,
                       ClassroomRepository classrooms, TaskUnlockRepository taskUnlocks) {
        this.tasks = tasks;
        this.subjects = subjects;
        this.people = people;
        this.classrooms = classrooms;
        this.taskUnlocks = taskUnlocks;
    }

    public List<PracticeTask> list(String teacherId, String subjectId) {
        people.requireTeacher(teacherId);
        List<PracticeTask> owned = subjectId == null || subjectId.isBlank()
                ? tasks.findByCreatedBy(teacherId)
                : tasks.findByCreatedByAndSubjectId(teacherId, subjectId.strip());
        return owned.stream()
                .sorted(Comparator.comparing((PracticeTask task) -> lower(task.title()))
                        .thenComparing(PracticeTask::id))
                .toList();
    }

    public PracticeTask detail(String teacherId, String taskId) {
        return requireOwned(teacherId, taskId);
    }

    public Map<String, List<String>> assignments(String teacherId) {
        people.requireTeacher(teacherId);
        var rooms = classrooms.findByTeacherId(teacherId).stream().map(Classroom::id).toList();
        return taskUnlocks.findByClassroomIdIn(rooms).stream().collect(Collectors.groupingBy(
                TaskUnlock::taskId, Collectors.mapping(TaskUnlock::classroomId, Collectors.toList())));
    }

    @Transactional
    public PracticeTask create(String teacherId, CreateTaskRequest request) {
        people.requireTeacher(teacherId);
        if (request == null) throw new TaskException(INVALID, "Task details are required");
        String subjectId = requireSubject(request.subjectId());
        String title = required(request.title(), "Task title");
        String description = optional(request.description());
        List<Question> questions = normalizeQuestions(request.questions());
        boolean published = Boolean.TRUE.equals(request.published());
        validatePublishable(published, questions);
        PracticeTask task = tasks.insert(new PracticeTask(UUID.randomUUID().toString(), subjectId, title,
                description, questions, published, teacherId, Instant.now()));
        assign(task, request.classroomIds());
        return task;
    }

    @Transactional
    public PracticeTask update(String teacherId, String taskId, UpdateTaskRequest request) {
        PracticeTask existing = requireOwned(teacherId, taskId);
        if (request == null) throw new TaskException(INVALID, "Task details are required");
        String subjectId = request.subjectId() == null
                ? existing.subjectId() : requireSubject(request.subjectId());
        String title = request.title() == null
                ? existing.title() : required(request.title(), "Task title");
        String description = request.description() == null
                ? existing.description() : optional(request.description());
        List<Question> questions = request.questions() == null
                ? existing.questions() : normalizeQuestions(request.questions());
        boolean published = request.published() == null ? existing.published() : request.published();
        validatePublishable(published, questions);
        PracticeTask task = tasks.save(new PracticeTask(existing.id(), subjectId, title, description,
                questions, published, existing.createdBy(), existing.createdAt()));
        if (!published || !subjectId.equals(existing.subjectId())) taskUnlocks.deleteByTaskId(taskId);
        assign(task, request.classroomIds());
        return task;
    }

    // An omitted selection preserves existing unlocks on ordinary edits. Explicit
    // selections only replace unlocks in classrooms owned by this author.
    private void assign(PracticeTask task, List<String> selection) {
        if (selection == null) return;
        if (!task.published()) {
            if (!selection.isEmpty()) throw new TaskException(INVALID, "Publish before assigning classrooms");
            return;
        }
        Map<String, Classroom> owned = classrooms.findByTeacherId(task.createdBy()).stream()
                .collect(Collectors.toMap(Classroom::id, Function.identity()));
        Set<String> requested = new HashSet<>(selection);
        for (String id : requested) {
            Classroom room = owned.get(id);
            if (room == null) throw new TaskException(FORBIDDEN, "Select your own classrooms");
            if (!room.subjectIds().contains(task.subjectId()))
                throw new TaskException(INVALID, "Classroom does not include this subject");
        }
        for (TaskUnlock unlock : taskUnlocks.findByTaskId(task.id())) {
            if (owned.containsKey(unlock.classroomId()) && !requested.remove(unlock.classroomId()))
                taskUnlocks.delete(unlock);
        }
        for (String room : requested) {
            taskUnlocks.insert(new TaskUnlock(UUID.randomUUID().toString(), room, task.id(),
                    task.createdBy(), Instant.now()));
        }
    }

    @Transactional
    public void delete(String teacherId, String taskId) {
        PracticeTask task = requireOwned(teacherId, taskId);
        taskUnlocks.deleteByTaskId(task.id());
        tasks.delete(task);
    }

    public List<ClassroomTaskSet> listClassroomTaskSets(String teacherId, String classroomId) {
        Classroom classroom = requireOwnedClassroom(teacherId, classroomId);
        if (classroom.subjectIds().isEmpty()) return List.of();
        List<PracticeTask> available = tasks.findBySubjectIdIn(classroom.subjectIds());
        Map<String, TaskUnlock> unlockByTaskId = taskUnlocks.findByClassroomId(classroom.id()).stream()
                .collect(Collectors.toMap(TaskUnlock::taskId, Function.identity(), (first, second) -> first));
        Map<String, Subject> subjectById = subjects.findAllById(classroom.subjectIds()).stream()
                .collect(Collectors.toMap(Subject::id, Function.identity()));
        return available.stream()
                .filter(task -> task.published() || teacherId.equals(task.createdBy()))
                .map(task -> {
                    Subject subject = subjectById.get(task.subjectId());
                    TaskUnlock unlock = unlockByTaskId.get(task.id());
                    return new ClassroomTaskSet(task.id(), task.subjectId(),
                            subject == null ? task.subjectId() : subject.name(),
                            task.title(), task.description(), task.questions().size(),
                            task.published(), unlock != null, unlock == null ? null : unlock.unlockedAt());
                })
                .sorted(Comparator.comparing((ClassroomTaskSet task) -> lower(task.subjectName()))
                        .thenComparing(task -> lower(task.title()))
                        .thenComparing(ClassroomTaskSet::id))
                .toList();
    }

    public ClassroomTaskUnlock unlockForClassroom(String teacherId, String classroomId, String taskId) {
        Classroom classroom = requireOwnedClassroom(teacherId, classroomId);
        PracticeTask task = requireTask(taskId);
        if (!task.published()) throw new TaskException(INVALID, "Publish this assignment before unlocking it");
        if (!classroom.subjectIds().contains(task.subjectId())) {
            throw new TaskException(INVALID, "Task subject is not assigned to this classroom");
        }
        TaskUnlock existing = taskUnlocks.findByClassroomIdAndTaskId(classroom.id(), task.id()).orElse(null);
        if (existing != null) {
            return new ClassroomTaskUnlock(classroom.id(), task.id(), true, existing.unlockedAt());
        }
        try {
            TaskUnlock created = taskUnlocks.insert(new TaskUnlock(UUID.randomUUID().toString(),
                    classroom.id(), task.id(), teacherId, Instant.now()));
            return new ClassroomTaskUnlock(created.classroomId(), created.taskId(), true, created.unlockedAt());
        } catch (DuplicateKeyException e) {
            TaskUnlock raced = taskUnlocks.findByClassroomIdAndTaskId(classroom.id(), task.id())
                    .orElseThrow(() -> new TaskException(INVALID, "Task set is already unlocked"));
            return new ClassroomTaskUnlock(raced.classroomId(), raced.taskId(), true, raced.unlockedAt());
        }
    }

    public void lockForClassroom(String teacherId, String classroomId, String taskId) {
        Classroom classroom = requireOwnedClassroom(teacherId, classroomId);
        PracticeTask task = requireTask(taskId);
        long removed = taskUnlocks.deleteByClassroomIdAndTaskId(classroom.id(), task.id());
        if (removed == 0) {
            throw new TaskException(NOT_FOUND, "Task set is not unlocked for this classroom");
        }
    }

    private Classroom requireOwnedClassroom(String teacherId, String classroomId) {
        if (teacherId == null || teacherId.isBlank()) {
            throw new TaskException(INVALID, "Teacher ID is required");
        }
        people.requireTeacher(teacherId);
        if (classroomId == null || classroomId.isBlank()) {
            throw new TaskException(INVALID, "Classroom ID is required");
        }
        Classroom classroom = classrooms.findById(classroomId)
                .orElseThrow(() -> new TaskException(NOT_FOUND, "Classroom not found"));
        if (!teacherId.equals(classroom.teacherId())) {
            throw new TaskException(FORBIDDEN, "Classroom does not belong to this teacher");
        }
        return classroom;
    }

    private PracticeTask requireTask(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            throw new TaskException(INVALID, "Task ID is required");
        }
        return tasks.findById(taskId)
                .orElseThrow(() -> new TaskException(NOT_FOUND, "Task not found"));
    }

    private PracticeTask requireOwned(String teacherId, String taskId) {
        if (teacherId == null || teacherId.isBlank()) {
            throw new TaskException(INVALID, "Teacher ID is required");
        }
        people.requireTeacher(teacherId);
        if (taskId == null || taskId.isBlank()) {
            throw new TaskException(INVALID, "Task ID is required");
        }
        PracticeTask task = tasks.findById(taskId)
                .orElseThrow(() -> new TaskException(NOT_FOUND, "Task not found"));
        if (!teacherId.equals(task.createdBy())) {
            throw new TaskException(FORBIDDEN, "Task does not belong to this teacher");
        }
        return task;
    }

    private String requireSubject(String subjectId) {
        String id = required(subjectId, "Subject ID");
        if (!subjects.existsById(id)) {
            throw new TaskException(INVALID, "Subject not found: " + id);
        }
        return id;
    }

    private static void validatePublishable(boolean published, List<Question> questions) {
        if (published && questions.isEmpty()) {
            throw new TaskException(INVALID, "Published task must include at least one question");
        }
    }

    private static List<Question> normalizeQuestions(List<QuestionInput> input) {
        if (input == null) return List.of();
        Set<String> questionIds = new HashSet<>();
        List<Question> result = new ArrayList<>();
        for (QuestionInput question : input) {
            if (question == null) throw new TaskException(INVALID, "Question details are required");
            String questionId = optional(question.id());
            if (questionId == null) questionId = UUID.randomUUID().toString();
            if (!questionIds.add(questionId)) {
                throw new TaskException(INVALID, "Duplicate question ID: " + questionId);
            }
            if (question.type() == null) throw new TaskException(INVALID, "Question type is required");
            String prompt = required(question.prompt(), "Question prompt");
            List<String> options;
            String correctAnswer;
            if (question.type() == QuestionType.MULTIPLE_CHOICE) {
                List<String> raw = question.options() == null ? List.of() : question.options().stream()
                        .map(option -> option == null ? "" : option.strip())
                        .toList();
                if (raw.size() < 2) {
                    throw new TaskException(INVALID, "Multiple choice questions need at least two options");
                }
                if (raw.stream().anyMatch(String::isBlank)) {
                    throw new TaskException(INVALID, "Question options cannot be blank");
                }
                options = raw.stream().distinct().toList();
                if (options.size() != raw.size()) {
                    throw new TaskException(INVALID, "Question options must be unique");
                }
                correctAnswer = required(question.correctAnswer(), "Correct answer");
                if (!options.contains(correctAnswer)) {
                    throw new TaskException(INVALID, "Correct answer must be one of the options");
                }
            } else {
                options = List.of();
                correctAnswer = required(question.correctAnswer(), "Correct answer");
            }
            result.add(new Question(questionId, question.type(), prompt, options, correctAnswer,
                    optional(question.hint()), optional(question.explanation())));
        }
        return List.copyOf(result);
    }

    private static String required(String value, String label) {
        if (value == null || value.isBlank()) throw new TaskException(INVALID, label + " is required");
        return value.strip();
    }

    private static String optional(String value) {
        if (value == null || value.isBlank()) return null;
        return value.strip();
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
