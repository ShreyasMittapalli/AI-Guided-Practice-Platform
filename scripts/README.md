# Classroom demo data

Start the backend MongoDB replica set first. From the project root run

```powershell
.\scripts\seed-demo.ps1
```

The script inserts demo records into `ai_guided_practice` in the running
`practice-mongodb` container. Reruns leave existing seed records unchanged.
A conflicting record causes the transaction to roll back. No data is deleted.

## Postman examples

Start the backend with `mvn spring-boot:run` from the backend folder.
Use `http://localhost:8080` as the base URL.

### List Grade 7 students

GET `/api/v1/classrooms/10000000-0000-4000-8000-000000000101/students`

### Create a classroom

POST `/api/v1/classrooms`

```json
{"teacherId":"10000000-0000-4000-8000-000000000001","name":"Grade 9 Mathematics"}
```

### Create a student and enroll them in Grade 7

POST `/api/v1/classrooms/10000000-0000-4000-8000-000000000101/students`

```json
{"username":"demo.isha.mehta","fullName":"Isha Mehta","parents":[{"fullName":"Priya Mehta","phone":"+12025550105","email":"priya.mehta@example.com"}]}
```

### Enroll an existing student in Grade 8

POST `/api/v1/classrooms/10000000-0000-4000-8000-000000000102/enrollments`

```json
{"studentId":"10000000-0000-4000-8000-000000000201"}
```

Set the request body to raw JSON. Repeating an enrollment returns 409.
Repeating student creation with the same username returns an error.

## Bulk classroom data

From the project root, run `.\scripts\seed-bulk.ps1` with the MongoDB
container running and replica set initialized. It adds 12 teachers, 150 students,
95 parents and 24 classrooms. Fifty-five parents have two linked students.
The small demo dataset remains intact. Reruns leave existing bulk records
unchanged and conflicts abort the transaction.

For a bulk roster, GET
`/api/v1/classrooms/20000000-0000-4000-8000-000000000101/students`.
The first bulk teacher ID is `20000000-0000-4000-8000-000000000001`.