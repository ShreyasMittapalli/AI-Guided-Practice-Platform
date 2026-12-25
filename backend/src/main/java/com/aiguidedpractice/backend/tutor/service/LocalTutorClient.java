package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.learning.domain.Question;
import org.springframework.stereotype.Component;

@Component
public class LocalTutorClient implements TutorClient {
    // Offline coaching only. Never use the explanation as a hint.
    @Override
    public String reply(Question q, String text, int step, boolean chat, Context context) {
        String clue = q.hint();
        boolean hasHint = clue != null && !clue.isBlank()
                && !clue.toLowerCase(java.util.Locale.ROOT).contains(q.correctAnswer().strip().toLowerCase(java.util.Locale.ROOT));
        if (hasHint && (step == 1 || (chat && text.equalsIgnoreCase("Repeat hint")))) return clue;
        if (chat && text.equalsIgnoreCase(q.correctAnswer().strip()))
            return "That matches. Try it in the answer field and choose Check again to finish.";
        if (chat && text.equalsIgnoreCase("I'm ready"))
            return "Enter your answer in the question and choose Check again. I'll keep our conversation here.";
        if (chat && text.matches("(?is).*(give me|tell me|show me).*answer.*"))
            return "Let's work it out together. Which part of the question are you unsure about?";
        if (chat && text.matches("(?is).*(stuck|confused|don.t know|help).*"))
            return hasHint ? "Let's break down this clue: " + clue + " Which word or step is unclear?"
                    : "Start small. Can you restate the question in your own words?";
        if (chat && q.options().stream().anyMatch(text::equalsIgnoreCase))
            return "Try ruling out that choice. Which other option fits the clue better?";
        if (!q.options().isEmpty()) {
            return switch ((step - 1) % 3) {
                case 0 -> "Which choice can you rule out first? Look for a detail that contradicts the question.";
                case 1 -> "Compare the two most likely choices. What makes them different?";
                default -> "Try reading your choice as part of the question. Does it satisfy every condition?";
            };
        }
        return switch ((step - 1) % 3) {
            case 0 -> "What is the question asking you to find? Write down one fact it gives you.";
            case 1 -> "What rule or definition connects that fact to the missing answer?";
            default -> "Test your idea against the original question. Which step might need changing?";
        };
    }
}
