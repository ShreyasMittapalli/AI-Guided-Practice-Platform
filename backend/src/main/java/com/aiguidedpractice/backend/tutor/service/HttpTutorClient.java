package com.aiguidedpractice.backend.tutor.service;

import java.util.function.Consumer;
import com.aiguidedpractice.backend.learning.domain.Question;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.HttpURLConnection;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

@Component
@Primary
public class HttpTutorClient implements TutorClient {
    private static final org.slf4j.Logger log = LoggerFactory.getLogger(HttpTutorClient.class);
    private final ObjectMapper mapper;
    private final LocalTutorClient fallback;
    private final URI endpoint;
    private final String key;

    public HttpTutorClient(ObjectMapper mapper, LocalTutorClient fallback,
            @Value("${TUTOR_URL:http://127.0.0.1:8000/internal/tutor/stream}") URI endpoint,
            @Value("${TUTOR_INTERNAL_KEY:}") String key) {
        this.mapper = mapper;
        this.fallback = fallback;
        this.endpoint = endpoint;
        this.key = key;
    }

    private record Request(String question, String answerKey, String wrongAnswer, String message,
                           String hint, List<String> options, List<Exchange> history, boolean chat,
                           int tokenBudget) {}

    @Override
    public String reply(Question q, String text, int step, boolean chat, Context context) {
        return stream(q, text, step, chat, context, ignored -> {}).text();
    }

    @Override
    public Reply stream(Question q, String text, int step, boolean chat, Context context,
                         Consumer<String> onDelta) {
        if (key.isBlank()) return fallback.stream(q, text, step, chat, context, onDelta);
        var reply = new StringBuilder();
        HttpURLConnection connection = null;
        try {
            var body = new Request(q.prompt(), q.correctAnswer(), context.wrongAnswer(), text,
                    TutorGuard.safe(q, q.hint()) ? q.hint() : null, q.options(), context.history(), chat,
                    context.tokenBudget());
            connection = (HttpURLConnection) endpoint.toURL().openConnection();
            connection.setConnectTimeout(2000);
            connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("X-Internal-Key", key);
            try (var out = connection.getOutputStream()) {
                mapper.writeValue(out, body);
            }
            if (connection.getResponseCode() != 200) throw new IOException("Tutor unavailable");
            try (var lines = new BufferedReader(new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = lines.readLine()) != null) {
                    if (line.isBlank()) continue;
                    var event = mapper.readTree(line);
                    String type = event.path("type").asText();
                    if (("done".equals(type) || "error".equals(type)) && event.hasNonNull("model")) {
                        int input = event.path("inputTokens").asInt(-1);
                        int output = event.path("outputTokens").asInt(-1);
                        if (input < 0 || output < 0) throw new IOException("Invalid tutor usage");
                        context.report().accept(new Usage(event.get("model").asText(), input, output));
                    }
                    if ("done".equals(type) && !reply.toString().isBlank()) {
                        return new Reply(reply.toString(), event.path("usedSolver").asBoolean(false));
                    }
                    if (!"delta".equals(type) || !event.path("text").isTextual())
                        throw new IOException("Invalid tutor event");
                    String part = event.get("text").asText();
                    if (reply.length() + part.length() > 2000) throw new IOException("Tutor reply too long");
                    reply.append(part);
                    onDelta.accept(part);
                }
                throw new IOException("Incomplete tutor stream");
            }
        } catch (IOException e) {
            // A second answer must never be appended to a partially displayed one.
            if (!reply.isEmpty()) throw new java.io.UncheckedIOException(e);
            log.warn("Tutor unavailable. Using local guidance.");
            return fallback.stream(q, text, step, chat, context, onDelta);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
