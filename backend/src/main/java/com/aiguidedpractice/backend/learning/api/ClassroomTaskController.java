package com.aiguidedpractice.backend.learning.api;

import java.util.List;
import com.aiguidedpractice.backend.learning.service.TaskService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/classrooms/{classroomId}/task-sets")
public class ClassroomTaskController {
    private final TaskService tasks;

    public ClassroomTaskController(TaskService tasks) {
        this.tasks = tasks;
    }

    @GetMapping
    public List<TaskService.ClassroomTaskSet> list(@AuthenticationPrincipal Jwt jwt,
                                                   @PathVariable String classroomId) {
        return tasks.listClassroomTaskSets(jwt.getSubject(), classroomId);
    }

    @PutMapping("/{taskId}/unlock")
    public TaskService.ClassroomTaskUnlock unlock(@AuthenticationPrincipal Jwt jwt,
                                                  @PathVariable String classroomId,
                                                  @PathVariable String taskId) {
        return tasks.unlockForClassroom(jwt.getSubject(), classroomId, taskId);
    }

    @DeleteMapping("/{taskId}/unlock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void lock(@AuthenticationPrincipal Jwt jwt, @PathVariable String classroomId,
                     @PathVariable String taskId) {
        tasks.lockForClassroom(jwt.getSubject(), classroomId, taskId);
    }
}
