package com.aiguidedpractice.backend.analytics;

import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.people.repo.ParentLinkRepository;
import com.fasterxml.jackson.databind.JsonNode;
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

    public AnalyticsController(ClickHouse clickHouse, ClassroomRepository classrooms,
                               EnrollmentRepository enrollments, ParentLinkRepository links,
                               @Value("${app.analytics.enabled}") boolean enabled) {
        this.clickHouse = clickHouse;
        this.classrooms = classrooms;
        this.enrollments = enrollments;
        this.links = links;
        this.enabled = enabled;
    }

    @GetMapping("/classrooms/{id}/insights")
    public JsonNode insights(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        classrooms.findById(id).filter(c -> jwt.getSubject().equals(c.teacherId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return read(null, List.of(id));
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
        if (enabled) {
            try {
                return clickHouse.report(student, rooms);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } catch (IOException unavailable) {
                // Never surface provider errors or credentials to the caller.
            }
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Analytics temporarily unavailable");
    }
}
