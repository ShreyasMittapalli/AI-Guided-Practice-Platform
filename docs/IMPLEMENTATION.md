# AI Guided Practice Platform — Implementation Handoff

> **Purpose:** This document is a detailed handoff for another engineer/agent continuing work on the repository. It describes the current design, files, MongoDB collections, APIs, UI, seed data, tests, and local development workflow.
>
> **Repository state at handoff:** branch `main`, commit `95134c9` (`feat: add classroom task unlocking, student practice, and attempt history`), working tree clean before this document was added. This document itself is intentionally uncommitted unless the team chooses to commit it.
>
> **Date:** 2026-12-25

---

## 1. Product overview

The project is a school learning workspace with three roles:

- **Teacher** — creates/manages classrooms, assigns subjects to classrooms, manages rosters and parent contacts, and unlocks/locks practice task sets for each classroom.
- **Student** — sees only task sets unlocked for a classroom they are enrolled in, answers plain multiple-choice and short-answer questions, gets server-checked feedback, and can retake sets without limit. Every completed attempt is saved and shown in practice history and a Progress page.
- **Parent** — authentication exists (phone/password and Google for registered emails), but parent workspace features are still placeholders.

The current learning loop is:

1. A teacher owns a classroom.
2. The classroom is assigned one or more **subjects** (e.g. Mathematics, Science, General Knowledge).
3. A **practice task** is a question set mapped to one subject. Tasks can be created by teachers through the API or loaded from seed/question-bank scripts.
4. A teacher opens a classroom and **unlocks** individual task sets whose subject is assigned to that classroom.
5. A student enrolled in that classroom sees the unlocked sets in **Practice**.
6. The student answers each question; the frontend calls a server-side **check** endpoint for immediate feedback.
7. When the student finishes the set, the frontend submits all answers to the **attempts** endpoint. The backend re-evaluates every answer, computes the score, and stores an immutable attempt snapshot.
8. The student sees the saved attempt, best score, per-set attempt history, and a global **Progress** record.

There is **no task-authoring UI yet**; teacher task CRUD exists as backend APIs. The teacher UI currently covers classrooms, subjects, task-set unlocking, rosters, and the student directory.

---

## 2. Architecture

### 2.1 Stack

| Layer | Technology |
|---|---|
| Backend | Java 19, Spring Boot `3.5.16`, Maven |
| Backend security | Spring Security, OAuth2 Resource Server, HS256 JWT, BCrypt |
| Database | MongoDB 8.0, replica set `rs0` (required for transactions) |
| Google auth | Google Identity Services on frontend; `google-api-client` `2.7.2` on backend |
| Frontend | React `19`, Vite `6`, plain CSS |
| Frontend routing | Hash-based routing in `AppShell.jsx` (no router library) |
| Tests | JUnit 5, Spring Boot Test, MockMvc, TestRestTemplate, AssertJ |

### 2.2 Runtime topology

- Backend: `http://localhost:8080`
- Frontend dev server: `http://localhost:5173`
- Vite proxies `/api` to `http://localhost:8080` (`frontend/vite.config.js`).
- MongoDB container: `practice-mongodb`, host port `27018` mapped to container port `27017`.
- Dev database: `ai_guided_practice`.
- Tests use unique databases named `practice_test_<uuid>` and drop them after the test class finishes.

### 2.3 High-level request flow

```text
Browser (React)
  │  fetch /api/... (Vite proxy in dev)
  ▼
Spring Security filter chain
  ├─ JWT bearer authentication (role claim -> ROLE_<ROLE>)
  ├─ MustChangePasswordFilter
  └─ endpoint authorization
  ▼
Controllers (auth / classroom / people / learning)
  ▼
Services
  ├─ AuthService, JwtService, GoogleTokenVerifierImpl
  ├─ PeopleService
  ├─ ClassroomService
  ├─ TaskService
  └─ StudentPracticeService
  ▼
Spring Data MongoDB repositories
  ▼
MongoDB (ai_guided_practice)
```

---

## 3. Repository map

```text
.
├── backend/
│   ├── compose.yaml
│   ├── pom.xml
│   ├── README.md
│   ├── .env.example
│   ├── .gitignore
│   └── src/
│       ├── main/
│       │   ├── java/com/aiguidedpractice/backend/
│       │   │   ├── AiGuidedPracticeApplication.java
│       │   │   ├── common/
│       │   │   │   └── PhoneNumber.java
│       │   │   ├── auth/
│       │   │   │   ├── api/          AuthController, MeController, DTOs, AuthErrorHandler
│       │   │   │   ├── config/       SecurityConfig, AuthProperties, MustChangePasswordFilter
│       │   │   │   ├── domain/       RefreshToken
│       │   │   │   ├── repo/         RefreshTokenRepository
│       │   │   │   └── service/      AuthService, JwtService, GoogleTokenVerifier*
│       │   │   ├── people/
│       │   │   │   ├── api/          StudentController
│       │   │   │   ├── config/       MongoTransactionConfig
│       │   │   │   ├── domain/       User, Role, LoginIdentity, IdentityKind, ParentContact, ParentLink
│       │   │   │   ├── repo/         UserRepository, LoginIdentityRepository, ParentContactRepository, ParentLinkRepository
│       │   │   │   └── service/      PeopleService, PeopleException, CreateStudentRequest
│       │   │   ├── classroom/
│       │   │   │   ├── api/          ClassroomController, ClassroomErrorHandler
│       │   │   │   ├── domain/       Classroom, Enrollment
│       │   │   │   ├── repo/         ClassroomRepository, EnrollmentRepository
│       │   │   │   └── service/      ClassroomService, ClassroomException
│       │   │   └── learning/
│       │   │       ├── api/          TaskController, SubjectController, ClassroomTaskController,
│       │   │       │                 StudentPracticeController, TaskErrorHandler
│       │   │       ├── domain/       Subject, PracticeTask, Question, QuestionType,
│       │   │       │                 TaskUnlock, TaskAttempt, AttemptAnswer
│       │   │       ├── repo/         SubjectRepository, PracticeTaskRepository,
│       │   │       │                 TaskUnlockRepository, TaskAttemptRepository
│       │   │       └── service/      TaskService, StudentPracticeService, TaskException
│       │   └── resources/
│       │       └── application.properties
│       └── test/java/com/aiguidedpractice/backend/
│           ├── AiGuidedPracticeApplicationTests.java
│           ├── auth/AuthHttpTests.java
│           ├── people/PeopleServiceTests.java
│           ├── classroom/ClassroomTests.java
│           ├── classroom/ClassroomHttpSmokeTests.java
│           └── learning/LearningModelTests.java
│               learning/LearningHttpTests.java
├── frontend/
│   ├── package.json
│   ├── vite.config.js
│   ├── index.html
│   └── src/
│       ├── main.jsx
│       ├── App.jsx
│       ├── AppShell.jsx
│       ├── api.js
│       ├── TeacherWorkspace.jsx
│       ├── StudentPractice.jsx
│       ├── StudentProgress.jsx
│       ├── Icons.jsx
│       ├── LearningArt.jsx
│       └── styles.css
├── scripts/
│   ├── README.md
│   ├── seed-demo.js / seed-demo.ps1
│   ├── seed-learning.js / seed-learning.ps1
│   ├── seed-net-questions.ps1
│   ├── seed-auth.js / seed-auth.ps1
│   ├── seed-bulk.js / seed-bulk.ps1
│   └── register-email.js / register-email.ps1
└── docs/
    └── IMPLEMENTATION.md   ← this document
```

---

## 4. Domain model and MongoDB collections

MongoDB database: `ai_guided_practice` (dev). Spring Data MongoDB maps Java record components to document fields. `@Id` maps to `_id`. `spring.data.mongodb.auto-index-creation=true` creates the annotated indexes at startup.

### 4.1 Collection summary

| Collection | Java type | Purpose |
|---|---|---|
| `users` | `people.domain.User` | All accounts: teachers, students, parents |
| `loginIdentities` | `people.domain.LoginIdentity` | Phone/email login identities and Google `sub` binding |
| `refreshTokens` | `auth.domain.RefreshToken` | Rotating refresh-token families, TTL cleanup |
| `parentContacts` | `people.domain.ParentContact` | Parent phone/email contact details |
| `parentLinks` | `people.domain.ParentLink` | Parent ↔ student links |
| `classrooms` | `classroom.domain.Classroom` | Teacher-owned classrooms and assigned subject IDs |
| `enrollments` | `classroom.domain.Enrollment` | Student ↔ classroom enrollment |
| `subjects` | `learning.domain.Subject` | Subject catalog |
| `practiceTasks` | `learning.domain.PracticeTask` | Question sets mapped to a subject; questions embedded |
| `taskUnlocks` | `learning.domain.TaskUnlock` | Per-classroom unlock records for task sets |
| `taskAttempts` | `learning.domain.TaskAttempt` | Saved student attempt snapshots |

### 4.2 Collection details

#### `users`

Java record:

```java
@Document("users")
public record User(
    @Id String id,
    @Indexed(unique = true) String username,
    String fullName,
    Role role,                    // TEACHER, STUDENT, PARENT
    @JsonIgnore String passwordHash,
    boolean mustChangePassword,
    String createdBy,
    Instant createdAt
) { ... }
```

- `username` is unique and stored lowercase for students created through the API.
- `passwordHash` is BCrypt and is excluded from JSON responses via `@JsonIgnore`.
- `createdBy` is the teacher ID for teacher-created students/parents; `null` for seeded teachers.
- Seeded documents also carry `_seed` metadata (e.g. `classroom-demo-v1`, `classroom-bulk-v1`). Do not rely on `_seed` in application logic.
- New students and new parents created with a password start with `mustChangePassword: true`. Seeded accounts also start with `true`.

#### `loginIdentities`

```java
@Document("loginIdentities")
@CompoundIndex(name = "kind_value_unique", def = "{'kind': 1, 'value': 1}", unique = true)
public record LoginIdentity(
    @Id String id,
    @Indexed String userId,
    IdentityKind kind,            // PHONE, EMAIL
    String value,
    String googleSub,
    Instant createdAt
) { }
```

- Unique `(kind, value)`.
- Phone values are normalized to E.164 (`+[1-9]\d{7,14}` after removing spaces, parentheses, hyphens).
- Email values are lowercased.
- `googleSub` is bound on first successful Google sign-in for an existing email identity.
- Teachers/parents log in with phone/password or Google; students log in with username/password only.

#### `refreshTokens`

