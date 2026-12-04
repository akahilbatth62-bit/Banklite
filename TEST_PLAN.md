# BankLite – Test Plan

| | |
|---|---|
| **Product** | BankLite: demo digital banking web app (simulated money) |
| **Version under test** | 1.0.0 (`main`) |
| **Document owner** | QA / Full-stack developer |
| **Related docs** | [TEST_CASES.md](TEST_CASES.md) (cases + traceability), [BUG_REPORTS.md](BUG_REPORTS.md) |

## 1. Objective

Give stakeholders evidence that BankLite moves money **correctly**, **safely** and **accessibly** before each release, and catch regressions on every commit through automation.

In practice that means four things:
- Balances are always right.
- Money is never created or lost.
- Customers can only see and touch their own accounts.
- The UI is usable by everyone, including keyboard and screen-reader users.

## 2. Scope

### In scope
| Area | Requirements covered |
|---|---|
| Authentication | Register, login, logout (token revocation), password rules, lockout after 5 failures, roles CUSTOMER/ADMIN |
| Accounts | Chequing + savings, balances, masked account numbers, account details |
| Money movement | Deposit, withdraw, transfer (own accounts / other customer by email), daily limit ($3,000 external), single-transaction max ($10,000), insufficient funds, 2-decimal amounts, idempotency, atomicity |
| History | Filters (date, type, amount), pagination, CSV export (incl. formula-injection safety) |
| Bill payments | Payees (Hydro One, Rogers, Enbridge…), pay now, one-time scheduled payment, cancel |
| Admin | Customer list, freeze/unfreeze accounts, audit log |
| Non-functional | Security (OWASP Top 10 basics), accessibility (WCAG 2.1 AA), performance smoke, cross-browser (Chrome, Firefox) |

### Out of scope
- Real payment networks (Interac, EFT), real money, KYC/AML.
- Mobile native apps.
- Load/stress beyond a smoke test.
- Penetration testing by a third party.
- Browser versions older than the current stable release.

## 3. Test strategy – the test pyramid

```
            ▲  fewer, slower, more realistic
           ╱ ╲      UI E2E          Selenium 4 + Cucumber + TestNG      39 scenarios × 2 browsers
          ╱───╲     Performance     k6 smoke                            login + transfer
         ╱─────╲    Integration     Testcontainers + real PostgreSQL    13 tests (concurrency, constraints)
        ╱───────╲   API             REST Assured + JSON Schema          53 tests
       ╱─────────╲  Component       Vitest + React Testing Library      42 tests (incl. axe-core)
      ╱───────────╲ Unit            JUnit 5 + Mockito                   131 tests
            ▼  many, fast, isolated
```

| Level | What it proves | Tooling | Runs |
|---|---|---|---|
| **Unit** | Business rules in isolation: limits, rounding (HALF_EVEN), insufficient funds, idempotency logic, lockout, interest, CSV escaping | JUnit 5, Mockito, AssertJ, a fixed `Clock` | Every push (seconds) |
| **Component (frontend)** | Forms validate, errors are announced, routes are guarded, pages have no axe violations | Vitest, React Testing Library, axe-core | Every push |
| **API** | HTTP contract: status codes, error codes (RFC 7807), JSON schemas, authz/IDOR, boundaries, headers | REST Assured, JSON Schema validator, Spring Boot on a random port with H2 | Every push |
| **Integration** | What mocks and H2 can't prove: row locks under real concurrency, deadlock freedom, DB constraints, Flyway on PostgreSQL, NUMERIC precision, time zones | Testcontainers (PostgreSQL 16) | Every push |
| **UI end-to-end** | Real user journeys through the browser, cross-browser, accessibility of rendered pages | Selenium 4, Cucumber (BDD), TestNG (parallel), Page Object Model, axe-core | Pull requests + nightly |
| **Performance smoke** | Login and transfer stay fast and error-free under light concurrent load | k6 with thresholds | Pull requests + nightly |
| **Exploratory** | The unknown unknowns (found BUG-003) | Time-boxed charters, Swagger UI, curl | Before each release |

**Why this shape:** most checks live where they are cheap, fast and precise (unit/API). Only behaviour that *needs* a browser or a real database is tested there, which keeps the slow suites small and stable.

