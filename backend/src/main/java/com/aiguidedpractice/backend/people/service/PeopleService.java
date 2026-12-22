package com.aiguidedpractice.backend.people.service;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import com.aiguidedpractice.backend.people.domain.*;
import com.aiguidedpractice.backend.people.repo.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PeopleService {
    private final UserRepository users;
    private final ParentContactRepository contacts;
    private final ParentLinkRepository links;

    public PeopleService(UserRepository users, ParentContactRepository contacts, ParentLinkRepository links) {
        this.users = users;
        this.contacts = contacts;
        this.links = links;
    }

    @Transactional
    public User createStudent(String teacherId, CreateStudentRequest request) {
        if (request == null || request.parents() == null || request.parents().isEmpty()) {
            throw new PeopleException("At least one parent is required");
        }
        User teacher = users.findById(teacherId)
                .filter(user -> user.role() == Role.TEACHER)
                .orElseThrow(() -> new PeopleException("Teacher not found"));
        String username = required(request.username(), "Username").toLowerCase(Locale.ROOT);
        String name = required(request.fullName(), "Student name");
        if (users.findByUsername(username).isPresent()) {
            throw new PeopleException("Username already exists");
        }
        // Validate all contacts before writing any records.
        for (var parent : request.parents()) {
            if (parent == null) throw new PeopleException("Parent details are required");
            required(parent.fullName(), "Parent name");
            phone(parent.phone());
            email(parent.email());
        }
        try {
            Instant now = Instant.now();
            User student = users.insert(new User(id(), username, name, Role.STUDENT, teacher.id(), now));
            Set<String> linkedParents = new LinkedHashSet<>();
            for (var input : request.parents()) {
                String phone = phone(input.phone());
                String email = email(input.email());
                var byPhone = contacts.findByPhone(phone);
                var byEmail = email == null ? java.util.Optional.<ParentContact>empty() : contacts.findByEmail(email);
                if (byPhone.isPresent() && byEmail.isPresent()
                        && !byPhone.get().parentId().equals(byEmail.get().parentId())) {
                    throw new PeopleException("Phone and email belong to different parents");
                }
                if (byPhone.isEmpty() && byEmail.isPresent()) {
                    throw new PeopleException("Email is already linked to a different phone");
                }
                String parentId;
                if (byPhone.isPresent()) {
                    ParentContact existing = byPhone.get();
                    if (email != null && !email.equals(existing.email())) {
                        throw new PeopleException("Email differs from the existing parent contact");
                    }
                    parentId = existing.parentId();
                } else {
                    parentId = id();
                    users.insert(new User(parentId, "parent." + parentId, required(input.fullName(), "Parent name"),
                            Role.PARENT, teacher.id(), now));
                    contacts.insert(new ParentContact(id(), parentId, phone, email));
                }
                if (linkedParents.add(parentId)) {
                    links.insert(new ParentLink(id(), parentId, student.id(), teacher.id(), now));
                }
            }
            return student;
        } catch (DuplicateKeyException e) {
            throw new PeopleException("Username or parent contact already exists");
        }
    }

    public User requireTeacher(String id) {
        return requireRole(id, Role.TEACHER);
    }

    public User requireStudent(String id) {
        return requireRole(id, Role.STUDENT);
    }

    public java.util.List<User> studentsByIds(java.util.Collection<String> ids) {
        return users.findAllById(ids).stream().filter(user -> user.role() == Role.STUDENT).toList();
    }

    private User requireRole(String id, Role role) {
        if (id == null || id.isBlank()) throw new PeopleException("User ID is required");
        return users.findById(id).filter(user -> user.role() == role)
                .orElseThrow(() -> new PeopleException(role + " not found"));
    }
    private static String id() {
        return UUID.randomUUID().toString();
    }

    private static String required(String value, String label) {
        if (value == null || value.isBlank()) throw new PeopleException(label + " is required");
        return value.strip();
    }

    private static String phone(String value) {
        String normalized = required(value, "Parent phone").replaceAll("[\\s()\\-]", "");
        if (!normalized.matches("\\+[1-9]\\d{7,14}")) {
            throw new PeopleException("Parent phone must include the country code");
        }
        return normalized;
    }

    private static String email(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.strip().toLowerCase(Locale.ROOT);
        if (!normalized.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            throw new PeopleException("Invalid parent email");
        }
        return normalized;
    }
}