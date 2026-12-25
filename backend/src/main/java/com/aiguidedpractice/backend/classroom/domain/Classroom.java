package com.aiguidedpractice.backend.classroom.domain;

import java.util.List;
import java.util.Objects;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("classrooms")
public record Classroom(@Id String id, String teacherId, String name, List<String> subjectIds) {
    public Classroom {
        subjectIds = subjectIds == null ? List.of() : subjectIds.stream()
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(subjectId -> !subjectId.isEmpty())
                .distinct()
                .toList();
    }

    public Classroom(String id, String teacherId, String name) {
        this(id, teacherId, name, List.of());
    }
}
