package com.aiguidedpractice.backend.classroom.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.learning.domain.PracticeTask;
import com.aiguidedpractice.backend.learning.domain.Subject;
import com.aiguidedpractice.backend.learning.domain.TaskUnlock;
import com.aiguidedpractice.backend.learning.repo.PracticeTaskRepository;
import com.aiguidedpractice.backend.learning.repo.SubjectRepository;
import com.aiguidedpractice.backend.learning.repo.TaskUnlockRepository;
import com.aiguidedpractice.backend.people.domain.ParentContact;
import com.aiguidedpractice.backend.people.domain.ParentLink;
import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.domain.User;
import com.aiguidedpractice.backend.people.repo.ParentContactRepository;
import com.aiguidedpractice.backend.people.repo.ParentLinkRepository;
import com.aiguidedpractice.backend.people.repo.UserRepository;
import com.aiguidedpractice.backend.people.service.CreateStudentRequest;
import com.aiguidedpractice.backend.people.service.PeopleService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.aiguidedpractice.backend.classroom.service.ClassroomException.Kind.*;

@Service
public class ClassroomService {
    private final ClassroomRepository classrooms;
    private final EnrollmentRepository enrollments;
    private final PeopleService people;
    private final UserRepository users;
    private final ParentLinkRepository links;
    private final ParentContactRepository contacts;
    private final SubjectRepository subjects;
    private final PracticeTaskRepository tasks;
    private final TaskUnlockRepository taskUnlocks;

    public ClassroomService(ClassroomRepository classrooms, EnrollmentRepository enrollments,
                            PeopleService people, UserRepository users, ParentLinkRepository links,
                            ParentContactRepository contacts, SubjectRepository subjects,
                            PracticeTaskRepository tasks, TaskUnlockRepository taskUnlocks) {
        this.classrooms = classrooms;
        this.enrollments = enrollments;
        this.people = people;
        this.users = users;
        this.links = links;
        this.contacts = contacts;
        this.subjects = subjects;
        this.tasks = tasks;
        this.taskUnlocks = taskUnlocks;
    }

    public record ParentView(String id, String fullName, String phone, String email) {
    }

    public record SubjectView(String id, String name, String description) {
    }

    public record RosterStudent(String id, String username, String fullName, List<ParentView> parents) {
    }

    public record ClassroomSummary(String id, String teacherId, String name, List<SubjectView> subjects,
                                   long studentCount) {
    }

    public record ClassroomDetail(String id, String teacherId, String name, List<SubjectView> subjects,
                                  List<RosterStudent> students) {
    }

    public record StudentClassroom(String id, String name) {
    }

    public record TeacherStudent(String id, String username, String fullName, Instant createdAt,
                                 List<StudentClassroom> classrooms, List<ParentView> parents) {
    }

    public Classroom create(String teacherId, String name) {
        return create(teacherId, name, null);
    }

    public Classroom create(String teacherId, String name, List<String> subjectIds) {
        if (teacherId == null || teacherId.isBlank() || name == null || name.isBlank()) {
            throw new ClassroomException(INVALID, "Teacher ID and classroom name are required");
        }
        people.requireTeacher(teacherId);
        return classrooms.insert(new Classroom(id(), teacherId, name.strip(), validateSubjects(subjectIds)));
    }

    public List<ClassroomSummary> list(String teacherId) {
        people.requireTeacher(teacherId);
        List<Classroom> owned = classrooms.findByTeacherId(teacherId);
        Map<String, Long> counts = owned.isEmpty() ? Map.of()
                : enrollments.findByClassroomIdIn(owned.stream().map(Classroom::id).toList()).stream()
                .collect(Collectors.groupingBy(Enrollment::classroomId, Collectors.counting()));
        Map<String, Subject> subjectById = subjectsById(owned.stream()
                .flatMap(classroom -> classroom.subjectIds().stream()).toList());
        return owned.stream()
                .sorted(Comparator.comparing((Classroom c) -> lower(c.name())).thenComparing(Classroom::id))
                .map(c -> new ClassroomSummary(c.id(), c.teacherId(), c.name(),
                        subjectViews(c.subjectIds(), subjectById), counts.getOrDefault(c.id(), 0L)))
                .toList();
    }

