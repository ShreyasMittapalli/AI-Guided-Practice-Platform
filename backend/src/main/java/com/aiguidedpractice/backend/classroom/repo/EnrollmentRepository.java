package com.aiguidedpractice.backend.classroom.repo;

import java.util.Collection;
import java.util.List;
import com.aiguidedpractice.backend.classroom.domain.Enrollment;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface EnrollmentRepository extends MongoRepository<Enrollment, String> {
    List<Enrollment> findByClassroomId(String classroomId);
    List<Enrollment> findByClassroomIdIn(Collection<String> classroomIds);
    List<Enrollment> findByStudentIdIn(Collection<String> studentIds);
    List<Enrollment> findByStudentId(String studentId);
    boolean existsByClassroomIdAndStudentId(String classroomId, String studentId);
    long deleteByClassroomId(String classroomId);
    long deleteByClassroomIdAndStudentId(String classroomId, String studentId);
}
