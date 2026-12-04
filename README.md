# 🏦 BankLite

[![CI](https://github.com/akahilbatth62-bit/Banklite/actions/workflows/ci.yml/badge.svg)](https://github.com/akahilbatth62-bit/Banklite/actions/workflows/ci.yml)
[![E2E](https://github.com/akahilbatth62-bit/Banklite/actions/workflows/e2e.yml/badge.svg)](https://github.com/akahilbatth62-bit/Banklite/actions/workflows/e2e.yml)
[![Coverage](https://raw.githubusercontent.com/akahilbatth62-bit/Banklite/badges/jacoco.svg)](https://github.com/akahilbatth62-bit/Banklite/actions/workflows/ci.yml)
[![Branches](https://raw.githubusercontent.com/akahilbatth62-bit/Banklite/badges/branches.svg)](https://github.com/akahilbatth62-bit/Banklite/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3](https://img.shields.io/badge/Spring%20Boot-3.5-green)
![React 19](https://img.shields.io/badge/React-19%20%2B%20TypeScript-blue)

**BankLite is a full-stack digital banking demo, built to show professional QA and test automation.**
Customers can open chequing and savings accounts, move money, pay bills and export their history. Admins can freeze accounts and read the audit trail. Behind it sits a complete test pyramid: unit, API, integration on real PostgreSQL, cross-browser BDD UI tests, accessibility, performance, coverage gates, CI and a combined Allure report.

> ⚠️ **Demo only.** All money is simulated. BankLite is not connected to any payment network and must not be used with real personal or financial data.

---

## Contents
[Features](#features) · [Architecture](#architecture) · [Tech stack](#tech-stack) · [Run it on Windows](#run-it-on-windows) · [Demo logins](#demo-logins) · [API docs](#api-documentation) · [Testing](#testing) · [CI/CD](#cicd) · [Deploy](#deploy-to-render) · [Screenshots](#screenshots) · [Future improvements](#future-improvements)

**Docs:**
- [TEST_PLAN.md](TEST_PLAN.md)
- [TEST_CASES.md](TEST_CASES.md) (with a traceability matrix)
- [BUG_REPORTS.md](BUG_REPORTS.md) (4 real bugs found and fixed)
- [LEARNING.md](LEARNING.md) (Java/Spring for JS developers, plus 15 interview Q&As)

## Features

| Area | What you can do | Rules that are enforced (and tested) |
|---|---|---|
| **Auth** | Register, sign in, sign out | Strong passwords (8–64 characters, upper, lower, digit, symbol). **Lockout for 15 min after 5 failed attempts.** JWT with server-side revocation on logout. Roles CUSTOMER / ADMIN. The same message for an unknown email and a wrong password. |
| **Accounts** | Chequing + savings, balances, account details | Masked account numbers. Other customers' accounts return 404 (no IDOR). |
| **Move money** | Deposit, withdraw, transfer between own accounts or to another customer by email | Positive amounts only, max 2 decimals, max $10,000 per transaction. **Insufficient funds blocked.** **Daily limit of $3,000 to other customers** (Toronto day). `BigDecimal` money. **Atomic transfers** with row locks in deadlock-free order. **`Idempotency-Key`** prevents double-sends. |
| **History** | Filter by date, type and amount, paginated, **CSV export** | Newest first. CSV is protected against formula injection. |
| **Bills** | Payees (Hydro One, Rogers, Enbridge, …), pay now or **schedule a one-time future payment**, cancel | Can't pay from someone else's account or to someone else's payee. A nightly job pays due bills and marks unfunded ones FAILED. |
| **Admin** | Customer list, **freeze/unfreeze accounts**, **audit log** | Frozen accounts can't move money. Every login, lockout, money movement and admin action is audited. |
| **Seed data** | 5 customers with ~3 months of realistic transactions (payroll, rent, groceries, bills, interest) plus an admin | Deterministic: the same data on every start. |

## Architecture

```mermaid
flowchart LR
    subgraph Browser
        UI["React 19 + TypeScript SPA<br/>(Vite, React Router)"]
    end
    subgraph "Spring Boot 3 app (one jar / one container)"
        direction TB
        SEC["Spring Security<br/>JWT filter + role rules"]
        CTRL["REST controllers<br/>(@Valid DTOs, RFC 7807 errors)"]
        SVC["Services<br/>TransactionService · IdempotencyService<br/>AuthService · BillPaymentService · AdminService"]
        REPO["Spring Data JPA repositories<br/>(pessimistic locks)"]
        SCHED["@Scheduled jobs<br/>bill payments · token cleanup"]
        STATIC["Static React build<br/>+ SPA fallback"]
        SEC --> CTRL --> SVC --> REPO
        SCHED --> SVC
    end
    DB[("PostgreSQL 16<br/>(H2 in-memory for local/demo)<br/>schema by Flyway")]
    UI -- "HTTPS /api/** + Bearer JWT" --> SEC
    UI -. "GET /, /assets" .-> STATIC
    REPO --> DB
```

### Data model (ERD)

```mermaid
erDiagram
    USERS ||--o{ ACCOUNTS : owns
    USERS ||--o{ PAYEES : saves
    USERS ||--o{ BILL_PAYMENTS : schedules
    USERS ||--o{ IDEMPOTENCY_RECORDS : sends
    ACCOUNTS ||--o{ TRANSACTIONS : records
    ACCOUNTS ||--o{ BILL_PAYMENTS : "paid from"
    PAYEES ||--o{ BILL_PAYMENTS : "paid to"

    USERS {
        bigint id PK
        varchar email UK
        varchar password_hash "BCrypt"
        varchar role "CUSTOMER | ADMIN"
        int failed_login_attempts
        timestamptz locked_until
    }
    ACCOUNTS {
        bigint id PK
        varchar account_number UK
        varchar type "CHEQUING | SAVINGS"
        numeric balance "NUMERIC(19,2) CHECK >= 0"
        varchar status "ACTIVE | FROZEN"
        bigint owner_id FK
        bigint version
    }
    TRANSACTIONS {
        bigint id PK
        bigint account_id FK
        varchar type "DEPOSIT | WITHDRAWAL | TRANSFER_IN | TRANSFER_OUT | BILL_PAYMENT | INTEREST"
        numeric amount "CHECK > 0"
        numeric balance_after
        varchar reference_id "links both legs of a transfer"
        boolean external_transfer "counts toward daily limit"
        timestamptz created_at
    }
    PAYEES {
        bigint id PK
        bigint owner_id FK
        varchar name
        varchar category
        varchar payee_account_number
    }
    BILL_PAYMENTS {
        bigint id PK
        bigint payee_id FK
        bigint from_account_id FK
        numeric amount
        date scheduled_date
        varchar status "SCHEDULED | PAID | FAILED | CANCELLED"
    }
    IDEMPOTENCY_RECORDS {
        bigint id PK
        bigint user_id FK
        varchar idempotency_key "UNIQUE per user"
        varchar request_hash "SHA-256(operation + body)"
        text response_body
    }
    AUDIT_LOGS {
        bigint id PK
        varchar actor_email
        varchar action
        varchar details
        timestamptz created_at
    }
    REVOKED_TOKENS {
        varchar jti PK
        timestamptz expires_at
    }
```

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.5 (Web, Data JPA, Security, Validation, Actuator), jjwt, Flyway, springdoc-openapi (Swagger UI) |
| Database | PostgreSQL 16 (Docker/production), H2 in PostgreSQL mode (local and demo, zero install) |
| Frontend | React 19, TypeScript, Vite, React Router 7. Accessible and responsive, plain CSS |
| Unit / component | JUnit 5, Mockito, AssertJ · Vitest, React Testing Library, axe-core |
| API | REST Assured + JSON Schema validation, Allure |
| Integration | Testcontainers (PostgreSQL 16) |
| UI E2E | Selenium 4, Cucumber 7 (BDD), TestNG (parallel), Page Object Model, axe-core, Allure |
| Performance | k6 |
| Quality | JaCoCo (80% gate on services), Allure reports |
| Delivery | Docker (multi-stage, non-root), docker-compose, GitHub Actions, Render blueprint |

## Run it on Windows

You need **Java 21** in every option except Docker. Get it with `winget install EclipseAdoptium.Temurin.21.JDK`, then check with `java -version`. Maven is **not** required: the repo ships `mvnw.cmd`.

### Option 1 – Quickest: one command, no database to install (H2 in memory)

```powershell
git clone https://github.com/akahilbatth62-bit/Banklite.git
cd Banklite
.\mvnw.cmd -pl backend spring-boot:run
```
- API and Swagger: <http://localhost:8080/swagger-ui.html>
- Data is in memory and re-seeded on every start.

For the **UI**, open a second terminal. This needs **Node.js 20+**: `winget install OpenJS.NodeJS.LTS`.
```powershell
cd frontend
npm install
npm run dev
```
→ open <http://localhost:5173>. Vite forwards `/api` to port 8080.

### Option 2 – Single jar: what production runs (UI + API on one port)

```powershell
cd frontend
npm install
npm run build:backend          # builds React into backend/src/main/resources/static
cd ..
.\mvnw.cmd -pl backend package -DskipTests
java -jar backend\target\banklite.jar
```
→ <http://localhost:8080>

### Option 3 – Docker Desktop: the app + a real PostgreSQL

```powershell
docker compose up --build
```
→ <http://localhost:8080>. Data persists in the `banklite-data` volume; reset it with `docker compose down -v`.

### Configuration (environment variables)

| Variable | Default | Purpose |
|---|---|---|
| `PORT` | `8080` | HTTP port (Render sets this) |
| `JWT_SECRET` | dev-only value | **Set a long random value anywhere shared** |
| `SPRING_PROFILES_ACTIVE` | *(none = H2)* | `postgres` to use PostgreSQL |
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | – | PostgreSQL connection (or `DATABASE_URL=postgres://user:pass@host/db`) |
| `SEED_DEMO_DATA` | `true` | Seed demo customers when the database is empty |

## Demo logins

| Role | Email | Password |
|---|---|---|
| Admin | `admin@banklite.ca` | `Admin123!` |
| Customer | `aisha.khan@demo.banklite.ca` | `Demo123!` |
| Customer | `liam.tremblay@demo.banklite.ca` | `Demo123!` |
| Customer | `priya.patel@demo.banklite.ca` | `Demo123!` |
| Customer | `marc.gagnon@demo.banklite.ca` | `Demo123!` |
| Customer | `emily.chen@demo.banklite.ca` | `Demo123!` |

**Things to try:**
- Send money to `liam.tremblay@demo.banklite.ca`, then try to exceed the $3,000 daily limit.
- Enter a wrong password 5 times to trigger the lockout.
- As admin, freeze an account, then try to move money from it.

## API documentation

- Swagger UI: <http://localhost:8080/swagger-ui.html>. Click **Authorize** and paste the `token` from `POST /api/auth/login`.
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>
- Errors follow RFC 7807 (`application/problem+json`) with a stable `code`, for example `INSUFFICIENT_FUNDS`, `DAILY_LIMIT_EXCEEDED`, `ACCOUNT_LOCKED` or `IDEMPOTENCY_KEY_REUSED`.

```bash
curl -X POST localhost:8080/api/transactions/transfer \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -H "Idempotency-Key: 7d0e7c1a-2f7b-4a51-9d0f-2c1f9b7e0a11" \
  -d '{"fromAccountId":1,"toEmail":"liam.tremblay@demo.banklite.ca","amount":25.00,"description":"Pizza"}'
```

## Testing

### Test strategy at a glance

```
               ▲  Selenium + Cucumber (Chrome & Firefox)   39 scenarios     PRs + nightly
              ╱ ╲ k6 smoke (login + transfer)              thresholds       PRs + nightly
             ╱   ╲ Testcontainers + PostgreSQL             13 tests         every push
            ╱     ╲ REST Assured + JSON Schema             53 tests         every push
           ╱       ╲ Vitest + RTL + axe-core               42 tests         every push
          ╱_________╲ JUnit 5 + Mockito                    131 tests        every push
```

- Every rule is tested at the lowest level that can prove it.
- Concurrency and database behaviour are proven on **real PostgreSQL**.
- The browser suite covers only real user journeys, cross-browser behaviour and accessibility.
- Test names carry IDs (for example `TC-TRF-06`) that trace back to requirements in [TEST_CASES.md](TEST_CASES.md).

**Highlights:**
- 20 parallel withdrawals never overdraw.
- Opposite-direction transfers don't deadlock.
- 10 double-submits move money once.
- The daily limit is tested at exactly $3,000.00 and at +$0.01.
- 20 parallel wrong passwords still lock the account.
- No WCAG 2.1 AA violations on any page.

### How to run each test type

Run from the repository root (on macOS/Linux use `./mvnw` instead of `.\mvnw.cmd`).

| What | Command | Needs |
|---|---|---|
| Unit tests | `.\mvnw.cmd -pl backend test -Dgroups=unit` | Java |
| API tests (REST Assured) | `.\mvnw.cmd -pl backend test -Dgroups=api` | Java |
| Everything backend + coverage gate | `.\mvnw.cmd verify` | Java (+ Docker for integration) |
| Integration only | `.\mvnw.cmd -pl backend verify -Dgroups=none -Djacoco.skip=true` | Docker Desktop |
| Frontend tests | `cd frontend; npm test` | Node |
| UI E2E (Chrome, headless) | Start the app (Option 2), then `.\mvnw.cmd -Pe2e -pl e2e-tests test` | Chrome |
| UI E2E (Firefox, visible) | `.\mvnw.cmd -Pe2e -pl e2e-tests test -Dbrowser=firefox -Dheadless=false` | Firefox |
| UI subset by tag | `... test "-Dcucumber.filter.tags=@smoke"` | |
| Performance smoke | `k6 run perf/k6/smoke.js` (install: `winget install k6`) or `docker run --rm -i grafana/k6 run - <perf/k6/smoke.js` | k6 or Docker |

**Reports:**
- Coverage: `backend/target/site/jacoco/index.html`
- Allure: `allure serve backend/target/allure-results` (or `e2e-tests/target/allure-results`). Install with `npm i -g allure-commandline`.
- Cucumber: `e2e-tests/target/cucumber-report.html`
- Failure screenshots: `e2e-tests/target/screenshots/`

> **No Docker?** Integration tests are marked `@Testcontainers(disabledWithoutDocker = true)`, so they are **skipped, not failed**, and everything else still runs. Note that the 80% coverage gate is computed over unit + API tests too, so it still passes. CI always runs the integration suite on real PostgreSQL, so nothing is lost. If you want them locally, install Docker Desktop (WSL 2 backend) and re-run `.\mvnw.cmd verify`.

### What the UI suite demonstrates
- **Page Object Model:** `e2e-tests/src/test/java/ca/banklite/e2e/pages`.
- **Explicit waits only:** implicit wait is 0 and there are no sleeps.
- **Fresh data per scenario:** a new customer is created through the API, so scenarios are independent and run **in parallel** (TestNG, `-Dthreads=4`).
- **Data-driven `Scenario Outline`s.**
- **Screenshots on failure:** attached to Allure and saved to disk.
- **axe-core** accessibility scans in the real browser.

## CI/CD

| Workflow | Trigger | What runs |
|---|---|---|
| [`ci.yml`](.github/workflows/ci.yml) | Every push and PR | Backend build, unit, API and integration tests (Testcontainers) with the **JaCoCo quality gate (≥ 80% services)** · frontend type check, Vitest and build · Docker image build · coverage badge (on `main`) |
| [`e2e.yml`](.github/workflows/e2e.yml) | Pull requests, **nightly**, manual | Builds the jar → **Selenium/Cucumber on Chrome and Firefox** (matrix, headless) · REST Assured suite · **k6 smoke** with thresholds · **combined Allure report (API + UI)** |

**Artifacts:**
- `allure-report`
- `allure-results-*`
- `screenshots-<browser>` (on failure)
- `cucumber-report-<browser>`
- `backend-test-reports` (JUnit + JaCoCo)
- `k6-summary`

## Deploy to Render

The repo includes a [`render.yaml`](render.yaml) blueprint. In Render, choose **New → Blueprint** and pick this repository.
- It builds the `Dockerfile` and generates a random `JWT_SECRET`.
- It runs on H2 with demo data re-seeded on each start, which is ideal for a free portfolio demo.
- For persistence, uncomment the PostgreSQL block. `DATABASE_URL` is converted to JDBC automatically.

## Screenshots

> _Add screenshots here after running the app locally:_
>
> | Dashboard | Move money | Transaction history | Admin console |
> |---|---|---|---|
> | `docs/screenshots/dashboard.png` | `docs/screenshots/move-money.png` | `docs/screenshots/history.png` | `docs/screenshots/admin.png` |

## Project structure

```
Banklite/
├── backend/            Spring Boot API (src/main/java/ca/banklite: config, domain, repository, security, service, web, seed)
│   └── src/test/       unit/ (JUnit+Mockito) · api/ (REST Assured) · integration/ (*IT, Testcontainers)
├── frontend/           React + TypeScript (Vite); *.test.tsx next to components
├── e2e-tests/          Selenium + Cucumber + TestNG (features/, steps/, pages/)
├── perf/k6/            k6 smoke test
├── .github/workflows/  CI pipelines
├── Dockerfile · docker-compose.yml · render.yaml
└── TEST_PLAN.md · TEST_CASES.md · BUG_REPORTS.md · LEARNING.md
```

## Future improvements

- **Auth hardening:** refresh tokens in `HttpOnly`, `SameSite` cookies instead of `sessionStorage`; MFA (TOTP); password reset by email.
- **Idempotency record expiry** (for example 24 h) and a rate limiter (bucket4j) on login and transfers.
- **Recurring bill payments** and e-Transfer-style requests with recipient acceptance.
- **Mutation testing** (PIT) to measure assertion quality, not just coverage.
- **Contract testing** (Pact) between the React client and the API.
- **Visual regression** (Percy/Playwright snapshots) and a mobile-viewport UI suite.
- **OWASP ZAP** baseline scan in CI and dependency scanning (Dependabot / OWASP Dependency-Check).
- Allure history published to GitHub Pages for trend graphs across nightly runs.
- Observability: structured JSON logs, Micrometer metrics, OpenTelemetry tracing.

---

Built as a portfolio project for a junior Full-Stack Developer / Quality Engineer role. Feedback welcome!
