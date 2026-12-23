package com.aiguidedpractice.backend.auth.service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;
import java.util.Optional;
import com.aiguidedpractice.backend.auth.config.AuthProperties;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.springframework.stereotype.Service;

@Service
public class GoogleTokenVerifierImpl implements GoogleTokenVerifier {
    private final GoogleIdTokenVerifier verifier;

    public GoogleTokenVerifierImpl(AuthProperties props) {
        String clientId = props.googleClientId();
        if (clientId == null || clientId.isBlank()) {
            this.verifier = null;
        } else {
            this.verifier = new GoogleIdTokenVerifier.Builder(
                    new NetHttpTransport(), GsonFactory.getDefaultInstance())
                    .setAudience(List.of(clientId.strip()))
                    .build();
        }
    }

    @Override
    public Optional<VerifiedGoogleAccount> verify(String idToken) {
        if (verifier == null) return Optional.empty();
        try {
            GoogleIdToken token = verifier.verify(idToken);
            if (token == null) return Optional.empty();
            GoogleIdToken.Payload payload = token.getPayload();
            String email = payload.getEmail();
            String subject = payload.getSubject();
            if (email == null || email.isBlank() || subject == null || subject.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(new VerifiedGoogleAccount(
                    email, Boolean.TRUE.equals(payload.getEmailVerified()), subject));
        } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
