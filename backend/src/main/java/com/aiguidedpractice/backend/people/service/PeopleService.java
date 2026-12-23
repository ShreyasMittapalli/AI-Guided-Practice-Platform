package com.aiguidedpractice.backend.people.service;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import com.aiguidedpractice.backend.common.PhoneNumber;
import com.aiguidedpractice.backend.people.domain.*;
import com.aiguidedpractice.backend.people.repo.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PeopleService {
    private final UserRepository users;
    private final ParentContactRepository contacts;
    private final ParentLinkRepository links;
    private final LoginIdentityRepository identities;
    private final PasswordEncoder passwordEncoder;

    public PeopleService(UserRepository users, ParentContactRepository contacts,
                         ParentLinkRepository links, LoginIdentityRepository identities,
                         PasswordEncoder passwordEncoder) {
        this.users = users;
        this.contacts = contacts;
        this.links = links;
        this.identities = identities;
        this.passwordEncoder = passwordEncoder;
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
        String temporaryPassword = required(request.temporaryPassword(), "Temporary password");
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
            User student = users.insert(new User(id(), username, name, Role.STUDENT,
                    passwordEncoder.encode(temporaryPassword), true, teacher.id(), now));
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
                    ensureIdentity(parentId, IdentityKind.PHONE, phone, now);
                    if (email != null) ensureIdentity(parentId, IdentityKind.EMAIL, email, now);
                } else {
                    if (identities.findByKindAndValue(IdentityKind.PHONE, phone).isPresent()
                            || (email != null && identities.findByKindAndValue(IdentityKind.EMAIL, email).isPresent())) {
                        throw new PeopleException("Phone or email already belongs to another account");
                    }
                    parentId = id();
                    String passwordHash = input.password() == null || input.password().isBlank()
                            ? null : passwordEncoder.encode(input.password());
                    users.insert(new User(parentId, "parent." + parentId, required(input.fullName(), "Parent name"),
                            Role.PARENT, passwordHash, passwordHash != null, teacher.id(), now));
                    contacts.insert(new ParentContact(id(), parentId, phone, email));
                    ensureIdentity(parentId, IdentityKind.PHONE, phone, now);
                    if (email != null) ensureIdentity(parentId, IdentityKind.EMAIL, email, now);
                }
                if (linkedParents.add(parentId)) {
                    links.insert(new ParentLink(id(), parentId, student.id(), teacher.id(), now));
                }
            }
            return student;
        } catch (DuplicateKeyException e) {
            throw new PeopleException("Username, phone or email already exists");
        }
    }

    private void ensureIdentity(String parentId, IdentityKind kind, String value, Instant now) {
        var existing = identities.findByKindAndValue(kind, value);
        if (existing.isPresent()) {
            if (!existing.get().userId().equals(parentId)) {
                throw new PeopleException("Phone or email belongs to another account");
            }
            return;
        }
        identities.insert(new LoginIdentity(id(), parentId, kind, value, null, now));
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
        required(value, "Parent phone");
        try {
            return PhoneNumber.normalize(value);
        } catch (IllegalArgumentException e) {
            throw new PeopleException("Parent phone must include the country code");
        }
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
