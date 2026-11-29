# CoreBank — Architecture Note

## Overview
```
 Angular 21 SPA  ──(/api, JWT bearer)──▶  Spring Boot 4 REST API  ──JPA/JDBC──▶  PostgreSQL 16
 (dashboard, forms,                         controllers → services → repositories     (Flyway-managed schema,
  statement, admin)                         @Scheduled interest job                    CHECK constraints)
        │
        └──(/agent, same JWT)──▶  Ask CoreBank agent (Python, optional) ──▶ bank API with the customer's token
```
Three tiers, stateless API, single database. The Angular dev server proxies `/api` to `:8080` and `/agent` to `:8095`,
so there is no CORS in development; in production the bank itself passes `/agent` to the agent service (`AGENT_URL`). Secrets come from environment variables, or locally from a git-ignored `.env` in the
repo root that both docker compose and the backend read; there are no built-in defaults.

## Backend layers (`backend/src/main/java/com/bank`)
| Package | Responsibility |
|---|---|
| `web` | REST controllers, request validation, ownership checks (`AccessGuard`), uniform JSON errors |
| `service` | Business rules: onboarding, account lifecycle, money movement, interest, reports |
| `repo` | Spring Data JPA repositories (incl. `SELECT … FOR UPDATE` lock query) |
| `domain` | JPA entities: `Customer`, `AppUser`, `Account`, `Transaction` |
| `security` | JWT issue/parse/revoke, request filter, sign-in rate limits (`LoginThrottle`) |
| `config` | Security chain, CORS, bootstrap admin seeding |

## Data model
- `customers` 1—* `accounts` 1—* `transactions`; `app_users` links a login to a customer (or is an ADMIN).
- `transactions` is an append-only ledger. Every row stores `balance_after`, so statements never need recomputation.
- A transfer writes two ledger rows (`TRANSFER_OUT` + `TRANSFER_IN`) sharing one `reference`. A unique index on
  `(reference, txn_type)` keeps every ledger entry distinct.

## Who does what
- **Customers** sign up (or are onboarded by staff), open savings or current accounts, withdraw, transfer to any CoreBank
  account number, and read mini and full statements (date range, CSV export).
- **Staff (admin)** create customers and open accounts for them, record **cash deposits** paid in at a branch, freeze,
  unfreeze or close accounts, run the interest job, and read the reports and KPI overview.
- Deposits are staff-only on purpose: a customer-initiated "deposit" with no cash behind it would create money.

## Correctness guarantees
1. **No overdraft — enforced twice.** The service checks funds, and the DB has `CHECK (balance >= 0)` on accounts and on `balance_after`.
2. **Atomicity.** Each operation is one `@Transactional` unit: balance updates and ledger rows commit or roll back together.
3. **Concurrency.** Accounts are locked with `PESSIMISTIC_WRITE` (`SELECT … FOR UPDATE`) before reading the balance. Transfers lock both accounts in ascending-id order, so two opposite transfers can't deadlock. `@Version` adds optimistic-lock protection for any other write path. A test fires 20 concurrent ₹10 withdrawals at a ₹100 balance: exactly 10 succeed.
4. **Money type.** `NUMERIC(19,2)` / `BigDecimal` everywhere. Amounts with more than 2 decimal places are rejected.
5. **Account lifecycle.** ACTIVE ⇄ FROZEN → CLOSED. Frozen and closed accounts can't send or receive money. Closing requires a zero balance, and CLOSED is terminal.

## Interest job
- `InterestService.scheduledRun()` runs at `0 5 0 1 * *` (00:05 on the 1st) and credits the month that just ended.
- Formula: `balance × rate / 100 / 12`, rounded HALF_EVEN to 2 dp, applied to ACTIVE SAVINGS accounts (default rate 4% p.a.).
- **Idempotent.** The reference is `INT-yyyyMM-<accountId>`. The job skips accounts that already have it, and the unique
  ledger index rejects a second credit even when two runs overlap, so manual triggers
  (`POST /api/admin/interest/run?period=YYYY-MM`) never double-credit.
- Future months are refused, and an account is never paid for months before it was opened. Each manual run is logged with the admin's username.
- Each account is credited in its own transaction, so one failure doesn't block the others.
- Simplification: interest uses the balance at run time, not the average daily balance. That is the documented "simple monthly interest" scope.

## Security
- **Tokens.** `POST /api/auth/register|login` returns an HS512 JWT (secret from `JWT_SECRET`, 32+ bytes) with claims `uid`,
  `role`, `cid` and a unique `jti`. `POST /api/auth/logout` revokes the token on the server.
- **Access.** `/api/admin/**` requires ROLE_ADMIN. Other endpoints require any authenticated user, and controllers check that a customer owns the account they act on.
- **Passwords.** BCrypt; 12+ characters for new accounts. The admin login is seeded from `ADMIN_USER` / `ADMIN_PASSWORD`
  and its password always follows `ADMIN_PASSWORD`.
- **Brute force and probing.** 5 failed sign-ins per username or 20 per IP in 15 minutes give 429 until the window ends;
  unknown usernames take as long to reject as real ones; sign-ups are rate-limited per IP. A missing, frozen or closed
  recipient all get the same transfer error, after the sender's own checks.
- **Exports.** Statement CSV cells that a spreadsheet would run as formulas are prefixed with `'`.
- **Database.** docker compose binds Postgres to `127.0.0.1` only.

## Reporting SQL
Window-function queries live in `ReportService` and in `sql/reports.sql`:
running balance (`SUM() OVER (PARTITION BY … ORDER BY …)`), monthly interest with month totals (`SUM(SUM()) OVER`), and top-N by volume (`DENSE_RANK()`).
The admin **Overview** tab adds KPI totals (money held, customers, money in/out, interest this year, daily activity) from `GET /api/admin/reports/overview`.

## Ask CoreBank assistant (optional, `agent/`)
A read-only customer assistant built with CrewAI: five agents (account data, banking rules, policy research over a small
TF-IDF knowledge base, advisor, reviewer). Its tools call the bank API with the customer's own token, so ownership checks
apply, and the rules verdict (`agent/rules.py`, the same checks as the backend) is authoritative. It cannot move money.
Questions and the account data needed go to an external model provider (Groq or Ollama Cloud); notes on incoming
transfers are hidden from the model. Limits: one question at a time and 10 an hour per customer. Conversations are kept
90 days in an owner-only SQLite file.

## Testing
36 backend tests (JUnit 5 + Spring Boot Test, H2 in PostgreSQL mode, with the same Flyway migrations):
deposit, withdraw, overdraft rejection, exact-balance withdrawal, transfer legs, failed-transfer rollback, frozen and closed rules, DB-level CHECK, interest formula, idempotency and period rules, window-function vs. ledger consistency, statement opening/closing balances, concurrency, plus MockMvc tests for 401/403, ownership, staff-only deposits, staff onboarding, admin flows, sign-in limits, logout, secret handling and the /agent pass-through.
2 frontend tests (Karma + Jasmine) cover the CSV formula-injection guard. The agent has `assert`-based self-checks in `rules.py` and `history.py`.

## Possible extensions
Average-daily-balance interest, deposit limits and an audit table for staff actions, idempotency keys on POST endpoints,
shorter tokens with refresh tokens, a database-backed store for revoked tokens and sign-in limits (they are in memory today),
email verification at sign-up, pagination on admin lists, and Testcontainers-based Postgres tests.
