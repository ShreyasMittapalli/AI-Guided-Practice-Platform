package com.aiguidedpractice.backend.tutor.service;

import java.util.function.Consumer;
import com.aiguidedpractice.backend.learning.domain.Question;

import java.util.List;

public interface TutorClient {
    record Exchange(String student, String tutor) {}
    record Context(String wrongAnswer, List<Exchange> history) {}

    default String stream(Question question, String text, int step, boolean chat, Context context,
                          Consumer<String> onDelta) {
        String result = reply(question, text, step, chat, context);
        onDelta.accept(result);
        return result;
    }

    String reply(Question question, String text, int step, boolean chat, Context context);
}