    public ClassroomDetail detail(String teacherId, String classroomId) {
        Classroom classroom = requireOwned(teacherId, classroomId);
        Map<String, Subject> subjectById = subjectsById(classroom.subjectIds());
        List<String> studentIds = enrollments.findByClassroomId(classroom.id()).stream()
                .map(Enrollment::studentId).toList();
        Map<String, User> studentsById = users.findAllById(studentIds).stream()
                .filter(user -> user.role() == Role.STUDENT)
                .collect(Collectors.toMap(User::id, Function.identity()));
        Map<String, List<ParentView>> parents = parentsByStudent(studentsById.keySet());
        List<RosterStudent> roster = studentIds.stream()
                .map(studentsById::get)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing((User u) -> lower(u.fullName())).thenComparing(User::username))
                .map(u -> new RosterStudent(u.id(), u.username(), u.fullName(),
                        parents.getOrDefault(u.id(), List.of())))
                .toList();
        return new ClassroomDetail(classroom.id(), classroom.teacherId(), classroom.name(),
                subjectViews(classroom.subjectIds(), subjectById), roster);
    }

    @Transactional
    public Classroom update(String teacherId, String classroomId, String name) {
        return update(teacherId, classroomId, name, null);
    }

    @Transactional
    public Classroom update(String teacherId, String classroomId, String name, List<String> subjectIds) {
        Classroom classroom = requireOwned(teacherId, classroomId);
        boolean rename = name != null;
        boolean reassignSubjects = subjectIds != null;
        if (!rename && !reassignSubjects) {
            throw new ClassroomException(INVALID, "Classroom name or subjects required");
        }
        if (rename && name.isBlank()) {
            throw new ClassroomException(INVALID, "Classroom name is required");
        }
        String nextName = rename ? name.strip() : classroom.name();
        List<String> nextSubjects = reassignSubjects ? validateSubjects(subjectIds) : classroom.subjectIds();
        if (reassignSubjects) {
            pruneUnlocks(classroom.id(), nextSubjects);
        }
        return classrooms.save(new Classroom(classroom.id(), classroom.teacherId(), nextName, nextSubjects));
    }

    @Transactional
    public void delete(String teacherId, String classroomId) {
        Classroom classroom = requireOwned(teacherId, classroomId);
        enrollments.deleteByClassroomId(classroom.id());
        taskUnlocks.deleteByClassroomId(classroom.id());
        classrooms.delete(classroom);
    }

    @Transactional
    public User createStudent(String teacherId, String classroomId, CreateStudentRequest request) {
        Classroom classroom = requireOwned(teacherId, classroomId);
        User student = people.createStudent(teacherId, request);
        enrollStudent(classroom.id(), student.id());
        return student;
    }

    public Enrollment enroll(String teacherId, String classroomId, String studentId) {
        Classroom classroom = requireOwned(teacherId, classroomId);
        if (studentId == null || studentId.isBlank()) {
            throw new ClassroomException(INVALID, "Student ID is required");
        }
        people.requireStudent(studentId);
        return enrollStudent(classroom.id(), studentId);
    }

    public void unenroll(String teacherId, String classroomId, String studentId) {
        Classroom classroom = requireOwned(teacherId, classroomId);
        if (studentId == null || studentId.isBlank()) {
            throw new ClassroomException(INVALID, "Student ID is required");
        }
        long removed = enrollments.deleteByClassroomIdAndStudentId(classroom.id(), studentId.strip());
        if (removed == 0) {
            throw new ClassroomException(NOT_FOUND, "Student is not enrolled in this classroom");
        }
    }

    public List<User> students(String teacherId, String classroomId) {
        requireOwned(teacherId, classroomId);
        var ids = enrollments.findByClassroomId(classroomId).stream().map(Enrollment::studentId).toList();
        return people.studentsByIds(ids);
    }

    public List<TeacherStudent> teacherStudents(String teacherId, String query) {
        people.requireTeacher(teacherId);
        List<Classroom> owned = classrooms.findByTeacherId(teacherId);
        Map<String, Classroom> ownedById = owned.stream()
                .collect(Collectors.toMap(Classroom::id, Function.identity()));
        List<Enrollment> classEnrollments = owned.isEmpty() ? List.of()
                : enrollments.findByClassroomIdIn(ownedById.keySet());
        Map<String, List<StudentClassroom>> classroomsByStudent = new HashMap<>();
        for (Enrollment enrollment : classEnrollments) {
            Classroom classroom = ownedById.get(enrollment.classroomId());
            if (classroom != null) {
                classroomsByStudent.computeIfAbsent(enrollment.studentId(), k -> new ArrayList<>())
                        .add(new StudentClassroom(classroom.id(), classroom.name()));
            }
        }
        classroomsByStudent.values().forEach(list -> list.sort(
                Comparator.comparing((StudentClassroom c) -> lower(c.name())).thenComparing(StudentClassroom::id)));

        Set<String> studentIds = new LinkedHashSet<>(classroomsByStudent.keySet());
        users.findByCreatedByAndRole(teacherId, Role.STUDENT).forEach(user -> studentIds.add(user.id()));
        if (studentIds.isEmpty()) return List.of();

        Map<String, User> studentsById = users.findAllById(studentIds).stream()
                .filter(user -> user.role() == Role.STUDENT)
                .collect(Collectors.toMap(User::id, Function.identity()));
        Map<String, List<ParentView>> parents = parentsByStudent(studentsById.keySet());
        String needle = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        return studentsById.values().stream()
                .filter(user -> needle.isEmpty()
                        || lower(user.username()).contains(needle)
                        || lower(user.fullName()).contains(needle))
                .sorted(Comparator.comparing((User u) -> lower(u.fullName()))
                        .thenComparing(u -> lower(u.username())))
                .map(u -> new TeacherStudent(u.id(), u.username(), u.fullName(), u.createdAt(),
                        classroomsByStudent.getOrDefault(u.id(), List.of()),
                        parents.getOrDefault(u.id(), List.of())))
                .toList();
    }

    private Map<String, List<ParentView>> parentsByStudent(Collection<String> studentIds) {
        if (studentIds.isEmpty()) return Map.of();
        List<ParentLink> studentLinks = links.findByStudentIdIn(studentIds);
        if (studentLinks.isEmpty()) return Map.of();
        Set<String> parentIds = studentLinks.stream().map(ParentLink::parentId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<String, User> parentsById = users.findAllById(parentIds).stream()
                .collect(Collectors.toMap(User::id, Function.identity()));
        Map<String, ParentContact> contactsByParent = contacts.findByParentIdIn(parentIds).stream()
                .collect(Collectors.toMap(ParentContact::parentId, Function.identity(), (a, b) -> a));
        Map<String, List<ParentView>> result = new HashMap<>();
        for (ParentLink link : studentLinks) {
            User parent = parentsById.get(link.parentId());
            ParentContact contact = contactsByParent.get(link.parentId());
            ParentView view = new ParentView(link.parentId(),
                    parent != null ? parent.fullName() : "Parent",
                    contact != null ? contact.phone() : null,
                    contact != null ? contact.email() : null);
            result.computeIfAbsent(link.studentId(), k -> new ArrayList<>()).add(view);
        }
        result.values().forEach(list -> list.sort(
                Comparator.comparing((ParentView p) -> lower(p.fullName())).thenComparing(ParentView::id)));
        return result;
    }

    private List<String> validateSubjects(Collection<String> subjectIds) {
        if (subjectIds == null) return List.of();
        List<String> normalized = subjectIds.stream()
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
        if (normalized.isEmpty()) return List.of();
        Set<String> found = subjects.findAllById(normalized).stream()
                .map(Subject::id)
                .collect(Collectors.toSet());
        for (String subjectId : normalized) {
            if (!found.contains(subjectId)) {
                throw new ClassroomException(INVALID, "Subject not found: " + subjectId);
            }
        }
        return normalized;
    }

    private Map<String, Subject> subjectsById(Collection<String> subjectIds) {
        List<String> ids = subjectIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return Map.of();
        return subjects.findAllById(ids).stream()
                .collect(Collectors.toMap(Subject::id, Function.identity()));
    }

    private static List<SubjectView> subjectViews(List<String> subjectIds, Map<String, Subject> subjectById) {
        return subjectIds.stream()
                .map(subjectById::get)
                .filter(Objects::nonNull)
                .map(subject -> new SubjectView(subject.id(), subject.name(), subject.description()))
                .toList();
    }

    private void pruneUnlocks(String classroomId, List<String> subjectIds) {
        List<TaskUnlock> unlocks = taskUnlocks.findByClassroomId(classroomId);
        if (unlocks.isEmpty()) return;
        Set<String> taskIds = unlocks.stream().map(TaskUnlock::taskId).collect(Collectors.toSet());
        Set<String> stillAssigned = tasks.findAllById(taskIds).stream()
                .filter(task -> subjectIds.contains(task.subjectId()))
                .map(PracticeTask::id)
                .collect(Collectors.toSet());
        List<TaskUnlock> stale = unlocks.stream()
                .filter(unlock -> !stillAssigned.contains(unlock.taskId()))
                .toList();
        if (!stale.isEmpty()) taskUnlocks.deleteAll(stale);
    }

    private Enrollment enrollStudent(String classroomId, String studentId) {
        if (enrollments.existsByClassroomIdAndStudentId(classroomId, studentId)) {
            throw new ClassroomException(CONFLICT, "Student is already enrolled");
        }
        try {
            return enrollments.insert(new Enrollment(id(), classroomId, studentId));
        } catch (DuplicateKeyException e) {
            throw new ClassroomException(CONFLICT, "Student is already enrolled");
        }
    }

    private Classroom requireOwned(String teacherId, String classroomId) {
        if (teacherId == null || teacherId.isBlank()) {
            throw new ClassroomException(INVALID, "Teacher ID is required");
        }
        people.requireTeacher(teacherId);
        Classroom classroom = requireClassroom(classroomId);
        if (!classroom.teacherId().equals(teacherId)) {
            throw new ClassroomException(FORBIDDEN, "Classroom does not belong to this teacher");
        }
        return classroom;
    }

    private Classroom requireClassroom(String id) {
        if (id == null || id.isBlank()) throw new ClassroomException(INVALID, "Classroom ID is required");
        return classrooms.findById(id).orElseThrow(() -> new ClassroomException(NOT_FOUND, "Classroom not found"));
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }

    private static String id() {
        return UUID.randomUUID().toString();
    }
}
