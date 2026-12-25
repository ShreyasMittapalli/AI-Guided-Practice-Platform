package com.aiguidedpractice.backend.tutor.service;

import java.util.function.Consumer;
import com.aiguidedpractice.backend.learning.domain.Question;

import java.util.List;

public interface TutorClient {
    record Exchange(String student, String tutor) {}
    record Usage(String model, int inputTokens, int outputTokens) {
        public Usage {
            if (inputTokens < 0 || outputTokens < 0) throw new IllegalArgumentException("Invalid token counts");
        }

        long total() { return (long) inputTokens + outputTokens; }
    }

    record Context(String wrongAnswer, List<Exchange> history, int tokenBudget, Consumer<Usage> report) {
        public Context(String wrongAnswer, List<Exchange> history) {
            this(wrongAnswer, history, 20000, ignored -> {});
        }
    }

    record Reply(String text, boolean usedSolver) {}

    default Reply stream(Question question, String text, int step, boolean chat, Context context,
                          Consumer<String> onDelta) {
        String result = reply(question, text, step, chat, context);
        onDelta.accept(result);
        return new Reply(result, false);
    }

    String reply(Question question, String text, int step, boolean chat, Context context);
}
