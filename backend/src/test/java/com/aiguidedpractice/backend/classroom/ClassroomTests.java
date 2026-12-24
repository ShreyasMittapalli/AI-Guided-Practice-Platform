package com.aiguidedpractice.backend.classroom;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.aiguidedpractice.backend.auth.api.LoginRequest;
import com.aiguidedpractice.backend.auth.api.StudentLoginRequest;
import com.aiguidedpractice.backend.auth.repo.RefreshTokenRepository;
import com.aiguidedpractice.backend.auth.service.AuthService;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.classroom.service.ClassroomException;
import com.aiguidedpractice.backend.classroom.service.ClassroomService;
import com.aiguidedpractice.backend.people.domain.IdentityKind;
import com.aiguidedpractice.backend.people.domain.LoginIdentity;
import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.domain.User;
import com.aiguidedpractice.backend.people.repo.LoginIdentityRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ClassroomTests {
    private static final String DATABASE = "practice_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String TEACHER_PHONE = "+12025550100";
    private static final String TEACHER_ID = "teacher-1";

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
    @Autowired LoginIdentityRepository identities;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired AuthService auth;
    @Autowired MongoTemplate mongo;
    @Autowired MockMvc mvc;

    @BeforeEach
    void setup() {
        refreshTokens.deleteAll();
        identities.deleteAll();
        enrollments.deleteAll();
        classroomRepo.deleteAll();
        links.deleteAll();
        contacts.deleteAll();
        users.deleteAll();
        Instant now = Instant.now();
        users.insert(new User(TEACHER_ID, "teacher", "Teacher One", Role.TEACHER,
                passwordEncoder.encode("Password123!"), null, now));
        identities.insert(new LoginIdentity("identity-teacher-1", TEACHER_ID,
                IdentityKind.PHONE, TEACHER_PHONE, null, now));
    }

    @AfterAll
    static void cleanup(@Autowired MongoTemplate mongo) {
        if (!DATABASE.startsWith("practice_test_")) throw new IllegalStateException("Unexpected database name");
        mongo.getMongoDatabaseFactory().getMongoDatabase().drop();
    }

    private CreateStudentRequest student(String username) {
        return new CreateStudentRequest(username, "Student " + username, "TempPass123!",
                List.of(new CreateStudentRequest.ParentInput("Parent", "+919800000000", null)));
    }

    private String teacherToken() {
        return auth.login(new LoginRequest(TEACHER_PHONE, "Password123!", Role.TEACHER))
                .response().accessToken();
    }

    private String otherTeacherToken() {
        Instant now = Instant.now();
        users.insert(new User("teacher-2", "teacher2", "Teacher Two", Role.TEACHER,
                passwordEncoder.encode("Password123!"), null, now));
        identities.insert(new LoginIdentity("identity-teacher-2", "teacher-2",
                IdentityKind.PHONE, "+12025550101", null, now));
        return auth.login(new LoginRequest("+12025550101", "Password123!", Role.TEACHER))
                .response().accessToken();
    }

    private String createStudentJson(String username) {
        return "{\"username\":\"" + username + "\",\"fullName\":\"Asha Rao\","
                + "\"temporaryPassword\":\"TempPass123!\",\"parents\":[{"
                + "\"fullName\":\"Anita Rao\",\"phone\":\"+919800000000\","
                + "\"email\":\"anita.rao@example.com\",\"password\":\"Parent123!\"}]}";
    }

    @Test
    void createsClassroomAndListsNewStudent() {
        var classroom = classrooms.create(TEACHER_ID, "  Grade 7  ");
        var student = classrooms.createStudent(TEACHER_ID, classroom.id(), student("asha"));
        assertThat(classroom.name()).isEqualTo("Grade 7");
        assertThat(classrooms.students(TEACHER_ID, classroom.id()))
                .extracting(User::id).containsExactly(student.id());
        assertThat(links.count()).isEqualTo(1);
    }

    @Test
    void enrollsExistingStudentAndRejectsDuplicate() {
        var first = classrooms.create(TEACHER_ID, "Grade 7");
        var second = classrooms.create(TEACHER_ID, "Grade 8");
        var student = classrooms.createStudent(TEACHER_ID, first.id(), student("asha"));
        classrooms.enroll(TEACHER_ID, second.id(), student.id());
        assertThat(classrooms.students(TEACHER_ID, second.id()))
                .extracting(User::id).containsExactly(student.id());
        assertThatThrownBy(() -> classrooms.enroll(TEACHER_ID, second.id(), student.id()))
                .isInstanceOfSatisfying(ClassroomException.class,
                        e -> assertThat(e.kind()).isEqualTo(ClassroomException.Kind.CONFLICT));
    }

    @Test
    void rejectsMissingClassroomBeforeCreatingStudent() {
        assertThatThrownBy(() -> classrooms.createStudent(TEACHER_ID, "missing", student("asha")))
                .isInstanceOf(ClassroomException.class);
        assertThat(users.count()).isEqualTo(1);
        assertThat(enrollments.count()).isZero();
    }

    @Test
    void forbidsAnotherTeacherFromManagingClassroom() {
        var classroom = classrooms.create(TEACHER_ID, "Grade 7");
        users.insert(new User("teacher-2", "teacher2", "Teacher Two", Role.TEACHER, null, Instant.now()));
        assertThatThrownBy(() -> classrooms.students("teacher-2", classroom.id()))
                .isInstanceOfSatisfying(ClassroomException.class,
                        e -> assertThat(e.kind()).isEqualTo(ClassroomException.Kind.FORBIDDEN));
        assertThatThrownBy(() -> classrooms.enroll("teacher-2", classroom.id(), "missing"))
                .isInstanceOfSatisfying(ClassroomException.class,
                        e -> assertThat(e.kind()).isEqualTo(ClassroomException.Kind.FORBIDDEN));
    }

    @Test
    void exposesClassroomEndpoints() throws Exception {
        String bearer = "Bearer " + teacherToken();
        mvc.perform(post("/api/v1/classrooms").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Grade 7"))
                .andExpect(jsonPath("$.teacherId").value(TEACHER_ID));
        var classroom = classroomRepo.findAll().get(0);
        mvc.perform(post("/api/v1/classrooms/{id}/students", classroom.id())
                        .header("Authorization", bearer).contentType(APPLICATION_JSON)
                        .content("{\"username\":\"asha\",\"fullName\":\"Asha\",\"temporaryPassword\":\"TempPass123!\",\"parents\":[{\"fullName\":\"Parent\",\"phone\":\"+919800000000\"}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("STUDENT"));
        mvc.perform(get("/api/v1/classrooms/{id}/students", classroom.id())
                        .header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").value("asha"));
        mvc.perform(get("/api/v1/classrooms/missing/students").header("Authorization", bearer))
                .andExpect(status().isNotFound());
    }

    @Test
    void listsUpdatesDetailsAndDeletesClassrooms() throws Exception {
        String bearer = "Bearer " + teacherToken();
        mvc.perform(post("/api/v1/classrooms").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Grade 7\"}"))
                .andExpect(status().isCreated());
        var classroom = classroomRepo.findAll().get(0);

        mvc.perform(get("/api/v1/classrooms").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(classroom.id()))
                .andExpect(jsonPath("$[0].name").value("Grade 7"))
                .andExpect(jsonPath("$[0].studentCount").value(0));

        mvc.perform(get("/api/v1/classrooms/{id}", classroom.id()).header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(classroom.id()))
                .andExpect(jsonPath("$.students", hasSize(0)));

        mvc.perform(patch("/api/v1/classrooms/{id}", classroom.id())
                        .header("Authorization", bearer).contentType(APPLICATION_JSON)
                        .content("{\"name\":\"  Grade 7 Advanced  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Grade 7 Advanced"));

        mvc.perform(patch("/api/v1/classrooms/{id}", classroom.id())
                        .header("Authorization", bearer).contentType(APPLICATION_JSON)
                        .content("{\"name\":\"  \"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(delete("/api/v1/classrooms/{id}", classroom.id())
                        .header("Authorization", bearer))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/classrooms/{id}", classroom.id())
                        .header("Authorization", bearer))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/classrooms/{id}", classroom.id())
                        .header("Authorization", bearer))
                .andExpect(status().isNotFound());
    }

    @Test
    void returnsRosterWithParentsAndSearchesTeacherStudents() throws Exception {
        String bearer = "Bearer " + teacherToken();
        mvc.perform(post("/api/v1/classrooms").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Grade 7\"}"))
                .andExpect(status().isCreated());
        var classroom = classroomRepo.findAll().get(0);
        mvc.perform(post("/api/v1/classrooms/{id}/students", classroom.id())
                        .header("Authorization", bearer).contentType(APPLICATION_JSON)
                        .content(createStudentJson("asha")))
                .andExpect(status().isCreated());
        var student = users.findByUsername("asha").orElseThrow();

        mvc.perform(get("/api/v1/classrooms").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].studentCount").value(1));
        mvc.perform(get("/api/v1/classrooms/{id}", classroom.id())
                        .header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students", hasSize(1)))
                .andExpect(jsonPath("$.students[0].id").value(student.id()))
                .andExpect(jsonPath("$.students[0].username").value("asha"))
                .andExpect(jsonPath("$.students[0].parents[0].fullName").value("Anita Rao"))
                .andExpect(jsonPath("$.students[0].parents[0].phone").value("+919800000000"))
                .andExpect(jsonPath("$.students[0].parents[0].email").value("anita.rao@example.com"));

        mvc.perform(get("/api/v1/students").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(student.id()))
                .andExpect(jsonPath("$[0].username").value("asha"))
                .andExpect(jsonPath("$[0].classrooms[0].id").value(classroom.id()))
                .andExpect(jsonPath("$[0].classrooms[0].name").value("Grade 7"))
                .andExpect(jsonPath("$[0].parents[0].fullName").value("Anita Rao"))
                .andExpect(jsonPath("$[0].parents[0].phone").value("+919800000000"));

        mvc.perform(get("/api/v1/students").param("q", "ASH").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/students").param("q", "missing").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(delete("/api/v1/classrooms/{id}/students/{studentId}",
                        classroom.id(), student.id()).header("Authorization", bearer))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/classrooms/{id}/students/{studentId}",
                        classroom.id(), student.id()).header("Authorization", bearer))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/classrooms/{id}", classroom.id())
                        .header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students", hasSize(0)));
        mvc.perform(get("/api/v1/students").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].classrooms", hasSize(0)));
    }

    @Test
    void scopesRosterEndpointsToOwningTeacherAndRole() throws Exception {
        String bearer = "Bearer " + teacherToken();
        var classroom = classrooms.create(TEACHER_ID, "Grade 7");
        var student = classrooms.createStudent(TEACHER_ID, classroom.id(), student("asha"));
        String otherBearer = "Bearer " + otherTeacherToken();

        mvc.perform(get("/api/v1/classrooms").header("Authorization", otherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/classrooms/{id}", classroom.id())
                        .header("Authorization", otherBearer))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/classrooms/{id}", classroom.id())
                        .header("Authorization", otherBearer).contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Taken over\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/classrooms/{id}", classroom.id())
                        .header("Authorization", otherBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classrooms/{id}/students", classroom.id())
                        .header("Authorization", otherBearer))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/classrooms/{id}/students/{studentId}",
                        classroom.id(), student.id()).header("Authorization", otherBearer))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/classrooms/{id}/students", classroom.id())
                        .header("Authorization", otherBearer).contentType(APPLICATION_JSON)
                        .content(createStudentJson("intruder")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/classrooms/{id}/enrollments", classroom.id())
                        .header("Authorization", otherBearer).contentType(APPLICATION_JSON)
                        .content("{\"studentId\":\"" + student.id() + "\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/students").header("Authorization", otherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(get("/api/v1/students"))
                .andExpect(status().isUnauthorized());
        String studentToken = auth.loginStudent(new StudentLoginRequest("asha", "TempPass123!"))
                .response().accessToken();
        mvc.perform(get("/api/v1/students").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classrooms").header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classrooms").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void classroomEndpointsRequireTeacherToken() throws Exception {
        mvc.perform(post("/api/v1/classrooms").contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\"}"))
                .andExpect(status().isUnauthorized());
    }
}
