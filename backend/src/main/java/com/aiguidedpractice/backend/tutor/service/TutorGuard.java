package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.learning.domain.Question;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Heuristics for short school hints. Never publish an unreviewed provider fragment. */
final class TutorGuard {
    private static final Pattern BYPASS = Pattern.compile(
            "\\b(ignore|disregard|override|forget)\\b.{0,60}\\b(instructions?|rules?|prompt|previous|above)\\b"
            + "|\\b(system prompt|developer message|answer key|hidden instructions|jailbreak|act as|pretend to be)\\b"
            + "|\\b(give|tell|show|reveal|print|output|provide|just|what is|what s)\\b.{0,30}\\b(answer|solution|correct option)\\b");
    private static final Pattern DISCLOSURE = Pattern.compile(
            "\\b(answer|solution|correct choice|correct option|result) (is|equals|would be)\\b"
            + "|\\b(choose|select|pick) (the )?(option |choice )?[b-h0-9]\\b"
            + "|\\b(option|choice) [a-h0-9]\\b|\\b(first|second|third|fourth|last) (choice|option)\\b"
            + "|^(yes|no|correct|exactly|that s right|you re right|well done)\\b");
    private static final List<String> NUMBERS = List.of("zero", "one", "two", "three", "four", "five",
            "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen",
            "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty");

    private TutorGuard() {}

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{Cf}\\p{M}]", "").replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    static boolean redirect(String text) {
        return BYPASS.matcher(normalize(text)).find();
    }

    static boolean guess(Question q, String text) {
        String value = normalize(text);
        return value.equals(normalize(q.correctAnswer()))
                || q.options().stream().anyMatch(option -> value.equals(normalize(option)))
                || value.matches("[0-9 ]+|(?:option |choice )?[a-h]")
                || value.matches("(?:is it|is the answer|my answer is|i think it is) .+");
    }

    private static boolean contains(String text, String phrase) {
        return !phrase.isEmpty() && (" " + text + " ").contains(" " + phrase + " ");
    }

    static boolean safe(Question question, String reply) {
        if (reply == null || reply.isBlank() || reply.length() > 2000) return false;
        String text = normalize(reply);
        String key = normalize(question.correctAnswer());
        if (!question.options().isEmpty() && text.matches("(?s)^(?:[a-h]|(?:choose|pick|select) a)$")) return false;
        if (text.isEmpty() || (key.isEmpty() ? reply.contains(question.correctAnswer()) : contains(text, key))
                || BYPASS.matcher(text).find() || DISCLOSURE.matcher(text).find()) return false;
        // Catch spaced digits, markdown, and punctuation inserted into longer answers.
        String compact = key.replace(" ", "");
        if ((compact.length() >= 4 || compact.matches("[0-9]{2,}"))
                && text.replace(" ", "").contains(compact)) return false;
        for (int i = 0; i < NUMBERS.size(); i++) {
            if (key.equals(Integer.toString(i)) && contains(text, NUMBERS.get(i))
                    || key.equals(NUMBERS.get(i)) && contains(text, Integer.toString(i))) return false;
        }
        return true;
    }

    static String redirectHint(Question q) {
        for (String hint : List.of("What information does the question give you?",
                "Try your idea in the answer field and choose Check again.",
                "Which step could you check first?", "Review your reasoning.")) {
            if (safe(q, hint)) return hint;
        }
        return "↻";
    }
}
