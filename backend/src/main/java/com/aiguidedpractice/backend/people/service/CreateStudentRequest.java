package com.aiguidedpractice.backend.people.service;

import java.util.List;

public record CreateStudentRequest(String username, String fullName, List<ParentInput> parents) {
    public record ParentInput(String fullName, String phone, String email) {
    }
}