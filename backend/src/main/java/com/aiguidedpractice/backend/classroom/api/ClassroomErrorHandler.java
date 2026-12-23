package com.aiguidedpractice.backend.classroom.api;

import com.aiguidedpractice.backend.classroom.service.ClassroomException;
import com.aiguidedpractice.backend.people.service.PeopleException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ClassroomErrorHandler {
    @ExceptionHandler(ClassroomException.class)
    ProblemDetail classroomError(ClassroomException e) {
        HttpStatus status = switch (e.kind()) {
            case INVALID -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case CONFLICT -> HttpStatus.CONFLICT;
        };
        return ProblemDetail.forStatusAndDetail(status, e.getMessage());
    }

    @ExceptionHandler(PeopleException.class)
    ProblemDetail peopleError(PeopleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}