package com.aiguidedpractice.backend.tutor.api;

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

    public TutorController(StudentPracticeService practice) {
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
}
