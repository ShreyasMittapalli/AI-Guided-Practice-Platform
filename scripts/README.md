# Classroom demo data

Start the backend MongoDB replica set first. From the project root run

```powershell
.\scripts\seed-demo.ps1
```

The script inserts demo records into `ai_guided_practice` in the running
`practice-mongodb` container. Reruns leave existing seed records unchanged.
A conflicting record causes the transaction to roll back. No data is deleted.

To also seed demo subjects, practice tasks and classroom subject assignments:

```powershell
.\scripts\seed-learning.ps1
```

Run it after `seed-demo.ps1`. Existing subject, task and classroom documents are
left unchanged on reruns; demo classrooms with no subjects yet get their seeded
subject assignments added.

To pull real quiz questions from Open Trivia DB into subject-mapped task sets:

```powershell
.\scripts\seed-net-questions.ps1
```

This fetches multiple-choice sets for Mathematics, Science, History and General
Knowledge (10 questions each) and stores them as tasks with `createdBy: null`.
It also adds General Knowledge to the Grade 7 demo classroom. Existing pulled
sets are left unchanged on reruns. Open Trivia DB rate limits requests, so the
script retries with backoff.

## Authentication (local development)

Teacher and parent phone/password login, Google sign-in for registered teacher
and parent emails, and student username/password login are enabled for accounts
already registered in MongoDB. Phone OTP sign-in is not connected yet.

After the demo or bulk seed, backfill credentials with:

```powershell
.\scripts\seed-auth.ps1
```

Every seeded teacher, parent and student gets the development password
`Password123!`. Example demo teacher: phone `+12025550901` (Maya Patel) or
`+12025550902` (Daniel Lee). Example demo parent: phone `+12025550101`
(Anita Rao). Example demo student: username `demo.asha.rao`. Every seeded
account starts with `mustChangePassword: true` and must choose a new password
on first sign-in. Never use these development credentials in a real deployment.

### Teacher and parent login

POST `/api/v1/auth/login`

```json
{"phone":"+12025550901","password":"Password123!","role":"TEACHER"}
```

### Student login

POST `/api/v1/auth/student/login`

```json
{"username":"demo.asha.rao","password":"Password123!"}
```

Usernames are case-insensitive. Teacher, parent and student logins all follow
the same first-login rule: when the response has
`user.mustChangePassword: true`, the access token is only accepted by the
password-change, refresh and logout endpoints; other requests return `403`
`Password change required`.

### Google sign-in (teachers and parents)

Google sign-in is available only for existing teacher and parent accounts whose
email is registered as an `EMAIL` login identity. Students cannot sign in with
Google. A Google session also skips the temporary-password change requirement;
phone/password login still enforces it.

Configure the backend with your Google OAuth **Web** client ID in
`backend/.env` (copy `backend/.env.example` first):

```dotenv
GOOGLE_CLIENT_ID=1234567890-abcdef.apps.googleusercontent.com
```

`backend/.env` is ignored by git. Real environment variables still override it
in deployments. Restart the backend after changing it (`mvn spring-boot:run`
from `backend/`).

Add `http://localhost:5173` (and any deployed frontend origin) to the client's
Authorized JavaScript origins in Google Cloud Console. No client secret is
needed. When `GOOGLE_CLIENT_ID` is blank, Google sign-in is disabled and the
frontend shows a not-configured hint.

The frontend reads `GET /api/v1/auth/google/config` and uses Google Identity
Services. It posts the returned Google credential to:

POST `/api/v1/auth/google`

```json
{"idToken":"<Google ID token>","role":"TEACHER"}
```

`role` must match the registered account role (`TEACHER` or `PARENT`). The
backend verifies the Google signature, audience, issuer, expiry and verified
email, looks up the registered email identity, binds the Google `sub` on first
sign-in, and returns the same access JWT and refresh cookie as other logins.
Unregistered or unverified emails return `401`; a role mismatch returns `403`.

Seeded teachers and parents get `@example.com` dev email identities. Those are
not real Google accounts. Register a real Google email for an existing account
from the project root:

```powershell
.\scripts\register-email.ps1 -Username "demo.maya.patel" -Email "your.email@gmail.com"
# or
.\scripts\register-email.ps1 -Phone "+12025550901" -Email "your.email@gmail.com"
```

Each email can belong to only one account.

### Change password (teacher, parent and student)

