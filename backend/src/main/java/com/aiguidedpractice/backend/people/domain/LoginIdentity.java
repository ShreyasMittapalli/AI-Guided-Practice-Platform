package com.aiguidedpractice.backend.people.domain;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("loginIdentities")
@CompoundIndex(name = "kind_value_unique", def = "{'kind': 1, 'value': 1}", unique = true)
public record LoginIdentity(@Id String id, @Indexed String userId, IdentityKind kind,
                            String value, String googleSub, Instant createdAt) {
}
