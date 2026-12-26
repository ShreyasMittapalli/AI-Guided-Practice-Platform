# Phase 9 teacher workspace

Sign in as a teacher. The overview shows the teacher's classrooms, students, published assignments and drafts. Select a classroom in the overview for its analytics, or open Classrooms to manage its roster and subjects.

## Publish a practice set

1. Open Assignments and choose New assignment. Starting from a classroom preselects that room and its first subject.
2. Enter a title, choose the subject and optionally add instructions. Only classrooms with the subject appear in the selection.
3. Add multiple-choice or short-answer questions. Select the correct choice with the radio button. Add a tutor hint and explanation as needed. Student preview omits answer keys, hints and explanations.
4. Save a draft or publish. A draft may contain zero questions. Complete any partially written questions before saving. Drafts have no assigned classrooms.
5. Publishing applies the selected classrooms in the same MongoDB transaction as the assignment. Published sets also appear in the subject library where other teachers may unlock them in their own rooms. Publishing without a selection only adds the set to the library.
6. Edit a published set to change its content or selection. A subject change or move to draft clears previous unlocks across classrooms. Deletion removes access and preserves submitted attempts.

## Analytics

Choose Analytics and a classroom. The class summary includes activity attributed to that room since Phase 8, including historical participation. Active students and individual drilldowns use the current roster. A student with no submitted answers has no accuracy percentage. The Below 70% filter considers submitted answers only. It is a display filter, not a grading rule.

Accuracy includes all submitted answers, including retakes. Completions count distinct student and task pairs. The review list ranks questions by incorrect submissions, breaking ties by incorrect practice checks. Labels use current titles and question prompts where available. Historical events do not contain question text. Tutor replies include automatic hints, local hints and chat responses. See [analytics setup](ANALYTICS.md) for collection and delivery details.

Use Refresh after a new attempt. Empty reports can indicate that the student has not practiced since Phase 8. A service unavailable message means the analytics service needs attention.

## API changes

- GET `/api/v1/tasks/assignments` returns task IDs mapped to unlocked classroom IDs for the signed-in teacher.
- POST `/api/v1/tasks` and PATCH `/api/v1/tasks/{id}` accept optional `classroomIds`. An explicit list replaces the author's classroom selection. Omission preserves existing unlocks on ordinary edits. An invalid classroom rolls back the assignment write.
- GET `/api/v1/classrooms/{id}/dashboard` returns aggregate rows, per-student rows for current members and question labels without answer keys. Use `?studentId=...` for a current student's activity in that room. Both routes require the classroom owner.

## Verify

Run `node --test teacherData.test.js tutorStream.test.js` and `npm run build` from frontend. From the repository root, run `./scripts/test-analytics.ps1 -FullSuite` with Docker and MongoDB running. See the [tutor setup](../tutor-service/README.md) for enabling the two optional tutor HTTP tests.