```java
@Document("refreshTokens")
public record RefreshToken(
    @Id String id,
    @Indexed(unique = true) String tokenHash,
    @Indexed String userId,
    @Indexed String familyId,
    @Indexed(expireAfterSeconds = 0) Instant expiresAt,
    Instant revokedAt,
    Instant createdAt,
    boolean googleLogin
) { }
```

- Only the SHA-256 hash of the raw refresh token is stored.
- `expiresAt` has a MongoDB TTL index (`expireAfterSeconds = 0`).
- Refresh tokens rotate: a successful refresh atomically marks the old token revoked and issues a new token in the same `familyId`.
- Reuse of a revoked/expired token revokes the whole family.
- `googleLogin` preserves the Google-session behavior across refresh (Google sessions skip the forced password-change gate).

#### `parentContacts`

```java
@Document("parentContacts")
public record ParentContact(
    @Id String id,
    @Indexed(unique = true) String parentId,
    @Indexed(unique = true) String phone,
    @Indexed(unique = true, sparse = true) String email
) { }
```

- One contact document per parent.
- `phone` unique; `email` unique and sparse (optional).
- Parent contact is separate from the `users` document.

#### `parentLinks`

```java
@Document("parentLinks")
@CompoundIndex(name = "parent_student_unique", def = "{'parentId': 1, 'studentId': 1}", unique = true)
public record ParentLink(
    @Id String id,
    String parentId,
    String studentId,
    String createdBy,
    Instant createdAt
) { }
```

- Unique `(parentId, studentId)`.
- A parent can link to multiple students; a student can have multiple parent links.

#### `classrooms`

```java
@Document("classrooms")
public record Classroom(
    @Id String id,
    String teacherId,
    String name,
    List<String> subjectIds
) { ... }
```

- `subjectIds` is normalized in the compact constructor: null → empty list; entries are stripped, blanks removed, duplicates removed.
- Legacy classroom documents without `subjectIds` load as an empty list.
- There is no explicit index on `teacherId`; queries use `findByTeacherId`.
- `subjectIds` is the source of truth for which task sets are available to unlock for that classroom.

#### `enrollments`

```java
@Document("enrollments")
@CompoundIndex(name = "classroom_student_unique", def = "{'classroomId': 1, 'studentId': 1}", unique = true)
public record Enrollment(@Id String id, String classroomId, String studentId) { }
```

- Unique `(classroomId, studentId)`.
- Duplicate enrollment returns `409 Conflict` from the service.

#### `subjects`

```java
@Document("subjects")
public record Subject(
    @Id String id,
    @Indexed(unique = true) String name,
    String description,
    Instant createdAt
) { }
```

- `name` unique.
- Subjects are currently seeded only; there is no subject create/update/delete API.

#### `practiceTasks`

```java
@Document("practiceTasks")
@CompoundIndex(name = "task_subject_published", def = "{'subjectId': 1, 'published': 1}")
public record PracticeTask(
    @Id String id,
    @Indexed String subjectId,
    String title,
    String description,
    List<Question> questions,
    boolean published,
    String createdBy,
    Instant createdAt
) { ... }
```

Embedded `Question`:

```java
public record Question(
    String id,
    QuestionType type,            // MULTIPLE_CHOICE, SHORT_ANSWER
    String prompt,
    List<String> options,
    String correctAnswer,
    String hint,
    String explanation
) { ... }
```

- `questions` is embedded in the task document.
- **Important MongoDB detail:** seeded question documents store the question identifier as `_id` (e.g. `"_id": "q-fd-1"`), not `id`. Spring Data maps that to the Java `Question.id` component, and JSON responses expose it as `id`. Seed scripts must use `_id` for embedded questions. All 48 seeded questions in the dev DB were migrated to `_id`; there are currently no seeded questions using `id`.
- `createdBy` is the teacher ID for teacher-created tasks, or `null` for question-bank tasks loaded by `seed-net-questions.ps1`.
- `published` is validated by task CRUD (a published task must have at least one question) and displayed in the teacher UI. **Current student access logic does not filter on `published`** — see §11.
- Question IDs are generated as UUIDs when omitted on create/update; supplied IDs must be unique within the task.

#### `taskUnlocks`

```java
@Document("taskUnlocks")
@CompoundIndex(name = "classroom_task_unlock_unique", def = "{'classroomId': 1, 'taskId': 1}", unique = true)
public record TaskUnlock(
    @Id String id,
    String classroomId,
    String taskId,
    String unlockedBy,
    Instant unlockedAt
) { }
```

- Unique `(classroomId, taskId)`.
- Presence of a document means the task is unlocked for that classroom.
- Unlock is idempotent: repeating `PUT` returns the existing unlock.
- Locking deletes the document; locking an unlocked task that is not unlocked returns `404`.

#### `taskAttempts`

```java
@Document("taskAttempts")
@CompoundIndex(name = "attempt_student_task_completed", def = "{'studentId': 1, 'taskId': 1, 'completedAt': -1}")
public record TaskAttempt(
    @Id String id,
    @Indexed String studentId,
    @Indexed String taskId,
    int attemptNumber,
    String taskTitle,
    String subjectId,
    String subjectName,
    List<AttemptAnswer> answers,
    int correctCount,
    int totalQuestions,
    int percent,
    Instant completedAt
) { ... }
```

Embedded `AttemptAnswer`:

```java
public record AttemptAnswer(
    String questionId,
    String prompt,
    String answer,
    boolean correct,
    String correctAnswer,
    String explanation
) { }
```

- Each completed attempt stores a snapshot of the task title, subject, evaluated answers, score, and timestamp.
- `answers` are stored in task-question order, not submission order.
- The snapshot keeps the student's global Progress history readable even if the task is later locked, edited, or deleted.
- `attemptNumber` is computed as `countByStudentIdAndTaskId + 1` at submission time. There is no unique index on `(studentId, taskId, attemptNumber)`; concurrent submissions could theoretically produce duplicate numbers.

### 4.3 Relationships

```text
User (TEACHER) 1 ─── * Classroom
Classroom * ─── * Subject            (classroom.subjectIds)
Classroom 1 ─── * Enrollment * ─── 1 User (STUDENT)
User (PARENT) * ─── * User (STUDENT) (parentLinks)
User (PARENT) 1 ─── 1 ParentContact
User * ─── * LoginIdentity           (PHONE / EMAIL)
Subject 1 ─── * PracticeTask
Classroom * ─── * PracticeTask       (taskUnlocks; unique per classroom+task)
User (STUDENT) 1 ─── * TaskAttempt   (snapshot; taskId may reference a deleted task)
```

### 4.4 Student access derivation

`StudentPracticeService.accessibleTasks(studentId)` computes access server-side:

1. Find all `enrollments` for `studentId` → classroom IDs.
2. Load those `classrooms`.
3. Load all `taskUnlocks` for those classroom IDs.
4. Load the referenced `practiceTasks`.
5. Keep an unlock only if:
   - the classroom still exists,
   - the task still exists, and
   - `classroom.subjectIds` contains `task.subjectId`.
6. Return the deduplicated set of accessible tasks.

Consequences:

- A student never sends a classroom ID or task list to prove access; access is derived from enrollment + unlock + subject assignment.
- A student enrolled in multiple classrooms sees the union of unlocked tasks across them.
- Locking a task, removing the subject from the classroom, unenrolling the student, or deleting the classroom immediately removes access.
- Attempt history is **not** deleted when access is removed. `GET /api/v1/student/attempts` still returns it.
- `published` is not part of the access filter (see §11).

---

## 5. Backend design

### 5.1 Package responsibilities

| Package | Responsibility |
|---|---|
| `auth` | Login (phone/password, student username/password, Google), JWT issuance, refresh rotation, logout, password change, security config, forced-password-change filter |
| `people` | Users, login identities, parent contacts/links, student creation, role checks |
| `classroom` | Classroom CRUD, subject assignment, roster, enrollment, student directory, unlock pruning |
| `learning` | Subjects, teacher task CRUD, classroom task-set library/unlocking, student practice, answer checking, attempts/history |
| `common` | Phone number normalization |

### 5.2 Authentication and security

#### Tokens and cookies

- Access token: HS256 JWT, issuer `ai-guided-practice`, TTL `PT15M` (15 minutes).
- JWT claims: `iss`, `iat`, `exp`, `sub` (user ID), `role` (`TEACHER`/`STUDENT`/`PARENT`), `username`, `mustChangePassword`.
- Refresh token: random 32-byte URL-safe token, stored hashed, TTL `P7D` (7 days).
- Refresh cookie: name `refresh_token`, `HttpOnly`, `SameSite=Strict`, path `/api/v1/auth`, `Secure` controlled by `AUTH_COOKIE_SECURE` (default `false` locally).
- Login/refresh responses return `LoginResponse` in JSON and set the refresh cookie.
- Logout revokes the token family and clears the cookie.

#### `SecurityConfig`

- CSRF disabled because the refresh cookie relies on `SameSite=Strict` and the API is stateless.
- Session policy `STATELESS`.
- Public endpoints:
  - `POST /api/v1/auth/login`
  - `POST /api/v1/auth/student/login`
  - `POST /api/v1/auth/google`
  - `POST /api/v1/auth/refresh`
  - `POST /api/v1/auth/logout`
  - `GET /api/v1/auth/google/config`
- Authenticated (any role): `POST /api/v1/auth/password`, `GET /api/v1/me`, `GET /api/v1/subjects` (falls through to `anyRequest().authenticated()`).
- Teachers manage classrooms, students and tasks. GET `/api/v1/students/{id}/progress` also permits the student and linked parents.
- `STUDENT` only: `/api/v1/student/**`.
- JWT authorities converter reads the `role` claim and prefixes `ROLE_`.
- Unauthenticated requests get `401` problem JSON; authenticated wrong-role requests get `403` problem JSON.

#### `MustChangePasswordFilter`

Runs after `BearerTokenAuthenticationFilter`. If the JWT has `mustChangePassword: true` and the request path is not one of:

- `/api/v1/auth/password`
- `/api/v1/auth/logout`
- `/api/v1/auth/refresh`

then it returns `403` with `{"status":403,"title":"Forbidden","detail":"Password change required"}`.

Google sessions issue tokens with `mustChangePassword: false` even if the stored user still has `mustChangePassword: true`; phone/password and student logins enforce the stored flag.

#### Login behavior

