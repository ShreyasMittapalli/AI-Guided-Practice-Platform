package com.aiguidedpractice.backend.classroom.api;

import java.util.List;
import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import com.aiguidedpractice.backend.classroom.service.ClassroomService;
import com.aiguidedpractice.backend.people.domain.User;
import com.aiguidedpractice.backend.people.service.CreateStudentRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/classrooms")
public class ClassroomController {
    private final ClassroomService classrooms;

    public ClassroomController(ClassroomService classrooms) {
        this.classrooms = classrooms;
    }

    public record CreateClassroomRequest(String name, List<String> subjectIds) {
    }

    public record UpdateClassroomRequest(String name, List<String> subjectIds) {
    }

    public record EnrollRequest(String studentId) {
    }

    @GetMapping
    public List<ClassroomService.ClassroomSummary> list(@AuthenticationPrincipal Jwt jwt) {
        return classrooms.list(jwt.getSubject());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Classroom create(@AuthenticationPrincipal Jwt jwt,
                            @RequestBody CreateClassroomRequest request) {
        return classrooms.create(jwt.getSubject(), request.name(), request.subjectIds());
    }

    @GetMapping("/{id}")
    public ClassroomService.ClassroomDetail detail(@AuthenticationPrincipal Jwt jwt,
                                                   @PathVariable String id) {
        return classrooms.detail(jwt.getSubject(), id);
    }

    @PatchMapping("/{id}")
    public Classroom update(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
                            @RequestBody UpdateClassroomRequest request) {
        return classrooms.update(jwt.getSubject(), id, request.name(), request.subjectIds());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        classrooms.delete(jwt.getSubject(), id);
    }

    @PostMapping("/{id}/students")
    @ResponseStatus(HttpStatus.CREATED)
    public User createStudent(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
                              @RequestBody CreateStudentRequest request) {
        return classrooms.createStudent(jwt.getSubject(), id, request);
    }

    @PostMapping("/{id}/enrollments")
    @ResponseStatus(HttpStatus.CREATED)
    public Enrollment enroll(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
                             @RequestBody EnrollRequest request) {
        return classrooms.enroll(jwt.getSubject(), id, request.studentId());
    }

    @GetMapping("/{id}/students")
    public List<User> students(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return classrooms.students(jwt.getSubject(), id);
    }

    @DeleteMapping("/{id}/students/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unenroll(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
                         @PathVariable String studentId) {
        classrooms.unenroll(jwt.getSubject(), id, studentId);
    }
}
