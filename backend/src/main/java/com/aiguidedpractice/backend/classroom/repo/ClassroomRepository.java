package com.aiguidedpractice.backend.classroom.repo;

import java.util.List;
import com.aiguidedpractice.backend.classroom.domain.Classroom;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ClassroomRepository extends MongoRepository<Classroom, String> {
    List<Classroom> findByTeacherId(String teacherId);
    List<Classroom> findBySubjectIdsContaining(String subjectId);
}