- **Teacher/parent phone login** (`POST /api/v1/auth/login`): body `{phone, password, role}`. `role` must be `TEACHER` or `PARENT`. Phone is normalized; identity must exist; user role must match; password hash must match. Invalid credentials return `401` with `"Invalid phone number or password"`.
- **Student login** (`POST /api/v1/auth/student/login`): body `{username, password}`. Username is trimmed/lowercased; user must be `STUDENT`; password must match. Invalid credentials return `401` with `"Invalid username or password"`.
- **Google login** (`POST /api/v1/auth/google`): body `{idToken, role}`. Requires configured `GOOGLE_CLIENT_ID`; verifies signature/audience/issuer/expiry/verified email; looks up an existing `EMAIL` login identity; role must match; binds `googleSub` on first sign-in. Unregistered/unverified → `401`; role mismatch → `403`; not configured → `503`.
- **Password change** (`POST /api/v1/auth/password`): body `{currentPassword, newPassword}`. Requires valid access token. Current password must match; new password must differ. Updates `passwordHash` and `mustChangePassword: false`; returns a fresh access token and user view. It does **not** rotate the refresh cookie.
- **Refresh** (`POST /api/v1/auth/refresh`): reads `refresh_token` cookie. Missing/invalid/revoked/expired → `401` (`"Invalid phone number or password"`). Rotates token atomically; reuse revokes the family. Returns new access token + new refresh cookie.
- **Logout** (`POST /api/v1/auth/logout`): revokes the token family if the cookie is present; always returns `204` and clears the cookie.

#### Google configuration

`backend/.env` (ignored by git) is loaded via `spring.config.import`. Copy `backend/.env.example` and set:

```dotenv
JWT_SECRET=replace-with-at-least-32-bytes-of-random-secret
GOOGLE_CLIENT_ID=your-google-oauth-web-client-id.apps.googleusercontent.com
AUTH_COOKIE_SECURE=false
```

- `JWT_SECRET` must be at least 32 bytes; startup fails otherwise.
- Blank `GOOGLE_CLIENT_ID` disables Google sign-in; `GET /api/v1/auth/google/config` returns `{enabled:false, clientId:null}`.
- Real environment variables override `.env`.
- `application.properties` contains only placeholders and non-secret defaults.

### 5.3 Services

#### `AuthService`

- `login`, `loginStudent`, `loginWithGoogle`, `changePassword`, `refresh`, `logout`, `me`.
- Uses `MongoTemplate` for atomic refresh-token claim/revocation and for password update that preserves extra document metadata (e.g. `_seed`).
- `tokens(...)` computes `mustChangePassword = !googleLogin && user.mustChangePassword()`.

#### `PeopleService`

- `createStudent(teacherId, CreateStudentRequest)`:
  - Requires at least one parent.
  - Requires teacher to exist with role `TEACHER`.
  - Validates username, student name, temporary password, and all parent inputs before writing.
  - Creates student with BCrypt temporary password and `mustChangePassword: true`.
  - For each parent:
    - Normalizes phone and email.
    - Looks up existing `ParentContact` by phone and email.
    - Rejects conflicting phone/email ownership.
    - Reuses an existing parent if phone matches (and email matches if supplied); ensures phone/email identities exist.
    - Otherwise creates a new `PARENT` user with username `parent.<uuid>`, optional password (if supplied, `mustChangePassword: true`), contact, and identities.
    - Creates a `ParentLink` once per parent.
  - `@Transactional`; duplicate keys become `PeopleException("Username, phone or email already exists")`.
- `requireTeacher`, `requireStudent`, `studentsByIds` are used by other services.
- `PeopleException` is mapped to `400` by `ClassroomErrorHandler`.

#### `ClassroomService`

- `create(teacherId, name, subjectIds)` — validates teacher, strips name, validates subject IDs, inserts classroom.
- `list(teacherId)` — owned classrooms sorted by name; returns `ClassroomSummary` with resolved `subjects` and `studentCount`.
- `detail(teacherId, classroomId)` — owned classroom with resolved subjects and roster (students sorted by full name/username; parents sorted by full name/id).
- `update(teacherId, classroomId, name, subjectIds)` — at least one of name/subjects required; blank name rejected; subject IDs validated; if `subjectIds` is supplied, replaces the list and prunes unlocks for tasks whose subject is no longer assigned. `@Transactional`.
- `delete(teacherId, classroomId)` — deletes enrollments and unlocks, then the classroom. Students remain in the teacher's student list. `@Transactional`.
- `createStudent(teacherId, classroomId, request)` — verifies classroom ownership, delegates to `PeopleService.createStudent`, enrolls student. `@Transactional`.
- `enroll(teacherId, classroomId, studentId)` — verifies ownership and student role; duplicate → `409`.
- `unenroll(teacherId, classroomId, studentId)` — deletes enrollment; missing → `404`.
- `students(teacherId, classroomId)` — returns enrolled student `User` documents.
- `teacherStudents(teacherId, query)` — union of students created by the teacher and students enrolled in the teacher's classrooms; includes classroom summaries and parent contacts; optional case-insensitive substring filter on username/full name.
- Ownership checks throw `FORBIDDEN` (`403`) when another teacher accesses a classroom.

#### `TaskService`

- `list(teacherId, subjectId)` — tasks owned by the teacher (`createdBy == teacherId`), optional subject filter, sorted by title/id. Question-bank tasks with `createdBy: null` are not listed here.
- `detail(teacherId, taskId)` — owned task only; other teacher → `403`.
- `create(teacherId, request)` — validates subject exists, title required, description optional, normalizes questions, validates publishability, inserts with `createdBy = teacherId`.
- `update(teacherId, taskId, request)` — owned task only; omitted fields preserved; `null` means preserve; validates publishability after merge.
- `delete(teacherId, taskId)` — owned task only; deletes all `taskUnlocks` for the task, then the task. `@Transactional`. Attempts are not deleted.
- `listClassroomTaskSets(teacherId, classroomId)` — owned classroom only; returns **all** tasks whose `subjectId` is in `classroom.subjectIds`, including drafts and tasks created by other teachers / question bank; includes `unlocked` and `unlockedAt`; sorted by subject name, title, id.
- `unlockForClassroom(teacherId, classroomId, taskId)` — owned classroom; task must exist; task subject must be assigned to the classroom; idempotent; handles duplicate-key race by returning the existing unlock.
- `lockForClassroom(teacherId, classroomId, taskId)` — owned classroom; task must exist; deletes unlock; `404` if not unlocked.

Question normalization rules (`normalizeQuestions`):

- Null list → empty list.
- Null question entry → `400 "Question details are required"`.
- Question ID: optional; generated UUID if blank; duplicate within task → `400`.
- `type` required.
- `prompt` required.
- `MULTIPLE_CHOICE`:
  - At least 2 options.
  - Options are stripped; blank option → `400`.
  - Duplicate options after stripping → `400`.
  - `correctAnswer` required and must exactly equal one of the normalized options.
- `SHORT_ANSWER`:
  - `options` forced to empty list.
  - `correctAnswer` required.
- `hint` and `explanation` optional (blank → `null`).
- Published task must have at least one question.

#### `StudentPracticeService`

- `listTasks(studentId)` — requires student; computes accessible tasks; resolves subject names; groups all attempts for the student by task ID; returns `StudentTaskSummary` with `attemptCount`, `bestPercent`, `lastPercent`, `lastAttemptAt`; sorted by subject name, title, id.
- `detail(studentId, taskId)` — requires accessible task; returns `StudentTaskDetail` with questions stripped of `correctAnswer` and `explanation`.
- `checkAnswer` records a CHECK turn. A miss returns a hint and withholds both the solution and explanation.
- `submitAttempt(studentId, taskId, request)` — requires accessible task; validates nonempty questions, nonnull answers list, each input nonnull, question ID nonblank, no duplicate question IDs, answer nonblank, all question IDs known, and every task question answered. Evaluates in task-question order; computes `percent = round(correctCount * 100.0 / totalQuestions)`; computes `attemptNumber = countByStudentIdAndTaskId + 1`; inserts `TaskAttempt` snapshot; returns `StudentAttemptDetail`.
- `listTaskAttempts(studentId, taskId)` — requires accessible task; returns summaries newest first.
- `listAttempts(studentId)` — returns all attempts for the student newest first, regardless of current task access.
- Newest-first comparator: `completedAt` descending (nulls last), then `attemptNumber` descending.

Answer checking rules:

- Submitted answer is stripped before comparison.
- `MULTIPLE_CHOICE`: exact string equality with `correctAnswer` after trimming (case-sensitive).
- `SHORT_ANSWER`: `correctAnswer.strip().equalsIgnoreCase(submitted)` (case-insensitive, outer whitespace ignored).

### 5.4 Error handling

All error responses are Spring `ProblemDetail` JSON with `status`, `title`, and `detail`.

| Exception | Handler | Mapping |
|---|---|---|
| `TaskException(INVALID)` | `TaskErrorHandler` | `400` |
| `TaskException(NOT_FOUND)` | `TaskErrorHandler` | `404` |
| `TaskException(FORBIDDEN)` | `TaskErrorHandler` | `403` |
| `ClassroomException(INVALID)` | `ClassroomErrorHandler` | `400` |
| `ClassroomException(NOT_FOUND)` | `ClassroomErrorHandler` | `404` |
| `ClassroomException(FORBIDDEN)` | `ClassroomErrorHandler` | `403` |
| `ClassroomException(CONFLICT)` | `ClassroomErrorHandler` | `409` |
| `PeopleException` | `ClassroomErrorHandler` | `400` |
| `AuthException(INVALID)` | `AuthErrorHandler` | `400` |
| `AuthException(UNAUTHORIZED)` | `AuthErrorHandler` | `401` |
| `AuthException(FORBIDDEN)` | `AuthErrorHandler` | `403` |
| `AuthException(UNAVAILABLE)` | `AuthErrorHandler` | `503` |

Security entry point/denied handler write problem JSON directly (`401 "Authentication required"`, `403 "Access denied"`). `MustChangePasswordFilter` writes `403 "Password change required"`.

---

## 6. API reference

Base URL: `http://localhost:8080`.

Unless noted, send `Authorization: Bearer <accessToken>` and `Content-Type: application/json`.

### 6.1 Auth endpoints

