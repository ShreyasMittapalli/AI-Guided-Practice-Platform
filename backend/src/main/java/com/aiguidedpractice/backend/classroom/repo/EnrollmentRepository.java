package com.aiguidedpractice.backend.classroom.repo;

import java.util.List;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface EnrollmentRepository extends MongoRepository<Enrollment, String> {
    List<Enrollment> findByClassroomId(String classroomId);
    boolean existsByClassroomIdAndStudentId(String classroomId, String studentId);
}