### Design techniques used
| Technique | Example |
|---|---|
| **Boundary value analysis** | Amount 0.00 / 0.01 / 10,000.00 / 10,000.01; daily limit exactly $3,000.00 allowed, +$0.01 blocked; 5th vs 6th failed login |
| **Equivalence partitioning** | Valid / zero / negative / 3-decimal / non-numeric amounts; each password rule violated once |
| **Decision tables** | Transfer destination: own account vs email; same account; both/neither given; admin or self as recipient |
| **State transitions** | Account ACTIVE ↔ FROZEN; bill payment SCHEDULED → PAID / CANCELLED / FAILED; user unlocked → locked → unlocked after 15 min |
| **Negative & security testing** | Missing/tampered/revoked JWT, IDOR on other customers' accounts, malformed JSON, CSV formula injection |
| **Concurrency testing** | 20 parallel withdrawals, opposite-direction transfers, 10 double-submits with one idempotency key, 20 parallel wrong passwords |
| **Data-driven tests** | JUnit `@ParameterizedTest`, Cucumber `Scenario Outline`s |

## 4. Test environments

| Environment | Database | How | Used for |
|---|---|---|---|
| Local dev | H2 in-memory (PostgreSQL mode) | `mvnw spring-boot:run` / `java -jar` | Development, E2E, k6 |
| Test JVM | H2 in-memory per Spring context | `mvnw test` | Unit + API |
| Testcontainers | PostgreSQL 16 in Docker | `mvnw verify` | Integration |
| Docker Compose | PostgreSQL 16 | `docker compose up` | Production-like manual testing |
| CI | GitHub-hosted Ubuntu runners | `.github/workflows` | All automated suites |

**Test data**
- The app seeds 5 customers with ~3 months of transactions, plus an admin, from a fixed random seed, so the data is the same on every start.
- API and E2E tests create their *own* fresh customer per test, through the API, so tests are independent and can run in parallel.
- Times come from an injected `Clock` (America/Toronto), so date-sensitive logic is deterministic in unit tests.

## 5. Entry and exit criteria

**Entry:** the build compiles, the app starts, and the health endpoint reports `UP`.

**Exit (release)**
- 100% of automated tests pass on `main` (CI green, both browsers).
- JaCoCo line coverage ≥ 80% on the service layer (enforced, build fails otherwise).
- No open Critical/Major defects.
- Minor defects have a documented workaround or are accepted by the product owner.
- k6 thresholds met: p95 login < 800 ms, p95 transfer < 500 ms, error rate < 1%.
- No axe-core WCAG 2.1 A/AA violations on any page.

## 6. Defect management

- Defects are logged with steps, expected vs actual, environment, severity *and* priority, root cause and fix commit (see [BUG_REPORTS.md](BUG_REPORTS.md)).
- Every fixed defect gets a regression test that fails on the old code.
- Severity is set by QA (impact). Priority is agreed with the product owner (urgency).

## 7. Risks and mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Race conditions in money movement | Money created or lost | Pessimistic row locks in a fixed order + DB `CHECK (balance >= 0)` + concurrency ITs on real PostgreSQL |
| Double-submit / network retries | Duplicate transfers | Mandatory `Idempotency-Key` on transfers, unique DB index, IT with 10 parallel duplicates |
| H2 behaves differently from PostgreSQL | Passes tests, fails in prod | Integration suite runs on real PostgreSQL via Testcontainers |
| Flaky UI tests | Lost trust in CI | Explicit waits only (no `sleep`, implicit wait = 0), fresh data per scenario, API-based setup, screenshots on failure |
| Docker not available on a dev laptop | Integration tests can't run | ITs are skipped (not failed) without Docker; CI always runs them |
| Time-zone bugs around midnight | Wrong daily limit | All "today" logic uses the Toronto zone via an injected `Clock`; tested in TC-INT-08 |

## 8. Deliverables

- Automated suites in `backend/src/test`, `frontend/src/**/*.test.tsx`, `e2e-tests/`, `perf/k6/`.
- CI reports:
  - JUnit XML, JaCoCo HTML and coverage badge.
  - Combined Allure report (API + UI on Chrome and Firefox).
  - Cucumber HTML.
  - Failure screenshots.
  - k6 summary.
- [TEST_CASES.md](TEST_CASES.md) with a requirements traceability matrix.
- [BUG_REPORTS.md](BUG_REPORTS.md).
