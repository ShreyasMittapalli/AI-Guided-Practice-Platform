import asyncio
import re
from pydantic_ai import Agent
from pydantic_ai.messages import ModelRequest, ModelResponse, UserPromptPart, TextPart
from pydantic_ai.models.test import TestModel
from .schemas import TutorRequest


def guidance(req: TutorRequest) -> str:
    text = req.message.casefold()
    hint = req.hint
    if hint and req.answerKey.casefold() in hint.casefold():
        hint = None
    if hint and (not req.history or text == "repeat hint"):
        return hint
    if req.chat and text in ("i'm ready", req.answerKey.casefold()):
        return "Try your idea in the answer field and choose Check again."
    if "answer" in text and req.chat:
        return "Let's work it out together. What do you know from the question?"
    if hint and any(word in text for word in ("help", "confused", "stuck")):
        return f"Let's start here. {hint} Which part feels unclear?"
    if req.options:
        prompts = [
            "Which option contradicts a detail in the question?",
            "Compare your two strongest choices. What makes them different?",
            "Try each remaining choice in the question. Which fits every condition?",
        ]
    else:
        prompts = [
            "What are you trying to find? Write down one fact the question gives you.",
            "Which rule or definition connects that fact to your goal?",
            "Check your reasoning against the original question. What would you change?",
        ]
    return prompts[len(req.history) % len(prompts)]


async def events(req: TutorRequest):
    # A per-request TestModel exercises the agent and stream without provider calls.
    agent = Agent(TestModel(custom_output_text=guidance(req)))
    history = []
    for exchange in req.history:
        history.extend([ModelRequest(parts=[UserPromptPart(exchange.student)]),
                        ModelResponse(parts=[TextPart(exchange.tutor)])])
    async with agent.run_stream(req.message, message_history=history) as result:
        async for part in result.stream_text(delta=True, debounce_by=None):
            # TestModel can emit a whole answer at once. Pace only simulated chat.
            for piece in re.findall(r"\s+|\S+\s*", part) if req.chat else [part]:
                if piece:
                    if req.chat:
                        await asyncio.sleep(0.055)
                    yield {"type": "delta", "text": piece}
        usage = result.usage
        yield {"type": "done", "inputTokens": usage.input_tokens,
               "outputTokens": usage.output_tokens, "usedSolver": False}
