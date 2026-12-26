package com.aiguidedpractice.backend.analytics;

import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.people.repo.ParentLinkRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.aiguidedpractice.backend.learning.repo.PracticeTaskRepository;
import java.util.ArrayList;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
public class AnalyticsController {
    private final ClickHouse clickHouse;
    private final ClassroomRepository classrooms;
    private final EnrollmentRepository enrollments;
    private final ParentLinkRepository links;
    private final boolean enabled;
    private final PracticeTaskRepository tasks;

    public AnalyticsController(ClickHouse clickHouse, ClassroomRepository classrooms,
                               EnrollmentRepository enrollments, ParentLinkRepository links,
                               PracticeTaskRepository tasks,
                               @Value("${app.analytics.enabled}") boolean enabled) {
        this.clickHouse = clickHouse;
        this.classrooms = classrooms;
        this.enrollments = enrollments;
        this.links = links;
        this.enabled = enabled;
        this.tasks = tasks;
    }

    @GetMapping("/classrooms/{id}/insights")
    public JsonNode insights(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        classrooms.findById(id).filter(c -> jwt.getSubject().equals(c.teacherId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return read(null, List.of(id));
    }

    public record QuestionLabel(String id, String prompt) {}
    public record TaskLabel(String id, String title, List<QuestionLabel> questions) {}
    public record Dashboard(List<JsonNode> rows, List<TaskLabel> tasks) {}

    @GetMapping("/classrooms/{id}/dashboard")
    public Dashboard dashboard(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
                               @RequestParam(required = false) String studentId) {
        classrooms.findById(id).filter(c -> jwt.getSubject().equals(c.teacherId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var enrolled = enrollments.findByClassroomId(id).stream().map(Enrollment::studentId)
                .collect(Collectors.toSet());
        if (studentId != null && !enrolled.contains(studentId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var rows = new ArrayList<JsonNode>();
        for (var row : read(studentId, List.of(id), studentId == null)) {
            if (!"student".equals(row.path("scope").asText())
                    || enrolled.contains(row.path("studentId").asText())) rows.add(row);
        }
        var ids = rows.stream().filter(r -> "question".equals(r.path("scope").asText()))
                .map(r -> r.path("taskId").asText()).collect(Collectors.toSet());
        var labels = tasks.findAllById(ids).stream()
                .filter(t -> t.published() || jwt.getSubject().equals(t.createdBy()))
                .map(t -> new TaskLabel(t.id(), t.title(), t.questions().stream()
                        .map(q -> new QuestionLabel(q.id(), q.prompt())).toList())).toList();
        return new Dashboard(rows, labels);
    }

    @GetMapping("/students/{id}/progress")
    public JsonNode progress(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        String actor = jwt.getSubject();
        String role = jwt.getClaimAsString("role");
        if ("STUDENT".equals(role) && actor.equals(id)) return read(id, List.of());
        if ("PARENT".equals(role) && links.findByStudentIdIn(List.of(id)).stream()
                .anyMatch(link -> actor.equals(link.parentId()))) return read(id, List.of());
        if ("TEACHER".equals(role)) {
            var owned = classrooms.findByTeacherId(actor).stream().map(Classroom::id).collect(Collectors.toSet());
            var shared = enrollments.findByStudentId(id).stream().map(Enrollment::classroomId)
                    .filter(owned::contains).toList();
            if (!shared.isEmpty()) return read(id, shared);
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private JsonNode read(String student, List<String> rooms) {
        return read(student, rooms, false);
    }

    private JsonNode read(String student, List<String> rooms, boolean roster) {
        if (enabled) {
            try {
                return clickHouse.report(student, rooms, roster);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (IOException unavailable) {
                // Never surface provider errors or credentials to the caller.
            }
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Analytics temporarily unavailable");
    }
}
