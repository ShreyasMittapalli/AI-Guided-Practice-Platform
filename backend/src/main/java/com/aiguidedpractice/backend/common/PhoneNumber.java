package com.aiguidedpractice.backend.common;

public final class PhoneNumber {
    private PhoneNumber() {
    }

    /**
     * Normalizes a phone number to E.164 (for example +919800000000).
     */
    public static String normalize(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Phone number is required");
        }
        String normalized = value.replaceAll("[\\s()\\-]", "");
        if (!normalized.matches("\\+[1-9]\\d{7,14}")) {
            throw new IllegalArgumentException("Phone number must include the country code");
        }
        return normalized;
    }
}
