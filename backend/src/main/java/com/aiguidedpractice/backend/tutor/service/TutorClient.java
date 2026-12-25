package com.aiguidedpractice.backend.tutor.service;

import com.aiguidedpractice.backend.learning.domain.Question;

public interface TutorClient {
    String reply(Question question, String text, int step, boolean chat);
}
