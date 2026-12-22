package com.aiguidedpractice.backend.people.domain;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("parentLinks")
@CompoundIndex(name = "parent_student_unique", def = "{'parentId': 1, 'studentId': 1}", unique = true)
public record ParentLink(@Id String id, String parentId, String studentId,
                         String createdBy, Instant createdAt) {
}