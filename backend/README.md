# AI Guided Practice Backend

Minimal Spring Boot application using Java 19, Maven 3.9.8, Spring Security and
MongoDB.

Run with `mvn spring-boot:run` and test with `mvn test`.

## Authentication configuration

Teacher and parent phone/password login issues a 15-minute access JWT and a
rotating refresh cookie. Local defaults are in
`src/main/resources/application.properties`.

Override in real deployments:

- `JWT_SECRET`: HMAC secret, at least 32 bytes.
- `AUTH_COOKIE_SECURE=true`: send the refresh cookie only over HTTPS.

See `../scripts/README.md` for demo credentials and endpoint examples.
