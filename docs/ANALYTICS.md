# Phase 8 analytics

MongoDB remains the source of truth. Spring writes each graded answer and each completed check or chat to `outboxEvents` within the transaction that saves the source record. Practice continues during ClickHouse downtime. The new publisher only covers activity recorded after deploying Phase 8. Older records lack reliable historical classroom membership, so there is no automatic backfill.

## Local setup

The existing MongoDB replica set is required. On a fresh checkout set `CLICKHOUSE_PASSWORD` to a generated password and `ANALYTICS_ENABLED=true` in the ignored `backend/.env`. Keep that file out of Git. Run from the project root in PowerShell.

```powershell
Set-Location backend
docker compose --profile analytics up -d --wait clickhouse
mvn spring-boot:run
```

ClickHouse HTTP uses `127.0.0.1:18123`. The container initializes [the schema](../backend/clickhouse/001_schema.sql) on its first start and stores data in a named volume. Spring uses the `practice` user and database. Override `CLICKHOUSE_URL` only for a trusted endpoint. Use HTTPS outside loopback. Restart Spring after configuration changes. The default on an unconfigured checkout is to queue events with the worker and reports disabled.

## Try the API

Sign in, use a student to check an incorrect answer, ask for help and submit the set. Wait a few seconds for delivery. Send GET requests with the normal Bearer token.

| Path | Access |
|---|---|
| `/api/v1/students/{id}/progress` | The student or a linked parent can read the full report. A teacher can read only activity associated with that teacher's currently shared classrooms. |
| `/api/v1/classrooms/{id}/insights` | Owning teacher only. Includes aggregate activity attributed to the classroom at event time. |

An unauthorized role can receive 403. Inaccessible records return 404. Reports return 503 when analytics is disabled or unavailable. Results are eventually consistent. Use the existing MongoDB attempt endpoints for immediate submission confirmation.

Each response is an array of rows. The `scope` field selects overall, subject or question totals. Question rows use both taskId and questionId because question IDs can repeat across tasks. Subject IDs are the available topic grouping in this project.

- `attempts` counts distinct submitted attempts. `completedStudentTasks` counts distinct student and task pairs, so retakes do not inflate completion. `activeStudents` counts students with activity.
- `answers`, `correctAnswers` and `accuracyPercent` use submitted answers only. Accuracy is null without submissions.
- `checks` and `incorrectChecks` count practice checks, including repeated mistakes. A wrong check with an initial hint also counts as a tutor reply.
- `tutorReplies` includes local replies. `chats`, `solverCalls`, `inputTokens`, `outputTokens` and `averageReplyMs` reflect completed turns. Failed provider requests without a saved turn are excluded. Daily budgets remain authoritative for accounting.

## Delivery and recovery

- The worker polls every 3 seconds by default (`ANALYTICS_POLL_MS`). Each batch contains up to 100 events. Conditional updates give one worker ownership per event for 60 seconds. Acknowledgments require the same owner.
- The publisher sends JSONEachRow over HTTP and sets sentAt after success. Failed batches retry with exponential backoff up to five minutes. A crashed worker's claims become available after lease expiry.
- IDs derive from the immutable source turn or attempt and question. ClickHouse uses ReplacingMergeTree. Queries read with FINAL so a replay after insert and before acknowledgment counts once, even before background merges.
- One event stores the eligible classroom IDs at write time. The student report counts it once across overlapping classrooms. Only IDs, event type, correctness, timing and model usage are exported. No prompts, messages, answers, names or login details are included.
- Sent outbox rows are retained for recovery. Monitor storage as the demo grows. In mongosh on the application database, check `db.outboxEvents.countDocuments({sentAt: null})` for pending work.

Read the deduplicated ClickHouse views from the backend directory.

```powershell
docker compose --profile analytics exec -T clickhouse clickhouse-client --user practice --query "SELECT count() FROM practice.attempt_events"
docker compose --profile analytics exec -T clickhouse clickhouse-client --user practice --query "SELECT count() FROM practice.check_events"
docker compose --profile analytics exec -T clickhouse clickhouse-client --user practice --query "SELECT count(), sum(input_tokens), sum(output_tokens) FROM practice.turn_events"
```

## Tests

Run `./scripts/test-analytics.ps1` from the project root with Docker and the MongoDB replica set running. The script creates a temporary ClickHouse on loopback port 18124 and runs the analytics tests against a unique MongoDB test database. The integration test simulates a crash after insertion, replays the batch, verifies totals and checks report access. Use `-FullSuite` for the complete Maven suite. The two tutor HTTP tests additionally require the [offline tutor test environment](../tutor-service/README.md).
