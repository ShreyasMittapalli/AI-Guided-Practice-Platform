package com.aiguidedpractice.backend.classroom.service;

import java.util.List;
import java.util.UUID;
import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.people.domain.User;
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

    public ClassroomService(ClassroomRepository classrooms, EnrollmentRepository enrollments, PeopleService people) {
        this.classrooms = classrooms;
        this.enrollments = enrollments;
        this.people = people;
    }

    public Classroom create(String teacherId, String name) {
        if (teacherId == null || teacherId.isBlank() || name == null || name.isBlank()) {
            throw new ClassroomException(INVALID, "Teacher ID and classroom name are required");
        }
        people.requireTeacher(teacherId);
        return classrooms.insert(new Classroom(id(), teacherId, name.strip()));
    }

    @Transactional
    public User createStudent(String teacherId, String classroomId, CreateStudentRequest request) {
        Classroom classroom = requireOwned(teacherId, classroomId);
        User student = people.createStudent(teacherId, request);
        enrollStudent(classroom.id(), student.id());
        return student;
    }

    public Enrollment enroll(String teacherId, String classroomId, String studentId) {
        requireOwned(teacherId, classroomId);
        if (studentId == null || studentId.isBlank()) {
            throw new ClassroomException(INVALID, "Student ID is required");
        }
        people.requireStudent(studentId);
        return enrollStudent(classroomId, studentId);
    }

    public List<User> students(String teacherId, String classroomId) {
        requireOwned(teacherId, classroomId);
        var ids = enrollments.findByClassroomId(classroomId).stream().map(Enrollment::studentId).toList();
        return people.studentsByIds(ids);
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

    private static String id() {
        return UUID.randomUUID().toString();
    }
}
