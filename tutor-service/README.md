# Practice tutor • Phase 3

The tutor uses Python 3.12, FastAPI and Pydantic AI TestModel. Responses are deterministic. No provider account, billing, solver, or database connection is involved. The model's usage numbers are simulated.

## Local setup

Use the existing backend/.env file for the shared TUTOR_INTERNAL_KEY. For a new checkout, generate a random secret locally and add it to that ignored file alongside JWT_SECRET. Keep it out of frontend variables and Git. Both Spring and Compose load this file when started in backend.

From the project root in PowerShell, run

```powershell
Set-Location backend
docker compose --profile tutor up -d --build --wait tutor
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
$env:TEST_TUTOR_HTTP = 'true'
mvn test
Remove-Item Env:TEST_TUTOR_HTTP
```

The live Java test requires the container and shared key. It checks a response that differs from the fallback. Ordinary Maven runs skip the two live integration tests.
