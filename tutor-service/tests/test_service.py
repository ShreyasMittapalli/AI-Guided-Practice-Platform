import asyncio
import json
import pytest
from fastapi.testclient import TestClient
from app import main

client = TestClient(main.app)
route = "/internal/tutor/stream"
headers = {"X-Internal-Key": "test-only"}
body = dict(question="What is 2 + 2?", wrongAnswer="3", answerKey="4",
            hint="Count on from two.", message="Help", history=[])


@pytest.fixture(autouse=True)
def configure(monkeypatch):
    monkeypatch.setenv("TUTOR_INTERNAL_KEY", "test-only")


def read(**changes):
    response = client.post(route, json=body | changes, headers=headers)
    assert response.status_code == 200
    assert "application/x-ndjson" in response.headers["content-type"]
    return [json.loads(line) for line in response.iter_lines()]


def test_health_and_access(monkeypatch):
    assert client.get("/health").json()["status"] == "ok"
    assert client.post(route, json=body).status_code == 401
    monkeypatch.delenv("TUTOR_INTERNAL_KEY")
    assert client.post(route, json=body, headers=headers).status_code == 401


@pytest.mark.parametrize("changes", [{"message": " "}, {"message": "x"*1001},
                                    {"history": [{"student":"a","tutor":"b"}]*11}])
def test_validation(changes):
    assert client.post(route, json=body | changes, headers=headers).status_code == 422


def test_agent():
    events = read()
    assert events[-1]["type"] == "done", events
    assert events[-1]["usedSolver"] is False
    assert "".join(e["text"] for e in events[:-1]) == body["hint"]
    follow = read(history=[{"student":"3","tutor":body["hint"]}], message="I'm ready")
    assert "Check again" in "".join(e["text"] for e in follow[:-1])
    assert "4" not in "".join(e["text"] for e in read(hint="It is 4.")[:-1])


def test_timeout(monkeypatch):
    async def stalled(req):
        await asyncio.sleep(1)
        yield {}
    monkeypatch.setattr(main, "TIMEOUT", 0.01)
    monkeypatch.setattr(main.agent, "events", stalled)
    assert read() == [{"type":"error", "code":"timeout"}]
