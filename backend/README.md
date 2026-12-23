# AI Guided Practice Backend

Minimal Spring Boot application using Java 19, Maven 3.9.8, Spring Security and
MongoDB.

Run with `mvn spring-boot:run` and test with `mvn test`.

On Windows, running the packaged jar directly from `target/` locks that jar, so
`mvn clean` fails with "The process cannot access the file". Stop the backend
before cleaning, or run the jar from a copy outside `target/`.

## Authentication configuration

Teacher and parent phone/password login and student username/password login
issue a 15-minute access JWT and a rotating refresh cookie. New students and
new parents created with a password, plus seeded accounts, must change their
password on first sign-in via `POST /api/v1/auth/password` (available to all
signed-in roles). Local defaults are in
`src/main/resources/application.properties`.

Secrets and local configuration live in `backend/.env`, which is ignored by git.
Copy `backend/.env.example` to `backend/.env` and set:

- `JWT_SECRET`: HMAC secret, at least 32 bytes.
- `AUTH_COOKIE_SECURE=true`: send the refresh cookie only over HTTPS.
- `GOOGLE_CLIENT_ID`: Google OAuth Web client ID; blank disables Google sign-in.

The backend loads `backend/.env` automatically when started from `backend/` or
the project root. Real environment variables override values in `.env` in
deployments. `src/main/resources/application.properties` contains only
placeholders and non-secret defaults.

See `../scripts/README.md` for demo credentials and endpoint examples.