POST `/api/v1/auth/password` with any signed-in user's Bearer token. The old
token is rejected for other endpoints (when it carries
`mustChangePassword: true`) until the request succeeds. A successful change
returns a fresh access token with `mustChangePassword: false`.

```json
{"currentPassword":"Password123!","newPassword":"NewPassword123!"}
```

All login endpoints return an access JWT (15 minutes) in the JSON body and set
the rotating refresh token in an HttpOnly cookie. `POST /api/v1/auth/refresh`
rotates it; `POST /api/v1/auth/logout` revokes the token family.
`GET /api/v1/me` returns the signed-in user.

Classroom endpoints require `Authorization: Bearer <accessToken>` with a
teacher JWT. The classroom owner is taken from the token, so requests no longer
send `teacherId`. Students receive `403` on classroom endpoints.

## Postman examples

Start the backend with `mvn spring-boot:run` from the backend folder.
Use `http://localhost:8080` as the base URL. Log in first and add the returned
access token as `Authorization: Bearer <token>`.

### List your classrooms

GET `/api/v1/classrooms` with a teacher Bearer token. Returns classrooms owned by
the signed-in teacher with each roster count and assigned `subjects`.

### List Grade 7 students

GET `/api/v1/classrooms/10000000-0000-4000-8000-000000000101/students`

### Classroom detail, rename and delete

GET `/api/v1/classrooms/10000000-0000-4000-8000-000000000101` returns the
classroom roster with parent contact details.

PATCH `/api/v1/classrooms/{id}` with a teacher Bearer token. Send a new `name`,
a new `subjectIds` list, or both:

```json
{"name":"Grade 7 Advanced"}
```

```json
{"subjectIds":["30000000-0000-4000-8000-000000000001","30000000-0000-4000-8000-000000000002"]}
```

Subject IDs must exist. Renaming preserves assigned subjects; sending
`subjectIds` replaces the classroom's subject list.

DELETE `/api/v1/classrooms/{id}` deletes the classroom, its enrollments and its
task-set unlocks. Students remain in the teacher's student list.

### Search your students

GET `/api/v1/students` returns students created by the signed-in teacher or
enrolled in their classrooms, with classrooms and parent contacts. Add
`?q=asha` to filter by student name or username.

### Remove a student from a classroom

DELETE `/api/v1/classrooms/{id}/students/{studentId}` unenrolls the student.
Only the teacher who owns the classroom can view or change its roster.

### List subjects

GET `/api/v1/subjects` with any signed-in Bearer token returns the subject catalog.

### Create a classroom

POST `/api/v1/classrooms` with a teacher Bearer token. `subjectIds` is optional;
when provided it assigns subjects to every student in the classroom through their
enrollment:

```json
{"name":"Grade 9 Mathematics","subjectIds":["30000000-0000-4000-8000-000000000001"]}
```

### Teacher tasks

Teacher task endpoints require a teacher Bearer token. Tasks belong to the
teacher who created them; another teacher gets `403`. Published tasks require at
least one question. Multiple-choice questions need at least two unique options
and a `correctAnswer` matching one option.

- `GET /api/v1/tasks` lists your tasks; add `?subjectId={subjectId}` to filter.
- `POST /api/v1/tasks` creates a task (`201`).
- `GET /api/v1/tasks/{id}` returns task detail with questions and answers.
- `PATCH /api/v1/tasks/{id}` updates any of `subjectId`, `title`, `description`,
  `questions` or `published`; omitted fields are preserved.
- `DELETE /api/v1/tasks/{id}` deletes the task (`204`).

```json
{"subjectId":"30000000-0000-4000-8000-000000000001","title":"Fractions and Decimals","description":"Practice fractions.","published":false,"questions":[{"type":"MULTIPLE_CHOICE","prompt":"Which fraction is equivalent to 1/2?","options":["2/4","2/3","1/3"],"correctAnswer":"2/4","hint":"Simplify each fraction.","explanation":"2/4 simplifies to 1/2."},{"type":"SHORT_ANSWER","prompt":"What is 1/4 + 1/4?","correctAnswer":"1/2"}]}
```

Question `id` values are generated when omitted; when supplied they must be
unique within the task. A task is a question set mapped to one subject.
`published` is set with `PATCH {"published":true}` when a set is ready.

### Classroom task sets and unlocking

