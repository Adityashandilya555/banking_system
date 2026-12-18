

https://github.com/user-attachments/assets/9d3898b0-1865-48d8-8fb1-e932d69e33bd

# CoreBank — Banking Account & Transaction System

A simplified core-banking app built with **Java 17 / Spring Boot 4 / Spring Data JPA**, **Angular 21 / TypeScript**, and **PostgreSQL 16**.

Customers can onboard, open savings or current accounts, withdraw and transfer (overdrafts are not allowed), and view mini or full statements. Admins can list customers and accounts, create customers and open accounts for them, record cash deposits, freeze, unfreeze or close accounts, run the monthly interest job, and view the SQL reports.

**Live demo: [corebank-7p3h.onrender.com](https://corebank-7p3h.onrender.com/)** (Render free plan: after 15 idle minutes the first visit takes about a minute while the server wakes up).
to login to the admin account to work with demo
<img width="328" height="184" alt="image" src="https://github.com/user-attachments/assets/baa7aae5-2512-4240-b215-d8c46d4f18cb" />

## Prerequisites
- JDK 17+ and Maven 3.9+ (or use your IDE)
- Node 20.19+ / 22.12+ / 24+ and npm (Angular 21)
- Docker (for PostgreSQL), or a local PostgreSQL with database `bankdb` and user `bank`

## Run it
```bash
# 0. Secrets: one git-ignored .env in the repo root, read by docker compose and the backend (no built-in defaults)
printf 'JWT_SECRET=%s\nADMIN_PASSWORD=%s\nDB_PASSWORD=%s\n' "$(openssl rand -base64 48)" "$(openssl rand -base64 18)" "$(openssl rand -hex 16)" > .env

# 1. Database (listens on 127.0.0.1 only)
docker compose up -d

# 2. Backend  → http://localhost:8080
cd backend
mvn spring-boot:run

# 3. Frontend → http://localhost:4200  (proxies /api to :8080)
cd frontend
npm install
npm start
```
Flyway creates the schema on the backend's first start. It also creates the admin login **admin** with the password
from `ADMIN_PASSWORD` in `.env`. The backend refuses to start without `JWT_SECRET` (32+ bytes), `ADMIN_PASSWORD`
(12+ characters) and `DB_PASSWORD`; in production set them as environment variables instead of using `.env`.
The admin's password always follows `ADMIN_PASSWORD`: to change it, edit `.env` and restart the backend.

Sign-in allows 5 wrong passwords per username and 20 per IP address in 15 minutes, then answers 429 until the
window ends. New passwords need 12 to 72 characters (BCrypt's limit is 72 bytes). **Log out** revokes the token on the server (`POST /api/auth/logout`).

Other environment variables: `DB_URL`, `DB_USER`, `ADMIN_USER`, `CORS_ORIGIN`.

## Deploy to Render
`render.yaml` sets up a free Postgres database, the bank (one Docker web service) and the assistant (`corebank-agent`,
a Python web service). The `Dockerfile` builds the Angular app into the Spring Boot jar, so the site and the API share
one address, and the bank passes `/agent` on to the assistant.
1. Render dashboard: **New > Blueprint**, connect this GitHub repository.
2. Enter an `ADMIN_PASSWORD` (12+ characters) and a `GROQ_API_KEY` when asked. `JWT_SECRET` is generated and the
   database is wired in.
3. **Apply**. The first build takes several minutes; then sign in as `admin` at the service's `onrender.com` address.
4. For the assistant: on **corebank > Environment** set `AGENT_URL` to the `corebank-agent` service's address, and on
   **corebank-agent > Environment** check that `BANK_API` is the bank's address.

Free plan limits: services sleep after 15 idle minutes (the next request takes about a minute), free databases
expire after 30 days, and the assistant's saved conversations and usage stats reset whenever it restarts or sleeps.

## Ask CoreBank assistant (optional)
A read-only customer assistant at **/assistant**, built like the CrewAI Crop Advisory project: five CrewAI agents
on `gpt-oss:120b` through the **Ollama Cloud API**, with facts coming from tools, not from the model.

| Agent | Tool | Source of truth |
|---|---|---|
| Account Data Analyst | `my_accounts`, `account_activity` | the bank API, called with the customer's own token |
| Banking Rules Specialist | `transfer_check`, `interest_projection` | `agent/rules.py`, the same checks as the backend (authoritative) |
| Banking Policy Researcher | `search_bank_kb` | `agent/knowledge_base/*.md`, TF-IDF retrieval, cited as KB03-1 etc. |
| Customer Advisor | none | writes the answer |
| Answer Quality Reviewer | none | checks it and returns a typed `Reply` (Pydantic) |

It cannot move money. Every tool call uses the customer's own token, so the backend's ownership checks apply.
Each customer's conversation is saved in `agent/history.db` (SQLite, git-ignored): the page reloads it, follow-ups use
the last 3 turns of the past hour as context, and **Clear conversation** deletes it. Only that customer can read it.
Turns older than 90 days are deleted automatically. Each customer can ask 10 questions an hour, one at a time, and
at most 5 questions run or wait at once. Questions and the account data needed to answer them go to the external
model provider (Ollama Cloud or Groq); the Assistant page says so.

```bash
cd agent
python3.13 -m venv .venv && .venv/bin/pip install -r requirements.txt
cp .env.example .env        # add OLLAMA_API_KEY (https://ollama.com/settings/keys); set BANK_API if the backend is not on 8080
.venv/bin/python rules.py   # self-check of the rules and the knowledge base
.venv/bin/uvicorn app:app --port 8095
```
To use Groq's free tier instead of Ollama Cloud, set `LLM_PROVIDER=groq` and `GROQ_API_KEY` in `agent/.env`
(same `gpt-oss-120b` model; its 8,000 tokens-a-minute limit makes answers slower).
The Angular dev server proxies `/agent` to port 8095. The key stays in `agent/.env`. It is never logged and never
sent to the browser. `GET /agent/health` says whether the provider accepts it (checked at most every 5 minutes). An answer takes about 25 s.

The admin console's **Overview** tab shows bank KPIs (`/api/admin/reports/overview`) and the assistant's usage
(`/agent/stats`): questions answered, typical answer time, tokens per answer and failures. Question text is never stored.

## Tests
```bash
cd backend && mvn test     # 36 tests, uses in-memory H2 in PostgreSQL mode — no DB needed
```

## Demo script (≈5 min)
1. **Register** two customers (e.g. *Asha* and *Ravi*) via "Open an account".
2. As Asha, **open** a Savings and a Current account. As **admin**, open the Accounts tab and **Deposit** ₹50,000 into Asha's Savings (cash paid in at a branch: customers can't credit their own accounts).
3. **Withdraw** ₹60,000 → the UI blocks it, and the API returns *Insufficient funds* (no overdraft).
4. **Transfer** ₹5,000 to Ravi's account number, then check the mini-statement and the full statement (date range, CSV export).
5. Log in as **admin**:
   - **Accounts** tab: freeze Ravi's account, then show that a transfer to it now fails. Click **Ledger** to see the window-function running balance next to the stored `balance_after`.
   - **Interest** tab: run it for the current month, run it again to show nothing is credited twice, then see the ₹ amount in Asha's savings. Future months, and months before an account was opened, are never paid.
   - **Reports** tab: top-N accounts by volume and the monthly interest report.
   - Try **Close** on an account with a balance (rejected), then on one with ₹0 (succeeds).

## API
| Method | Path | Who |
|---|---|---|
| POST | `/api/auth/register`, `/api/auth/login`, `/api/auth/logout` | public |
| GET | `/api/me`, `/api/accounts`, `/api/accounts/{id}` | customer |
| POST | `/api/accounts` `{type}` | customer |
| GET | `/api/accounts/{id}/mini-statement?limit=10` | owner/admin |
| GET | `/api/accounts/{id}/statement?from=YYYY-MM-DD&to=YYYY-MM-DD` | owner/admin |
| POST | `/api/transactions/withdraw` `{accountId, amount, description?}` | owner/admin |
| POST | `/api/transactions/transfer` `{fromAccountId, toAccountNumber, amount, description?}` | owner/admin |
| GET/POST | `/api/admin/customers`, `/api/admin/customers/{id}/accounts` | admin |
| GET | `/api/admin/accounts` | admin |
| POST | `/api/admin/deposits` `{accountId, amount, description?}` (cash paid in at a branch) | admin |
| PATCH | `/api/admin/accounts/{id}/freeze` · `/unfreeze` · `/close` | admin |
| POST | `/api/admin/interest/run?period=YYYY-MM` | admin |
| GET | `/api/admin/reports/running-balance/{accountId}` · `/monthly-interest?year=` · `/top-accounts?n=&days=` · `/overview?days=` | admin |
| POST | `/agent/ask` `{question}` (agent service; the answer is saved to the customer's history) | customer |
| GET/DELETE | `/agent/history` (agent service; the customer's own saved conversation) | customer |
| GET | `/agent/health` · `/agent/stats?days=` (agent service) | public · admin |

## Project layout
```
banking-system/
├── backend/              Spring Boot API (Flyway migration in src/main/resources/db/migration)
├── frontend/             Angular SPA (src/app/pages, src/app/core)
├── agent/                Ask CoreBank: CrewAI crew + FastAPI service (Ollama Cloud)
├── sql/reports.sql       Window-function reports, standalone
├── docs/ARCHITECTURE.md  Architecture note
└── docker-compose.yml    PostgreSQL
```
