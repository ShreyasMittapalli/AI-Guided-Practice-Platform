package com.aiguidedpractice.backend.learning;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.aiguidedpractice.backend.auth.api.LoginRequest;
import com.aiguidedpractice.backend.auth.api.StudentLoginRequest;
import com.aiguidedpractice.backend.auth.repo.RefreshTokenRepository;
import com.aiguidedpractice.backend.auth.service.AuthService;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.classroom.repo.EnrollmentRepository;
import com.aiguidedpractice.backend.learning.domain.Subject;
import com.aiguidedpractice.backend.learning.domain.TaskUnlock;
import com.aiguidedpractice.backend.learning.repo.PracticeTaskRepository;
import com.aiguidedpractice.backend.learning.repo.SubjectRepository;
import com.aiguidedpractice.backend.learning.repo.TaskAttemptRepository;
import com.aiguidedpractice.backend.learning.repo.TaskUnlockRepository;
import com.aiguidedpractice.backend.people.domain.IdentityKind;
import com.aiguidedpractice.backend.people.domain.LoginIdentity;
import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.domain.User;
import com.aiguidedpractice.backend.people.repo.LoginIdentityRepository;
import com.aiguidedpractice.backend.people.repo.ParentContactRepository;
import com.aiguidedpractice.backend.people.repo.ParentLinkRepository;
import com.aiguidedpractice.backend.people.repo.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class LearningHttpTests {
    private static final String DATABASE = "practice_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String TEACHER_ID = "learning-teacher-1";
    private static final String OTHER_TEACHER_ID = "learning-teacher-2";
    private static final String TEACHER_PHONE = "+12025550211";
    private static final String OTHER_TEACHER_PHONE = "+12025550212";
    private static final String STUDENT_ID = "learning-student-1";
    private static final String OTHER_STUDENT_ID = "learning-student-2";
    private static final String UNENROLLED_STUDENT_ID = "learning-student-3";
    private static final String PASSWORD = "Password123!";

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        if (!"true".equals(System.getenv("TEST_TUTOR_HTTP"))) {
            registry.add("TUTOR_INTERNAL_KEY", () -> "");
        }
        registry.add("spring.data.mongodb.uri", () ->
                "mongodb://localhost:27018/" + DATABASE + "?replicaSet=rs0&directConnection=true");
    }

    @Autowired com.aiguidedpractice.backend.tutor.service.TutorClient tutorClient;

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "TEST_TUTOR_HTTP", matches = "true")
    void pythonTutorReturnsStreamedGuidance() {
        var question = new com.aiguidedpractice.backend.learning.domain.Question("demo",
                com.aiguidedpractice.backend.learning.domain.QuestionType.SHORT_ANSWER,
                "What is two plus two?", List.of(), "4", null, null);
        var context = new com.aiguidedpractice.backend.tutor.service.TutorClient.Context("3", List.of(
                new com.aiguidedpractice.backend.tutor.service.TutorClient.Exchange("3", "Try counting.")));
        assertThat(tutorClient.reply(question, "I'm ready", 2, true, context))
                .isEqualTo("Try your idea in the answer field and choose Check again.");
    }

    @Autowired com.aiguidedpractice.backend.auth.service.JwtService jwt;
    @Autowired AuthService auth;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired RefreshTokenRepository refreshTokens;
    @Autowired LoginIdentityRepository identities;
    @Autowired UserRepository users;
    @Autowired ParentContactRepository contacts;
    @Autowired ParentLinkRepository links;
    @Autowired EnrollmentRepository enrollments;
    @Autowired ClassroomRepository classrooms;
    @Autowired SubjectRepository subjects;
    @Autowired PracticeTaskRepository tasks;
    @Autowired TaskAttemptRepository attempts;
    @Autowired TaskUnlockRepository taskUnlocks;
    @Autowired MongoTemplate mongo;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;

    @BeforeEach
    void setup() {
        refreshTokens.deleteAll();
        identities.deleteAll();
        attempts.deleteAll();
        taskUnlocks.deleteAll();
        tasks.deleteAll();
        subjects.deleteAll();
        enrollments.deleteAll();
        classrooms.deleteAll();
        links.deleteAll();
        contacts.deleteAll();
        users.deleteAll();

        Instant now = Instant.now();
        String hash = passwordEncoder.encode(PASSWORD);
        users.insert(new User(TEACHER_ID, "learning.teacher1", "Teacher One", Role.TEACHER, hash, null, now));
        identities.insert(new LoginIdentity("identity-teacher-1", TEACHER_ID,
                IdentityKind.PHONE, TEACHER_PHONE, null, now));
        users.insert(new User(OTHER_TEACHER_ID, "learning.teacher2", "Teacher Two", Role.TEACHER, hash, null, now));
        identities.insert(new LoginIdentity("identity-teacher-2", OTHER_TEACHER_ID,
                IdentityKind.PHONE, OTHER_TEACHER_PHONE, null, now));
        users.insert(new User(STUDENT_ID, "learning.student1", "Student One", Role.STUDENT, hash, TEACHER_ID, now));
        users.insert(new User(OTHER_STUDENT_ID, "learning.student2", "Student Two",
                Role.STUDENT, hash, OTHER_TEACHER_ID, now));
        users.insert(new User(UNENROLLED_STUDENT_ID, "learning.student3", "Student Three",
                Role.STUDENT, hash, TEACHER_ID, now));
        subjects.insert(new Subject("subject-math", "Mathematics", "Math practice", now));
        subjects.insert(new Subject("subject-science", "Science", "Science practice", now));
        subjects.insert(new Subject("subject-history", "History", "History practice", now));
    }

    @AfterAll
    static void cleanup(@Autowired MongoTemplate mongo) {
        if (!DATABASE.startsWith("practice_test_")) throw new IllegalStateException("Unexpected database name");
        mongo.getMongoDatabaseFactory().getMongoDatabase().drop();
    }

    private String teacherBearer() {
        return "Bearer " + auth.login(new LoginRequest(TEACHER_PHONE, PASSWORD, Role.TEACHER))
                .response().accessToken();
    }

    private String otherTeacherBearer() {
        return "Bearer " + auth.login(new LoginRequest(OTHER_TEACHER_PHONE, PASSWORD, Role.TEACHER))
                .response().accessToken();
    }

    private String studentBearer(String username) {
        return "Bearer " + auth.loginStudent(new StudentLoginRequest(username, PASSWORD))
                .response().accessToken();
    }

    private String idFrom(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private String createTask(String bearer, String subjectId, String title, boolean published,
                              List<Map<String, Object>> questions) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("subjectId", subjectId);
        body.put("title", title);
        body.put("published", published);
        body.put("questions", questions);
        MvcResult result = mvc.perform(post("/api/v1/tasks").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return idFrom(result);
    }

    private List<Map<String, Object>> exampleQuestions() {
        Map<String, Object> choice = new LinkedHashMap<>();
        choice.put("id", "q-1");
        choice.put("type", "MULTIPLE_CHOICE");
        choice.put("prompt", "What is 2 + 2?");
        choice.put("options", List.of("3", "4", "5"));
        choice.put("correctAnswer", "4");
        choice.put("hint", "Count on from 2.");
        choice.put("explanation", "Four is two more than two.");
        Map<String, Object> shortAnswer = new LinkedHashMap<>();
        shortAnswer.put("id", "q-2");
        shortAnswer.put("type", "SHORT_ANSWER");
        shortAnswer.put("prompt", "What is 3 + 1?");
        shortAnswer.put("correctAnswer", "4");
        return List.of(choice, shortAnswer);
    }

    @Test
    void parentsSeeOnlyCurrentLinksAndSafeProgressSummaries() throws Exception {
        var now = Instant.now();
        var parent = users.insert(new User("p1", "parent.one", "Parent One", Role.PARENT, null, now));
        var other = users.insert(new User("p2", "parent.two", "Parent Two", Role.PARENT, null, now));
        String bearer = "Bearer " + jwt.issue(parent);
        String unrelated = "Bearer " + jwt.issue(other);
        String path = "/api/v1/me/children";
        String report = path + "/" + STUDENT_ID + "/progress";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", teacherBearer())).andExpect(status().isForbidden());
        mvc.perform(get(report).header("Authorization", studentBearer("learning.student1")))
                .andExpect(status().isForbidden());
        mvc.perform(get(path).header("Authorization", unrelated)).andExpect(jsonPath("$", hasSize(0)));
        links.insert(new com.aiguidedpractice.backend.people.domain.ParentLink(
                "link1", parent.id(), STUDENT_ID, TEACHER_ID, now));
        links.insert(new com.aiguidedpractice.backend.people.domain.ParentLink(
                "link2", parent.id(), OTHER_STUDENT_ID, OTHER_TEACHER_ID, now));
        classrooms.insert(new com.aiguidedpractice.backend.classroom.domain.Classroom(
                "family-class", TEACHER_ID, "Grade 7", List.of("subject-math")));
        enrollments.insert(new com.aiguidedpractice.backend.classroom.domain.Enrollment(
                "family-enrollment", "family-class", STUDENT_ID));
        String taskId = createTask(teacherBearer(), "subject-math", "Math practice", true, exampleQuestions());
        taskUnlocks.insert(new TaskUnlock("family-unlock", "family-class", taskId, TEACHER_ID, now));
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                .header("Authorization", studentBearer("learning.student1"))
                .contentType(APPLICATION_JSON).content("""
                        {"answers":[{"questionId":"q-1","answer":"3"},{"questionId":"q-2","answer":"4"}]}
                        """)).andExpect(status().isCreated());
        mvc.perform(get(path).header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].classrooms[0].subjects[0]").value("Mathematics"))
                .andExpect(jsonPath("$[0].accuracyPercent").value(50))
                .andExpect(jsonPath("$[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$[1].accuracyPercent").doesNotExist())
                .andExpect(jsonPath("$[1].classrooms", hasSize(0)));
        mvc.perform(get(report).header("Authorization", bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.assignments[0].attemptCount").value(1))
                .andExpect(jsonPath("$.history[0].percent").value(50))
                .andExpect(jsonPath("$.history[0].answers").doesNotExist())
                .andExpect(jsonPath("$.assignments[0].questions").doesNotExist());
        mvc.perform(get(path + "/" + OTHER_STUDENT_ID + "/progress").header("Authorization", bearer))
                .andExpect(jsonPath("$.history", hasSize(0)));
        mvc.perform(get(report).header("Authorization", unrelated)).andExpect(status().isNotFound());
        mvc.perform(get(path + "/unknown/progress").header("Authorization", bearer))
                .andExpect(status().isNotFound());
        links.deleteById("link1");
        mvc.perform(get(report).header("Authorization", bearer)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/students/{id}/progress", STUDENT_ID).header("Authorization", bearer))
                .andExpect(status().isNotFound());
        mvc.perform(get(path).header("Authorization", bearer)).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void classroomAssignsSubjectsAndValidatesUpdates() throws Exception {
        String bearer = teacherBearer();
        MvcResult created = mvc.perform(post("/api/v1/classrooms").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\",\"subjectIds\":[\"subject-math\",\"subject-science\",\"subject-math\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Grade 7"))
                .andExpect(jsonPath("$.subjectIds", hasSize(2)))
                .andExpect(jsonPath("$.subjectIds[0]").value("subject-math"))
                .andExpect(jsonPath("$.subjectIds[1]").value("subject-science"))
                .andReturn();
        String classroomId = idFrom(created);

        mvc.perform(post("/api/v1/classrooms").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Bad\",\"subjectIds\":[\"missing-subject\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Subject not found: missing-subject"));

        mvc.perform(get("/api/v1/classrooms").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].subjects", hasSize(2)))
                .andExpect(jsonPath("$[0].subjects[0].id").value("subject-math"))
                .andExpect(jsonPath("$[0].subjects[0].name").value("Mathematics"))
                .andExpect(jsonPath("$[0].subjects[1].name").value("Science"));

        mvc.perform(get("/api/v1/classrooms/{id}", classroomId).header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects", hasSize(2)));

        mvc.perform(patch("/api/v1/classrooms/{id}", classroomId).header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Grade 7 Advanced\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Grade 7 Advanced"))
                .andExpect(jsonPath("$.subjectIds", hasSize(2)));
        mvc.perform(get("/api/v1/classrooms/{id}", classroomId).header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Grade 7 Advanced"))
                .andExpect(jsonPath("$.subjects", hasSize(2)));

        mvc.perform(patch("/api/v1/classrooms/{id}", classroomId).header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("{\"subjectIds\":[\"subject-science\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjectIds", hasSize(1)))
                .andExpect(jsonPath("$.subjectIds[0]").value("subject-science"));
        mvc.perform(get("/api/v1/classrooms/{id}", classroomId).header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Grade 7 Advanced"))
                .andExpect(jsonPath("$.subjects", hasSize(1)))
                .andExpect(jsonPath("$.subjects[0].name").value("Science"));

        mvc.perform(patch("/api/v1/classrooms/{id}", classroomId).header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("{\"name\":\"  \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/classrooms/{id}", classroomId).header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("{\"subjectIds\":[\"missing-subject\"]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/classrooms/{id}", classroomId).header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/classrooms/{id}", classroomId).header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjects[0].id").value("subject-science"));

        mvc.perform(get("/api/v1/subjects").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].name").value("History"));
        mvc.perform(get("/api/v1/subjects"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void teacherTaskCrudValidatesAndIsolatesOwnership() throws Exception {
        String bearer = teacherBearer();
        String otherBearer = otherTeacherBearer();
        String studentBearer = "Bearer " + auth.loginStudent(new StudentLoginRequest("learning.student1", PASSWORD))
                .response().accessToken();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("subjectId", "subject-math");
        body.put("title", "Addition basics");
        body.put("description", "Practice addition facts");
        body.put("published", false);
        body.put("questions", exampleQuestions());
        MvcResult created = mvc.perform(post("/api/v1/tasks").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.subjectId").value("subject-math"))
                .andExpect(jsonPath("$.title").value("Addition basics"))
                .andExpect(jsonPath("$.published").value(false))
                .andExpect(jsonPath("$.createdBy").value(TEACHER_ID))
                .andExpect(jsonPath("$.questions", hasSize(2)))
                .andExpect(jsonPath("$.questions[0].id").value("q-1"))
                .andExpect(jsonPath("$.questions[0].correctAnswer").value("4"))
                .andExpect(jsonPath("$.questions[1].id").isNotEmpty())
                .andExpect(jsonPath("$.questions[1].options", hasSize(0)))
                .andReturn();
        String taskId = idFrom(created);

        mvc.perform(get("/api/v1/tasks").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(taskId));
        mvc.perform(get("/api/v1/tasks").param("subjectId", "subject-math")
                        .header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/tasks").param("subjectId", "subject-science")
                        .header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/tasks").header("Authorization", otherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(get("/api/v1/tasks/{id}", taskId).header("Authorization", otherBearer))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/tasks/{id}", taskId).header("Authorization", otherBearer)
                        .contentType(APPLICATION_JSON).content("{\"title\":\"Taken over\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/tasks/{id}", taskId).header("Authorization", otherBearer))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/v1/tasks/{id}", taskId).header("Authorization", bearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"title\":\"Addition Practice\",\"published\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Addition Practice"))
                .andExpect(jsonPath("$.published").value(true))
                .andExpect(jsonPath("$.subjectId").value("subject-math"))
                .andExpect(jsonPath("$.questions", hasSize(2)));

        mvc.perform(post("/api/v1/tasks").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"subjectId\":\"missing-subject\",\"title\":\"Bad\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/tasks").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"subjectId\":\"subject-math\",\"title\":\"  \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/tasks").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"subjectId\":\"subject-math\",\"title\":\"Empty\",\"published\":true,\"questions\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/tasks").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"subjectId\":\"subject-math\",\"title\":\"Bad answer\",\"questions\":["
                                + "{\"type\":\"MULTIPLE_CHOICE\",\"prompt\":\"Pick one\",\"options\":[\"a\",\"b\"],\"correctAnswer\":\"c\"}]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/tasks").header("Authorization", bearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"subjectId\":\"subject-math\",\"title\":\"Bad options\",\"questions\":["
                                + "{\"type\":\"MULTIPLE_CHOICE\",\"prompt\":\"Pick one\",\"options\":[\"a\",\"a\"],\"correctAnswer\":\"a\"}]}"))
                .andExpect(status().isBadRequest());

        mvc.perform(patch("/api/v1/tasks/{id}", taskId).header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("{\"questions\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/tasks/{id}", taskId).header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("{\"published\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.published").value(false));
        mvc.perform(patch("/api/v1/tasks/{id}", taskId).header("Authorization", bearer)
                        .contentType(APPLICATION_JSON).content("{\"questions\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions", hasSize(0)));

        mvc.perform(get("/api/v1/tasks/{id}", taskId).header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions", hasSize(0)));
        mvc.perform(delete("/api/v1/tasks/{id}", taskId).header("Authorization", bearer))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/tasks/{id}", taskId).header("Authorization", bearer))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/tasks/{id}", taskId).header("Authorization", bearer))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/tasks"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/tasks").header("Authorization", studentBearer))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/tasks").header("Authorization", studentBearer)
                        .contentType(APPLICATION_JSON).content("{\"title\":\"Nope\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void publishingAndClassroomSelectionAreAtomicAndDraftsStayPrivate() throws Exception {
        String teacher = teacherBearer();
        String other = otherTeacherBearer();
        String student = studentBearer("learning.student1");
        String room = idFrom(mvc.perform(post("/api/v1/classrooms").header("Authorization", teacher)
                .contentType(APPLICATION_JSON).content("{\"name\":\"Grade 7\",\"subjectIds\":[\"subject-math\"]}"))
                .andExpect(status().isCreated()).andReturn());
        mvc.perform(post("/api/v1/classrooms/{id}/enrollments", room).header("Authorization", teacher)
                .contentType(APPLICATION_JSON).content("{\"studentId\":\"" + STUDENT_ID + "\"}"))
                .andExpect(status().isCreated());
        String draft = createTask(teacher, "subject-math", "Draft", false, exampleQuestions());
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{task}/unlock", room, draft)
                .header("Authorization", teacher)).andExpect(status().isBadRequest());
        var body = objectMapper.writeValueAsString(Map.of("published", true, "classroomIds", List.of(room)));
        String foreign = createTask(other, "subject-math", "Other draft", false, exampleQuestions());
        mvc.perform(patch("/api/v1/tasks/{id}", foreign).header("Authorization", other)
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        assertThat(tasks.findById(foreign).orElseThrow().published()).isFalse();
        mvc.perform(get("/api/v1/classrooms/{id}/task-sets", room).header("Authorization", teacher))
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(patch("/api/v1/tasks/{id}", draft).header("Authorization", teacher)
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/tasks/assignments").header("Authorization", teacher))
                .andExpect(jsonPath("$['" + draft + "'][0]").value(room));
        mvc.perform(get("/api/v1/student/tasks/{id}", draft).header("Authorization", student))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/tasks/{id}", draft).header("Authorization", teacher)
                .contentType(APPLICATION_JSON).content("{\"published\":false}")).andExpect(status().isOk());
        assertThat(taskUnlocks.findByTaskId(draft)).isEmpty();
        mvc.perform(get("/api/v1/student/tasks/{id}", draft).header("Authorization", student))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/classrooms/{id}/dashboard", room).header("Authorization", student))
                .andExpect(status().isForbidden());
    }

    @Test
    void teachersUnlockTaskSetsGraduallyForTheirClassrooms() throws Exception {
        String teacherBearer = teacherBearer();
        String otherTeacherBearer = otherTeacherBearer();
        String studentBearer = studentBearer("learning.student1");
        String otherStudentBearer = studentBearer("learning.student2");
        String unenrolledBearer = studentBearer("learning.student3");

        MvcResult mathClassroom = mvc.perform(post("/api/v1/classrooms").header("Authorization", teacherBearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\",\"subjectIds\":[\"subject-math\",\"subject-science\"]}"))
                .andExpect(status().isCreated()).andReturn();
        String mathClassroomId = idFrom(mathClassroom);
        mvc.perform(post("/api/v1/classrooms/{id}/enrollments", mathClassroomId)
                        .header("Authorization", teacherBearer).contentType(APPLICATION_JSON)
                        .content("{\"studentId\":\"" + STUDENT_ID + "\"}"))
                .andExpect(status().isCreated());

        MvcResult historyClassroom = mvc.perform(post("/api/v1/classrooms").header("Authorization", otherTeacherBearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Grade 8\",\"subjectIds\":[\"subject-history\"]}"))
                .andExpect(status().isCreated()).andReturn();
        String historyClassroomId = idFrom(historyClassroom);
        mvc.perform(post("/api/v1/classrooms/{id}/enrollments", historyClassroomId)
                        .header("Authorization", otherTeacherBearer).contentType(APPLICATION_JSON)
                        .content("{\"studentId\":\"" + OTHER_STUDENT_ID + "\"}"))
                .andExpect(status().isCreated());

        String mathTaskId = createTask(teacherBearer, "subject-math", "Math Published", true,
                exampleQuestions());
        String scienceTaskId = createTask(teacherBearer, "subject-science", "Science Published", true,
                exampleQuestions());
        String draftTaskId = createTask(teacherBearer, "subject-math", "Math Draft", false,
                exampleQuestions());
        String otherMathTaskId = createTask(otherTeacherBearer, "subject-math", "Teacher Two Math", true,
                exampleQuestions());
        String historyTaskId = createTask(otherTeacherBearer, "subject-history", "History Published", true,
                exampleQuestions());

        mvc.perform(get("/api/v1/classrooms/{id}/task-sets", mathClassroomId)
                        .header("Authorization", teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].id").value(draftTaskId))
                .andExpect(jsonPath("$[0].subjectName").value("Mathematics"))
                .andExpect(jsonPath("$[0].questionCount").value(2))
                .andExpect(jsonPath("$[0].unlocked").value(false))
                .andExpect(jsonPath("$[0].published").value(false))
                .andExpect(jsonPath("$[1].id").value(mathTaskId))
                .andExpect(jsonPath("$[1].unlocked").value(false))
                .andExpect(jsonPath("$[2].id").value(otherMathTaskId))
                .andExpect(jsonPath("$[2].unlocked").value(false))
                .andExpect(jsonPath("$[3].id").value(scienceTaskId))
                .andExpect(jsonPath("$[3].subjectName").value("Science"));
        mvc.perform(get("/api/v1/classrooms/{id}/task-sets", mathClassroomId)
                        .header("Authorization", otherTeacherBearer))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/student/tasks").header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/student/tasks/{id}", mathTaskId)
                        .header("Authorization", studentBearer))
                .andExpect(status().isNotFound());

        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock",
                        mathClassroomId, historyTaskId).header("Authorization", teacherBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Task subject is not assigned to this classroom"));
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock",
                        mathClassroomId, "missing-task").header("Authorization", teacherBearer))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock",
                        mathClassroomId, mathTaskId).header("Authorization", otherTeacherBearer))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock",
                        mathClassroomId, mathTaskId).header("Authorization", teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classroomId").value(mathClassroomId))
                .andExpect(jsonPath("$.taskId").value(mathTaskId))
                .andExpect(jsonPath("$.unlocked").value(true))
                .andExpect(jsonPath("$.unlockedAt").isNotEmpty());
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock",
                        mathClassroomId, mathTaskId).header("Authorization", teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unlocked").value(true));
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock",
                        mathClassroomId, scienceTaskId).header("Authorization", teacherBearer))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/classrooms/{id}/task-sets", mathClassroomId)
                        .header("Authorization", teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].unlocked").value(false))
                .andExpect(jsonPath("$[1].unlocked").value(true))
                .andExpect(jsonPath("$[1].unlockedAt").isNotEmpty())
                .andExpect(jsonPath("$[2].unlocked").value(false))
                .andExpect(jsonPath("$[3].unlocked").value(true));

        mvc.perform(get("/api/v1/student/tasks").header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(mathTaskId))
                .andExpect(jsonPath("$[0].subjectName").value("Mathematics"))
                .andExpect(jsonPath("$[0].questionCount").value(2))
                .andExpect(jsonPath("$[1].id").value(scienceTaskId))
                .andExpect(jsonPath("$[1].subjectName").value("Science"));
        mvc.perform(get("/api/v1/student/tasks/{id}", mathTaskId)
                        .header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Math Published"))
                .andExpect(jsonPath("$.subjectName").value("Mathematics"))
                .andExpect(jsonPath("$.questions", hasSize(2)))
                .andExpect(jsonPath("$.questions[0].id").value("q-1"))
                .andExpect(jsonPath("$.questions[0].prompt").value("What is 2 + 2?"))
                .andExpect(jsonPath("$.questions[0].options", hasSize(3)))
                .andExpect(jsonPath("$.questions[0].hint").doesNotExist())
                .andExpect(jsonPath("$.questions[0].correctAnswer").doesNotExist())
                .andExpect(jsonPath("$.questions[0].explanation").doesNotExist());
        mvc.perform(get("/api/v1/student/tasks/{id}", draftTaskId)
                        .header("Authorization", studentBearer))
                .andExpect(status().isNotFound());

        mvc.perform(post("/api/v1/student/tasks/{id}/check", mathTaskId)
                        .header("Authorization", studentBearer).contentType(APPLICATION_JSON)
                        .content("{\"questionId\":\"q-1\",\"answer\":\"4\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questionId").value("q-1"))
                .andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.correctAnswer").value("4"))
                .andExpect(jsonPath("$.explanation").value("Four is two more than two."));
        mvc.perform(post("/api/v1/student/tasks/{id}/check", mathTaskId)
                        .header("Authorization", studentBearer).contentType(APPLICATION_JSON)
                        .content("{\"questionId\":\"q-1\",\"answer\":\"3\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.correctAnswer").doesNotExist())
                .andExpect(jsonPath("$.explanation").doesNotExist())
                .andExpect(jsonPath("$.turn.tutorText").value("Count on from 2."));
        mvc.perform(post("/api/v1/student/tasks/{id}/check", mathTaskId)
                        .header("Authorization", studentBearer).contentType(APPLICATION_JSON)
                        .content("{\"questionId\":\"q-2\",\"answer\":\" 4 \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true));
        mvc.perform(post("/api/v1/student/tasks/{id}/check", mathTaskId)
                        .header("Authorization", studentBearer).contentType(APPLICATION_JSON)
                        .content("{\"questionId\":\"q-1\",\"answer\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Answer is required"));
        mvc.perform(post("/api/v1/student/tasks/{id}/check", mathTaskId)
                        .header("Authorization", studentBearer).contentType(APPLICATION_JSON)
                        .content("{\"questionId\":\"missing\",\"answer\":\"4\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/student/tasks/{id}/check", draftTaskId)
                        .header("Authorization", studentBearer).contentType(APPLICATION_JSON)
                        .content("{\"questionId\":\"q-1\",\"answer\":\"4\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/student/tasks/{id}/check", mathTaskId)
                        .header("Authorization", unenrolledBearer).contentType(APPLICATION_JSON)
                        .content("{\"questionId\":\"q-1\",\"answer\":\"4\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/student/tasks/{id}/check", mathTaskId)
                        .header("Authorization", teacherBearer).contentType(APPLICATION_JSON)
                        .content("{\"questionId\":\"q-1\",\"answer\":\"4\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/student/tasks/{id}", otherMathTaskId)
                        .header("Authorization", studentBearer))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/student/tasks/{id}", historyTaskId)
                        .header("Authorization", studentBearer))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/student/tasks").header("Authorization", otherStudentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock",
                        historyClassroomId, historyTaskId).header("Authorization", otherTeacherBearer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/student/tasks").header("Authorization", otherStudentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(historyTaskId))
                .andExpect(jsonPath("$[0].subjectName").value("History"));
        mvc.perform(get("/api/v1/student/tasks/{id}", historyTaskId)
                        .header("Authorization", otherStudentBearer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/student/tasks/{id}", mathTaskId)
                        .header("Authorization", otherStudentBearer))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/student/tasks").header("Authorization", unenrolledBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/student/tasks/{id}", scienceTaskId)
                        .header("Authorization", unenrolledBearer))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock",
                        mathClassroomId, mathTaskId).header("Authorization", teacherBearer))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock",
                        mathClassroomId, mathTaskId).header("Authorization", teacherBearer))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/student/tasks").header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(scienceTaskId));
        mvc.perform(get("/api/v1/student/tasks/{id}", mathTaskId)
                        .header("Authorization", studentBearer))
                .andExpect(status().isNotFound());

        // Re-unlock math, then remove Math from the classroom. The math unlock is pruned and hidden.
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock",
                        mathClassroomId, mathTaskId).header("Authorization", teacherBearer))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/classrooms/{id}", mathClassroomId)
                        .header("Authorization", teacherBearer).contentType(APPLICATION_JSON)
                        .content("{\"subjectIds\":[\"subject-science\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subjectIds", hasSize(1)));
        assertThat(taskUnlocks.findByClassroomId(mathClassroomId))
                .extracting(TaskUnlock::taskId)
                .containsExactly(scienceTaskId);
        mvc.perform(get("/api/v1/classrooms/{id}/task-sets", mathClassroomId)
                        .header("Authorization", teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(scienceTaskId))
                .andExpect(jsonPath("$[0].unlocked").value(true));
        mvc.perform(get("/api/v1/student/tasks").header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(scienceTaskId));
        mvc.perform(get("/api/v1/student/tasks/{id}", mathTaskId)
                        .header("Authorization", studentBearer))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/classrooms/{id}/task-sets", mathClassroomId))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/classrooms/{id}/task-sets", mathClassroomId)
                        .header("Authorization", studentBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/student/tasks"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/student/tasks").header("Authorization", teacherBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tasks").header("Authorization", studentBearer))
                .andExpect(status().isForbidden());

        mvc.perform(delete("/api/v1/classrooms/{id}", mathClassroomId)
                        .header("Authorization", teacherBearer))
                .andExpect(status().isNoContent());
        assertThat(taskUnlocks.findByClassroomId(mathClassroomId)).isEmpty();
        mvc.perform(get("/api/v1/student/tasks").header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @org.springframework.boot.test.web.server.LocalServerPort
    int port;

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named = "TEST_TUTOR_HTTP", matches = "true")
    void streamsBeforeCommitAndReplaysSavedTurn() throws Exception {
        String teacherBearer = teacherBearer();
        String studentBearer = studentBearer("learning.student1");
        String otherStudentBearer = studentBearer("learning.student2");
        String unenrolledBearer = studentBearer("learning.student3");

        MvcResult classroom = mvc.perform(post("/api/v1/classrooms").header("Authorization", teacherBearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\",\"subjectIds\":[\"subject-math\"]}"))
                .andExpect(status().isCreated())
                .andReturn();
        String classroomId = idFrom(classroom);
        mvc.perform(post("/api/v1/classrooms/{id}/enrollments", classroomId)
                        .header("Authorization", teacherBearer).contentType(APPLICATION_JSON)
                        .content("{\"studentId\":\"" + STUDENT_ID + "\"}"))
                .andExpect(status().isCreated());

        String taskId = createTask(teacherBearer, "subject-math", "Addition Practice", true,
                exampleQuestions());
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock", classroomId, taskId)
                        .header("Authorization", teacherBearer))
                .andExpect(status().isOk());

        String path = "/api/v1/student/tasks/" + taskId;
        String open = path + "/questions/q-1/tutor-session";
        mvc.perform(post(open).header("Authorization", studentBearer)).andExpect(status().isBadRequest());
        String miss = """
                {"questionId":"q-1","answer":"3","attemptNumber":1,"requestId":"miss"}
                """;
        var result = mvc.perform(post(path + "/check").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content(miss)).andExpect(status().isOk())
                .andExpect(jsonPath("$.turn.sessionId").isNotEmpty()).andReturn();
        String id = objectMapper.readTree(result.getResponse().getContentAsString()).at("/turn/sessionId").asText();
        String route = "/api/v1/tutor-sessions/" + id + "/turns/stream";
        String message = """
                {"clientTurnId":"live1","text":"I'm ready"}
                """;
        mvc.perform(post(route).header("Authorization", otherStudentBearer)
                .contentType(APPLICATION_JSON).content(message)).andExpect(status().isNotFound());
        var client = java.net.http.HttpClient.newHttpClient();
        var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:" + port + route))
                .header("Authorization", studentBearer).header("Content-Type", "application/json")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(message)).build();
        var filter = new org.bson.Document("sessionId", id).append("requestId", "live1");
        for (int run = 0; run < 2; run++) {
            var response = client.send(request, java.net.http.HttpResponse.BodyHandlers.ofLines());
            assertThat(response.statusCode()).isEqualTo(200);
            var text = new StringBuilder();
            boolean complete = false;
            try (var lines = response.body()) {
                var it = lines.iterator();
                while (it.hasNext()) {
                    String event = it.next();
                    if (event.isBlank()) continue;
                    var data = objectMapper.readTree(it.next().substring(6));
                    if (event.equals("event: delta")) {
                        if (run == 0 && text.isEmpty()) {
                            assertThat(mongo.getCollection("tutorTurns").countDocuments(filter)).isZero();
                        }
                        text.append(data.get("text").asText());
                    } else {
                        assertThat(event).isEqualTo("event: done");
                        assertThat(data.get("tutorText").asText()).isEqualTo(text.toString());
                        complete = true;
                    }
                }
            }
            assertThat(complete).isTrue();
            assertThat(text.toString()).isEqualTo("Try your idea in the answer field and choose Check again.");
            assertThat(mongo.getCollection("tutorTurns").countDocuments(filter)).isEqualTo(1);
        }
    }

    @Test
    void sessionsFollowOwnershipChecksAndAttemptLifecycle() throws Exception {
        String teacherBearer = teacherBearer();
        String studentBearer = studentBearer("learning.student1");
        String otherStudentBearer = studentBearer("learning.student2");
        String unenrolledBearer = studentBearer("learning.student3");

        MvcResult classroom = mvc.perform(post("/api/v1/classrooms").header("Authorization", teacherBearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\",\"subjectIds\":[\"subject-math\"]}"))
                .andExpect(status().isCreated())
                .andReturn();
        String classroomId = idFrom(classroom);
        mvc.perform(post("/api/v1/classrooms/{id}/enrollments", classroomId)
                        .header("Authorization", teacherBearer).contentType(APPLICATION_JSON)
                        .content("{\"studentId\":\"" + STUDENT_ID + "\"}"))
                .andExpect(status().isCreated());

        String taskId = createTask(teacherBearer, "subject-math", "Addition Practice", true,
                exampleQuestions());
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock", classroomId, taskId)
                        .header("Authorization", teacherBearer))
                .andExpect(status().isOk());

        String path = "/api/v1/student/tasks/" + taskId;
        String open = path + "/questions/q-1/tutor-session";
        mvc.perform(post(open).header("Authorization", studentBearer)).andExpect(status().isBadRequest());
        String miss = """
                {"questionId":"q-1","answer":"3","attemptNumber":1,"requestId":"miss"}
                """;
        var result = mvc.perform(post(path + "/check").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content(miss)).andExpect(status().isOk())
                .andExpect(jsonPath("$.turn.sessionId").isNotEmpty()).andReturn();
        String id = objectMapper.readTree(result.getResponse().getContentAsString()).at("/turn/sessionId").asText();
        String session = "/api/v1/tutor-sessions/" + id;
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(open).header("Authorization", studentBearer))
                    .andExpect(jsonPath("$.session.id").value(id))
                    .andExpect(jsonPath("$.session.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.turns", hasSize(1)));
        }
        String message = """
                {"clientTurnId":"turn1","text":"Help me"}
                """;
        mvc.perform(get(session)).andExpect(status().isUnauthorized());
        mvc.perform(get(session).header("Authorization", teacherBearer)).andExpect(status().isForbidden());
        mvc.perform(get(session).header("Authorization", otherStudentBearer)).andExpect(status().isNotFound());
        mvc.perform(post(session + "/turns").header("Authorization", otherStudentBearer)
                .contentType(APPLICATION_JSON).content(message)).andExpect(status().isNotFound());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(session + "/turns").header("Authorization", studentBearer)
                    .contentType(APPLICATION_JSON).content(message)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.sequence").value(2)).andExpect(jsonPath("$.sessionId").value(id));
        }
        mvc.perform(post(session + "/turns").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content(message.replace("Help me", "Changed")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path + "/check").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content(miss.replace("\"3\"", "\"4\"").replace("miss","retry")))
                .andExpect(jsonPath("$.correct").value(true));
        mvc.perform(get(session).header("Authorization", studentBearer))
                .andExpect(jsonPath("$.session.status").value("SOLVED")).andExpect(jsonPath("$.turns", hasSize(3)));
        mvc.perform(post(session + "/turns").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content(message.replace("turn1","turn2")))
                .andExpect(status().isBadRequest());
        var second = mvc.perform(post(path + "/check").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content(miss.replace("q-1","q-2").replace("miss","other")))
                .andExpect(status().isOk()).andReturn();
        String secondId = objectMapper.readTree(second.getResponse().getContentAsString()).at("/turn/sessionId").asText();
        mvc.perform(post(path + "/attempts").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content("""
                {"answers":[{"questionId":"q-1","answer":"4"},{"questionId":"q-2","answer":"3"}]}
                """)).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/tutor-sessions/" + secondId).header("Authorization", studentBearer))
                .andExpect(jsonPath("$.session.status").value("CLOSED"));
        mvc.perform(post(open).header("Authorization", studentBearer)).andExpect(status().isBadRequest());
        mvc.perform(post(path + "/check").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content(miss.replace(":1,",":2,").replace("miss","retake")))
                .andExpect(jsonPath("$.turn.sequence").value(1))
                .andExpect(jsonPath("$.turn.sessionId").value(org.hamcrest.Matchers.not(id)));
        mvc.perform(delete("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock", classroomId, taskId)
                .header("Authorization", teacherBearer)).andExpect(status().isNoContent());
        mvc.perform(get(session).header("Authorization", studentBearer)).andExpect(status().isNotFound());
    }

    @Test
    void guidedPracticeStoresHintsAndChatPerStudentAndRetake() throws Exception {
        String teacherBearer = teacherBearer();
        String studentBearer = studentBearer("learning.student1");
        String otherStudentBearer = studentBearer("learning.student2");
        String unenrolledBearer = studentBearer("learning.student3");

        MvcResult classroom = mvc.perform(post("/api/v1/classrooms").header("Authorization", teacherBearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\",\"subjectIds\":[\"subject-math\"]}"))
                .andExpect(status().isCreated())
                .andReturn();
        String classroomId = idFrom(classroom);
        mvc.perform(post("/api/v1/classrooms/{id}/enrollments", classroomId)
                        .header("Authorization", teacherBearer).contentType(APPLICATION_JSON)
                        .content("{\"studentId\":\"" + STUDENT_ID + "\"}"))
                .andExpect(status().isCreated());

        String taskId = createTask(teacherBearer, "subject-math", "Addition Practice", true,
                exampleQuestions());
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock", classroomId, taskId)
                        .header("Authorization", teacherBearer))
                .andExpect(status().isOk());

        String path = "/api/v1/student/tasks/" + taskId;
        String message = """
                {"questionId":"q-1","attemptNumber":1,"requestId":"chat1","text":"Can I compare choices?"}
                """;
        mvc.perform(post(path + "/tutor").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content(message)).andExpect(status().isBadRequest());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(path + "/check").header("Authorization", studentBearer)
                    .contentType(APPLICATION_JSON).content("""
                    {"questionId":"q-1","answer":"3","requestId":"check1","attemptNumber":1}
                    """)).andExpect(status().isOk()).andExpect(jsonPath("$.turn.sequence").value(1))
                    .andExpect(jsonPath("$.turn.tutorText").value("Count on from 2."))
                    .andExpect(jsonPath("$.correctAnswer").doesNotExist());
            mvc.perform(post(path + "/tutor").header("Authorization", studentBearer)
                    .contentType(APPLICATION_JSON).content(message)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.sequence").value(2)).andExpect(jsonPath("$.tutorText").isNotEmpty());
        }
        mvc.perform(get(path).header("Authorization", studentBearer)).andExpect(jsonPath("$.turns", hasSize(2)))
                .andExpect(jsonPath("$.turns[1].studentText").value("Can I compare choices?"));
        mvc.perform(post(path + "/tutor").header("Authorization", otherStudentBearer)
                .contentType(APPLICATION_JSON).content(message)).andExpect(status().isNotFound());
        mvc.perform(post(path + "/tutor").header("Authorization", teacherBearer)
                .contentType(APPLICATION_JSON).content(message)).andExpect(status().isForbidden());
        mvc.perform(post(path + "/check").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content("""
                {"questionId":"q-1","answer":"4","requestId":"retry"}
                """)).andExpect(jsonPath("$.correct").value(true));
        mvc.perform(post(path + "/tutor").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content(message.replace("chat1","chat2")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path + "/attempts").header("Authorization", studentBearer)
                .contentType(APPLICATION_JSON).content("""
                {"answers":[{"questionId":"q-1","answer":"4"},{"questionId":"q-2","answer":"4"}]}
                """)).andExpect(status().isCreated()).andExpect(jsonPath("$.percent").value(100));
        mvc.perform(get(path).header("Authorization", studentBearer))
                .andExpect(jsonPath("$.turns", hasSize(0))).andExpect(jsonPath("$.attemptNumber").value(2));
        assertThat(mongo.getCollection("tutorTurns").countDocuments(
                new org.bson.Document("taskId", taskId))).isEqualTo(3);
    }

    @Test
    void studentsCanAttemptUnlockedSetsUnlimitedTimesAndSeeRecordedHistory() throws Exception {
        String teacherBearer = teacherBearer();
        String studentBearer = studentBearer("learning.student1");
        String otherStudentBearer = studentBearer("learning.student2");
        String unenrolledBearer = studentBearer("learning.student3");

        MvcResult classroom = mvc.perform(post("/api/v1/classrooms").header("Authorization", teacherBearer)
                        .contentType(APPLICATION_JSON)
                        .content("{\"name\":\"Grade 7\",\"subjectIds\":[\"subject-math\"]}"))
                .andExpect(status().isCreated())
                .andReturn();
        String classroomId = idFrom(classroom);
        mvc.perform(post("/api/v1/classrooms/{id}/enrollments", classroomId)
                        .header("Authorization", teacherBearer).contentType(APPLICATION_JSON)
                        .content("{\"studentId\":\"" + STUDENT_ID + "\"}"))
                .andExpect(status().isCreated());

        String taskId = createTask(teacherBearer, "subject-math", "Addition Practice", true,
                exampleQuestions());
        mvc.perform(put("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock", classroomId, taskId)
                        .header("Authorization", teacherBearer))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/student/tasks").header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].attemptCount").value(0))
                .andExpect(jsonPath("$[0].bestPercent").value(nullValue()))
                .andExpect(jsonPath("$[0].lastPercent").value(nullValue()))
                .andExpect(jsonPath("$[0].lastAttemptAt").value(nullValue()));

        String allCorrect = "{\"answers\":[{\"questionId\":\"q-1\",\"answer\":\"4\"},"
                + "{\"questionId\":\"q-2\",\"answer\":\" 4 \"}]}";
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer)
                        .contentType(APPLICATION_JSON).content(allCorrect))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taskId").value(taskId))
                .andExpect(jsonPath("$.taskTitle").value("Addition Practice"))
                .andExpect(jsonPath("$.subjectName").value("Mathematics"))
                .andExpect(jsonPath("$.attemptNumber").value(1))
                .andExpect(jsonPath("$.correctCount").value(2))
                .andExpect(jsonPath("$.totalQuestions").value(2))
                .andExpect(jsonPath("$.percent").value(100))
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andExpect(jsonPath("$.answers", hasSize(2)))
                .andExpect(jsonPath("$.answers[0].questionId").value("q-1"))
                .andExpect(jsonPath("$.answers[0].correct").value(true))
                .andExpect(jsonPath("$.answers[0].correctAnswer").value("4"))
                .andExpect(jsonPath("$.answers[1].answer").value("4"))
                .andExpect(jsonPath("$.answers[1].correct").value(true));

        assertThat(mongo.getCollection("outboxEvents").countDocuments(new org.bson.Document(
                "payload.taskId", taskId).append("payload.eventType", "ANSWER")
                .append("payload.classroomIds", classroomId).append("sentAt", null))).isEqualTo(2);
        mvc.perform(get("/api/v1/students/{id}/progress", STUDENT_ID).header("Authorization", studentBearer))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(get("/api/v1/students/{id}/progress", STUDENT_ID).header("Authorization", otherStudentBearer))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/classrooms/{id}/insights", classroomId).header("Authorization", studentBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/classrooms/{id}/insights", classroomId).header("Authorization", teacherBearer))
                .andExpect(status().isServiceUnavailable());

        String oneCorrect = "{\"answers\":[{\"questionId\":\"q-1\",\"answer\":\"3\"},"
                + "{\"questionId\":\"q-2\",\"answer\":\"4\"}]}";
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer)
                        .contentType(APPLICATION_JSON).content(oneCorrect))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attemptNumber").value(2))
                .andExpect(jsonPath("$.correctCount").value(1))
                .andExpect(jsonPath("$.percent").value(50));

        String noneCorrect = "{\"answers\":[{\"questionId\":\"q-1\",\"answer\":\"5\"},"
                + "{\"questionId\":\"q-2\",\"answer\":\"9\"}]}";
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer)
                        .contentType(APPLICATION_JSON).content(noneCorrect))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.attemptNumber").value(3))
                .andExpect(jsonPath("$.correctCount").value(0))
                .andExpect(jsonPath("$.percent").value(0));

        mvc.perform(get("/api/v1/student/tasks").header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].questionCount").value(2))
                .andExpect(jsonPath("$[0].attemptCount").value(3))
                .andExpect(jsonPath("$[0].bestPercent").value(100))
                .andExpect(jsonPath("$[0].lastPercent").value(0))
                .andExpect(jsonPath("$[0].lastAttemptAt").isNotEmpty());
        mvc.perform(get("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].attemptNumber").value(3))
                .andExpect(jsonPath("$[0].percent").value(0))
                .andExpect(jsonPath("$[1].attemptNumber").value(2))
                .andExpect(jsonPath("$[1].percent").value(50))
                .andExpect(jsonPath("$[2].attemptNumber").value(1))
                .andExpect(jsonPath("$[2].percent").value(100));
        mvc.perform(get("/api/v1/student/attempts").header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].taskId").value(taskId))
                .andExpect(jsonPath("$[0].taskTitle").value("Addition Practice"))
                .andExpect(jsonPath("$[0].subjectName").value("Mathematics"));

        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer)
                        .contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Answers are required"));
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer).contentType(APPLICATION_JSON)
                        .content("{\"answers\":[{\"questionId\":\"q-1\",\"answer\":\"4\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Answer every question before submitting the attempt"));
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer).contentType(APPLICATION_JSON)
                        .content("{\"answers\":[{\"questionId\":\"q-1\",\"answer\":\"4\"},"
                                + "{\"questionId\":\"q-1\",\"answer\":\"4\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Duplicate answer for question: q-1"));
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer).contentType(APPLICATION_JSON)
                        .content("{\"answers\":[{\"questionId\":\"q-1\",\"answer\":\" \"},"
                                + "{\"questionId\":\"q-2\",\"answer\":\"4\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Answer is required"));
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer).contentType(APPLICATION_JSON)
                        .content("{\"answers\":[{\"questionId\":\"q-1\",\"answer\":\"4\"},"
                                + "{\"questionId\":\"q-2\",\"answer\":\"4\"},"
                                + "{\"questionId\":\"missing\",\"answer\":\"4\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Question not found: missing"));
        assertThat(attempts.findByStudentIdAndTaskId(STUDENT_ID, taskId)).hasSize(3);

        String valid = "{\"answers\":[{\"questionId\":\"q-1\",\"answer\":\"4\"},"
                + "{\"questionId\":\"q-2\",\"answer\":\"4\"}]}";
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", otherStudentBearer)
                        .contentType(APPLICATION_JSON).content(valid))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", otherStudentBearer))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/student/attempts").header("Authorization", otherStudentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", unenrolledBearer)
                        .contentType(APPLICATION_JSON).content(valid))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/student/attempts").header("Authorization", teacherBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/student/attempts"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .contentType(APPLICATION_JSON).content(valid))
                .andExpect(status().isUnauthorized());

        mvc.perform(delete("/api/v1/classrooms/{id}/task-sets/{taskId}/unlock", classroomId, taskId)
                        .header("Authorization", teacherBearer))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer)
                        .contentType(APPLICATION_JSON).content(valid))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/student/tasks/{id}/attempts", taskId)
                        .header("Authorization", studentBearer))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/student/attempts").header("Authorization", studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
    }
}
