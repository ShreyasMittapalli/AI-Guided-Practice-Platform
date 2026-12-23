package com.aiguidedpractice.backend.auth;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.aiguidedpractice.backend.auth.repo.RefreshTokenRepository;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.people.domain.IdentityKind;
import com.aiguidedpractice.backend.people.domain.LoginIdentity;
import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.domain.User;
import com.aiguidedpractice.backend.people.repo.LoginIdentityRepository;
import com.aiguidedpractice.backend.people.repo.ParentContactRepository;
import com.aiguidedpractice.backend.people.repo.ParentLinkRepository;
import com.aiguidedpractice.backend.people.repo.UserRepository;
import com.aiguidedpractice.backend.people.service.CreateStudentRequest;
import com.aiguidedpractice.backend.people.service.PeopleService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AuthHttpTests {
    private static final String DATABASE = "practice_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String TEACHER_ID = "auth-teacher-1";
    private static final String TEACHER_PHONE = "+12025550101";
    private static final String TEACHER_PASSWORD = "TeacherPass1!";
    private static final String PARENT_ID = "auth-parent-1";
    private static final String PARENT_PHONE = "+12025550102";
    private static final String PARENT_PASSWORD = "ParentPass1!";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () ->
                "mongodb://localhost:27018/" + DATABASE + "?replicaSet=rs0&directConnection=true");
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired LoginIdentityRepository identities;
    @Autowired ParentContactRepository contacts;
    @Autowired ParentLinkRepository links;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired EnrollmentRepository enrollments;
    @Autowired ClassroomRepository classrooms;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired PeopleService people;
    @Autowired MongoTemplate mongo;

    @BeforeEach
    void setup() {
        refreshTokens.deleteAll();
        identities.deleteAll();
        enrollments.deleteAll();
        classrooms.deleteAll();
        links.deleteAll();
        contacts.deleteAll();
        users.deleteAll();

        Instant now = Instant.now();
        users.insert(new User(TEACHER_ID, "teacher.one", "Teacher One", Role.TEACHER,
                passwordEncoder.encode(TEACHER_PASSWORD), null, now));
        identities.insert(new LoginIdentity("id-teacher", TEACHER_ID,
                IdentityKind.PHONE, TEACHER_PHONE, null, now));
        users.insert(new User(PARENT_ID, "parent.one", "Parent One", Role.PARENT,
                passwordEncoder.encode(PARENT_PASSWORD), TEACHER_ID, now));
        identities.insert(new LoginIdentity("id-parent", PARENT_ID,
                IdentityKind.PHONE, PARENT_PHONE, null, now));
    }

    @AfterAll
    static void cleanup(@Autowired MongoTemplate mongo) {
        if (!DATABASE.startsWith("practice_test_")) throw new IllegalStateException("Unexpected database name");
        mongo.getMongoDatabaseFactory().getMongoDatabase().drop();
    }

    private MvcResult login(String phone, String password, Role role) throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of(
                                "phone", phone, "password", password, "role", role.name()))))
                .andReturn();
    }

    private String token(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).path("accessToken").asText();
    }

    private String refreshCookie(MvcResult result) {
        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("refresh_token=").contains("HttpOnly").contains("SameSite=Strict");
        String value = setCookie.substring("refresh_token=".length());
        return value.substring(0, value.indexOf(';'));
    }

    @Test
    void teacherLogsInWithNormalizedPhoneAndGetsJwt() throws Exception {
        MvcResult login = login("+1 (202) 555-0101", TEACHER_PASSWORD, Role.TEACHER);
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        var body = json.readTree(login.getResponse().getContentAsString());
        assertThat(body.path("accessToken").asText()).isNotBlank();
        assertThat(body.path("tokenType").asText()).isEqualTo("Bearer");
        assertThat(body.path("user").path("role").asText()).isEqualTo("TEACHER");
        assertThat(body.path("user").path("username").asText()).isEqualTo("teacher.one");
        refreshCookie(login);

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TEACHER_ID))
                .andExpect(jsonPath("$.role").value("TEACHER"));
    }

    @Test
    void parentLogsInButCannotUseTeacherEndpoints() throws Exception {
        MvcResult login = login(PARENT_PHONE, PARENT_PASSWORD, Role.PARENT);
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        String token = token(login);

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PARENT"));
        mvc.perform(post("/api/v1/classrooms").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unregisteredPhoneIsRefused() throws Exception {
        MvcResult result = login("+12025550999", TEACHER_PASSWORD, Role.TEACHER);
        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(result.getResponse().getContentAsString()).contains("Invalid phone number or password");
    }

    @Test
    void wrongPasswordAndRoleMismatchAreRefused() throws Exception {
        assertThat(login(TEACHER_PHONE, "wrong-password", Role.TEACHER).getResponse().getStatus()).isEqualTo(401);
        assertThat(login(TEACHER_PHONE, TEACHER_PASSWORD, Role.PARENT).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void studentPasswordLoginIsNotEnabledYet() throws Exception {
        assertThat(login(TEACHER_PHONE, TEACHER_PASSWORD, Role.STUDENT).getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void newParentCreatedByTeacherCanLogIn() throws Exception {
        people.createStudent(TEACHER_ID, new CreateStudentRequest("new.student", "New Student",
                List.of(new CreateStudentRequest.ParentInput("New Parent", "+12025550103",
                        "new.parent@example.com", "NewParent1!"))));

        MvcResult result = login("+12025550103", "NewParent1!", Role.PARENT);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(result.getResponse().getContentAsString())
                .path("user").path("role").asText()).isEqualTo("PARENT");
    }

    @Test
    void refreshRotatesTokenAndReusingOldTokenRevokesFamily() throws Exception {
        MvcResult login = login(TEACHER_PHONE, TEACHER_PASSWORD, Role.TEACHER);
        String firstRefresh = refreshCookie(login);

        MvcResult refreshed = mvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("refresh_token", firstRefresh)))
                .andExpect(status().isOk())
                .andReturn();
        String secondRefresh = refreshCookie(refreshed);
        assertThat(secondRefresh).isNotEqualTo(firstRefresh);

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token(refreshed)))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("refresh_token", firstRefresh)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("refresh_token", secondRefresh)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesRefreshTokenAndClearsCookie() throws Exception {
        MvcResult login = login(TEACHER_PHONE, TEACHER_PASSWORD, Role.TEACHER);
        String refresh = refreshCookie(login);

        mvc.perform(post("/api/v1/auth/logout").cookie(new Cookie("refresh_token", refresh)))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.containsString("refresh_token=;")));
        mvc.perform(post("/api/v1/auth/refresh").cookie(new Cookie("refresh_token", refresh)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/classrooms").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\"}"))
                .andExpect(status().isUnauthorized());
    }
}
