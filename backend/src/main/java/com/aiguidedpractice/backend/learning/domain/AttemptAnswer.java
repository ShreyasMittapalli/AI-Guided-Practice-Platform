package com.aiguidedpractice.backend.learning.domain;

public record AttemptAnswer(String questionId, String prompt, String answer, boolean correct,
                            String correctAnswer, String explanation) {
}
