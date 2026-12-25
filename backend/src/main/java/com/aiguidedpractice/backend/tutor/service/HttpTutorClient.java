package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.learning.domain.Question;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

@Component
@Primary
public class HttpTutorClient implements TutorClient {
    private static final org.slf4j.Logger log = LoggerFactory.getLogger(HttpTutorClient.class);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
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
                           String hint, List<String> options, List<Exchange> history, boolean chat) {}

    @Override
    public String reply(Question q, String text, int step, boolean chat, Context context) {
        if (!key.isBlank()) {
            try {
                var body = new Request(q.prompt(), q.correctAnswer(), context.wrongAnswer(), text,
                        q.hint() == null || q.hint().isBlank() ? null : q.hint(), q.options(), context.history(), chat);
                var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(15))
                        .header("Content-Type", "application/json").header("X-Internal-Key", key)
                        .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body))).build();
                var response = http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                        .get(16, TimeUnit.SECONDS);
                if (response.statusCode() == 200) return decode(response.body());
                log.warn("Tutor HTTP status {}. Using local guidance.", response.statusCode());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException | ExecutionException | TimeoutException e) {
                log.warn("Tutor unavailable. Using local guidance.");
            }
        }
        return fallback.reply(q, text, step, chat, context);
    }

    String decode(String stream) throws IOException {
        var reply = new StringBuilder();
        for (var line : stream.lines().toList()) {
            if (line.isBlank()) continue;
            var event = mapper.readTree(line);
            String type = event.path("type").asText();
            if ("done".equals(type) && !reply.toString().isBlank()) return reply.toString();
            if (!"delta".equals(type) || !event.path("text").isTextual())
                throw new IOException("Invalid tutor event");
            reply.append(event.get("text").asText());
        }
        throw new IOException("Incomplete tutor stream");
    }
}
