package com.aiguidedpractice.backend.learning.domain;

import java.util.List;

public record Question(String id,
                       QuestionType type,
                       String prompt,
                       List<String> options,
                       String correctAnswer,
                       String hint,
                       String explanation) {
    public Question {
        options = options == null ? List.of() : List.copyOf(options);
    }
}
