# CoreBank — Architecture Note

## Overview
```
 Angular 18 SPA  ──(/api, JWT bearer)──▶  Spring Boot 3 REST API  ──JPA/JDBC──▶  PostgreSQL 16
 (dashboard, forms,                         controllers → services → repositories     (Flyway-managed schema,
  statement, admin)                         @Scheduled interest job                    CHECK constraints)
```
Three tiers, stateless API, single database. The Angular dev server proxies `/api` to `:8080`, so no CORS in development.

## Backend layers (`backend/src/main/java/com/bank`)
| Package | Responsibility |
|---|---|
| `web` | REST controllers, request validation, ownership checks (`AccessGuard`), uniform JSON errors |
| `service` | Business rules: onboarding, account lifecycle, money movement, interest, reports |
| `repo` | Spring Data JPA repositories (incl. `SELECT … FOR UPDATE` lock query) |
| `domain` | JPA entities: `Customer`, `AppUser`, `Account`, `Transaction` |
| `security` | JWT issue/parse and request filter |
| `config` | Security chain, CORS, bootstrap admin seeding |

## Data model
- `customers` 1—* `accounts` 1—* `transactions`; `app_users` links a login to a customer (or is an ADMIN).
- `transactions` is an append-only ledger. Every row stores `balance_after`, so statements never need recomputation.
- A transfer writes two ledger rows (`TRANSFER_OUT` + `TRANSFER_IN`) sharing one `reference`.

## Correctness guarantees
1. **No overdraft — enforced twice.** The service checks funds, and the DB has `CHECK (balance >= 0)` on accounts and on `balance_after`.
2. **Atomicity.** Each operation is one `@Transactional` unit: balance updates and ledger rows commit or roll back together.
3. **Concurrency.** Accounts are locked with `PESSIMISTIC_WRITE` (`SELECT … FOR UPDATE`) before reading the balance. Transfers lock both accounts in ascending-id order, so two opposite transfers can't deadlock. `@Version` adds optimistic-lock protection for any other write path. A test fires 20 concurrent ₹10 withdrawals at a ₹100 balance: exactly 10 succeed.
4. **Money type.** `NUMERIC(19,2)` / `BigDecimal` everywhere. Amounts with more than 2 decimal places are rejected.
5. **Account lifecycle.** ACTIVE ⇄ FROZEN → CLOSED. Frozen and closed accounts can't send or receive money. Closing requires a zero balance, and CLOSED is terminal.

## Interest job
- `InterestService.scheduledRun()` runs at `0 5 0 1 * *` (00:05 on the 1st) and credits the month that just ended.
- Formula: `balance × rate / 100 / 12`, rounded HALF_EVEN to 2 dp, applied to ACTIVE SAVINGS accounts (default rate 4% p.a.).
- **Idempotent.** The reference is `INT-yyyyMM-<accountId>`, and the job skips accounts that already have it, so re-runs and manual triggers (`POST /api/admin/interest/run?period=YYYY-MM`) never double-credit.
- Each account is credited in its own transaction, so one failure doesn't block the others.
- Simplification: interest uses the balance at run time, not the average daily balance. That is the documented "simple monthly interest" scope.

## Security
- `POST /api/auth/register|login` returns an HS256 JWT with claims `uid`, `role`, and `cid` (customer id).
- `/api/admin/**` requires ROLE_ADMIN. Other endpoints require any authenticated user, and controllers check that a customer owns the account they act on.
- Passwords are hashed with BCrypt. A bootstrap admin is created from `ADMIN_USER` / `ADMIN_PASSWORD` on first start.

## Reporting SQL
Window-function queries live in `ReportService` and in `sql/reports.sql`:
running balance (`SUM() OVER (PARTITION BY … ORDER BY …)`), monthly interest with month totals (`SUM(SUM()) OVER`), and top-N by volume (`DENSE_RANK()`).

## Testing
20 tests (JUnit 5 + Spring Boot Test, H2 in PostgreSQL mode, with the same Flyway migrations):
deposit, withdraw, overdraft rejection, exact-balance withdrawal, transfer legs, failed-transfer rollback, frozen and closed rules, DB-level CHECK, interest formula and idempotency, window-function vs. ledger consistency, statement opening/closing balances, concurrency, plus MockMvc tests for 401/403, ownership and admin flows.

## Possible extensions
Average-daily-balance interest, idempotency keys on POST endpoints, refresh tokens, pagination on admin lists, an audit table for admin actions, and Testcontainers-based Postgres tests.
