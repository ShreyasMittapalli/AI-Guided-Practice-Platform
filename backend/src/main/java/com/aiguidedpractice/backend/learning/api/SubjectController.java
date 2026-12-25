package com.aiguidedpractice.backend.learning.api;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import com.aiguidedpractice.backend.learning.domain.Subject;
import com.aiguidedpractice.backend.learning.repo.SubjectRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/subjects")
public class SubjectController {
    private final SubjectRepository subjects;

    public SubjectController(SubjectRepository subjects) {
        this.subjects = subjects;
    }

    @GetMapping
    public List<Subject> list() {
        return subjects.findAll().stream()
                .sorted(Comparator.comparing((Subject subject) -> lower(subject.name()))
                        .thenComparing(Subject::id))
                .toList();
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