Each task is a set mapped to a subject. A teacher sees the full collection of
task sets whose subject is assigned to their classroom, including sets created
by other teachers or loaded from the question bank. Student visibility is
controlled per classroom by unlocking sets one at a time.

- `GET /api/v1/classrooms/{id}/task-sets` returns the available sets with
  `subjectName`, `questionCount`, `published`, `unlocked` and `unlockedAt`.
- `PUT /api/v1/classrooms/{id}/task-sets/{taskId}/unlock` unlocks one set for
  that classroom. Repeating it is idempotent. The task's subject must be
  assigned to the classroom.
- `DELETE /api/v1/classrooms/{id}/task-sets/{taskId}/unlock` locks the set again
  (`404` if it was not unlocked).

Changing a classroom's `subjectIds` prunes unlocks for removed subjects.
Deleting a task removes its unlocks from all classrooms. Only the teacher who
owns the classroom can list or change its task-set unlocks.

### Student task access

Student endpoints require a student Bearer token. A student sees only task sets
unlocked for a classroom where they are enrolled, provided the task's subject is
still assigned to that classroom. Access is derived server-side from
enrollments and unlocks.

- `GET /api/v1/student/tasks` lists unlocked tasks with subject name and
  question count.
- `GET /api/v1/student/tasks/{id}` returns the task questions for practice.
  `correctAnswer` and `explanation` are omitted from question responses.
- `POST /api/v1/student/tasks/{id}/check` with
  `{"questionId":"...","answer":"..."}` checks one answer and returns
  `correct`, `correctAnswer` and `explanation`. Multiple-choice answers must
  match an option exactly; short answers ignore case and outer whitespace.
  Locked tasks and questions outside the task return `404`.
- `POST /api/v1/student/tasks/{id}/attempts` records a completed attempt with
  `{"answers":[{"questionId":"...","answer":"..."}]}`. Every task question must
  be answered exactly once. The backend evaluates the answers and returns the
  saved attempt with `attemptNumber`, `correctCount`, `totalQuestions`,
  `percent`, `completedAt` and per-question results. Students can submit as many
  attempts as they like; each one is stored.
- `GET /api/v1/student/tasks/{id}/attempts` lists the student's attempts for an
  unlocked task, newest first. `GET /api/v1/student/attempts` lists all of the
  student's recorded attempts. The task list also includes `attemptCount`,
  `bestPercent`, `lastPercent` and `lastAttemptAt` for each unlocked set.

Attempts keep a snapshot of the task title, subject and evaluated answers, so
the student's practice record remains visible in the Progress section even if a
set is later locked or removed.

Locked tasks and tasks for other classrooms are hidden and return `404` on
detail. Example demo student: `demo.asha.rao` is enrolled in Grade 7
Mathematics, whose seed subjects are Mathematics, Science and General Knowledge.
Unlocking a task set through the classroom endpoint makes it visible to that
student.

### Create a student and enroll them in Grade 7

POST `/api/v1/classrooms/10000000-0000-4000-8000-000000000101/students`
with a teacher Bearer token. `temporaryPassword` is required and lets the
student sign in with their username; they must change it on first login. Add a
`password` in a parent object to let a newly created parent sign in with phone
and password; that parent must also change it on first login.

```json
{"username":"demo.isha.mehta","fullName":"Isha Mehta","temporaryPassword":"TempPass123!","parents":[{"fullName":"Priya Mehta","phone":"+12025550105","email":"priya.mehta@example.com","password":"Parent123!"}]}
```

### Enroll an existing student in Grade 8

POST `/api/v1/classrooms/10000000-0000-4000-8000-000000000102/enrollments`

```json
{"studentId":"10000000-0000-4000-8000-000000000201"}
```

Set the request body to raw JSON. Repeating an enrollment returns 409.
Repeating student creation with the same username returns an error. All
classroom endpoints require a teacher access token in the `Authorization: Bearer`
header; see Authentication above.

## Bulk classroom data

From the project root, run `.\scripts\seed-bulk.ps1` with the MongoDB
container running and replica set initialized. It adds 12 teachers, 150 students,
95 parents and 24 classrooms. Fifty-five parents have two linked students.
The small demo dataset remains intact. Reruns leave existing bulk records
unchanged and conflicts abort the transaction.

For a bulk roster, GET
`/api/v1/classrooms/20000000-0000-4000-8000-000000000101/students`.
The first bulk teacher ID is `20000000-0000-4000-8000-000000000001`.