package com.aiguidedpractice.backend.people.api;

import java.util.List;
import com.aiguidedpractice.backend.classroom.service.ClassroomService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/students")
public class StudentController {
    private final ClassroomService classrooms;

    public StudentController(ClassroomService classrooms) {
        this.classrooms = classrooms;
    }

    @GetMapping
    public List<ClassroomService.TeacherStudent> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "q", required = false) String query) {
        return classrooms.teacherStudents(jwt.getSubject(), query);
    }
}
