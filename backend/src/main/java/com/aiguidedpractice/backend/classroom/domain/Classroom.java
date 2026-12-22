package com.aiguidedpractice.backend.classroom.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("classrooms")
public record Classroom(@Id String id, String teacherId, String name) {
}