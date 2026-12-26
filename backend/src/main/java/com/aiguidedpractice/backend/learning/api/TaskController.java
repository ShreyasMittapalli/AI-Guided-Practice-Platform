package com.aiguidedpractice.backend.learning.api;

import java.util.List;
import com.aiguidedpractice.backend.learning.domain.PracticeTask;
import com.aiguidedpractice.backend.learning.service.TaskService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {
    private final TaskService tasks;

    public TaskController(TaskService tasks) {
        this.tasks = tasks;
    }

    @GetMapping
    public List<PracticeTask> list(@AuthenticationPrincipal Jwt jwt,
                                   @RequestParam(name = "subjectId", required = false) String subjectId) {
        return tasks.list(jwt.getSubject(), subjectId);
    }

    @GetMapping("/assignments")
    public java.util.Map<String, List<String>> assignments(@AuthenticationPrincipal Jwt jwt) {
        return tasks.assignments(jwt.getSubject());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PracticeTask create(@AuthenticationPrincipal Jwt jwt,
                               @RequestBody TaskService.CreateTaskRequest request) {
        return tasks.create(jwt.getSubject(), request);
    }

    @GetMapping("/{id}")
    public PracticeTask detail(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        return tasks.detail(jwt.getSubject(), id);
    }

    @PatchMapping("/{id}")
    public PracticeTask update(@AuthenticationPrincipal Jwt jwt, @PathVariable String id,
                               @RequestBody TaskService.UpdateTaskRequest request) {
        return tasks.update(jwt.getSubject(), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        tasks.delete(jwt.getSubject(), id);
    }
}
