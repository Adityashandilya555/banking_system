"""Ask CoreBank agent service (FastAPI).

    .venv/bin/uvicorn app:app --port 8095

POST /agent/ask     a customer's question -> the crew's typed reply (customer token required); saved to history
GET  /agent/history   the customer's own saved conversation;  DELETE /agent/history clears it
GET  /agent/health  whether the model provider's key is present and accepted (cached; the key itself is never returned)
GET  /agent/stats   usage numbers for the admin dashboard (admin token required)

Errors never use 401 for the assistant's own problems: the Angular app signs the user out on any 401, so 401 is
kept for one case only, an expired bank session.
"""
import json
import os
import re
import statistics
import threading
import time
from collections import Counter, defaultdict, deque
from datetime import datetime, timedelta, timezone

import httpx
from fastapi import FastAPI, Header, HTTPException
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

import crew
import history

RUNS = crew.ROOT / "runs.jsonl"  # one line per question: time, outcome, seconds, model calls, tokens. Never the question.
P = crew.PROVIDER_NAME
MESSAGES = {"missing": (503, f"The assistant is unavailable: no {P} API key is set on the server."),
            "key_rejected": (503, f"The assistant is unavailable: {P} rejected the API key."),
            "no_credits": (503, f"The assistant is unavailable: the {P} account has no usage left."),
            "busy": (503, "The assistant is busy right now. Try again in a minute."),
            "timeout": (504, "The assistant took too long to answer. Try again."),
            "error": (502, "The assistant could not finish this answer. Try again.")}

app = FastAPI(title="Ask CoreBank")


@app.exception_handler(HTTPException)
def as_message(_, exc: HTTPException):
    return JSONResponse({"message": exc.detail}, status_code=exc.status_code)  # same shape as the bank API's errors


@app.exception_handler(RequestValidationError)
def invalid_request(_, exc: RequestValidationError):
    return JSONResponse({"message": "Ask a question of 3 to 500 characters."}, status_code=422)


BY_STATUS = {401: "key_rejected", 403: "key_rejected", 402: "no_credits", 429: "busy", 408: "timeout", 504: "timeout"}


def classify(exc: BaseException) -> str:
    """Name a model-provider failure. Uses the HTTP status on the exception chain (providers wrap their errors),
    or the 'Error code: NNN' CrewAI puts in its own messages; phrases are the last resort."""
    text, e = "", exc
    for _ in range(10):
        if e is None:
            break
        if getattr(e, "status_code", None) in BY_STATUS:
            return BY_STATUS[e.status_code]
        text += f" {type(e).__name__} {e}".lower()
        e = e.__cause__ or e.__context__
    code = re.search(r"error code: (\d{3})", text)
    if code and int(code.group(1)) in BY_STATUS:
        return BY_STATUS[int(code.group(1))]
    if any(s in text for s in ("unauthorized", "invalid api key", "authenticationerror")):
        return "key_rejected"
    if any(s in text for s in ("rate limit", "too many requests", "ratelimiterror")):
        return "busy"
    if any(s in text for s in ("usage credits", "payment required", "credits are depleted")):
        return "no_credits"
    if "timeout" in text or "timed out" in text:
        return "timeout"
    return "error"


_health: dict = {}
_health_lock = threading.Lock()


def check_key(force: bool = False) -> dict:
    """One tiny model call proves the key works. Cached for 5 minutes."""
    with _health_lock:
        if not force and _health and time.time() - _health["checked_at"] < 300:
            return _health
        if not os.environ.get(crew.KEY_ENV):
            problem = "missing"
        else:
            try:
                crew.make_llm().call("Reply with exactly: ok")
                problem = None
            except Exception as exc:
                problem = classify(exc)
                print(f"{P} check failed: {problem} ({type(exc).__name__})")  # the type only: messages may echo request details
        _health.clear()
        _health.update(ok=problem is None, problem=problem, provider=P, model=crew.MODEL, checked_at=time.time(),
                       message=f"{P} key accepted." if problem is None else MESSAGES[problem][1])
        return _health


threading.Thread(target=check_key, kwargs={"force": True}, daemon=True).start()  # check at start-up without delaying it


def bearer(authorization: str) -> str:
    scheme, _, token = authorization.partition(" ")
    if scheme.lower() != "bearer" or not token:
        raise HTTPException(401, "Sign in to use the assistant.")
    return token


def require_bank(token: str, path: str, refused: str):
    """Ask the bank API whether this token may call `path` and return its JSON; the bank API decides who is who."""
    def get(p: str) -> httpx.Response:
        try:
            return httpx.get(f"{crew.BANK_API}{p}", headers={"Authorization": f"Bearer {token}"}, timeout=10)
        except httpx.HTTPError:
            raise HTTPException(502, "The bank service is not reachable.")

    r = get(path)
    code = r.status_code
    if code == 401 and path != "/api/me" and get("/api/me").status_code != 401:
        code = 403  # the bank API answers 401 when a valid token lacks the role; only a dead token is "expired"
    if code == 401:
        raise HTTPException(401, "Your session has expired. Sign in again.")
    if code in (400, 403):
        raise HTTPException(403, refused)
    if code >= 400:
        raise HTTPException(502, "The bank service returned an error.")
    return r.json()


