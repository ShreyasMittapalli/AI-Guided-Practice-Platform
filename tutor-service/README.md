# Practice tutor • Phase 7

The Python 3.12 service streams Gemini responses through Pydantic AI. Without local configuration it uses the offline TestModel.

## Gemini demo

Copy tutor-service/.env.example to tutor-service/.env on a new checkout. Set GEMINI_API_KEY locally and select TUTOR_MODEL=gemini-3.1-flash-lite. Use TUTOR_MODEL=test for offline practice. Recreate the tutor after changing the key or mode. Never commit the .env file. The health endpoint reports configuration only. A successful streamed done event with the model name confirms provider generation.

The provider receives the prompt, answer choices, teacher hint, latest incorrect answer, student message and up to ten exchanges. The dedicated answerKey field and student identifiers are excluded. Use synthetic data. Free text can still contain private information or solutions. Prompt instructions cannot guarantee answer secrecy.

Each process allows 30 generation attempts by default (TUTOR_REQUEST_LIMIT), 12,000 characters of combined input per request, up to two model requests per turn and 256 output tokens per model request. Restarting resets the counter. This process-wide safeguard runs alongside the persistent student budget. Java falls back to local guidance if generation fails before any text is streamed. Partial failures are retriable.

## Guardrails and recovery

Spring checks common attempts to override instructions or extract the solution. A direct guess such as a choice or a number gets a neutral reminder to use Check again. These local replies skip Gemini. Question history excludes flagged messages and direct chat guesses. Python includes the newest complete exchanges within the input limit.

Spring buffers the short hint before sending any student-facing text. It checks normalized answer text, common number words, option references and explicit confirmations. A flagged hint is replaced by a guiding question. The browser shows a typing indicator while waiting and receives approved words over SSE. This delays the first visible word until generation finishes. Rules can miss indirect disclosures or reject a useful hint. Existing transcript entries are unchanged.

Each generated hint or chat request has a `tutorRequests` record scoped by student, task and request ID. While active, it stores the original input for retry validation. Successful completion removes that copy and links to the immutable turn. A failed or abandoned request can be retried with the same ID, text, kind, attempt, question and sequence. An abandoned owner loses its claim on retry after 90 seconds. Keep the same request ID to avoid repeat generation.

If a chat connection drops, the browser checks the authenticated session history for a matching saved turn before restoring the draft. Retry reuses the ID while the panel is mounted. An earlier failed generation uses local guidance on retry. Editing the draft creates a new request. A page reload restores saved conversations only.

## Student token budget

Defaults work without changing either .env file. Restart Spring after changing backend values and recreate the tutor after changing Python values.

| Setting | Location | Default | Meaning |
|---|---|---|---|
| TUTOR_DAILY_TOKENS | backend/.env | 20000 | Input plus output tokens per student per calendar day across all tasks. Zero disables remote tutoring. |
| TUTOR_BUDGET_ZONE | backend/.env | Asia/Kolkata | Day changes at midnight IST. |
| TUTOR_MAX_TURNS | backend/.env | 15 | Replies eligible for remote tutoring per question per attempt, including the first hint and local replies. |
| TUTOR_HISTORY_LIMIT | backend/.env | 10 | Recent exchanges sent to Python, from 1 to 10. |
| TUTOR_MAX_OUTPUT_TOKENS | tutor-service/.env | 256 | Output ceiling per Gemini response, from 1 to 256. |

Spring reserves the remaining allowance for a single active generation per student and day. Concurrent requests for that student should retry after the current reply. A lease expires after 90 seconds if the worker crashes. A new day gets a new record. The original day is charged even if a reply crosses midnight. Completed request IDs replay without another charge. Answer checks remain available after either limit. Additional hints use local guidance.

Python checks the estimated prompt before each model call, including a follow-up after solving. It allows 512 extra tokens for instructions and tool definitions plus the configured output ceiling. Local fallback can start before the counter reaches 20,000 if the next request cannot fit. Actual usage can differ from the estimate. Reported usage is charged in full, including any known usage on an error. If the connection dies before usage is reported, provider billing cannot be reconstructed. This is an application budget, not a billing guarantee.

To inspect a synthetic student's records in mongosh, select the application database and run

```javascript
db.dailyBudgets.find({studentId: "<student-id>"}).sort({day: -1})
db.tutorTurns.find({studentId: "<student-id>"}, {
  model: 1, inputTokens: 1, outputTokens: 1, latencyMs: 1,
  budgetDay: 1, reservedTokens: 1, usedSolver: 1
}).sort({createdAt: -1}).limit(5)
```

## Math solver

Gemini can call `solve_math` once per turn for arithmetic. The tool accepts up to 200 characters with decimal numbers, parentheses, +, -, *, / and ** (integer powers from -12 to 12). It uses exact fractions and limits each numerator and denominator to 10^15 in magnitude. Use 25/100 for 25%. Unsupported expressions return guidance to give a conceptual hint. Symbolic algebra is outside this tool's scope.

The internal done event reports `usedSolver` for a completed call, including a rejected calculation. Spring stores the flag in `tutorTurns`. Tool arguments and results stay out of the student event protocol. Offline TestModel and fallback replies skip the tool.

## Local setup

Use the existing backend/.env file for the shared TUTOR_INTERNAL_KEY. For a new checkout, generate a random secret locally and add it to that ignored file alongside JWT_SECRET. Keep it out of frontend variables and Git. Both Spring and Compose load this file when started in backend.

From the project root in PowerShell, run

```powershell
Set-Location backend
docker compose --profile tutor up -d --build --force-recreate --wait tutor
Invoke-RestMethod http://127.0.0.1:8000/health
mvn spring-boot:run
```

The existing MongoDB replica set must be running. Restart Spring after changing environment values. Use `docker compose --profile tutor stop tutor` to stop only Python. Without a key or on a failed request, Java uses local guidance.

## Contract

Spring sends POST /internal/tutor/stream with X-Internal-Key to the loopback endpoint. TUTOR_URL overrides the full URL. Only configure a trusted internal destination. The payload contains question, answerKey, wrongAnswer, message, chat, hint, options and up to ten previous student/tutor pairs. Avoid personal information in free text. Python returns newline-delimited JSON delta events followed by done or error. Spring reviews the complete hint and streams approved words to React over POST /api/v1/tutor-sessions/{id}/turns/stream. TestModel chat output is paced for demonstration. The initial check and legacy JSON endpoints still return complete responses.

## Tests

From the project root with Python 3.12 installed

```powershell
python -m venv .tutor-venv
.\.tutor-venv\Scripts\python.exe -m pip install -r tutor-service/requirements-dev.txt
Set-Location tutor-service
..\.tutor-venv\Scripts\python.exe -m pytest -q
Set-Location ../backend
# Use a separate offline container to keep the tests deterministic.
docker compose --profile tutor build tutor
$env:TUTOR_INTERNAL_KEY = [Guid]::NewGuid().ToString("N")
$env:TUTOR_URL = "http://127.0.0.1:18001/internal/tutor/stream"
$container = docker run --rm -d -p 127.0.0.1:18001:8000 -e TUTOR_INTERNAL_KEY practice-tutor:phase7
if ($LASTEXITCODE) { throw "Could not start the test container" }
try {
    $env:TEST_TUTOR_HTTP = "true"
    mvn test
} finally {
    docker stop $container
    Remove-Item Env:TEST_TUTOR_HTTP, Env:TUTOR_INTERNAL_KEY, Env:TUTOR_URL
}
```

The live Java test requires the container and shared key. It checks a response that differs from the fallback. Ordinary Maven runs skip the two live integration tests.
