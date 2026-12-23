package com.aiguidedpractice.backend.auth;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import com.aiguidedpractice.backend.auth.repo.RefreshTokenRepository;
import com.aiguidedpractice.backend.auth.service.GoogleTokenVerifier;
import com.aiguidedpractice.backend.auth.service.VerifiedGoogleAccount;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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
@Import(AuthHttpTests.GoogleTestConfig.class)
class AuthHttpTests {
    private static final String DATABASE = "practice_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String TEACHER_ID = "auth-teacher-1";
    private static final String TEACHER_PHONE = "+12025550101";
    private static final String TEACHER_PASSWORD = "TeacherPass1!";
    private static final String TEACHER_EMAIL = "teacher.one@example.com";
    private static final String PARENT_ID = "auth-parent-1";
    private static final String PARENT_PHONE = "+12025550102";
    private static final String PARENT_PASSWORD = "ParentPass1!";
    private static final String PARENT_EMAIL = "parent.one@example.com";
    private static final String STUDENT_ID = "auth-student-1";
    private static final String STUDENT_USERNAME = "student.one";
    private static final String STUDENT_TEMP_PASSWORD = "StudentTemp1!";
    private static final String STUDENT_EMAIL = "student.one@example.com";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () ->
                "mongodb://localhost:27018/" + DATABASE + "?replicaSet=rs0&directConnection=true");
        registry.add("app.auth.google-client-id", () -> "test-google-client-id");
    }

    static class StubGoogleTokenVerifier implements GoogleTokenVerifier {
        private final ConcurrentHashMap<String, VerifiedGoogleAccount> accounts = new ConcurrentHashMap<>();

        void register(String token, String email, boolean emailVerified, String subject) {
            accounts.put(token, new VerifiedGoogleAccount(email, emailVerified, subject));
        }

        @Override
        public Optional<VerifiedGoogleAccount> verify(String idToken) {
            return Optional.ofNullable(accounts.get(idToken));
        }
    }

    @TestConfiguration
    static class GoogleTestConfig {
        @Bean
        @Primary
        StubGoogleTokenVerifier googleTokenVerifier() {
            return new StubGoogleTokenVerifier();
        }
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
    @Autowired StubGoogleTokenVerifier googleVerifier;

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
        identities.insert(new LoginIdentity("id-teacher-email", TEACHER_ID,
                IdentityKind.EMAIL, TEACHER_EMAIL, null, now));
        users.insert(new User(PARENT_ID, "parent.one", "Parent One", Role.PARENT,
                passwordEncoder.encode(PARENT_PASSWORD), TEACHER_ID, now));
        identities.insert(new LoginIdentity("id-parent", PARENT_ID,
                IdentityKind.PHONE, PARENT_PHONE, null, now));
        identities.insert(new LoginIdentity("id-parent-email", PARENT_ID,
                IdentityKind.EMAIL, PARENT_EMAIL, null, now));
        users.insert(new User(STUDENT_ID, STUDENT_USERNAME, "Student One", Role.STUDENT,
                passwordEncoder.encode(STUDENT_TEMP_PASSWORD), true, TEACHER_ID, now));
        identities.insert(new LoginIdentity("id-student-email", STUDENT_ID,
                IdentityKind.EMAIL, STUDENT_EMAIL, null, now));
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

    private MvcResult studentLogin(String username, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/student/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of(
                                "username", username, "password", password))))
                .andReturn();
    }

    private String token(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).path("accessToken").asText();
    }

    private MvcResult googleLogin(String idToken, Role role) throws Exception {
        return mvc.perform(post("/api/v1/auth/google").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of(
                                "idToken", idToken, "role", role.name()))))
                .andReturn();
    }

    private MvcResult changePassword(String token, String currentPassword, String newPassword) throws Exception {
        return mvc.perform(post("/api/v1/auth/password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of(
                                "currentPassword", currentPassword,
                                "newPassword", newPassword))))
                .andReturn();
    }

    private void requirePasswordChange(String userId) {
        User user = users.findById(userId).orElseThrow();
        users.save(new User(user.id(), user.username(), user.fullName(), user.role(),
                user.passwordHash(), true, user.createdBy(), user.createdAt()));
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
    void googleConfigEndpointReturnsEnabledClientId() throws Exception {
        mvc.perform(get("/api/v1/auth/google/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.clientId").value("test-google-client-id"));
    }

    @Test
    void teacherLogsInWithGoogleUsingRegisteredEmailAndBypassesTemporaryPassword() throws Exception {
        requirePasswordChange(TEACHER_ID);
        googleVerifier.register("teacher-google-token", "Teacher.One@Example.com", true, "google-teacher-1");

        MvcResult login = googleLogin("teacher-google-token", Role.TEACHER);
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        var body = json.readTree(login.getResponse().getContentAsString());
        assertThat(body.path("accessToken").asText()).isNotBlank();
        assertThat(body.path("user").path("role").asText()).isEqualTo("TEACHER");
        assertThat(body.path("user").path("username").asText()).isEqualTo("teacher.one");
        assertThat(body.path("user").path("mustChangePassword").asBoolean()).isFalse();
        String refresh = refreshCookie(login);

        String token = token(login);
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("TEACHER"))
                .andExpect(jsonPath("$.mustChangePassword").value(false));
        mvc.perform(post("/api/v1/classrooms").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Google Teacher Classroom\"}"))
                .andExpect(status().isCreated());

        // Refreshing keeps the Google session unrestricted even though the
        // stored temporary password flag is still set for phone logins.
        MvcResult refreshed = mvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("refresh_token", refresh)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(false))
                .andReturn();
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token(refreshed)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));

        // The phone login still requires changing the temporary password.
        MvcResult phoneLogin = login(TEACHER_PHONE, TEACHER_PASSWORD, Role.TEACHER);
        assertThat(phoneLogin.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(phoneLogin.getResponse().getContentAsString())
                .path("user").path("mustChangePassword").asBoolean()).isTrue();

        // The Google subject is bound on first sign-in and a different subject is rejected.
        var identity = identities.findByKindAndValue(IdentityKind.EMAIL, TEACHER_EMAIL).orElseThrow();
        assertThat(identity.googleSub()).isEqualTo("google-teacher-1");
        googleVerifier.register("teacher-google-other-sub", TEACHER_EMAIL, true, "google-teacher-2");
        assertThat(googleLogin("teacher-google-other-sub", Role.TEACHER).getResponse().getStatus())
                .isEqualTo(401);
    }

    @Test
    void parentLogsInWithGoogleAndTeacherEndpointsStayForbidden() throws Exception {
        googleVerifier.register("parent-google-token", PARENT_EMAIL, true, "google-parent-1");
        MvcResult login = googleLogin("parent-google-token", Role.PARENT);
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(login.getResponse().getContentAsString())
                .path("user").path("role").asText()).isEqualTo("PARENT");
        String token = token(login);
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PARENT"));
        mvc.perform(post("/api/v1/classrooms").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Nope\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void googleLoginRejectsInvalidUnregisteredUnverifiedAndWrongRole() throws Exception {
        googleVerifier.register("unregistered-token", "nobody@example.com", true, "google-nobody");
        googleVerifier.register("unverified-token", TEACHER_EMAIL, false, "google-teacher-1");
        googleVerifier.register("teacher-wrong-role", TEACHER_EMAIL, true, "google-teacher-1");
        googleVerifier.register("student-google-token", STUDENT_EMAIL, true, "google-student-1");

        assertThat(googleLogin("not-a-google-token", Role.TEACHER).getResponse().getStatus()).isEqualTo(401);
        MvcResult unregistered = googleLogin("unregistered-token", Role.TEACHER);
        assertThat(unregistered.getResponse().getStatus()).isEqualTo(401);
        assertThat(unregistered.getResponse().getContentAsString()).contains("not registered");
        assertThat(googleLogin("unverified-token", Role.TEACHER).getResponse().getStatus()).isEqualTo(401);

        MvcResult wrongRole = googleLogin("teacher-wrong-role", Role.PARENT);
        assertThat(wrongRole.getResponse().getStatus()).isEqualTo(403);
        assertThat(wrongRole.getResponse().getContentAsString())
                .contains("not registered for the selected role");
        assertThat(wrongRole.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();

        assertThat(googleLogin("student-google-token", Role.TEACHER).getResponse().getStatus()).isEqualTo(403);
        assertThat(googleLogin("student-google-token", Role.STUDENT).getResponse().getStatus()).isEqualTo(400);
        MvcResult missingToken = mvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"  \",\"role\":\"TEACHER\"}"))
                .andReturn();
        assertThat(missingToken.getResponse().getStatus()).isEqualTo(400);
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
    void genericLoginDoesNotAcceptStudentRole() throws Exception {
        assertThat(login(TEACHER_PHONE, TEACHER_PASSWORD, Role.STUDENT).getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void studentLogsInWithTemporaryPasswordAndIsBlockedUntilChanged() throws Exception {
        MvcResult login = studentLogin(" STUDENT.ONE ", STUDENT_TEMP_PASSWORD);
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        var body = json.readTree(login.getResponse().getContentAsString());
        assertThat(body.path("tokenType").asText()).isEqualTo("Bearer");
        assertThat(body.path("user").path("role").asText()).isEqualTo("STUDENT");
        assertThat(body.path("user").path("username").asText()).isEqualTo("student.one");
        assertThat(body.path("user").path("mustChangePassword").asBoolean()).isTrue();
        refreshCookie(login);

        String token = token(login);
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Password change required"));
        mvc.perform(post("/api/v1/classrooms").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentChangesPasswordAndGetsUnrestrictedToken() throws Exception {
        MvcResult login = studentLogin(STUDENT_USERNAME, STUDENT_TEMP_PASSWORD);
        String tempToken = token(login);
        String refresh = refreshCookie(login);

        MvcResult changed = mvc.perform(post("/api/v1/auth/password")
                        .header("Authorization", "Bearer " + tempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of(
                                "currentPassword", STUDENT_TEMP_PASSWORD,
                                "newPassword", "NewStudent1!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(false))
                .andReturn();
        String newToken = token(changed);
        assertThat(newToken).isNotEqualTo(tempToken);

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.mustChangePassword").value(false));
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isForbidden());

        MvcResult refreshed = mvc.perform(post("/api/v1/auth/refresh")
                        .cookie(new Cookie("refresh_token", refresh)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(false))
                .andReturn();
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token(refreshed)))
                .andExpect(status().isOk());

        assertThat(studentLogin(STUDENT_USERNAME, STUDENT_TEMP_PASSWORD).getResponse().getStatus())
                .isEqualTo(401);
        MvcResult relogin = studentLogin(STUDENT_USERNAME, "NewStudent1!");
        assertThat(relogin.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(relogin.getResponse().getContentAsString())
                .path("user").path("mustChangePassword").asBoolean()).isFalse();
    }

    @Test
    void studentPasswordChangeValidatesCurrentAndNewPassword() throws Exception {
        String tempToken = token(studentLogin(STUDENT_USERNAME, STUDENT_TEMP_PASSWORD));

        mvc.perform(post("/api/v1/auth/password")
                        .header("Authorization", "Bearer " + tempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of(
                                "currentPassword", "wrong-current",
                                "newPassword", "NewStudent1!"))))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/password")
                        .header("Authorization", "Bearer " + tempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of(
                                "currentPassword", STUDENT_TEMP_PASSWORD,
                                "newPassword", STUDENT_TEMP_PASSWORD))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/password")
                        .header("Authorization", "Bearer " + tempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"x\",\"newPassword\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void studentLoginRejectsUnknownUserAndWrongPassword() throws Exception {
        assertThat(studentLogin("no.such.student", STUDENT_TEMP_PASSWORD).getResponse().getStatus()).isEqualTo(401);
        assertThat(studentLogin(STUDENT_USERNAME, "wrong-password").getResponse().getStatus()).isEqualTo(401);
        assertThat(studentLogin("", "x").getResponse().getStatus()).isEqualTo(400);
        assertThat(studentLogin(TEACHER_PHONE, TEACHER_PASSWORD).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void teacherCreatedStudentCanLogInAndChangePassword() throws Exception {
        people.createStudent(TEACHER_ID, new CreateStudentRequest("created.student", "Created Student", "TempPass999!",
                List.of(new CreateStudentRequest.ParentInput("Parent", "+12025550104", null))));

        MvcResult login = studentLogin("created.student", "TempPass999!");
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(login.getResponse().getContentAsString())
                .path("user").path("mustChangePassword").asBoolean()).isTrue();

        mvc.perform(post("/api/v1/auth/password")
                        .header("Authorization", "Bearer " + token(login))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of(
                                "currentPassword", "TempPass999!",
                                "newPassword", "ChangedPass999!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(false));
        assertThat(studentLogin("created.student", "ChangedPass999!").getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void newParentCreatedByTeacherMustChangePasswordOnFirstLogin() throws Exception {
        people.createStudent(TEACHER_ID, new CreateStudentRequest("new.student", "New Student", "TempPass123!",
                List.of(new CreateStudentRequest.ParentInput("New Parent", "+12025550103",
                        "new.parent@example.com", "NewParent1!"))));

        MvcResult result = login("+12025550103", "NewParent1!", Role.PARENT);
        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        var body = json.readTree(result.getResponse().getContentAsString());
        assertThat(body.path("user").path("role").asText()).isEqualTo("PARENT");
        assertThat(body.path("user").path("mustChangePassword").asBoolean()).isTrue();
        String tempToken = token(result);

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Password change required"));

        MvcResult changed = changePassword(tempToken, "NewParent1!", "ParentNew1!");
        assertThat(changed.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(changed.getResponse().getContentAsString())
                .path("user").path("mustChangePassword").asBoolean()).isFalse();

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token(changed)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PARENT"));
        assertThat(login("+12025550103", "NewParent1!", Role.PARENT).getResponse().getStatus()).isEqualTo(401);
        MvcResult relogin = login("+12025550103", "ParentNew1!", Role.PARENT);
        assertThat(relogin.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(relogin.getResponse().getContentAsString())
                .path("user").path("mustChangePassword").asBoolean()).isFalse();
    }

    @Test
    void teacherWithTemporaryPasswordIsBlockedUntilPasswordChanged() throws Exception {
        requirePasswordChange(TEACHER_ID);
        mongo.updateFirst(org.springframework.data.mongodb.core.query.Query.query(
                        org.springframework.data.mongodb.core.query.Criteria.where("_id").is(TEACHER_ID)),
                new org.springframework.data.mongodb.core.query.Update().set("_seed", "keep-me"), "users");
        MvcResult login = login(TEACHER_PHONE, TEACHER_PASSWORD, Role.TEACHER);
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        var body = json.readTree(login.getResponse().getContentAsString());
        assertThat(body.path("user").path("role").asText()).isEqualTo("TEACHER");
        assertThat(body.path("user").path("mustChangePassword").asBoolean()).isTrue();
        String tempToken = token(login);

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Password change required"));
        mvc.perform(post("/api/v1/classrooms").header("Authorization", "Bearer " + tempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Password change required"));

        MvcResult changed = changePassword(tempToken, TEACHER_PASSWORD, "NewTeacher1!");
        assertThat(changed.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(changed.getResponse().getContentAsString())
                .path("user").path("mustChangePassword").asBoolean()).isFalse();
        String newToken = token(changed);
        assertThat(newToken).isNotEqualTo(tempToken);

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("TEACHER"))
                .andExpect(jsonPath("$.mustChangePassword").value(false));
        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/classrooms").header("Authorization", "Bearer " + newToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\"}"))
                .andExpect(status().isCreated());

        assertThat(login(TEACHER_PHONE, TEACHER_PASSWORD, Role.TEACHER).getResponse().getStatus()).isEqualTo(401);
        MvcResult relogin = login(TEACHER_PHONE, "NewTeacher1!", Role.TEACHER);
        assertThat(relogin.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(relogin.getResponse().getContentAsString())
                .path("user").path("mustChangePassword").asBoolean()).isFalse();

        var stored = mongo.findOne(org.springframework.data.mongodb.core.query.Query.query(
                org.springframework.data.mongodb.core.query.Criteria.where("_id").is(TEACHER_ID)),
                org.bson.Document.class, "users");
        assertThat(stored).isNotNull();
        assertThat(stored.getString("_seed")).isEqualTo("keep-me");
    }

    @Test
    void parentWithTemporaryPasswordIsBlockedUntilPasswordChanged() throws Exception {
        requirePasswordChange(PARENT_ID);
        MvcResult login = login(PARENT_PHONE, PARENT_PASSWORD, Role.PARENT);
        assertThat(login.getResponse().getStatus()).isEqualTo(200);
        assertThat(json.readTree(login.getResponse().getContentAsString())
                .path("user").path("mustChangePassword").asBoolean()).isTrue();
        String tempToken = token(login);

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Password change required"));

        MvcResult changed = changePassword(tempToken, PARENT_PASSWORD, "NewParent2!");
        assertThat(changed.getResponse().getStatus()).isEqualTo(200);
        String newToken = token(changed);

        mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("PARENT"))
                .andExpect(jsonPath("$.mustChangePassword").value(false));
        mvc.perform(post("/api/v1/classrooms").header("Authorization", "Bearer " + newToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\"}"))
                .andExpect(status().isForbidden());

        assertThat(login(PARENT_PHONE, PARENT_PASSWORD, Role.PARENT).getResponse().getStatus()).isEqualTo(401);
        assertThat(login(PARENT_PHONE, "NewParent2!", Role.PARENT).getResponse().getStatus()).isEqualTo(200);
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
        mvc.perform(post("/api/v1/auth/password").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"x\",\"newPassword\":\"y\"}"))
                .andExpect(status().isUnauthorized());
    }
}
