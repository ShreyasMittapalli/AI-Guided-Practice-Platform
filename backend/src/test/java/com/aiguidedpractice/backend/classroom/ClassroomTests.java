package com.aiguidedpractice.backend.classroom;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.classroom.service.ClassroomException;
import com.aiguidedpractice.backend.classroom.service.ClassroomService;
import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.domain.User;
import com.aiguidedpractice.backend.people.repo.ParentContactRepository;
import com.aiguidedpractice.backend.people.repo.ParentLinkRepository;
import com.aiguidedpractice.backend.people.repo.UserRepository;
import com.aiguidedpractice.backend.people.service.CreateStudentRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ClassroomTests {
    private static final String DATABASE = "practice_test_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () ->
                "mongodb://localhost:27018/" + DATABASE + "?replicaSet=rs0&directConnection=true");
    }

    @Autowired ClassroomService classrooms;
    @Autowired ClassroomRepository classroomRepo;
    @Autowired EnrollmentRepository enrollments;
    @Autowired UserRepository users;
    @Autowired ParentContactRepository contacts;
    @Autowired ParentLinkRepository links;
    @Autowired MongoTemplate mongo;
    @Autowired MockMvc mvc;

    @BeforeEach
    void setup() {
        enrollments.deleteAll();
        classroomRepo.deleteAll();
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

    private CreateStudentRequest student(String username) {
        return new CreateStudentRequest(username, "Student " + username,
                List.of(new CreateStudentRequest.ParentInput("Parent", "+919800000000", null)));
    }

    @Test
    void createsClassroomAndListsNewStudent() {
        var classroom = classrooms.create("teacher-1", "  Grade 7  ");
        var student = classrooms.createStudent(classroom.id(), student("asha"));
        assertThat(classroom.name()).isEqualTo("Grade 7");
        assertThat(classrooms.students(classroom.id())).extracting(User::id).containsExactly(student.id());
        assertThat(links.count()).isEqualTo(1);
    }

    @Test
    void enrollsExistingStudentAndRejectsDuplicate() {
        var first = classrooms.create("teacher-1", "Grade 7");
        var second = classrooms.create("teacher-1", "Grade 8");
        var student = classrooms.createStudent(first.id(), student("asha"));
        classrooms.enroll(second.id(), student.id());
        assertThat(classrooms.students(second.id())).extracting(User::id).containsExactly(student.id());
        assertThatThrownBy(() -> classrooms.enroll(second.id(), student.id()))
                .isInstanceOfSatisfying(ClassroomException.class,
                        e -> assertThat(e.kind()).isEqualTo(ClassroomException.Kind.CONFLICT));
    }

    @Test
    void rejectsMissingClassroomBeforeCreatingStudent() {
        assertThatThrownBy(() -> classrooms.createStudent("missing", student("asha")))
                .isInstanceOf(ClassroomException.class);
        assertThat(users.count()).isEqualTo(1);
        assertThat(enrollments.count()).isZero();
    }

    @Test
    void exposesClassroomEndpoints() throws Exception {
        mvc.perform(post("/api/v1/classrooms").contentType(APPLICATION_JSON)
                        .content("{\"teacherId\":\"teacher-1\",\"name\":\"Grade 7\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Grade 7"));
        var classroom = classroomRepo.findAll().get(0);
        mvc.perform(post("/api/v1/classrooms/{id}/students", classroom.id()).contentType(APPLICATION_JSON)
                        .content("{\"username\":\"asha\",\"fullName\":\"Asha\",\"parents\":[{\"fullName\":\"Parent\",\"phone\":\"+919800000000\"}]}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("STUDENT"));
        mvc.perform(get("/api/v1/classrooms/{id}/students", classroom.id()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].username").value("asha"));
        mvc.perform(get("/api/v1/classrooms/missing/students")).andExpect(status().isNotFound());
    }
}