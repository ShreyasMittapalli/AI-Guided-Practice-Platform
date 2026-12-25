import asyncio
import json
import os
import secrets

from fastapi import FastAPI, Header, HTTPException
from fastapi.responses import StreamingResponse
from . import agent
from .schemas import TutorRequest

app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)
TIMEOUT = 12


@app.get("/health")
def health():
    if agent.MODEL != "test" and not os.getenv("GEMINI_API_KEY"):
        raise HTTPException(503, "Missing model configuration")
    return {"status": "ok", "model": agent.MODEL}


@app.post("/internal/tutor/stream")
async def stream(req: TutorRequest, x_internal_key: str = Header(default="")):
    key = os.getenv("TUTOR_INTERNAL_KEY")
    if not key or not secrets.compare_digest(x_internal_key.encode(), key.encode()):
        raise HTTPException(401, "Unauthorized")

    async def lines():
        try:
            async with asyncio.timeout(TIMEOUT):
                async for event in agent.events(req):
                    yield json.dumps(event) + "\n"
        except TimeoutError:
            yield '{"type":"error","code":"timeout"}\n'
        except Exception as exc:
            # Log only the exception type and numeric provider status, never request content.
            print("Tutor failure", type(exc).__name__, getattr(exc, "status_code", None))

            yield '{"type":"error","code":"unavailable"}\n'

    return StreamingResponse(lines(), media_type="application/x-ndjson",
                             headers={"Cache-Control": "no-store", "X-Accel-Buffering": "no"})
