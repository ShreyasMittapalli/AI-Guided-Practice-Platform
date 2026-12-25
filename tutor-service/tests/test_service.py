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
    monkeypatch.setattr(main.agent, "MODEL", "test")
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
    assert events[-1]["inputTokens"] == events[-1]["outputTokens"] == 0
    assert "".join(e["text"] for e in events[:-1]) == body["hint"]
    follow = read(history=[{"student":"3","tutor":body["hint"]}], message="I'm ready")
    assert "Check again" in "".join(e["text"] for e in follow[:-1])
    assert "4" not in "".join(e["text"] for e in read(hint="It is 4.")[:-1])


def test_timeout(monkeypatch):
    async def stalled(req, usage):
        await asyncio.sleep(1)
        yield {}
    monkeypatch.setattr(main, "TIMEOUT", 0.01)
    monkeypatch.setattr(main.agent, "events", stalled)
    assert read() == [{"type":"error", "code":"timeout"}]


def test_key_not_in_prompt():
    data = main.TutorRequest(**(body | {"answerKey": "hidden-key"}))
    assert "hidden-key" not in main.agent.prompt(data)


def test_budget_and_missing_key(monkeypatch):
    monkeypatch.setattr(main.agent, "MODEL", "gemini-3.1-flash-lite")
    monkeypatch.delenv("GEMINI_API_KEY", raising=False)
    assert client.get("/health").status_code == 503
    monkeypatch.setattr(main.agent, "LIMIT", 0)
    assert read() == [{"type": "error", "code": "limit"}]


def test_provider_failure_is_sanitized(monkeypatch):
    monkeypatch.setattr(main.agent, "MODEL", "gemini-3.1-flash-lite")
    def unavailable():
        raise RuntimeError("private provider details")
    monkeypatch.setattr(main.agent, "gemini_agent", unavailable)
    assert read() == [{"type": "error", "code": "unavailable"}]


def test_tool_round_trip(monkeypatch):
    from pydantic_ai.models.function import DeltaToolCall, FunctionModel
    from pydantic_ai.messages import ToolReturnPart

    results = []

    async def stream(messages, info):
        if len(messages) == 1:
            yield {0: DeltaToolCall(name="solve_math", json_args='{"expression":"2+2"}')}
        else:
            results.extend(p.content for p in messages[-1].parts if isinstance(p, ToolReturnPart))
            yield "Count on from two."

    from pydantic_ai.usage import RequestUsage

    class CountingModel(FunctionModel):
        async def count_tokens(self, *args, **kwargs):
            return RequestUsage(input_tokens=50)

    agent = main.agent.tutor_agent(CountingModel(stream_function=stream))
    monkeypatch.setattr(main.agent, "MODEL", "mock")
    monkeypatch.setattr(main.agent, "gemini_agent", lambda: agent)
    monkeypatch.setattr(main.agent, "calls", 0)
    events = read()
    assert results == ["4"], events
    assert events[-1]["usedSolver"] is True
    assert "".join(e["text"] for e in events[:-1]) == "Count on from two."


def test_exhausted_budget_skips_provider(monkeypatch):
    monkeypatch.setattr(main.agent, "MODEL", "mock")
    monkeypatch.setattr(main.agent, "calls", 0)
    assert read(tokenBudget=100) == [{"type": "error", "code": "limit"}]
    assert main.agent.calls == 0


def test_preflight_checks_cumulative_usage():
    limits = main.agent.BudgetLimits(total_tokens_limit=1200)
    limits.check_before_request(main.RunUsage(input_tokens=300))
    with pytest.raises(main.UsageLimitExceeded):
        limits.check_before_request(main.RunUsage(input_tokens=430, output_tokens=100))


def test_error_preserves_reported_usage(monkeypatch):
    async def failed(req, usage):
        usage.input_tokens = 500
        usage.output_tokens = 30
        raise main.UsageLimitExceeded("Second request denied")
        yield {}

    monkeypatch.setattr(main.agent, "MODEL", "mock")
    monkeypatch.setattr(main.agent, "events", failed)
    assert read() == [{"type": "error", "code": "limit", "inputTokens": 500,
                       "outputTokens": 30, "model": "mock"}]


def test_final_stream_usage_is_included(monkeypatch):
    from pydantic_ai.models.function import FunctionModel
    from pydantic_ai.usage import RequestUsage

    class CountingModel(FunctionModel):
        async def count_tokens(self, *args, **kwargs):
            return RequestUsage(input_tokens=50)

    async def stream(messages, info):
        yield "Try counting forward from two."

    model = CountingModel(stream_function=stream)
    monkeypatch.setattr(main.agent, "MODEL", "mock")
    monkeypatch.setattr(main.agent, "calls", 0)
    monkeypatch.setattr(main.agent, "gemini_agent", lambda: main.agent.tutor_agent(model))
    done = read()[-1]
    assert done["inputTokens"] > 0 and done["outputTokens"] > 0


def test_context_keeps_newest_complete_exchanges():
    entries = [{"student": "a" * 5000, "tutor": "b" * 5000},
               {"student": "try", "tutor": "yes"}, {"student": "ok", "tutor": "go"}]
    req = main.TutorRequest(**(body | {"history": entries}))
    assert main.agent.recent_context(req, 10) == req.history[1:]
    assert main.agent.recent_context(req, 9) == req.history[2:]
    assert not main.agent.recent_context(req, 3)