| Method | Path | Auth | Body | Success |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/login` | Public | `{phone, password, role}` | `200 LoginResponse` + refresh cookie |
| `POST` | `/api/v1/auth/student/login` | Public | `{username, password}` | `200 LoginResponse` + refresh cookie |
| `POST` | `/api/v1/auth/google` | Public | `{idToken, role}` | `200 LoginResponse` + refresh cookie |
| `GET` | `/api/v1/auth/google/config` | Public | — | `200 {enabled, clientId}` |
| `POST` | `/api/v1/auth/password` | Any authenticated | `{currentPassword, newPassword}` | `200 LoginResponse` |
| `POST` | `/api/v1/auth/refresh` | Refresh cookie | — | `200 LoginResponse` + rotated cookie |
| `POST` | `/api/v1/auth/logout` | Refresh cookie | — | `204` + cleared cookie |
| `GET` | `/api/v1/me` | Any authenticated | — | `200 UserView` |

`LoginResponse`:

```json
{
  "accessToken": "<jwt>",
  "tokenType": "Bearer",
  "expiresInSeconds": 900,
  "user": {
    "id": "10000000-0000-4000-8000-000000000201",
    "username": "demo.asha.rao",
    "fullName": "Asha Rao",
    "role": "STUDENT",
    "mustChangePassword": true
  }
}
```

### 6.2 Subjects

| Method | Path | Auth | Success |
|---|---|---|---|
| `GET` | `/api/v1/subjects` | Any authenticated | `200 Subject[]` sorted by name (case-insensitive), then id |

`Subject` JSON: `{id, name, description, createdAt}`.

### 6.3 Classrooms

| Method | Path | Auth | Body | Success |
|---|---|---|---|---|
| `GET` | `/api/v1/classrooms` | Teacher | — | `200 ClassroomSummary[]` |
| `POST` | `/api/v1/classrooms` | Teacher | `{name, subjectIds?}` | `201 Classroom` |
| `GET` | `/api/v1/classrooms/{id}` | Teacher (owner) | — | `200 ClassroomDetail` |
| `PATCH` | `/api/v1/classrooms/{id}` | Teacher (owner) | `{name?, subjectIds?}` | `200 Classroom` |
| `DELETE` | `/api/v1/classrooms/{id}` | Teacher (owner) | — | `204` |
| `POST` | `/api/v1/classrooms/{id}/students` | Teacher (owner) | `CreateStudentRequest` | `201 User` |
| `POST` | `/api/v1/classrooms/{id}/enrollments` | Teacher (owner) | `{studentId}` | `201 Enrollment` |
| `GET` | `/api/v1/classrooms/{id}/students` | Teacher (owner) | — | `200 User[]` |
| `DELETE` | `/api/v1/classrooms/{id}/students/{studentId}` | Teacher (owner) | — | `204` |

`ClassroomSummary`:

```json
{
  "id": "...",
  "teacherId": "...",
  "name": "Grade 7 Mathematics",
  "subjects": [{"id": "...", "name": "Mathematics", "description": "..."}],
  "studentCount": 3
}
```

`ClassroomDetail`:

```json
{
  "id": "...",
  "teacherId": "...",
  "name": "Grade 7 Mathematics",
  "subjects": [{"id": "...", "name": "Mathematics", "description": "..."}],
  "students": [
    {
      "id": "...",
      "username": "demo.asha.rao",
      "fullName": "Asha Rao",
      "parents": [
        {"id": "...", "fullName": "Anita Rao", "phone": "+12025550101", "email": "anita.rao@example.com"}
      ]
    }
  ]
}
```

`CreateStudentRequest`:

```json
{
  "username": "demo.isha.mehta",
  "fullName": "Isha Mehta",
  "temporaryPassword": "TempPass123!",
  "parents": [
    {
      "fullName": "Priya Mehta",
      "phone": "+12025550105",
      "email": "priya.mehta@example.com",
      "password": "Parent123!"
    }
  ]
}
```

- `parents` must contain at least one entry.
- `email` and `password` on a parent are optional.
- `temporaryPassword` is required.
- `PATCH /api/v1/classrooms/{id}` requires at least one of `name` or `subjectIds`; sending `subjectIds` replaces the list; removing a subject prunes unlocks for tasks of that subject.
- `DELETE /api/v1/classrooms/{id}` deletes enrollments and unlocks, not students, tasks, or attempts.

### 6.4 Student directory

| Method | Path | Auth | Query | Success |
|---|---|---|---|---|
| `GET` | `/api/v1/students` | Teacher | `q?` | `200 TeacherStudent[]` |

`TeacherStudent` JSON:

```json
{
  "id": "...",
  "username": "demo.asha.rao",
  "fullName": "Asha Rao",
  "createdAt": "...",
  "classrooms": [{"id": "...", "name": "Grade 7 Mathematics"}],
  "parents": [{"id": "...", "fullName": "Anita Rao", "phone": "+12025550101", "email": "anita.rao@example.com"}]
}
```

- Includes students created by the teacher and students enrolled in the teacher's classrooms.
- `q` filters case-insensitively on username or full name.

### 6.5 Teacher tasks

| Method | Path | Auth | Body | Success |
|---|---|---|---|---|
| `GET` | `/api/v1/tasks` | Teacher | `subjectId?` query | `200 PracticeTask[]` (owned only) |
| `POST` | `/api/v1/tasks` | Teacher | `CreateTaskRequest` | `201 PracticeTask` |
| `GET` | `/api/v1/tasks/{id}` | Teacher (owner) | — | `200 PracticeTask` |
| `PATCH` | `/api/v1/tasks/{id}` | Teacher (owner) | `UpdateTaskRequest` | `200 PracticeTask` |
| `DELETE` | `/api/v1/tasks/{id}` | Teacher (owner) | — | `204` |

`CreateTaskRequest` / `UpdateTaskRequest`:

```json
{
  "subjectId": "30000000-0000-4000-8000-000000000001",
  "title": "Fractions and Decimals",
  "description": "Practice fractions.",
  "published": false,
  "questions": [
    {
      "type": "MULTIPLE_CHOICE",
      "prompt": "Which fraction is equivalent to 1/2?",
      "options": ["2/4", "2/3", "1/3"],
      "correctAnswer": "2/4",
      "hint": "Simplify each fraction.",
      "explanation": "2/4 simplifies to 1/2."
    },
    {
      "type": "SHORT_ANSWER",
      "prompt": "What is 1/4 + 1/4?",
      "correctAnswer": "1/2"
    }
  ]
}
```

`PracticeTask` JSON:

```json
{
  "id": "...",
  "subjectId": "...",
  "title": "Fractions and Decimals",
  "description": "...",
  "questions": [
    {
      "id": "q-fd-1",
      "type": "MULTIPLE_CHOICE",
      "prompt": "...",
      "options": ["2/4", "2/3", "1/3", "3/5"],
      "correctAnswer": "2/4",
      "hint": "...",
      "explanation": "..."
    }
  ],
  "published": true,
  "createdBy": "...",
  "createdAt": "..."
}
```

- `PATCH` preserves omitted fields; `null` means preserve. Sending `questions: []` is allowed only if the resulting task is not published.
- Another teacher gets `403` on detail/update/delete.
- `DELETE` removes unlocks for the task; attempts remain.

### 6.6 Classroom task sets and unlocking

| Method | Path | Auth | Body | Success |
|---|---|---|---|---|
| `GET` | `/api/v1/classrooms/{classroomId}/task-sets` | Teacher (classroom owner) | — | `200 ClassroomTaskSet[]` |
| `PUT` | `/api/v1/classrooms/{classroomId}/task-sets/{taskId}/unlock` | Teacher (classroom owner) | — | `200 ClassroomTaskUnlock` |
| `DELETE` | `/api/v1/classrooms/{classroomId}/task-sets/{taskId}/unlock` | Teacher (classroom owner) | — | `204` |

`ClassroomTaskSet`:

```json
{
  "id": "...",
  "subjectId": "...",
  "subjectName": "Mathematics",
  "title": "Fractions and Decimals",
  "description": "...",
  "questionCount": 3,
  "published": true,
  "unlocked": false,
  "unlockedAt": null
}
```

`ClassroomTaskUnlock`:

```json
{
  "classroomId": "...",
  "taskId": "...",
  "unlocked": true,
  "unlockedAt": "2026-12-24T11:02:07.844Z"
}
```

Behavior:

- The list includes **all** tasks whose subject is assigned to the classroom, including drafts and tasks created by other teachers / question bank (`createdBy: null`).
- `PUT` is idempotent. The task's subject must be assigned to the classroom, otherwise `400 "Task subject is not assigned to this classroom"`.
- `DELETE` returns `404` if the set was not unlocked.
- Another teacher gets `403`.
- Changing classroom subjects prunes unlocks for removed subjects.
- Deleting a task removes its unlocks from all classrooms.
- Deleting a classroom removes its unlocks.

### 6.7 Student practice

| Method | Path | Auth | Body | Success |
|---|---|---|---|---|
| `GET` | `/api/v1/student/tasks` | Student | — | `200 StudentTaskSummary[]` |
| `GET` | `/api/v1/student/tasks/{id}` | Student | — | `200 StudentTaskDetail` |
| `POST` | `/api/v1/student/tasks/{id}/check` | Student | `{questionId, answer}` | `200 AnswerCheck` |
| `POST` | `/api/v1/student/tasks/{id}/attempts` | Student | `{answers:[{questionId, answer}]}` | `201 StudentAttemptDetail` |
| `GET` | `/api/v1/student/tasks/{id}/attempts` | Student | — | `200 StudentAttemptSummary[]` |
| `GET` | `/api/v1/student/attempts` | Student | — | `200 StudentAttemptSummary[]` |

`StudentTaskSummary`:

```json
{
  "id": "...",
  "subjectId": "...",
  "subjectName": "General Knowledge",
  "title": "General Knowledge Quiz Set 1",
  "description": "...",
  "questionCount": 10,
  "attemptCount": 2,
  "bestPercent": 80,
  "lastPercent": 60,
  "lastAttemptAt": "2026-12-24T11:20:00Z"
}
```

`StudentTaskDetail`:

```json
{
  "id": "...",
  "subjectId": "...",
  "subjectName": "General Knowledge",
  "title": "General Knowledge Quiz Set 1",
  "description": "...",
  "questions": [
    {
      "id": "gk-1",
      "type": "MULTIPLE_CHOICE",
      "prompt": "What is the largest organ of the human body?",
      "options": ["Heart", "Liver", "large Intestine", "Skin"],
      "hint": null
    }
  ]
}
```

- `correctAnswer` and `explanation` are omitted from detail questions.
- Inaccessible/locked tasks return `404 "Task not available"`.

### Guided practice and MongoDB

Phase 7 tracks generation in `tutorRequests`. A conditional MongoDB upsert claims a request as STREAMING. Completion switches it to COMPLETED in the turn, session and budget transaction. Failed work becomes FAILED and never enters the transcript. Retrying a failed request, or reclaiming one after its 90-second lease expires, uses a local hint. Only the current owner can finalize the request. Correct checks skip generation. See [guardrails and recovery](../tutor-service/README.md#guardrails-and-recovery).

Phase 6 stores daily token usage in `dailyBudgets` with one unique _id per student and IST date. Spring reserves remaining capacity before contacting Python. The transaction saves the session, turn and actual charge together. A failed stream releases the reservation and charges any reported usage. Successful replays skip reservation. New `tutorTurns` include model, inputTokens, outputTokens, latencyMs, budgetDay and reservedTokens. Older documents remain readable. Local and offline replies use zero model tokens. If generation fails after a tool call, a local reply can still carry the failed model's usage. See [budget settings and verification](../tutor-service/README.md#student-token-budget).

Phase 5 adds the private Pydantic AI `solve_math` arithmetic tool. Gemini decides when to call it. Spring records `usedSolver` on each new `tutorTurns` document. Older turns may omit the field. The tutor uses a stateless Python FastAPI service with Gemini 3.1 Flash-Lite via Pydantic AI. Use the isolated TestModel container in the tutor setup instructions when running the HTTP integration suite. See [tutor setup](../tutor-service/README.md). StudentPracticeService checks access and grades answers. TutorService orchestrates replies outside the MongoDB transaction, then verifies the previous turn and writes the session and turn atomically. HttpTutorClient reads NDJSON incrementally. TutorService checks the complete text and TutorController streams approved words over server-sent events. Initial answer checks still return JSON. LocalTutorClient provides fallback prompts. PracticeJournal handles storage only.

A wrong check creates an ACTIVE session and stores its first hint in the same MongoDB transaction. The check response includes turn.sessionId. A correct retry marks the session SOLVED. Finishing the set closes any remaining ACTIVE sessions as CLOSED. Both terminal states preserve history. Correct first tries create only a check record.

| Student endpoint | Behavior |
|---|---|
| POST `/api/v1/student/tasks/{taskId}/questions/{questionId}/tutor-session` | Open or resume after a miss. Optional body `{"attemptNumber":1}`. Returns session and turns. |
| POST `/api/v1/tutor-sessions/{id}/turns` | Send `{"clientTurnId":"unique-id","text":"Help me"}`. Returns the saved turn. Reuse the ID for retries only. |
| GET `/api/v1/tutor-sessions/{id}` | Read the owner's session and ordered transcript while task access remains valid. |

MongoDB enforces one tutorSessions entry per studentId, taskId, attemptNumber and questionId. Turn history uses those same fields to include older entries without sessionId. The panel resumes legacy unfinished chats on first send. Earlier completed sets are left unchanged.


#### Streaming chat

React posts `{clientTurnId, text}` to `/api/v1/tutor-sessions/{id}/turns/stream` using authenticated fetch. Keep buffering off in any reverse proxy. The original JSON turns endpoint remains available.

- Each delta contains a text fragment. The done event contains the full saved turn, replacing the draft bubble. The client checks authenticated session history on interruption, restores the draft if no saved reply is found and reuses the same ID on retry.
- Java can fall back to local guidance before the first provider delta. A partial upstream failure discards unapproved text. A failure after SSE starts sends an error if the connection is still open. If the browser disconnects, Java continues processing the upstream reply.
- The streaming route uses one servlet thread per stream, capped at 100 with one stream per student/session per JVM. A concurrent stream returns 409 and capacity exhaustion returns 503. This is a per-instance limit.
- Run `node --test tutorStream.test.js` from frontend. With TEST_TUTOR_HTTP=true the Maven suite checks actual HTTP delivery before persistence and replay.

A wrong check opens the tutor automatically. The local tutor uses teacher hints and rule-based prompts. No model service or API key is required. The student can chat, retry, or advance with the last checked answer. The completed score uses the last submitted answer per question. Full explanations remain available in the completed review.

- POST `/api/v1/student/tasks/{id}/check` accepts questionId, answer, requestId and attemptNumber. The last two fields are optional for older clients.
- Legacy POST `/api/v1/student/tasks/{id}/tutor` accepts questionId, text (1–1000 characters), requestId and attemptNumber. Requires an incorrect check and current student access.
- GET `/api/v1/student/tasks/{id}` includes attemptNumber and ordered turns for the unfinished run. Reopening restores the first unsolved question.
- MongoDB `tutorTurns` stores one immutable CHECK or CHAT document per exchange. Fields include studentId, taskId, attemptNumber, questionId, sequence, requestId, studentText, tutorText, correct and createdAt. A correct check has no tutor reply. Unique indexes protect per-question ordering and per-student/task request IDs. Retry a failed send with the same ID.
- Completing a set advances the attempt number. Earlier conversations remain stored. The existing count-based attempt numbering assumes one active run per student and set. Concurrent set completion still needs atomic numbering.

Manual test — miss a question, send a message, reopen the set, retry correctly and finish. Verify the next retake starts clean and the previous records remain in tutorTurns.

Example correct check (turn omitted for brevity)

```json
{
  "questionId": "gk-1",
  "correct": true,
  "correctAnswer": "Skin",
  "explanation": null
}
```

- `questionId` and `answer` are required and nonblank.
- Unknown question ID → `404 "Question not found"`.
- Inaccessible task → `404 "Task not available"`.
- Checking does not save an attempt.

`SubmitAttemptRequest`:

```json
{
  "answers": [
    {"questionId": "q-1", "answer": "4"},
    {"questionId": "q-2", "answer": " 4 "}
  ]
}
```

`StudentAttemptDetail`:

```json
{
  "id": "...",
  "taskId": "...",
  "taskTitle": "Addition Practice",
  "subjectId": "...",
  "subjectName": "Mathematics",
  "attemptNumber": 1,
  "correctCount": 2,
  "totalQuestions": 2,
  "percent": 100,
  "completedAt": "2026-12-24T11:20:00Z",
  "answers": [
    {
      "questionId": "q-1",
      "prompt": "What is 2 + 2?",
      "answer": "4",
      "correct": true,
      "correctAnswer": "4",
      "explanation": "Four is two more than two."
    }
  ]
}
```

`StudentAttemptSummary`:

```json
{
  "id": "...",
  "taskId": "...",
  "taskTitle": "Addition Practice",
  "subjectId": "...",
  "subjectName": "Mathematics",
  "attemptNumber": 1,
  "correctCount": 2,
  "totalQuestions": 2,
  "percent": 100,
  "completedAt": "2026-12-24T11:20:00Z"
}
```

Attempt submission validation (all return `400` unless noted):

- Task inaccessible → `404 "Task not available"`.
- Task has no questions → `"Task has no questions to attempt"`.
- Missing body / `answers` null → `"Answers are required"`.
- Null answer entry → `"Answer details are required"`.
- Blank question ID → `"Question ID is required"`.
- Duplicate question ID → `"Duplicate answer for question: <id>"`.
- Blank answer → `"Answer is required"`.
- Unknown question ID → `"Question not found: <id>"`.
- Missing any task question → `"Answer every question before submitting the attempt"`.

History behavior:

- `GET /api/v1/student/tasks/{id}/attempts` requires the task to be currently accessible; if locked, returns `404`.
- `GET /api/v1/student/attempts` returns all attempts for the student, including attempts for tasks that are now locked or deleted.
- Attempts are returned newest first.
- Task list stats (`attemptCount`, `bestPercent`, `lastPercent`, `lastAttemptAt`) are computed from all attempts for that student and task; if a task is re-unlocked, previous stats reappear.

### Analytics and delivery

Phase 8 records graded answers, answer checks, tutor replies and model usage in the same MongoDB transaction as the source write. A scheduled worker publishes batches to ClickHouse. The student progress and classroom insights APIs query deduplicated events. See [analytics setup, API and tests](ANALYTICS.md).

### 6.8 Permission matrix

| Endpoint group | Unauthenticated | Student | Teacher | Parent |
|---|---|---|---|---|
| `POST /api/v1/auth/login` | `200` | — | `200` (teacher role) | `200` (parent role) |
| `POST /api/v1/auth/student/login` | `200` | — | — | — |
| `POST /api/v1/auth/google` | `200` | — | `200` (teacher role) | `200` (parent role) |
| `GET /api/v1/auth/google/config` | `200` | `200` | `200` | `200` |
| `POST /api/v1/auth/password` | `401` | `200` | `200` | `200` |
| `POST /api/v1/auth/refresh` | `200` with cookie | `200` | `200` | `200` |
| `POST /api/v1/auth/logout` | `204` | `204` | `204` | `204` |
| `GET /api/v1/me` | `401` | `200` | `200` | `200` |
| `GET /api/v1/subjects` | `401` | `200` | `200` | `200` |
| `/api/v1/classrooms/**` | `401` | `403` | `200`/owner-scoped | `403` |
| `GET /api/v1/students/{id}/progress` | `401` | Self | Shared classrooms | Linked child |
| Other `/api/v1/students/**` | `401` | `403` | `200` | `403` |
| `/api/v1/tasks/**` | `401` | `403` | `200`/owner-scoped | `403` |
| `/api/v1/student/**` | `401` | `200` | `403` | `403` |

`mustChangePassword: true` blocks all authenticated endpoints except password change, logout, and refresh with `403 "Password change required"`.

---

## 7. Frontend design

### 7.1 Files

| File | Responsibility |
|---|---|
| `src/main.jsx` | React root render |
| `src/App.jsx` | Login/session restore/first-login password change/logout; role tabs; Google/phone/student forms |
| `src/AppShell.jsx` | Authenticated workspace shell, role navigation, hash routing, overview, placeholders |
| `src/api.js` | In-memory access token, automatic refresh on `401`, JSON fetch helper |
| `src/TeacherWorkspace.jsx` | Teacher classrooms, subjects, task-set unlocking, roster, student directory |
| `src/StudentPractice.jsx` | Student unlocked set list, question runner, results, attempt history |
| `src/StudentProgress.jsx` | Student global practice record and attempt history |
| `src/Icons.jsx` | Inline SVG icon set |
| `src/LearningArt.jsx` | Decorative login illustration |
| `src/styles.css` | All application styles (dark workspace theme) |

### 7.2 Auth flow (`App.jsx`)

- On mount, `restoreSession()` calls `POST /api/v1/auth/refresh` with `credentials: 'include'` (module-level promise prevents duplicate calls). If it returns an access token and user, the user is signed in.
- `GET /api/v1/auth/google/config` is fetched on mount to decide whether Google sign-in is available.
- Role tabs: Student, Teacher, Parent.
- Student form: username + password → `POST /api/v1/auth/student/login`.
- Teacher/Parent:
  - Google tab: loads Google Identity Services script, initializes with client ID, renders Google button, posts credential to `POST /api/v1/auth/google` with selected role.
  - Phone tab: phone + password + role → `POST /api/v1/auth/login`.
- If `user.mustChangePassword` is true, the form switches to a change-password form. It posts `{currentPassword, newPassword}` to `POST /api/v1/auth/password` with the current access token and updates the token/user on success.
- `signOut()` calls `POST /api/v1/auth/logout`, clears local state, resets to the student role tab, and shows a signed-out notice.
- `setApiToken` and `setAuthHandlers` connect `App` to `api.js` so automatic refreshes update the in-memory token and session-expiry events return to the login screen.
- `AppShell` is rendered only when `user && accessToken && !mustChangePassword`.

### 7.3 API client (`api.js`)

- Holds the access token in module memory (not localStorage).
- `apiFetch(path, options)`:
  - Adds `Authorization: Bearer <token>` unless `skipAuth`.
  - Always sends `credentials: 'include'` for the refresh cookie.
  - On `401`, calls `POST /api/v1/auth/refresh` once (shared promise), updates the token, calls `onTokenRefreshed`, and retries the original request.
  - If still `401`, clears the token and calls `onSessionExpired` once.
- `apiJson(path, options)`:
  - Serializes plain object bodies as JSON and sets `Content-Type: application/json`.
  - Returns `null` for `204`.
  - Parses JSON; on non-OK throws an `Error` with `message` from `payload.detail`, plus `status` and `payload`.

### 7.4 Workspace shell and routing (`AppShell.jsx`)

Hash routes:

- Student: `#/student/overview`, `#/student/practice`, `#/student/progress`
- Teacher: `#/teacher/overview`, `#/teacher/classrooms`, `#/teacher/students`
- Parent: `#/parent/overview`, `#/parent/children`, `#/parent/progress` (placeholders)

Behavior:

- `pageFromHash` validates the role and page; invalid or missing hashes fall back to `overview` and replace the hash.
- Sidebar navigation uses buttons that set `window.location.hash`.
- Header shows user name, role, `@username`, and Sign out.
- Overview shows role-specific hero, section cards, and signed-in account panel.
- Teacher `classrooms` renders `TeacherClassrooms`; teacher `students` renders `TeacherStudents`.
- Student `practice` renders `StudentPractice`; student `progress` renders `StudentProgress`.
- Parent sections and any unimplemented section render `PlaceholderSection`.

### 7.5 Teacher workspace (`TeacherWorkspace.jsx`)

#### `TeacherClassrooms`

List view:

- Fetches `GET /api/v1/classrooms` and `GET /api/v1/subjects`.
- Create classroom form: name + optional subject picker (`SubjectPicker` checkboxes) → `POST /api/v1/classrooms`.
- Classroom cards show student count, subject chips, and "Open classroom".

Classroom detail view:

- Loads `GET /api/v1/classrooms/{id}`, `GET /api/v1/students` (for enrollment dropdown), and `GET /api/v1/classrooms/{id}/task-sets` in parallel.
- Header: back link, classroom name, enrolled count, subject names, Rename and Delete actions.
- Rename form → `PATCH /api/v1/classrooms/{id}` with `{name}`.
- Delete → confirm dialog → `DELETE /api/v1/classrooms/{id}`; students remain in the teacher's student list.
- **Classroom subjects** panel:
  - Shows subject chips.
  - "Edit subjects" opens `SubjectPicker`; save → `PATCH /api/v1/classrooms/{id}` with `{subjectIds}`.
  - Refreshes detail, classroom list, and task sets; resets task filters.
  - Hint: removing a subject also locks its task sets for this classroom.
- **Task sets** panel:
  - Shows count badge `unlocked of total unlocked`.
  - Subject filter chips and status filter chips (`All sets`, `Locked`, `Unlocked`).
  - Each row shows subject tag, Published/Draft tag, Unlocked/Locked tag, title, description, question count, unlock timestamp, and Unlock/Lock button.
  - Unlock → `PUT /api/v1/classrooms/{id}/task-sets/{taskId}/unlock`.
  - Lock → confirm dialog → `DELETE .../unlock`.
  - Empty states for no subjects, no mapped sets, no filter matches, and load errors.
- **Roster** panel:
  - Lists enrolled students with avatar initials, name, `@username`, parent contacts, and Remove button.
  - Remove → confirm → `DELETE /api/v1/classrooms/{id}/students/{studentId}`.
  - "+ Create student" opens `StudentForm` fixed to this classroom.
- **Add existing student** panel:
  - Dropdown of teacher students not already in the roster.
  - Enroll → `POST /api/v1/classrooms/{id}/enrollments` with `{studentId}`.

`StudentForm`:

- Fields: classroom (when not fixed), username, student name, temporary password, parent name, parent phone, parent email (optional), parent password (optional).
- Submits `POST /api/v1/classrooms/{classroomId}/students`.
- Parent name/phone are required by the form; at least one parent is required by the backend.
- On success, shows a notice telling the teacher to share `@username` and the temporary password securely.

#### `TeacherStudents`

- Fetches `GET /api/v1/classrooms` for the create-student classroom dropdown.
- Search input debounced 220 ms; calls `GET /api/v1/students` or `GET /api/v1/students?q=...` with `AbortController`.
- Shows student cards with avatar, name, `@username`, classroom chips, and parent contacts.
- "+ Add student" opens `StudentForm` with a classroom selector.
- If the teacher has no classrooms, shows a CTA to create a classroom first.

### 7.6 Student practice (`StudentPractice.jsx`)

#### Set list

- Fetches `GET /api/v1/student/tasks`.
- Loading, error, and empty states.
- Subject filter chips when more than one subject is present.
- Set cards show:
  - Subject chip and question count.
  - Title and description (or fallback copy).
  - Attempt history chips: attempt count, best %, last %, last attempt date; or "No attempts yet".
  - Button: "Start practice" or "Practice again".
- Clicking a set opens `StudentTaskRunner`; returning refreshes the set list.

#### `StudentTaskRunner`

- Loads `GET /api/v1/student/tasks/{id}` and `GET /api/v1/student/tasks/{id}/attempts` in parallel.
- Header: back link, subject + "PLAIN Q&A", title, `Attempt N`, previous best, "Unlimited attempts".
- Progress bar and question counter.
- Question rendering:
  - `MULTIPLE_CHOICE`: option buttons with letter keys; selected state; a miss marks only the selected option red. A correct answer turns green.
  - `SHORT_ANSWER`: text input.
- "Check answer" → `POST /api/v1/student/tasks/{id}/check` with `{questionId, answer}`.
  - Feedback panel shows Correct/Not quite, correct answer when wrong, and explanation when present.
  - Each retry replaces the previous answer for that question in `results` with `{questionId, prompt, type, answer, correct, correctAnswer, explanation}`.
- "Next question" advances; on the last question, "See results" calls `finishAttempt()`.
- `finishAttempt()` → `POST /api/v1/student/tasks/{id}/attempts` with all answers.
  - On success, stores `savedAttempt`, prepends it to local `attempts`, and shows the results screen.
  - On failure, shows an error and keeps the button available for retry.
- Results screen:
  - Score ring with percent and correct/total.
  - "Attempt #N saved" badge and "Best score" tag when applicable.
  - Score message and best-score copy.
  - "Try again" resets local runner state but keeps attempt history.
  - "Back to practice sets" returns to the list.
  - Attempt history panel for this set, newest first, highlighting the current attempt and best score.
  - Answer review panel using saved attempt answers (or local results fallback): prompt, your answer, correct answer when wrong, explanation.
- Leaving mid-attempt does not save anything; only completed attempts are persisted.

### 7.7 Student progress (`StudentProgress.jsx`)

- Fetches `GET /api/v1/student/attempts`.
- Loading, error, and empty states.
- Summary cards:
  - Total attempts
  - Sets practiced (distinct `taskId`)
  - Average score (rounded)
  - Best score
- "All attempts" panel lists every attempt newest first:
  - Attempt number badge
  - Subject tag
  - Task title
  - Completion timestamp
  - Percent and correct/total
- Buttons: Refresh and "Practice sets" (navigates to `practice`).
- Uses `formatAttemptWhen` exported from `StudentPractice.jsx`.

### 7.8 Styling

- Single stylesheet `frontend/src/styles.css` (~44 KB) with a dark indigo/navy workspace theme.
- Major sections:
  - Login/auth shell and story panel
  - Authenticated workspace shell (`shell-*`)
  - Teacher workspace (`tw-*`)
  - Classroom subjects and task-set unlocking (`tw-subject-*`, `tw-taskset-*`, `tw-tag-*`)
  - Student practice (`sp-*`)
  - Attempt history and progress rows (`sp-attempt-*`, `sp-stat-*`, `progress-row`)
- No CSS framework or component library; icons are inline SVG in `Icons.jsx`.

---

## 8. Seed data and scripts

All seed scripts target the `ai_guided_practice` database in the running `practice-mongodb` container. They are PowerShell wrappers that pipe JavaScript into `mongosh` inside the container. Reruns are designed to leave existing seeded documents unchanged; conflicts abort the transaction.

### 8.1 Recommended order

```powershell
# From project root, with MongoDB running and rs0 initialized
.\scripts\seed-demo.ps1
.\scripts\seed-learning.ps1
.\scripts\seed-net-questions.ps1   # optional; requires network access to Open Trivia DB
.\scripts\seed-auth.ps1
```

Optional bulk data:

```powershell
.\scripts\seed-bulk.ps1
.\scripts\seed-auth.ps1
```

Optional Google email registration for an existing teacher/parent:

```powershell
.\scripts\register-email.ps1 -Username "demo.maya.patel" -Email "your.email@gmail.com"
# or
.\scripts\register-email.ps1 -Phone "+12025550901" -Email "your.email@gmail.com"
```

### 8.2 Demo seed (`seed-demo.js` / `seed-demo.ps1`)

Seed tag: `classroom-demo-v1`.

Teachers:

| ID | Name | Username | Phone | Email |
|---|---|---|---|---|
| `10000000-0000-4000-8000-000000000001` | Maya Patel | `demo.maya.patel` | `+12025550901` | `maya.patel@example.com` |
| `10000000-0000-4000-8000-000000000002` | Daniel Lee | `demo.daniel.lee` | `+12025550902` | `daniel.lee@example.com` |

Classrooms:

| ID | Teacher | Name |
|---|---|---|
| `10000000-0000-4000-8000-000000000101` | Maya Patel | Grade 7 Mathematics |
| `10000000-0000-4000-8000-000000000102` | Daniel Lee | Grade 8 Mathematics |

Students:

| ID | Username | Name | Parent | Classroom |
|---|---|---|---|---|
| `10000000-0000-4000-8000-000000000201` | `demo.asha.rao` | Asha Rao | Anita Rao | Grade 7 |
| `10000000-0000-4000-8000-000000000202` | `demo.arjun.rao` | Arjun Rao | Anita Rao | Grade 7 |
| `10000000-0000-4000-8000-000000000203` | `demo.nora.chen` | Nora Chen | Wei Chen | Grade 7 |
| `10000000-0000-4000-8000-000000000204` | `demo.eli.morgan` | Eli Morgan | Jordan Morgan | Grade 8 |
| `10000000-0000-4000-8000-000000000205` | `demo.lily.morgan` | Lily Morgan | Jordan Morgan | Grade 8 |
| `10000000-0000-4000-8000-000000000206` | `demo.sofia.reyes` | Sofia Reyes | Elena Reyes | Grade 8 |

Parents:

| ID | Name | Phone | Email |
|---|---|---|---|
| `10000000-0000-4000-8000-000000000301` | Anita Rao | `+12025550101` | `anita.rao@example.com` |
| `10000000-0000-4000-8000-000000000302` | Wei Chen | `+12025550102` | `wei.chen@example.com` |
| `10000000-0000-4000-8000-000000000303` | Jordan Morgan | `+12025550103` | `jordan.morgan@example.com` |
| `10000000-0000-4000-8000-000000000304` | Elena Reyes | `+12025550104` | `elena.reyes@example.com` |

All demo users are inserted with the development BCrypt hash for `Password123!` and `mustChangePassword: true`.

### 8.3 Learning seed (`seed-learning.js` / `seed-learning.ps1`)

Seed tag: `learning-demo-v1`. Run after `seed-demo.ps1`.

Subjects:

| ID | Name | Description |
|---|---|---|
| `30000000-0000-4000-8000-000000000001` | Mathematics | Number sense, algebra and geometry practice |
| `30000000-0000-4000-8000-000000000002` | Science | Life, earth and physical science practice |
| `30000000-0000-4000-8000-000000000003` | History | World and local history practice |

Tasks:

| ID | Title | Subject | Created by | Published | Questions |
|---|---|---|---|---|---|
| `30000000-0000-4000-8000-000000000101` | Fractions and Decimals | Mathematics | Maya Patel | yes | 3 (`q-fd-1`..`q-fd-3`) |
| `30000000-0000-4000-8000-000000000102` | Plant Cells | Science | Maya Patel | yes | 2 (`q-pc-1`, `q-pc-2`) |
| `30000000-0000-4000-8000-000000000103` | Algebra Warm-Up (Draft) | Mathematics | Maya Patel | no | 1 (`q-aw-1`) |
| `30000000-0000-4000-8000-000000000104` | Linear Equations | Mathematics | Daniel Lee | yes | 2 (`q-le-1`, `q-le-2`) |

Question IDs are stored as `_id` in MongoDB.

Classroom subject assignments (only applied when the classroom currently has no subjects):

- Grade 7 (`...101`): Mathematics, Science
- Grade 8 (`...102`): Mathematics

### 8.4 Open Trivia DB seed (`seed-net-questions.ps1`)

Seed tag: `net-questions-v1`.

Fetches 10 multiple-choice questions per category from Open Trivia DB and stores them as published tasks with `createdBy: null`:

| Task ID | Title | Subject | Open Trivia category | Question ID prefix |
|---|---|---|---|---|
| `40000000-0000-4000-8000-000000000101` | Mathematics Quiz Set 1 | Mathematics | 19 | `math-1`..`math-10` |
| `40000000-0000-4000-8000-000000000102` | Science Quiz Set 1 | Science | 17 | `science-1`..`science-10` |
| `40000000-0000-4000-8000-000000000103` | History Quiz Set 1 | History | 23 | `history-1`..`history-10` |
| `40000000-0000-4000-8000-000000000104` | General Knowledge Quiz Set 1 | General Knowledge | 9 | `gk-1`..`gk-10` |

Details:

- Adds subject `30000000-0000-4000-8000-000000000004` (`General Knowledge`) if missing.
- HTML-decodes prompts/answers, shuffles options, sets `hint` and `explanation` to `null`.
- Retries up to 5 times with backoff (`3 * attempt` seconds) because Open Trivia DB rate-limits.
- Adds General Knowledge to the Grade 7 demo classroom (`...101`) if the classroom is still the demo seed and does not already include it.
- Existing pulled sets are left unchanged on reruns.
- Requires network access; if offline, skip this script and use the local learning seed only.

### 8.5 Auth seed (`seed-auth.js` / `seed-auth.ps1`)

- Backfills credentials and login identities for demo and bulk seeded accounts.
- Sets every seeded teacher/parent/student password to `Password123!` and `mustChangePassword: true`.
- Ensures teacher phone/email identities and parent phone/email identities exist.
- **Caution:** rerunning this script resets seeded accounts' passwords and forced-change flags, including accounts that may have already changed their password.
- Real deployments must provision accounts separately; never reuse these development credentials.

### 8.6 Bulk seed (`seed-bulk.js` / `seed-bulk.ps1`)

Seed tag: `classroom-bulk-v1`.

- Adds 12 teachers, 150 students, 95 parents, and 24 classrooms.
- 55 parents are linked to two students.
- IDs use prefix `20000000-0000-4000-8000-...`.
- First bulk teacher ID: `20000000-0000-4000-8000-000000000001`.
- First bulk classroom ID: `20000000-0000-4000-8000-000000000101`.
- Reruns leave existing bulk records unchanged; conflicts abort the transaction.
- Run `seed-auth.ps1` afterward to ensure identities/credentials.

### 8.7 Current live dev DB state (as of this handoff)

Verified against the running `practice-mongodb` container:

- Collections: `classrooms`, `enrollments`, `loginIdentities`, `parentContacts`, `parentLinks`, `practiceTasks`, `refreshTokens`, `subjects`, `taskAttempts`, `taskUnlocks`, `users`.
- Counts: 270 users, 26 classrooms, 4 subjects, 8 tasks, 1 unlock, 0 attempts.
- 48 embedded questions total, all using `_id` (0 using `id`).
- Grade 7 classroom `...101` subjects: Mathematics, Science, General Knowledge.
- Grade 8 classroom `...102` subjects: Mathematics, General Knowledge.
- One live unlock: Grade 8 classroom `...102` → `General Knowledge Quiz Set 1` (`40000000-0000-4000-8000-000000000104`), unlocked by Daniel Lee.
- Manual local test account (not created by any seed script):
  - User ID: `test-student-unlocked-20261224`
  - Username: `test.student.unlocked`
  - Password: `Password123!`
  - `mustChangePassword: false`
  - Created by Daniel Lee; enrolled in Grade 8 classroom `...102`.
  - Smoke-test attempts were cleared, so this account starts with no attempts.
- If the database is reset, this manual account/unlock will not exist; recreate it manually or add a dedicated seed script.

---

## 9. Local development workflow

### 9.1 Prerequisites

- Java 19
- Maven 3.9.x
- Node.js/npm (for Vite 6 / React 19)
- Docker Desktop (for MongoDB container)
- PowerShell (seed scripts are `.ps1` wrappers)

### 9.2 Start MongoDB

From `backend/`:

```powershell
docker compose up -d
```

This starts `practice-mongodb` with `mongod --replSet rs0 --bind_ip_all`, exposing `127.0.0.1:27018:27017`.

If this is the first start, initialize the replica set once:

```powershell
docker exec -it practice-mongodb mongosh --eval "rs.initiate()"
docker exec -it practice-mongodb mongosh --eval "rs.status()"
```

The backend URI is:

```text
mongodb://localhost:27018/ai_guided_practice?replicaSet=rs0&directConnection=true
```

Transactions require the replica set; a standalone MongoDB will not support the transactional service methods.

### 9.3 Configure backend environment

From `backend/`:

```powershell
Copy-Item .env.example .env
```

Edit `backend/.env`:

```dotenv
JWT_SECRET=<at least 32 random bytes>
GOOGLE_CLIENT_ID=<optional Google OAuth Web client ID>
AUTH_COOKIE_SECURE=false
```

- `backend/.env` is ignored by git.
- `JWT_SECRET` is required and must be at least 32 bytes.
- Leave `GOOGLE_CLIENT_ID` blank to disable Google sign-in.
- For Google sign-in, add `http://localhost:5173` to the OAuth client's Authorized JavaScript origins.

### 9.4 Seed data

From the project root, with MongoDB running:

```powershell
.\scripts\seed-demo.ps1
.\scripts\seed-learning.ps1
.\scripts\seed-net-questions.ps1   # optional, needs internet
.\scripts\seed-auth.ps1
```

Optional:

```powershell
.\scripts\seed-bulk.ps1
.\scripts\seed-auth.ps1
```

For ClickHouse reports, follow [analytics setup](ANALYTICS.md) before starting Spring.

### 9.5 Run backend

From `backend/`:

```powershell
mvn spring-boot:run
```

Backend: `http://localhost:8080`.

On Windows, running the packaged jar directly from `target/` locks that jar, so `mvn clean` can fail with "The process cannot access the file". Stop the backend before cleaning, or run the jar from a copy outside `target/`.

### 9.6 Run frontend

From `frontend/`:

```powershell
npm install
npm run dev
```

Frontend: `http://localhost:5173`. Vite proxies `/api` to `http://localhost:8080`.

### 9.7 Example logins

- Teacher (Maya Patel): phone `+12025550901`, password `Password123!`, role `TEACHER`.
- Teacher (Daniel Lee): phone `+12025550902`, password `Password123!`, role `TEACHER`.
- Parent (Anita Rao): phone `+12025550101`, password `Password123!`, role `PARENT`.
- Student: username `demo.asha.rao`, password `Password123!`.
- Local test student (already past forced password change): username `test.student.unlocked`, password `Password123!`.

Seeded accounts start with `mustChangePassword: true` and are forced to choose a new password on first sign-in. The local test student has `mustChangePassword: false`.

### 9.8 Useful commands

```powershell
# Backend tests (requires MongoDB on localhost:27018, replica set rs0)
cd backend
mvn test

# Frontend production build
cd frontend
npm run build

# Check git state
git status --short
git log --oneline -5
```

---

## 10. Testing and verification

### 10.1 Backend test suite

Last verified result: **47 tests with TEST_TUTOR_HTTP=true, 0 failures, 0 errors, 0 skipped** (`mvn test` from `backend/`).

| Test class | Tests | Coverage |
|---|---:|---|
| `AiGuidedPracticeApplicationTests` | 1 | Spring context loads |
| `AuthHttpTests` | 20 | Phone/student/Google login, JWT, refresh rotation/reuse, logout, password change, forced-change filter, role restrictions, Google config |
| `PeopleServiceTests` | 6 | Student/parent creation, parent reuse/conflicts, identities, validation |
| `ClassroomTests` | 9 | Classroom CRUD, roster, parent contacts, enrollment, ownership, role restrictions |
| `ClassroomHttpSmokeTests` | 1 | End-to-end classroom HTTP flow with `TestRestTemplate` |
| `LearningModelTests` | 2 | Subject/task persistence, filters, classroom subject normalization, legacy documents |
| `LearningHttpTests` | 4 | Classroom subjects, teacher task CRUD/ownership, unlocking/student access, attempts/history |
| **Total** | **43** | |

Test infrastructure:

- Each test class uses a unique `practice_test_<uuid>` database via `@DynamicPropertySource`.
- `@AfterAll` drops the test database after checking the name starts with `practice_test_`.
- Tests require MongoDB at `localhost:27018` with replica set `rs0`.
- `pom.xml` sets `JWT_SECRET` for Surefire via a system property, so tests do not depend on `backend/.env`.
- `LearningHttpTests` covers:
  - Classroom subject assignment/validation and rename/update.
  - Teacher task CRUD, validation, ownership isolation, role restrictions.
  - Classroom task-set listing (including drafts/other teachers), unlock idempotency, lock, subject pruning, classroom deletion cleanup.
  - Student access derivation, hidden locked/unenrolled tasks, answer checking, server-side omission of answers from detail.
  - Unlimited attempts, attempt numbering, scoring, task stats, per-task history, global history, validation errors, and history remaining after lock.

### 10.2 Frontend verification

- `npm run build` from `frontend/` passes.
- Manual browser smoke test previously passed for:
  - Teacher editing classroom subjects and unlocking/locking task sets.
  - Student seeing the unlocked set, completing all questions, receiving feedback, and saving an attempt.
  - Results screen showing saved attempt, best score, attempt history, and answer review.
  - Practice card updating with attempt count/best/last score.
  - Progress page showing summary stats and newest-first attempt history.
- There are currently **no automated frontend unit or E2E tests**.

### 10.3 Known test gaps / suggested next tests

- No test asserting that a draft task cannot be accessed by a student (current code would allow it if unlocked).
- No test for changing a task's subject and checking stale unlocks.
- No test for concurrent attempt submissions / attempt-number uniqueness.
- No test for teacher UI task authoring (no UI exists).
- No test for parent workspace (placeholders only).
- No test for task deletion leaving attempts readable via global history (behavior is implemented but not explicitly asserted in `LearningHttpTests`).

---

## 11. Known limitations, gotchas, and next steps

### 11.1 Important current behaviors / gotchas

1. **Draft tasks can be unlocked and accessed by students.**
   - `TaskService.listClassroomTaskSets` includes unpublished tasks.
   - `TaskService.unlockForClassroom` does not reject unpublished tasks.
   - `StudentPracticeService.accessibleTasks` does not filter on `task.published()`.
   - The teacher UI labels them "Draft" but still offers Unlock.
   - If drafts must be hidden from students, add a `published` check in `accessibleTasks` and decide whether unlocking a draft should be rejected or simply remain hidden until published.

2. **Question-bank tasks are read-only through the teacher task API.**
   - `seed-net-questions.ps1` creates tasks with `createdBy: null`.
   - `TaskService.list` only returns tasks owned by the teacher; `detail/update/delete` require `createdBy == teacherId`.
   - These tasks still appear in classroom task-set libraries and can be unlocked.
   - There is no admin/question-bank management API yet.

3. **Changing a task's subject does not prune existing unlocks.**
   - `TaskService.update` can change `subjectId` without touching `taskUnlocks`.
   - Student access still checks `classroom.subjectIds.contains(task.subjectId)`, so stale unlocks are inert while the subject is absent.
   - If the subject is later re-added to the classroom, a stale unlock could become active again.
   - Consider pruning unlocks when a task's subject changes, or treating unlocks as invalid unless the subject matches at read time (the latter is already done for student access).

4. **`published` is not part of student access.**
   - See item 1. `published` currently affects task validation and teacher UI badges only.

5. **Attempt numbering is count-based.**
   - `attemptNumber = countByStudentIdAndTaskId + 1`.
   - No unique index on `(studentId, taskId, attemptNumber)`.
   - Concurrent submissions could produce duplicate attempt numbers. Add a unique compound index or use an atomic counter if this matters.

6. **Attempt snapshots are immutable, but task edits are not versioned.**
   - Attempts store their own `taskTitle`, `subjectName`, prompts, correct answers, and explanations.
   - If a teacher edits a task after attempts exist, old attempts remain internally consistent, but new attempts use the edited task.
   - There is no task version field.

7. **Deleting a task or classroom does not delete attempts.**
   - This is intentional so global Progress history remains.
   - `GET /api/v1/student/tasks/{id}/attempts` returns `404` once the task is locked/deleted; `GET /api/v1/student/attempts` still returns the history.
   - `StudentProgress` copy says "on your unlocked sets", but the backend returns all attempts including locked/deleted sets. Consider updating the copy.

8. **No task-authoring UI.**
   - Teacher task CRUD exists only as REST endpoints.
   - Teachers currently manage subjects and unlock/lock seeded or API-created task sets.

9. **No parent workspace features.**
   - Parent login works, but `#/parent/children` and `#/parent/progress` are placeholders.
   - Linked parents can query student progress. The workspace UI still needs to consume the API.

10. **No phone OTP.**
    - Phone/password login is implemented; OTP sign-in is not connected.

11. **No CORS configuration.**
    - Local dev relies on the Vite proxy (`/api` → `localhost:8080`).
    - A deployed frontend on a different origin will need CORS or a same-origin reverse proxy, and `AUTH_COOKIE_SECURE=true` for HTTPS.

12. **Google sign-in requires pre-registered email identities.**
    - Only existing teacher/parent accounts with an `EMAIL` login identity can use Google.
    - Students cannot use Google.
    - Seeded `@example.com` emails are not real Google accounts; use `register-email.ps1` to attach a real Google email.
    - First Google sign-in binds `googleSub`; a later different Google `sub` for the same email is rejected.

13. **Seeded question IDs must use `_id`.**
    - MongoDB embedded question documents use `_id`; Spring Data maps it to Java/JSON `id`.
    - Seed scripts were fixed to use `_id`; all 48 seeded questions in the dev DB were migrated.
    - If adding new seed scripts, use `_id` for embedded questions, not `id`.

14. **`seed-auth.ps1` resets seeded credentials.**
    - Rerunning it sets seeded accounts back to `Password123!` and `mustChangePassword: true`.
    - Do not run it against data you care about preserving.

15. **`mvn clean` jar lock on Windows.**
    - Stop a backend running from `target/` before cleaning, or run the jar from a copy outside `target/`.

16. **No automated frontend tests.**
    - The frontend is verified by `npm run build` and manual smoke tests.

### 11.2 Suggested next steps

1. Decide and enforce draft visibility semantics (hide unpublished tasks from students; optionally block unlocking drafts).
2. Add a teacher task-authoring UI (create/edit/publish/delete tasks, question editor) or a question-bank admin UI.
3. Add task-subject-change unlock cleanup.
4. Add a unique index/atomic counter for attempt numbers if concurrent submissions are expected.
5. Add parent workspace APIs/UI (linked children, classroom/attempt summaries).
6. Add automated frontend tests (Vitest/React Testing Library) and an E2E smoke test (Playwright).
7. Add CORS/HTTPS/deployment configuration and production cookie settings.
8. Add pagination/filtering for global attempt history if data grows.
9. Add a dedicated seed script for the local `test.student.unlocked` account/unlock if it should be reproducible.
10. Consider adding `teacherId`/`studentId` indexes where queries are frequent (`classrooms.teacherId`, `taskUnlocks.classroomId`, etc.) based on production query patterns.

---

## 12. Handoff checklist

- [ ] Read `scripts/README.md` for endpoint examples and demo credentials.
- [ ] Start MongoDB from `backend/` with `docker compose up -d` (uses `backend/compose.yaml`) and initialize `rs0` if needed.
- [ ] Create `backend/.env` with a 32+ byte `JWT_SECRET`.
- [ ] Run seed order: `seed-demo.ps1` → `seed-learning.ps1` → optional `seed-net-questions.ps1` → `seed-auth.ps1`.
- [ ] Run backend (`cd backend; mvn spring-boot:run`) and frontend (`cd frontend; npm run dev`).
- [ ] Verify `mvn test` (47 tests with TEST_TUTOR_HTTP=true) and `npm run build`.
- [ ] Review §11 for known limitations before changing student access or attempt behavior.
- [ ] Keep `docs/IMPLEMENTATION.md` updated as the implementation evolves.

---

### Quick reference: key files for common changes

| Change | Files to inspect |
|---|---|
| Student access rules | `learning/service/StudentPracticeService.java` |
| Answer checking / attempt scoring | `learning/service/StudentPracticeService.java` |
| Task CRUD / unlock rules | `learning/service/TaskService.java` |
| Classroom subjects / roster / pruning | `classroom/service/ClassroomService.java` |
| Auth / JWT / refresh / forced password change | `auth/service/AuthService.java`, `auth/config/SecurityConfig.java`, `auth/config/MustChangePasswordFilter.java` |
| Student/parent creation | `people/service/PeopleService.java` |
| Teacher UI | `frontend/src/TeacherWorkspace.jsx` |
| Student practice UI | `frontend/src/StudentPractice.jsx` |
| Student progress UI | `frontend/src/StudentProgress.jsx` |
| Workspace routing/nav | `frontend/src/AppShell.jsx` |
| Auth UI | `frontend/src/App.jsx` |
| API client / auto-refresh | `frontend/src/api.js` |
| Seed data | `scripts/seed-*.js`, `scripts/seed-*.ps1` |
| Backend learning tests | `backend/src/test/java/com/aiguidedpractice/backend/learning/LearningHttpTests.java` |
