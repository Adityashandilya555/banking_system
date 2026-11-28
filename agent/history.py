"""Per-customer conversation history for Ask CoreBank (SQLite from the standard library).

Each row is one finished question with the full answer the page shows. Rows are keyed by the customer id that the
bank API returns for the caller's token, so a customer can only read or clear their own conversation.
Turns older than RETENTION_DAYS are deleted, and the file is readable by its owner only.

    .venv/bin/python history.py     # self-check
"""
import json
import os
import sqlite3
import threading
import time
from contextlib import closing
from datetime import datetime, timezone
from pathlib import Path

DB = Path(__file__).resolve().parent / "history.db"  # git-ignored
RETENTION_DAYS = 90  # saved answers hold balances and account numbers: keep them no longer than this
CONTEXT_TURNS, CONTEXT_SECONDS = 3, 3600  # ponytail: follow-ups use the last 3 turns of the past hour; tune if chats run longer
_lock = threading.Lock()


def _connect() -> sqlite3.Connection:
    con = sqlite3.connect(DB)
    con.execute("CREATE TABLE IF NOT EXISTS turns (id INTEGER PRIMARY KEY, customer_id INTEGER NOT NULL, "
                "at REAL NOT NULL, question TEXT NOT NULL, run TEXT NOT NULL)")
    con.execute("CREATE INDEX IF NOT EXISTS turns_customer ON turns (customer_id, id)")
    with con:
        con.execute("DELETE FROM turns WHERE at < ?", (time.time() - RETENTION_DAYS * 86400,))
    os.chmod(DB, 0o600)
    return con


def add(customer_id: int, question: str, run: dict) -> None:
    with _lock, closing(_connect()) as con, con:
        con.execute("INSERT INTO turns (customer_id, at, question, run) VALUES (?, ?, ?, ?)",
                    (customer_id, time.time(), question, json.dumps(run)))


def recent(customer_id: int, limit: int = 20) -> list[dict]:
    """The customer's latest turns, oldest first, as the Assistant page shows them."""
    with _lock, closing(_connect()) as con:
        rows = con.execute("SELECT at, question, run FROM turns WHERE customer_id = ? ORDER BY id DESC LIMIT ?",
                           (customer_id, limit)).fetchall()
    return [{"at": datetime.fromtimestamp(at, timezone.utc).isoformat(timespec="seconds"), "question": q, "run": json.loads(run)}
            for at, q, run in reversed(rows)]


def context(customer_id: int) -> list[dict]:
    """Recent question/answer pairs the crew sees, so a follow-up like 'what about ₹5,000?' makes sense."""
    with _lock, closing(_connect()) as con:
        rows = con.execute("SELECT question, run FROM turns WHERE customer_id = ? AND at >= ? ORDER BY id DESC LIMIT ?",
                           (customer_id, time.time() - CONTEXT_SECONDS, CONTEXT_TURNS)).fetchall()
    return [{"question": q, "answer": json.loads(run)["reply"]["answer"]} for q, run in reversed(rows)]


def clear(customer_id: int) -> int:
    with _lock, closing(_connect()) as con, con:
        return con.execute("DELETE FROM turns WHERE customer_id = ?", (customer_id,)).rowcount


if __name__ == "__main__":
    import tempfile

    with tempfile.TemporaryDirectory() as tmp:
        DB = Path(tmp) / "check.db"
        run = lambda answer: {"reply": {"answer": answer}, "seconds": 1}  # noqa: E731
        for i in range(5):
            add(1, f"q{i}", run(f"a{i}"))
        add(2, "other customer's question", run("other answer"))

        assert [t["question"] for t in recent(1)] == ["q0", "q1", "q2", "q3", "q4"]          # oldest first
        assert [t["question"] for t in recent(1, limit=2)] == ["q3", "q4"]                    # the latest ones
        assert context(1) == [{"question": "q2", "answer": "a2"}, {"question": "q3", "answer": "a3"},
                              {"question": "q4", "answer": "a4"}]                              # last 3, in order
        assert [t["question"] for t in recent(2)] == ["other customer's question"]           # kept apart
        with closing(sqlite3.connect(DB)) as con, con:                                        # older than an hour
            con.execute("UPDATE turns SET at = at - 7200 WHERE customer_id = 1")
        assert context(1) == [] and len(recent(1)) == 5                                       # shown, not used as context
        assert clear(1) == 5 and recent(1) == [] and len(recent(2)) == 1                      # clears only customer 1
        with closing(sqlite3.connect(DB)) as con, con:                                        # past the retention period
            con.execute("UPDATE turns SET at = at - ? WHERE customer_id = 2", (RETENTION_DAYS * 86400 + 60,))
        assert recent(2) == []                                                                # deleted (issue #9)
        assert DB.stat().st_mode & 0o777 == 0o600                                             # owner-only file
    print("history.py self-check passed")
