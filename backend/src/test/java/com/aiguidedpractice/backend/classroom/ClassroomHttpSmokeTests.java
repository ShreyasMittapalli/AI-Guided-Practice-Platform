package com.aiguidedpractice.backend.classroom;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.aiguidedpractice.backend.people.domain.IdentityKind;
import com.aiguidedpractice.backend.people.domain.LoginIdentity;
import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.domain.User;
import com.aiguidedpractice.backend.people.repo.LoginIdentityRepository;
import com.aiguidedpractice.backend.people.repo.UserRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClassroomHttpSmokeTests {
    private static final String DATABASE = "practice_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String BASE = "/api/v1/classrooms";
    private static final String TEACHER_ID = "smoke-teacher";
    private static final String TEACHER_PHONE = "+12025550199";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () ->
                "mongodb://localhost:27018/" + DATABASE + "?replicaSet=rs0&directConnection=true");
    }

    @Autowired TestRestTemplate http;
    @Autowired UserRepository users;
    @Autowired LoginIdentityRepository identities;
    @Autowired PasswordEncoder passwordEncoder;

    @AfterAll
    static void cleanup(@Autowired MongoTemplate mongo) {
        if (!DATABASE.startsWith("practice_test_")) throw new IllegalStateException("Unexpected database");
        mongo.getMongoDatabaseFactory().getMongoDatabase().drop();
    }

    @Test
    void exercisesAllClassroomEndpoints() {
        Instant now = Instant.now();
        users.insert(new User(TEACHER_ID, "smoke.teacher", "Test Teacher", Role.TEACHER,
                passwordEncoder.encode("Password123!"), null, now));
        identities.insert(new LoginIdentity("smoke-teacher-identity", TEACHER_ID,
                IdentityKind.PHONE, TEACHER_PHONE, null, now));

        var login = http.postForEntity("/api/v1/auth/login",
                Map.of("phone", TEACHER_PHONE, "password", "Password123!", "role", "TEACHER"), Map.class);
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
        String token = (String) login.getBody().get("accessToken");

        var classroom = exchange(HttpMethod.POST, BASE, token,
                Map.of("name", "Grade 7 Math"), Map.class);
        assertThat(classroom.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String classroomId = (String) classroom.getBody().get("id");

        var student = exchange(HttpMethod.POST, BASE + "/" + classroomId + "/students", token, Map.of(
                "username", "smoke.student", "fullName", "Test Student",
                "temporaryPassword", "TempPass123!",
                "parents", List.of(Map.of("fullName", "Test Parent", "phone", "+12025550111",
                        "password", "Parent123!"))), Map.class);
        assertThat(student.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String studentId = (String) student.getBody().get("id");

        var roster = exchange(HttpMethod.GET, BASE + "/" + classroomId + "/students", token, null, Map[].class);
        assertThat(roster.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(roster.getBody()).hasSize(1);
        assertThat(roster.getBody()[0].get("id")).isEqualTo(studentId);

        var second = exchange(HttpMethod.POST, BASE, token, Map.of("name", "Grade 7 Science"), Map.class);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String secondId = (String) second.getBody().get("id");
        var enrollment = exchange(HttpMethod.POST, BASE + "/" + secondId + "/enrollments", token,
                Map.of("studentId", studentId), Map.class);
        assertThat(enrollment.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var duplicate = exchange(HttpMethod.POST, BASE + "/" + secondId + "/enrollments", token,
                Map.of("studentId", studentId), Map.class);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    private <T> ResponseEntity<T> exchange(HttpMethod method, String path, String token,
                                           Object body, Class<T> type) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        if (body != null) headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        return http.exchange(path, method, new HttpEntity<>(body, headers), type);
    }
}
