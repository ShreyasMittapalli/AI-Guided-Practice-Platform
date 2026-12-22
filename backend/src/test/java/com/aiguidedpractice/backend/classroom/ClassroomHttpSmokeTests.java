package com.aiguidedpractice.backend.classroom;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.domain.User;
import com.aiguidedpractice.backend.people.repo.UserRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClassroomHttpSmokeTests {
    private static final String DATABASE = "practice_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String BASE = "/api/v1/classrooms";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () ->
                "mongodb://localhost:27018/" + DATABASE + "?replicaSet=rs0&directConnection=true");
    }

    @Autowired TestRestTemplate http;
    @Autowired UserRepository users;

    @AfterAll
    static void cleanup(@Autowired MongoTemplate mongo) {
        if (!DATABASE.startsWith("practice_test_")) throw new IllegalStateException("Unexpected database");
        mongo.getMongoDatabaseFactory().getMongoDatabase().drop();
    }

    @Test
    void exercisesAllClassroomEndpoints() {
        users.insert(new User("smoke-teacher", "smoke.teacher", "Test Teacher", Role.TEACHER, null, Instant.now()));
        var classroom = http.postForEntity(BASE, Map.of("teacherId", "smoke-teacher", "name", "Grade 7 Math"), Map.class);
        assertThat(classroom.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String classroomId = (String) classroom.getBody().get("id");

        var student = http.postForEntity(BASE + "/" + classroomId + "/students", Map.of(
                "username", "smoke.student", "fullName", "Test Student",
                "parents", List.of(Map.of("fullName", "Test Parent", "phone", "+12025550199"))), Map.class);
        assertThat(student.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String studentId = (String) student.getBody().get("id");

        var roster = http.getForEntity(BASE + "/" + classroomId + "/students", Map[].class);
        assertThat(roster.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(roster.getBody()).hasSize(1);
        assertThat(roster.getBody()[0].get("id")).isEqualTo(studentId);

        var second = http.postForEntity(BASE, Map.of("teacherId", "smoke-teacher", "name", "Grade 7 Science"), Map.class);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String secondId = (String) second.getBody().get("id");
        var enrollment = http.postForEntity(BASE + "/" + secondId + "/enrollments", Map.of("studentId", studentId), Map.class);
        assertThat(enrollment.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var duplicate = http.postForEntity(BASE + "/" + secondId + "/enrollments", Map.of("studentId", studentId), Map.class);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        System.out.println("HTTP RESULTS: create classroom 201, create student 201, roster 200, enrollment 201, duplicate 409");
    }
}