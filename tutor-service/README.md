# Practice tutor • Phase 5

The Python 3.12 service streams Gemini responses through Pydantic AI. Without local configuration it uses the offline TestModel.

## Gemini demo

Copy tutor-service/.env.example to tutor-service/.env on a new checkout. Set GEMINI_API_KEY locally and select TUTOR_MODEL=gemini-3.1-flash-lite. Use TUTOR_MODEL=test for offline practice. Recreate the tutor after changing the key or mode. Never commit the .env file. The health endpoint reports configuration only. A successful streamed done event with the model name confirms provider generation.

The provider receives the prompt, answer choices, teacher hint, latest incorrect answer, student message and up to ten exchanges. The dedicated answerKey field and student identifiers are excluded. Use synthetic data. Free text can still contain private information or solutions. Prompt instructions cannot guarantee answer secrecy.

Each process allows 30 generation attempts by default (TUTOR_REQUEST_LIMIT), 12,000 characters of combined input per request, up to two model requests per turn and 256 output tokens per model request. Restarting resets the counter. This is a demo safeguard, not a monetary or per-student budget. Java falls back to local guidance if generation fails before any text is streamed. Partial failures are retriable.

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

Spring sends POST /internal/tutor/stream with X-Internal-Key to the loopback endpoint. TUTOR_URL overrides the full URL. Only configure a trusted internal destination. The payload contains question, answerKey, wrongAnswer, message, chat, hint, options and up to ten previous student/tutor pairs. Avoid personal information in free text. Python returns newline-delimited JSON delta events followed by done or error. Spring relays chat fragments to React over POST /api/v1/tutor-sessions/{id}/turns/stream. TestModel chat output is paced for demonstration. The initial check and legacy JSON endpoints still return complete responses.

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
$container = docker run --rm -d -p 127.0.0.1:18001:8000 -e TUTOR_INTERNAL_KEY practice-tutor:phase5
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
