package com.aiguidedpractice.backend.people.api;

import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.learning.domain.TaskAttempt;
import com.aiguidedpractice.backend.learning.repo.SubjectRepository;
import com.aiguidedpractice.backend.learning.repo.TaskAttemptRepository;
import com.aiguidedpractice.backend.learning.service.StudentPracticeService;
import com.aiguidedpractice.backend.people.domain.ParentLink;
import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.repo.ParentLinkRepository;
import com.aiguidedpractice.backend.people.repo.UserRepository;
import com.aiguidedpractice.backend.people.service.PeopleService;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/me/children")
@Transactional(readOnly = true)
public class ParentController {
    private final ParentLinkRepository links;
    private final PeopleService people;
    private final UserRepository users;
    private final EnrollmentRepository enrollments;
    private final ClassroomRepository classrooms;
    private final SubjectRepository subjects;
    private final TaskAttemptRepository attempts;
    private final StudentPracticeService practice;

    public ParentController(ParentLinkRepository links, PeopleService people, UserRepository users,
                            EnrollmentRepository enrollments, ClassroomRepository classrooms,
                            SubjectRepository subjects, TaskAttemptRepository attempts,
                            StudentPracticeService practice) {
        this.links = links;
        this.people = people;
        this.users = users;
        this.enrollments = enrollments;
        this.classrooms = classrooms;
        this.subjects = subjects;
        this.attempts = attempts;
        this.practice = practice;
    }

    public record Room(String id, String name, List<String> subjects) {}
    public record Child(String id, String fullName, String username, List<Room> classrooms,
                        int attempts, Integer accuracyPercent, Instant lastAttemptAt, String lastTaskTitle) {}

    @GetMapping
    public List<Child> children(@AuthenticationPrincipal Jwt jwt) {
        var ids = links.findByParentId(jwt.getSubject()).stream().map(ParentLink::studentId).distinct().toList();
        if (ids.isEmpty()) return List.of();
        var members = enrollments.findByStudentIdIn(ids);
        var rooms = classrooms.findAllById(members.stream().map(Enrollment::classroomId).distinct().toList());
        var names = subjects.findAllById(rooms.stream().flatMap(r -> r.subjectIds().stream()).distinct().toList())
                .stream().collect(Collectors.toMap(s -> s.id(), s -> s.name()));
        var byRoom = rooms.stream().collect(Collectors.toMap(Classroom::id,
                r -> new Room(r.id(), r.name(), r.subjectIds().stream().map(names::get)
                        .filter(Objects::nonNull).sorted().toList())));
        var byChild = members.stream().collect(Collectors.groupingBy(Enrollment::studentId));
        var records = attempts.summariesFor(ids).stream().collect(Collectors.groupingBy(TaskAttempt::studentId));
        return people.studentsByIds(ids).stream().map(student -> {
            var assigned = byChild.getOrDefault(student.id(), List.of()).stream()
                    .map(e -> byRoom.get(e.classroomId())).filter(Objects::nonNull)
                    .sorted(Comparator.comparing(Room::name)).toList();
            var history = records.getOrDefault(student.id(), List.of());
            long answered = history.stream().mapToLong(TaskAttempt::totalQuestions).sum();
            long correct = history.stream().mapToLong(TaskAttempt::correctCount).sum();
            var latest = history.stream().filter(a -> a.completedAt() != null)
                    .max(Comparator.comparing(TaskAttempt::completedAt)).orElse(null);
            return new Child(student.id(), student.fullName(), student.username(), assigned, history.size(),
                    answered == 0 ? null : (int) Math.round(100.0 * correct / answered),
                    latest == null ? null : latest.completedAt(), latest == null ? null : latest.taskTitle());
        }).sorted(Comparator.comparing(Child::fullName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Child::id)).toList();
    }

    @GetMapping("/{id}/progress")
    public StudentPracticeService.PracticeSummary progress(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        if (!links.existsByParentIdAndStudentId(jwt.getSubject(), id)
                || users.findById(id).filter(user -> user.role() == Role.STUDENT).isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return practice.summary(id);
    }
}
