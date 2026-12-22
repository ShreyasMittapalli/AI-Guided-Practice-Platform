package com.aiguidedpractice.backend.classroom.api;

import java.util.List;
import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import com.aiguidedpractice.backend.classroom.service.ClassroomService;
import com.aiguidedpractice.backend.people.domain.User;
import com.aiguidedpractice.backend.people.service.CreateStudentRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/classrooms")
public class ClassroomController {
    private final ClassroomService classrooms;

    public ClassroomController(ClassroomService classrooms) {
        this.classrooms = classrooms;
    }

    public record CreateClassroomRequest(String teacherId, String name) {
    }

    public record EnrollRequest(String studentId) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Classroom create(@RequestBody CreateClassroomRequest request) {
        return classrooms.create(request.teacherId(), request.name());
    }

    @PostMapping("/{id}/students")
    @ResponseStatus(HttpStatus.CREATED)
    public User createStudent(@PathVariable String id, @RequestBody CreateStudentRequest request) {
        return classrooms.createStudent(id, request);
    }

    @PostMapping("/{id}/enrollments")
    @ResponseStatus(HttpStatus.CREATED)
    public Enrollment enroll(@PathVariable String id, @RequestBody EnrollRequest request) {
        return classrooms.enroll(id, request.studentId());
    }

    @GetMapping("/{id}/students")
    public List<User> students(@PathVariable String id) {
        return classrooms.students(id);
    }
}