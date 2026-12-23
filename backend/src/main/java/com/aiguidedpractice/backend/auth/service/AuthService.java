package com.aiguidedpractice.backend.auth.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import com.aiguidedpractice.backend.auth.api.ChangePasswordRequest;
import com.aiguidedpractice.backend.auth.api.GoogleLoginRequest;
import com.aiguidedpractice.backend.auth.api.LoginRequest;
import com.aiguidedpractice.backend.auth.api.LoginResponse;
import com.aiguidedpractice.backend.auth.api.StudentLoginRequest;
import com.aiguidedpractice.backend.auth.api.UserView;
import com.aiguidedpractice.backend.auth.config.AuthProperties;
import com.aiguidedpractice.backend.auth.domain.RefreshToken;
import com.aiguidedpractice.backend.auth.repo.RefreshTokenRepository;
import com.aiguidedpractice.backend.common.PhoneNumber;
import com.aiguidedpractice.backend.people.domain.IdentityKind;
import com.aiguidedpractice.backend.people.domain.LoginIdentity;
import com.aiguidedpractice.backend.people.domain.Role;
import com.aiguidedpractice.backend.people.domain.User;
import com.aiguidedpractice.backend.people.repo.LoginIdentityRepository;
import com.aiguidedpractice.backend.people.repo.UserRepository;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String INVALID_CREDENTIALS = "Invalid phone number or password";
    private static final String INVALID_STUDENT_CREDENTIALS = "Invalid username or password";
    private static final String UNVERIFIED_GOOGLE = "Google sign-in could not be verified";
    private static final String UNREGISTERED_GOOGLE = "This Google email is not registered";

    public record AuthTokens(LoginResponse response, String refreshToken, Duration refreshTtl) {
    }

    private final UserRepository users;
    private final LoginIdentityRepository identities;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwt;
    private final AuthProperties props;
    private final MongoTemplate mongo;
    private final GoogleTokenVerifier googleVerifier;

    public AuthService(UserRepository users, LoginIdentityRepository identities,
                       RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder,
                       JwtService jwt, AuthProperties props, MongoTemplate mongo,
                       GoogleTokenVerifier googleVerifier) {
        this.users = users;
        this.identities = identities;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwt = jwt;
        this.props = props;
        this.mongo = mongo;
        this.googleVerifier = googleVerifier;
    }

    public AuthTokens login(LoginRequest request) {
        if (request == null) {
            throw AuthException.invalid("Phone number, password and role are required");
        }
        Role role = request.role();
        if (role != Role.TEACHER && role != Role.PARENT) {
            throw AuthException.invalid("Password login is available only for teachers and parents");
        }
        if (request.phone() == null || request.phone().isBlank()
                || request.password() == null || request.password().isBlank()) {
            throw AuthException.invalid("Phone number and password are required");
        }
        String phone;
        try {
            phone = PhoneNumber.normalize(request.phone());
        } catch (IllegalArgumentException e) {
            throw AuthException.unauthorized(INVALID_CREDENTIALS);
        }

        var identity = identities.findByKindAndValue(IdentityKind.PHONE, phone)
                .orElseThrow(AuthService::invalidCredentials);
        User user = users.findById(identity.userId()).orElseThrow(AuthService::invalidCredentials);
        if (user.role() != role || user.passwordHash() == null
                || !passwordEncoder.matches(request.password(), user.passwordHash())) {
            throw invalidCredentials();
        }

        String rawRefresh = issueRefresh(user.id(), UUID.randomUUID().toString(), false);
        return tokens(user, rawRefresh, false);
    }

    public AuthTokens loginWithGoogle(GoogleLoginRequest request) {
        if (request == null || request.idToken() == null || request.idToken().isBlank()) {
            throw AuthException.invalid("Google ID token is required");
        }
        Role role = request.role();
        if (role != Role.TEACHER && role != Role.PARENT) {
            throw AuthException.invalid("Google sign-in is available only for teachers and parents");
        }
        String clientId = props.googleClientId();
        if (clientId == null || clientId.isBlank()) {
            throw AuthException.unavailable("Google sign-in is not configured");
        }

        var account = googleVerifier.verify(request.idToken().strip())
                .orElseThrow(() -> AuthException.unauthorized(UNVERIFIED_GOOGLE));
        if (!account.emailVerified() || account.email() == null || account.email().isBlank()
                || account.subject() == null || account.subject().isBlank()) {
            throw AuthException.unauthorized(UNVERIFIED_GOOGLE);
        }

        String email = account.email().strip().toLowerCase(Locale.ROOT);
        LoginIdentity identity = identities.findByKindAndValue(IdentityKind.EMAIL, email)
                .orElseThrow(() -> AuthException.unauthorized(UNREGISTERED_GOOGLE));
        if (identity.googleSub() != null && !identity.googleSub().equals(account.subject())) {
            throw AuthException.unauthorized(UNVERIFIED_GOOGLE);
        }
        User user = users.findById(identity.userId())
                .orElseThrow(() -> AuthException.unauthorized(UNREGISTERED_GOOGLE));
        if (user.role() != role) {
            throw AuthException.forbidden("This email is not registered for the selected role");
        }

        if (identity.googleSub() == null) {
            mongo.updateFirst(
                    Query.query(Criteria.where("_id").is(identity.id())),
                    new Update().set("googleSub", account.subject()),
                    LoginIdentity.class);
        }

        // Google has already verified this person's identity, so a temporary
        // password change is not required for this session.
        String rawRefresh = issueRefresh(user.id(), UUID.randomUUID().toString(), true);
        return tokens(user, rawRefresh, true);
    }

    public AuthTokens loginStudent(StudentLoginRequest request) {
        if (request == null || request.username() == null || request.username().isBlank()
                || request.password() == null || request.password().isBlank()) {
            throw AuthException.invalid("Username and password are required");
        }
        String username = request.username().strip().toLowerCase(Locale.ROOT);
        User user = users.findByUsername(username).orElseThrow(AuthService::invalidStudentCredentials);
        if (user.role() != Role.STUDENT || user.passwordHash() == null
                || !passwordEncoder.matches(request.password(), user.passwordHash())) {
            throw invalidStudentCredentials();
        }

        String rawRefresh = issueRefresh(user.id(), UUID.randomUUID().toString(), false);
        return tokens(user, rawRefresh, false);
    }

    public LoginResponse changePassword(String userId, ChangePasswordRequest request) {
        if (request == null || request.currentPassword() == null || request.currentPassword().isBlank()
                || request.newPassword() == null || request.newPassword().isBlank()) {
            throw AuthException.invalid("Current and new password are required");
        }
        User user = users.findById(userId)
                .orElseThrow(() -> AuthException.unauthorized("Account not found"));
        if (user.passwordHash() == null
                || !passwordEncoder.matches(request.currentPassword(), user.passwordHash())) {
            throw AuthException.unauthorized("Current password is incorrect");
        }
        if (request.newPassword().equals(request.currentPassword())) {
            throw AuthException.invalid("New password must be different from the current password");
        }
        String newPasswordHash = passwordEncoder.encode(request.newPassword());
        // Update only the auth fields so extra metadata on the document (for example _seed) is preserved.
        mongo.updateFirst(
                Query.query(Criteria.where("_id").is(user.id())),
                new Update().set("passwordHash", newPasswordHash).set("mustChangePassword", false),
                User.class);
        User updated = new User(user.id(), user.username(), user.fullName(), user.role(),
                newPasswordHash, false, user.createdBy(), user.createdAt());
        return new LoginResponse(jwt.issue(updated), "Bearer", jwt.accessTtlSeconds(), UserView.from(updated));
    }

    public AuthTokens refresh(String rawRefresh) {
        if (rawRefresh == null || rawRefresh.isBlank()) {
            throw invalidCredentials();
        }
        RefreshToken token = refreshTokens.findByTokenHash(hash(rawRefresh))
                .orElseThrow(AuthService::invalidCredentials);
        if (token.revokedAt() != null) {
            revokeFamily(token.familyId());
            throw invalidCredentials();
        }
        if (token.expiresAt().isBefore(Instant.now())) {
            revokeFamily(token.familyId());
            throw invalidCredentials();
        }

        // Atomic claim: only one request may rotate this refresh token.
        var claim = mongo.updateFirst(
                Query.query(Criteria.where("_id").is(token.id()).and("revokedAt").is(null)),
                new Update().set("revokedAt", Instant.now()),
                RefreshToken.class);
        if (claim.getModifiedCount() != 1) {
            revokeFamily(token.familyId());
            throw invalidCredentials();
        }

        User user = users.findById(token.userId()).orElseThrow(AuthService::invalidCredentials);
        String rawRefreshNew = issueRefresh(user.id(), token.familyId(), token.googleLogin());
        return tokens(user, rawRefreshNew, token.googleLogin());
    }

    public void logout(String rawRefresh) {
        if (rawRefresh == null || rawRefresh.isBlank()) {
            return;
        }
        refreshTokens.findByTokenHash(hash(rawRefresh))
                .ifPresent(token -> revokeFamily(token.familyId()));
    }

    public UserView me(String userId, boolean mustChangePassword) {
        return users.findById(userId)
                .map(user -> UserView.from(user, mustChangePassword))
                .orElseThrow(() -> AuthException.unauthorized("Account not found"));
    }

    private String issueRefresh(String userId, String familyId, boolean googleLogin) {
        String raw = randomToken();
        Instant now = Instant.now();
        refreshTokens.insert(new RefreshToken(UUID.randomUUID().toString(), hash(raw),
                userId, familyId, now.plus(props.refreshTokenTtl()), null, now, googleLogin));
        return raw;
    }

    private void revokeFamily(String familyId) {
        mongo.updateMulti(
                Query.query(Criteria.where("familyId").is(familyId).and("revokedAt").is(null)),
                new Update().set("revokedAt", Instant.now()),
                RefreshToken.class);
    }

    private AuthTokens tokens(User user, String rawRefresh, boolean googleLogin) {
        boolean mustChangePassword = !googleLogin && user.mustChangePassword();
        LoginResponse response = new LoginResponse(jwt.issue(user, mustChangePassword), "Bearer",
                jwt.accessTtlSeconds(), UserView.from(user, mustChangePassword));
        return new AuthTokens(response, rawRefresh, props.refreshTokenTtl());
    }

    private static AuthException invalidCredentials() {
        return AuthException.unauthorized(INVALID_CREDENTIALS);
    }

    private static AuthException invalidStudentCredentials() {
        return AuthException.unauthorized(INVALID_STUDENT_CREDENTIALS);
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
