package com.aiguidedpractice.backend.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import static java.nio.charset.StandardCharsets.UTF_8;

@Component
public class ClickHouse {
    private final ObjectMapper mapper;
    private final URI endpoint;
    private final String password;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(2)).build();

    public ClickHouse(ObjectMapper mapper,
                      @Value("${CLICKHOUSE_URL:http://127.0.0.1:18123}") String url,
                      @Value("${CLICKHOUSE_PASSWORD:}") String password) {
        this.mapper = mapper;
        this.endpoint = URI.create(url + "/?wait_end_of_query=1&output_format_json_quote_64bit_integers=0");
        this.password = password;
    }

    private String execute(String sql) throws IOException, InterruptedException {
        if (password.isBlank()) throw new IOException("Analytics unavailable");
        var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(10))
                .header("X-ClickHouse-User", "practice").header("X-ClickHouse-Key", password)
                .POST(HttpRequest.BodyPublishers.ofString(sql)).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString(UTF_8));
        if (response.statusCode() != 200) throw new IOException("ClickHouse status " + response.statusCode());
        return response.body();
    }

    void insert(List<OutboxEvent> batch) throws IOException, InterruptedException {
        var sql = new StringBuilder("INSERT INTO practice.learning_events FORMAT JSONEachRow\n");
        for (var event : batch) sql.append(mapper.writeValueAsString(event.payload())).append('\n');
        if (!execute(sql.toString()).isBlank()) throw new IOException("Unexpected insert response");
    }

    // IDs are strings, including seeded non-UUID IDs. Only hex digits enter SQL literals.
    private static String literal(String id) {
        return "unhex('" + HexFormat.of().formatHex(id.getBytes(UTF_8)) + "')";
    }

    JsonNode report(String student, List<String> classrooms) throws IOException, InterruptedException {
        return report(student, classrooms, false);
    }

    JsonNode report(String student, List<String> classrooms, boolean includeRoster)
            throws IOException, InterruptedException {
        if (student == null && classrooms.isEmpty()) throw new IllegalArgumentException("Missing report scope");
        String filter = student == null ? "1" : "student_id = " + literal(student);
        if (!classrooms.isEmpty()) {
            String ids = classrooms.stream().map(ClickHouse::literal).collect(Collectors.joining(","));
            filter += " AND hasAny(classroom_ids, [" + ids + "])";
        }
        // One grouped query for a classroom, regardless of roster size.
        String roster = includeRoster ? "grouping(student_id) = 0, 'student'," : "";
        String studentColumn = includeRoster ? "student_id AS studentId," : "";
        var sql = """
                SELECT multiIf(%s grouping(subject_id) = 1, 'overall', grouping(task_id) = 1, 'subject', 'question') AS scope, %s
                       subject_id AS subjectId, task_id AS taskId, question_id AS questionId,
                       uniqExact(student_id) AS activeStudents,
                       uniqExactIf(source_id, event_type = 'ANSWER') AS attempts,
                       uniqExactIf(tuple(student_id, task_id), event_type = 'ANSWER') AS completedStudentTasks,
                       countIf(event_type = 'ANSWER') AS answers,
                       countIf(event_type = 'ANSWER' AND correct = 1) AS correctAnswers,
                       round(100.0 * correctAnswers / nullIf(answers, 0), 2) AS accuracyPercent,
                       countIf(event_type = 'CHECK') AS checks,
                       countIf(event_type = 'CHECK' AND correct = 0) AS incorrectChecks,
                       sum(has_reply) AS tutorReplies, countIf(event_type = 'CHAT') AS chats,
                       sum(used_solver) AS solverCalls, sum(input_tokens) AS inputTokens,
                       sum(output_tokens) AS outputTokens,
                       round(sum(latency_ms) / nullIf(tutorReplies, 0), 1) AS averageReplyMs
                FROM practice.learning_events FINAL
                WHERE %s
                GROUP BY GROUPING SETS ((), (subject_id), (subject_id, task_id, question_id)%s)
                ORDER BY scope, subjectId, taskId, questionId
                FORMAT JSON
                """.formatted(roster, studentColumn, filter, includeRoster ? ", (student_id)" : "");
        return mapper.readTree(execute(sql)).required("data");
    }
}
