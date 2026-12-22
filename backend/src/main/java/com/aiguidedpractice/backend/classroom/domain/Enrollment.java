package com.aiguidedpractice.backend.classroom.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("enrollments")
@CompoundIndex(name = "classroom_student_unique", def = "{'classroomId': 1, 'studentId': 1}", unique = true)
public record Enrollment(@Id String id, String classroomId, String studentId) {
}