package com.aiguidedpractice.backend.learning;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.aiguidedpractice.backend.classroom.domain.Classroom;
import com.aiguidedpractice.backend.classroom.repo.ClassroomRepository;
import com.aiguidedpractice.backend.learning.domain.PracticeTask;
import com.aiguidedpractice.backend.learning.domain.Question;
import com.aiguidedpractice.backend.learning.domain.QuestionType;
import com.aiguidedpractice.backend.learning.domain.Subject;
import com.aiguidedpractice.backend.learning.repo.PracticeTaskRepository;
import com.aiguidedpractice.backend.learning.repo.SubjectRepository;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class LearningModelTests {
    private static final String DATABASE = "practice_test_" + UUID.randomUUID().toString().replace("-", "");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () ->
                "mongodb://localhost:27018/" + DATABASE + "?replicaSet=rs0&directConnection=true");
    }

    @Autowired SubjectRepository subjects;
    @Autowired PracticeTaskRepository tasks;
    @Autowired ClassroomRepository classrooms;
    @Autowired MongoTemplate mongo;

    @BeforeEach
    void setup() {
        tasks.deleteAll();
        subjects.deleteAll();
        classrooms.deleteAll();
    }

    @AfterAll
    static void cleanup(@Autowired MongoTemplate mongo) {
        if (!DATABASE.startsWith("practice_test_")) throw new IllegalStateException("Unexpected database name");
        mongo.getMongoDatabaseFactory().getMongoDatabase().drop();
    }

    @Test
    void persistsSubjectsAndFiltersTasksBySubjectAndPublishedState() {
        Instant now = Instant.parse("2026-12-24T10:00:00Z");
        subjects.save(new Subject("subject-math", "Mathematics", "Core math practice", now));
        subjects.save(new Subject("subject-science", "Science", "Science practice", now));

        Question choice = new Question("q-1", QuestionType.MULTIPLE_CHOICE, "What is 2 + 2?",
                List.of("3", "4", "5"), "4", "Count on from 2.", "Four is two more than two.");
        Question shortAnswer = new Question("q-2", QuestionType.SHORT_ANSWER, "Name the operation.",
                null, "addition", "Think about combining groups.", null);
        tasks.save(new PracticeTask("task-1", "subject-math", "Addition basics",
                "Practice addition facts", List.of(choice, shortAnswer), true, "teacher-1", now));
        tasks.save(new PracticeTask("task-2", "subject-math", "Draft task",
                null, List.of(), false, "teacher-1", now));
        tasks.save(new PracticeTask("task-3", "subject-science", "Plant cells",
                null, List.of(), true, "teacher-1", now));

        assertThat(subjects.findByNameIgnoreCase("mathematics"))
                .isPresent().get().extracting(Subject::id).isEqualTo("subject-math");
        assertThat(tasks.findBySubjectId("subject-math")).hasSize(2);
        assertThat(tasks.findBySubjectIdIn(List.of("subject-math", "subject-science"))).hasSize(3);
        assertThat(tasks.findBySubjectIdInAndPublishedTrue(List.of("subject-math")))
                .extracting(PracticeTask::id).containsExactly("task-1");

        PracticeTask saved = tasks.findById("task-1").orElseThrow();
        assertThat(saved.questions()).hasSize(2);
        assertThat(saved.questions().get(0).options()).containsExactly("3", "4", "5");
        assertThat(saved.questions().get(0).correctAnswer()).isEqualTo("4");
        assertThat(saved.questions().get(1).options()).isEmpty();
        assertThat(saved.questions().get(1).type()).isEqualTo(QuestionType.SHORT_ANSWER);
    }

    @Test
    void normalizesClassroomSubjectsAndSupportsLegacyDocuments() {
        Classroom normalized = new Classroom("classroom-1", "teacher-1", "Grade 7",
                java.util.Arrays.asList(" subject-math ", null, "subject-science", "subject-math", "  "));
        assertThat(normalized.subjectIds()).containsExactly("subject-math", "subject-science");
        assertThat(new Classroom("classroom-2", "teacher-1", "Grade 8").subjectIds()).isEmpty();

        classrooms.save(normalized);
        classrooms.save(new Classroom("classroom-2", "teacher-1", "Grade 8", List.of("subject-science")));
        assertThat(classrooms.findBySubjectIdsContaining("subject-math"))
                .extracting(Classroom::id).containsExactly("classroom-1");

        mongo.getCollection("classrooms").insertOne(new Document("_id", "legacy-classroom")
                .append("teacherId", "teacher-1")
                .append("name", "Legacy Classroom"));
        Classroom legacy = classrooms.findById("legacy-classroom").orElseThrow();
        assertThat(legacy.subjectIds()).isEmpty();
    }
}
