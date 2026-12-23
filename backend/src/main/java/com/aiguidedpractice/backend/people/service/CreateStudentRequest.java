package com.aiguidedpractice.backend.people.service;

import java.util.List;

public record CreateStudentRequest(String username, String fullName, String temporaryPassword,
                                   List<ParentInput> parents) {
    public record ParentInput(String fullName, String phone, String email, String password) {
        public ParentInput(String fullName, String phone, String email) {
            this(fullName, phone, email, null);
        }
    }
}
