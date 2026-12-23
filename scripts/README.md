# Classroom demo data

Start the backend MongoDB replica set first. From the project root run

```powershell
.\scripts\seed-demo.ps1
```

The script inserts demo records into `ai_guided_practice` in the running
`practice-mongodb` container. Reruns leave existing seed records unchanged.
A conflicting record causes the transaction to roll back. No data is deleted.

## Authentication (local development)

Teacher and parent password login is enabled for phone numbers already registered
in MongoDB. Students, Google OAuth and phone OTP sign-in are not connected yet.

After the demo or bulk seed, backfill phone credentials with:

```powershell
.\scripts\seed-auth.ps1
```

Every seeded teacher and parent gets the development password `Password123!`.
Example demo teacher: phone `+12025550901` (Maya Patel) or `+12025550902`
(Daniel Lee). Example demo parent: phone `+12025550101` (Anita Rao).
Never use these development credentials in a real deployment.

### Login endpoint

POST `/api/v1/auth/login`

```json
{"phone":"+12025550901","password":"Password123!","role":"TEACHER"}
```

Returns an access JWT (15 minutes) in the JSON body and sets the rotating refresh
token in an HttpOnly cookie. `POST /api/v1/auth/refresh` rotates it;
`POST /api/v1/auth/logout` revokes the token family. `GET /api/v1/me` returns the
signed-in user.

Classroom endpoints now require `Authorization: Bearer <accessToken>` with a
teacher JWT. The classroom owner is taken from the token, so requests no longer
send `teacherId`.

## Postman examples

Start the backend with `mvn spring-boot:run` from the backend folder.
Use `http://localhost:8080` as the base URL. Log in first and add the returned
access token as `Authorization: Bearer <token>`.

### List Grade 7 students

GET `/api/v1/classrooms/10000000-0000-4000-8000-000000000101/students`

### Create a classroom

POST `/api/v1/classrooms` with a teacher Bearer token

```json
{"name":"Grade 9 Mathematics"}
```

### Create a student and enroll them in Grade 7

POST `/api/v1/classrooms/10000000-0000-4000-8000-000000000101/students`
with a teacher Bearer token. Add a `password` in a parent object to let a newly
created parent sign in with phone and password.

```json
{"username":"demo.isha.mehta","fullName":"Isha Mehta","parents":[{"fullName":"Priya Mehta","phone":"+12025550105","email":"priya.mehta@example.com","password":"Parent123!"}]}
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