def customer_id(token: str) -> int:
    return require_bank(token, "/api/me", "The assistant is for customer accounts.")["id"]


def log_run(outcome: str, seconds: float, calls: int = 0, tokens: int = 0) -> None:
    line = {"at": datetime.now(timezone.utc).isoformat(timespec="seconds"), "outcome": outcome,
            "seconds": round(seconds, 1), "model_calls": calls, "tokens": tokens}
    with RUNS.open("a") as fh:
        fh.write(json.dumps(line) + "\n")


ASK_LIMIT, ASK_WINDOW, MAX_WAITING = 10, 3600, 5  # questions per customer per hour; questions running or queued at once
_asked: dict[int, deque] = defaultdict(deque)
_in_flight: set[int] = set()
_gate = threading.Lock()


def admit(cid: int) -> None:
    """Limits checked before any model call: one question at a time per customer, ASK_LIMIT an hour, and at most
    MAX_WAITING customers queued for the crew, so one customer can't run up the bill or hold the assistant for everyone."""
    # ponytail: in-memory and per process, like the crew lock; move to Redis if the agent runs as several processes
    now = time.time()
    with _gate:
        recent = _asked[cid]
        while recent and now - recent[0] > ASK_WINDOW:
            recent.popleft()
        if cid in _in_flight:
            raise HTTPException(429, "Your previous question is still being answered. Wait for it to finish.")
        if len(recent) >= ASK_LIMIT:
            minutes = int((ASK_WINDOW - (now - recent[0])) // 60) + 1
            raise HTTPException(429, f"You can ask {ASK_LIMIT} questions an hour. Try again in {minutes} minutes.")
        if len(_in_flight) >= MAX_WAITING:
            raise HTTPException(*MESSAGES["busy"])
        recent.append(now)
        _in_flight.add(cid)


def release(cid: int) -> None:
    with _gate:
        _in_flight.discard(cid)


class AskRequest(BaseModel):
    question: str = Field(min_length=3, max_length=500)


@app.post("/agent/ask")
def ask(body: AskRequest, authorization: str = Header(default="")):
    token = bearer(authorization)
    cid = customer_id(token)
    admit(cid)  # before any model call, including the key re-check below
    try:
        return answer(token, cid, body.question)
    finally:
        release(cid)


def answer(token: str, cid: int, question: str) -> dict:
    status = check_key()
    if not status["ok"]:
        status = check_key(force=True)  # the key may have been fixed since the last check
        if not status["ok"]:
            log_run(status["problem"], 0)  # admins should see that customers are being turned away
            code, message = MESSAGES[status["problem"]]
            raise HTTPException(code, message)
    t0 = time.perf_counter()
    try:
        result = crew.ask(token, question, history.context(cid))  # context comes from our store, not the browser
    except Exception as exc:
        kind = classify(exc)
        print(f"crew failed: {kind} ({type(exc).__name__})")
        log_run(kind, time.perf_counter() - t0)
        if kind == "key_rejected":
            check_key(force=True)
        code, message = MESSAGES[kind]
        raise HTTPException(code, message)
    log_run("ok", result["seconds"], result["model_calls"], result["tokens"])
    history.add(cid, question, result)
    return result


@app.get("/agent/history")
def get_history(authorization: str = Header(default="")):
    return history.recent(customer_id(bearer(authorization)))


@app.delete("/agent/history")
def clear_history(authorization: str = Header(default="")):
    return {"deleted": history.clear(customer_id(bearer(authorization)))}


@app.get("/agent/health")
def health():
    # cached: no caller can force a paid model call here (a failing key is re-checked on the next question anyway)
    return {k: v for k, v in check_key().items() if k != "checked_at"}


@app.get("/agent/stats")
def stats(days: int = 30, authorization: str = Header(default="")):
    require_bank(bearer(authorization), "/api/admin/reports/top-accounts?n=1&days=1", "Only bank staff can see assistant usage.")
    days = max(1, min(days, 365))
    since = datetime.now(timezone.utc) - timedelta(days=days)
    runs = [r for r in map(json.loads, RUNS.read_text().splitlines() if RUNS.exists() else [])
            if datetime.fromisoformat(r["at"]) >= since]
    ok = [r for r in runs if r["outcome"] == "ok"]
    key = check_key()
    return {"days": days, "questions": len(runs), "answered": len(ok),
            "median_seconds": round(statistics.median(r["seconds"] for r in ok), 1) if ok else None,
            "avg_tokens": round(statistics.mean(r["tokens"] for r in ok)) if ok else None,
            "errors": dict(Counter(r["outcome"] for r in runs if r["outcome"] != "ok")),
            "provider": P, "model": crew.MODEL, "key_ok": key["ok"], "key_message": key["message"]}
