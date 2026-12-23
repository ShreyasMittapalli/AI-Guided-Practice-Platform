package com.aiguidedpractice.backend.auth.service;

import java.util.Optional;

public interface GoogleTokenVerifier {
    Optional<VerifiedGoogleAccount> verify(String idToken);
}
