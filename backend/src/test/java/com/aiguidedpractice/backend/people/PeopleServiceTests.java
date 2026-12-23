package com.aiguidedpractice.backend.people;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.aiguidedpractice.backend.auth.repo.RefreshTokenRepository;
import com.aiguidedpractice.backend.people.domain.*;
import com.aiguidedpractice.backend.people.repo.*;
import com.aiguidedpractice.backend.people.service.CreateStudentRequest;
import com.aiguidedpractice.backend.people.service.PeopleException;
import com.aiguidedpractice.backend.people.service.PeopleService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class PeopleServiceTests {
    private static final String DATABASE = "practice_test_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () ->
                "mongodb://localhost:27018/" + DATABASE + "?replicaSet=rs0&directConnection=true");
        registry.add("spring.data.mongodb.auto-index-creation", () -> "true");
    }

    @Autowired PeopleService people;
    @Autowired UserRepository users;
    @Autowired ParentContactRepository contacts;
    @Autowired ParentLinkRepository links;
    @Autowired LoginIdentityRepository identities;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired MongoTemplate mongo;

    @BeforeEach
    void setup() {
        refreshTokens.deleteAll();
        identities.deleteAll();
        links.deleteAll();
        contacts.deleteAll();
        users.deleteAll();
        users.insert(new User("teacher-1", "teacher", "Teacher One", Role.TEACHER, null, Instant.now()));
    }

    @AfterAll
    static void cleanup(@Autowired MongoTemplate mongo) {
        if (!DATABASE.startsWith("practice_test_")) throw new IllegalStateException("Unexpected database name");
        mongo.getMongoDatabaseFactory().getMongoDatabase().drop();
    }

    @Test
    void createsStudentAndReusesParentForSibling() {
        var parent = new CreateStudentRequest.ParentInput("Parent One", "+91 98000 00000", "Parent@Example.com");
        var first = people.createStudent("teacher-1",
                new CreateStudentRequest("asha", "Asha", "TempPass123!", List.of(parent)));
        var second = people.createStudent("teacher-1",
                new CreateStudentRequest("ravi", "Ravi", "TempPass123!", List.of(parent)));
        assertThat(first.role()).isEqualTo(Role.STUDENT);
        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(contacts.count()).isEqualTo(1);
        assertThat(links.count()).isEqualTo(2);
        assertThat(users.count()).isEqualTo(4);
        assertThat(contacts.findByPhone("+919800000000")).isPresent();
        assertThat(identities.findByKindAndValue(IdentityKind.PHONE, "+919800000000")).isPresent();
        assertThat(identities.findByKindAndValue(IdentityKind.EMAIL, "parent@example.com")).isPresent();
        assertThat(first.mustChangePassword()).isTrue();
        assertThat(first.passwordHash()).isNotBlank();
    }

    @Test
    void newParentWithPasswordMustChangeOnFirstLogin() {
        var parent = new CreateStudentRequest.ParentInput("Parent One", "+919800000000", null, "TempParent1!");
        people.createStudent("teacher-1",
                new CreateStudentRequest("asha", "Asha", "TempPass123!", List.of(parent)));
        String parentId = contacts.findByPhone("+919800000000").orElseThrow().parentId();
        User saved = users.findById(parentId).orElseThrow();
        assertThat(saved.role()).isEqualTo(Role.PARENT);
        assertThat(saved.passwordHash()).isNotBlank();
        assertThat(saved.mustChangePassword()).isTrue();
    }

    @Test
    void rejectsMissingParentPhone() {
        var parent = new CreateStudentRequest.ParentInput("Parent One", null, null);
        assertThatThrownBy(() -> people.createStudent("teacher-1",
                new CreateStudentRequest("asha", "Asha", "TempPass123!", List.of(parent))))
                .isInstanceOf(PeopleException.class);
        assertThat(users.count()).isEqualTo(1);
        assertThat(links.count()).isZero();
    }

    @Test
    void rejectsMissingStudentPassword() {
        var parent = new CreateStudentRequest.ParentInput("Parent One", "+919800000000", null);
        assertThatThrownBy(() -> people.createStudent("teacher-1",
                new CreateStudentRequest("asha", "Asha", " ", List.of(parent))))
                .isInstanceOf(PeopleException.class);
        assertThat(users.findByUsername("asha")).isEmpty();
        assertThat(contacts.count()).isZero();
        assertThat(links.count()).isZero();
    }

    @Test
    void rollsBackStudentWhenContactConflicts() {
        var first = new CreateStudentRequest.ParentInput("Parent One", "+919800000000", "parent@example.com");
        people.createStudent("teacher-1",
                new CreateStudentRequest("asha", "Asha", "TempPass123!", List.of(first)));
        var conflicting = new CreateStudentRequest.ParentInput("Parent Two", "+919800000001", "parent@example.com");
        assertThatThrownBy(() -> people.createStudent("teacher-1",
                new CreateStudentRequest("ravi", "Ravi", "TempPass123!", List.of(conflicting))))
                .isInstanceOf(PeopleException.class);
        assertThat(users.findByUsername("ravi")).isEmpty();
        assertThat(contacts.count()).isEqualTo(1);
        assertThat(links.count()).isEqualTo(1);
    }

    @Test
    void rejectsDuplicateUsername() {
        var parent = new CreateStudentRequest.ParentInput("Parent One", "+919800000000", null);
        people.createStudent("teacher-1",
                new CreateStudentRequest("asha", "Asha", "TempPass123!", List.of(parent)));
        assertThatThrownBy(() -> people.createStudent("teacher-1",
                new CreateStudentRequest("ASHA", "Another Asha", "TempPass123!", List.of(parent))))
                .isInstanceOf(PeopleException.class);
        assertThat(links.count()).isEqualTo(1);
    }
}
