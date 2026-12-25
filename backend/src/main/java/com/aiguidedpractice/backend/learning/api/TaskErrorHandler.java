package com.aiguidedpractice.backend.learning.api;

import com.aiguidedpractice.backend.learning.service.TaskException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class TaskErrorHandler {
    @ExceptionHandler(TaskException.class)
    ProblemDetail taskError(TaskException e) {
        HttpStatus status = switch (e.kind()) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
        };
        return ProblemDetail.forStatusAndDetail(status, e.getMessage());
    }
}
