# Phase 10 parent workspace

Sign in with an existing parent account. Children appear automatically when the teacher has linked the parent to the student. This workspace is read-only. There is no join code or self-linking step.

## Pages

- **Overview** shows each child's classroom names, accuracy, submitted attempts and latest submission.
- **My children** lists linked children, their usernames, classrooms and subjects. A child who leaves a classroom keeps their submitted history.
- **Progress** shows completion of currently available sets, the latest eight scores, performance by subject, work to do and submission history. Switch children with the selector. The selected child is retained when moving between Progress and Learning insights.
- **Learning insights** suggests review topics, points out improvements on retakes and suggests an unsubmitted assignment when available. It also shows hints, chat replies and incorrect practice checks. These suggestions use the recorded scores without another Gemini call.

Accuracy is the total correct answers divided by the total questions across all submitted attempts. Every retake contributes to accuracy. Each currently unlocked assignment counts once toward completion if submitted at least once. A missing score displays as a dash. A score of zero displays as 0%.

The review suggestion uses the lowest-scoring subject with missed answers. The improvement suggestion compares the two latest submissions of the same set. Attempts store snapshots, so different attempts can reflect edits to a set. Guidance is descriptive and does not diagnose a learning difficulty.

## Data and access

| GET route | Response and permission |
|---|---|
| `/api/v1/me/children` | Parent only. Uses the JWT subject to load current links, enrolled classes, subjects and score summaries. |
| `/api/v1/me/children/{id}/progress` | Parent only. Rechecks the child link and student role before returning current assignments and submitted attempt summaries. |
| `/api/v1/students/{id}/progress` | Existing scoped analytics API. Parents must be linked to the requested child. The workspace uses these aggregates for guided practice. |

A missing or unlinked child returns 404. Parents cannot use these endpoints to list classmates, read answer keys or review private tutor messages. Refresh reloads the link list and selected report. New requests after unlinking lose access.

The first two routes use MongoDB, including historical submissions from before Phase 8. Tutor activity uses [ClickHouse](ANALYTICS.md) and covers events recorded since analytics was enabled. A temporary analytics outage leaves scores and assignment progress available.

## Verification

Run `node --test parentData.test.js teacherData.test.js tutorStream.test.js` and `npm run build` from frontend. From the project root run `./scripts/test-analytics.ps1 -FullSuite` with Docker and the MongoDB replica set running. See the [tutor setup](../tutor-service/README.md) for the optional HTTP tests.

For a manual walkthrough, sign in as a parent with multiple linked children. Open one child's progress, compare Assignments and History, then switch children in Learning insights. Check that previous scores disappear during the switch. A child with no submissions should have no score.
