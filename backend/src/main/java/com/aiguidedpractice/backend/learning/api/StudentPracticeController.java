package com.aiguidedpractice.backend.learning.api;

import java.util.List;
import com.aiguidedpractice.backend.learning.service.StudentPracticeService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/student")
public class StudentPracticeController {
    private final StudentPracticeService practice;

    public StudentPracticeController(StudentPracticeService practice) {
        this.practice = practice;
    }

    public record CheckAnswerRequest(String questionId, String answer, String requestId, Integer attemptNumber) {
    }

    @GetMapping("/tasks")
    public List<StudentPracticeService.StudentTaskSummary> list(@AuthenticationPrincipal Jwt jwt) {
        return practice.listTasks(jwt.getSubject());
    }

    @GetMapping("/tasks/{id}")
    public StudentPracticeService.StudentTaskDetail detail(@AuthenticationPrincipal Jwt jwt,
                                                           @PathVariable String id) {
        return practice.detail(jwt.getSubject(), id);
    }

    @PostMapping("/tasks/{id}/check")
    public StudentPracticeService.AnswerCheck check(@AuthenticationPrincipal Jwt jwt,
                                                    @PathVariable String id,
                                                    @RequestBody(required = false) CheckAnswerRequest request) {
        return practice.checkAnswer(jwt.getSubject(), id,
                request == null ? null : request.questionId(),
                request == null ? null : request.answer(),
                request == null ? null : request.requestId(),
                request == null ? null : request.attemptNumber());
    }

    public record Message(String questionId, String requestId, String text, Integer attemptNumber) {}

    @PostMapping("/tasks/{id}/tutor")
    public com.aiguidedpractice.backend.learning.service.PracticeJournal.Turn chat(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String id, @RequestBody Message message) {
        return practice.chat(jwt.getSubject(), id, message.questionId(), message.requestId(),
                message.text(), message.attemptNumber());
    }

    @PostMapping("/tasks/{id}/attempts")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentPracticeService.StudentAttemptDetail submitAttempt(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String id,
            @RequestBody(required = false) StudentPracticeService.SubmitAttemptRequest request) {
        return practice.submitAttempt(jwt.getSubject(), id, request);
    }

    @GetMapping("/tasks/{id}/attempts")
    public List<StudentPracticeService.StudentAttemptSummary> taskAttempts(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String id) {
        return practice.listTaskAttempts(jwt.getSubject(), id);
    }

    @GetMapping("/attempts")
    public List<StudentPracticeService.StudentAttemptSummary> attempts(
            @AuthenticationPrincipal Jwt jwt) {
        return practice.listAttempts(jwt.getSubject());
    }
}
