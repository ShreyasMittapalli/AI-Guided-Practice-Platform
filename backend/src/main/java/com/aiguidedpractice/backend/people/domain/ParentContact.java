package com.aiguidedpractice.backend.people.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("parentContacts")
public record ParentContact(@Id String id, @Indexed(unique = true) String parentId,
                            @Indexed(unique = true) String phone,
                            @Indexed(unique = true, sparse = true) String email) {
}