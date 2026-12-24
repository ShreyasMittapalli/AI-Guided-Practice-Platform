# Classroom demo data

Start the backend MongoDB replica set first. From the project root run

```powershell
.\scripts\seed-demo.ps1
```

The script inserts demo records into `ai_guided_practice` in the running
`practice-mongodb` container. Reruns leave existing seed records unchanged.
A conflicting record causes the transaction to roll back. No data is deleted.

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
the signed-in teacher with each roster count.

### List Grade 7 students

GET `/api/v1/classrooms/10000000-0000-4000-8000-000000000101/students`

### Classroom detail, rename and delete

GET `/api/v1/classrooms/10000000-0000-4000-8000-000000000101` returns the
classroom roster with parent contact details.

PATCH `/api/v1/classrooms/{id}` with a teacher Bearer token:

```json
{"name":"Grade 7 Advanced"}
```

DELETE `/api/v1/classrooms/{id}` deletes the classroom and its enrollments.
Students remain in the teacher's student list.

### Search your students

GET `/api/v1/students` returns students created by the signed-in teacher or
enrolled in their classrooms, with classrooms and parent contacts. Add
`?q=asha` to filter by student name or username.

### Remove a student from a classroom

DELETE `/api/v1/classrooms/{id}/students/{studentId}` unenrolls the student.
Only the teacher who owns the classroom can view or change its roster.

### Create a classroom

POST `/api/v1/classrooms` with a teacher Bearer token

```json
{"name":"Grade 9 Mathematics"}
```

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