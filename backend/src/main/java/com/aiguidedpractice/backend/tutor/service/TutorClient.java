package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.learning.domain.Question;

import java.util.List;

public interface TutorClient {
    record Exchange(String student, String tutor) {}
    record Context(String wrongAnswer, List<Exchange> history) {}

    String reply(Question question, String text, int step, boolean chat, Context context);
}
