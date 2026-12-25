package com.aiguidedpractice.backend.tutor.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import com.aiguidedpractice.backend.learning.service.PracticeJournal.Turn;
import com.aiguidedpractice.backend.learning.service.StudentPracticeService;
import com.aiguidedpractice.backend.tutor.service.TutorService.Conversation;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class TutorController {
    private final StudentPracticeService practice;

    private final ObjectMapper mapper;
    private final Set<String> active = ConcurrentHashMap.newKeySet();
    private final Semaphore capacity = new Semaphore(100);

    public TutorController(StudentPracticeService practice, ObjectMapper mapper) {
        this.mapper = mapper;
        this.practice = practice;
    }

    public record OpenRequest(Integer attemptNumber) {}
    public record Message(String clientTurnId, String text) {}

    @PostMapping("/student/tasks/{taskId}/questions/{questionId}/tutor-session")
    public Conversation open(@AuthenticationPrincipal Jwt jwt, @PathVariable String taskId,
                             @PathVariable String questionId, @RequestBody(required = false) OpenRequest body) {
        return practice.openTutor(jwt.getSubject(), taskId, questionId, body == null ? null : body.attemptNumber());
    }

    @GetMapping("/tutor-sessions/{id}")
    public Conversation history(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return practice.tutorHistory(jwt.getSubject(), id);
    }

    @PostMapping("/tutor-sessions/{id}/turns")
    public Turn send(@AuthenticationPrincipal Jwt jwt, @PathVariable String id, @RequestBody Message message) {
        return practice.sendTurn(jwt.getSubject(), id, message.clientTurnId(), message.text());
    }

    // Synchronous servlet streaming on Java 19. Keep the worker count bounded.
    @PostMapping("/tutor-sessions/{id}/turns/stream")
    public void stream(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
                       @RequestBody Message message, HttpServletResponse response) {
        String scope = jwt.getSubject() + "/" + id;
        if (!active.add(scope)) {
            response.setStatus(409);
            return;
        }
        try {
            if (!capacity.tryAcquire()) {
                response.setStatus(503);
                return;
            }
            var events = new Events(response);
            try {
                Turn saved = practice.streamTurn(jwt.getSubject(), id, message.clientTurnId(), message.text(),
                        events::approvedReply);
                events.send("done", saved);
            } catch (RuntimeException failure) {
                if (!response.isCommitted()) throw failure;
                events.send("error", Map.of("detail", "Reply interrupted. Please retry."));
            } finally {
                capacity.release();
            }
        } finally {
            active.remove(scope);
        }
    }

    private final class Events {
        private final HttpServletResponse response;
        private boolean disconnected;

        Events(HttpServletResponse response) {
            this.response = response;
        }

        void approvedReply(String reply) {
            var chunks = java.util.regex.Pattern.compile("\\S+\\s*|\\s+").matcher(reply);
            int count = 0;
            while (!disconnected && chunks.find()) {
                if (count > 0 && count < 60)
                    java.util.concurrent.locks.LockSupport.parkNanos(30_000_000L);
                send("delta", Map.of("text", chunks.group()));
                count++;
            }
        }

        void send(String name, Object data) {
            if (disconnected) return;
            try {
                if (!response.isCommitted()) {
                    response.setContentType("text/event-stream;charset=UTF-8");
                    response.setHeader("Cache-Control", "no-store, no-transform");
                    response.setHeader("X-Accel-Buffering", "no");
                }
                String frame = "event: " + name + "\ndata: " + mapper.writeValueAsString(data) + "\n\n";
                response.getOutputStream().write(frame.getBytes(StandardCharsets.UTF_8));
                response.flushBuffer();
            } catch (IOException | IllegalStateException gone) {
                // Finish consuming and saving the reply even when the tab goes away.
                disconnected = true;
            }
        }
    }
}
