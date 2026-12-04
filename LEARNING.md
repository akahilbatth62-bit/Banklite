# LEARNING.md – BankLite for a JavaScript developer

This guide explains how BankLite works, written for someone who knows **JavaScript/Node** better than **Java/Spring**. Each idea is mapped to something you already know, then linked to the real code in this repo.

---

## 1. Java/Spring vs Node/Express – the mental map

| You know (Node) | In BankLite (Java/Spring) | Notes |
|---|---|---|
| `package.json` | `pom.xml` (Maven) | Declares dependencies and build steps. `spring-boot-starter-parent` pins compatible versions, like a lockfile for a whole ecosystem. |
| `npm install` / `npx` | `mvnw` (Maven wrapper) | `mvnw` downloads the right Maven version, so nothing needs installing except Java. |
| `node_modules/` | `~/.m2/repository/` | Shared cache, not per project. |
| `npm test` | `mvnw test` / `mvnw verify` | `test` = unit + API; `verify` adds integration tests and the coverage gate. |
| Express app + `app.listen()` | `BankliteApplication.main()` | Spring Boot starts an embedded Tomcat web server inside the jar. |
| `app.get('/api/accounts', handler)` | `@GetMapping("/api/accounts")` on a method in a `@RestController` | Annotations (`@...`) are like decorators. |
| Middleware (`app.use(auth)`) | Servlet filters: `JwtAuthenticationFilter`, `SecurityConfig` | The Spring Security filter chain runs before your controller. |
| `req.body` + Joi/Zod validation | `@Valid @RequestBody TransferRequest` + annotations like `@DecimalMin` | Validation errors become a 400 response automatically (`GlobalExceptionHandler`). |
| Error-handling middleware `(err, req, res, next)` | `@RestControllerAdvice GlobalExceptionHandler` | Maps exceptions to HTTP responses in one place. |
| TypeScript `interface` / plain object | Java `record` (`MoneyDtos.TransferRequest`) | An immutable data class with a constructor, getters, `equals` and `toString` for free. |
| `require`/`import` a module and call it | **Dependency injection**: declare what you need in the constructor; Spring passes it in | No `new TransactionService(...)` anywhere. Spring builds the object graph at startup. Tests pass in mocks instead. |
| Prisma / Sequelize / TypeORM | Spring Data JPA + Hibernate | An entity class maps to a table; a repository interface gets methods generated from their names. |
| Knex/Prisma migrations | Flyway (`db/migration/V1__init_schema.sql`) | Versioned SQL scripts run at startup, in order, exactly once. |
| `.env` + `process.env.PORT` | `application.yml` with `${PORT:8080}` | The value after `:` is the default. Env vars override everything. |
| Jest | JUnit 5 (+ Mockito for mocks, AssertJ for `expect`-style assertions) | `@Test` ≈ `it()`, `@BeforeEach` ≈ `beforeEach()`, `@ParameterizedTest` ≈ `it.each()`. |
| Supertest | REST Assured | `given().body(..).when().post(..).then().statusCode(201)`. |
| Single thread + event loop | **Many threads**, one per request | This is the big difference. Two requests really do run at the same time, which is why locking and transactions matter so much (§4). |

### A request's journey

```
HTTP POST /api/transactions/transfer
  → JwtAuthenticationFilter     reads "Authorization: Bearer <jwt>", sets the current user
  → SecurityConfig rules        is the user allowed to call this URL? (CUSTOMER role)
  → TransactionController       @Valid checks the JSON body, reads the Idempotency-Key header
  → IdempotencyService          seen this key before? return the stored answer
  → TransactionService          business rules, inside ONE database transaction
  → AccountRepository           SELECT ... FOR UPDATE, then UPDATE via JPA
  ← TransferResponse            record → JSON (Jackson does what JSON.stringify does)
  ← GlobalExceptionHandler      if anything threw: turn it into a clean 4xx JSON error
```

## 2. Controllers → services → repositories → JPA

**Controller** (`web/TransactionController.java`): HTTP only. Parse, validate, call a service, return. There are no business rules here, which keeps rules testable without HTTP.

**Service** (`service/TransactionService.java`): business rules: limits, ownership, balances, audit. It is marked `@Transactional` (see §4). This is where most unit tests point.

**Repository** (`repository/AccountRepository.java`): data access. It is an *interface*; Spring writes the implementation:
```java
interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);   // SQL generated from the method name!
}
```
`JpaRepository` gives you `findById`, `save`, `findAll(pageable)` and more for free.

**Entity** (`domain/Account.java`): a class mapped to a table with `@Entity`, `@Column` and so on. Hibernate (the JPA implementation) tracks changes: inside a transaction, `account.debit(amount)` alone is enough, and Hibernate issues the `UPDATE` on commit. This is called *dirty checking*; no `save()` call is needed.

**Why keep rules in the entity too?** `Account.debit()` refuses to go below zero, and the database has `CHECK (balance >= 0)`. That is defence in depth: even a bug in a service can't create a negative balance.

## 3. JWT (JSON Web Token)

A JWT is three base64url parts: `header.payload.signature`.
- The payload holds *claims*: `sub` (user id), `role`, `exp` (expiry), `jti` (unique token id).
- The server signs it with a secret (HMAC-SHA). Anyone can *read* a JWT, but nobody can *change* it without the secret, or the signature check fails (tested in TC-SEC-02).

Flow in BankLite:
1. `POST /api/auth/login`: `AuthService` checks the BCrypt hash and `JwtService` issues a token (60 min).
2. The React app stores it in `sessionStorage`, which is cleared when the tab closes, and sends `Authorization: Bearer <token>` on every call.
3. `JwtAuthenticationFilter` verifies the signature and expiry on every request. The server keeps no session ("stateless").
4. **Logout problem:** a stateless token stays valid until it expires. BankLite solves this with a small deny-list: logout stores the token's `jti` in `revoked_tokens`, the filter rejects revoked ids, and `RevokedTokenCleanup` purges expired entries every hour.

**Why sessionStorage and not localStorage?** It is cleared when the tab closes, which reduces the risk on shared computers. An `HttpOnly` cookie would be even better against XSS (see Future improvements in the README).

## 4. BigDecimal and transactions – the two things that make it a *bank*

### BigDecimal: why not `number`/`double`?
```js
0.1 + 0.2   // 0.30000000000000004  (JavaScript)
```
Binary floating point can't represent most decimal fractions exactly. Over millions of transactions, those tiny errors add up and break the books. Java's `BigDecimal` stores exact decimal values:
```java
new BigDecimal("0.10").add(new BigDecimal("0.20"))   // 0.30 exactly
```
Rules used in BankLite (`service/Money.java`):
- **Always construct from a String**, never from a double: `new BigDecimal(0.1)` is already wrong.
- **Scale 2** (cents) everywhere, stored as `NUMERIC(19,2)` in the database.
- **Compare with `compareTo`**, not `equals`: `2.0` and `2.00` are *not* `equals()`.
- **Rounding = `HALF_EVEN`** ("banker's rounding"). 0.125 rounds to 0.12 and 0.135 rounds to 0.14. Rounding .5 to the nearest even digit avoids a systematic upward bias when you round millions of values (used for interest in `InterestCalculator`).
- In JSON, amounts travel as numbers with 2 decimals. The frontend never does money maths beyond display (`Intl.NumberFormat('en-CA', {style:'currency', currency:'CAD'})`).

### Transactions: all or nothing
`@Transactional` on a service method means Spring runs `BEGIN` before it and `COMMIT` after it, or `ROLLBACK` if an exception escapes. A transfer debits one account and credits another. If the credit fails, the debit is undone, so money can't vanish (TC-INT-04).

### Concurrency: the part Node developers rarely face
Two transfers from the same account at the same moment, on two threads:
```
T1: read balance 100   T2: read balance 100
T1: 100 - 80 = 20      T2: 100 - 80 = 20      → both succeed; 160 left an account that had 100!
```
Fixes used in BankLite:
- **Pessimistic lock:** `findByIdForUpdate` runs `SELECT … FOR UPDATE`. The second transaction *waits* until the first commits, then sees the new balance (TC-INT-01: 20 parallel withdrawals, exactly 10 succeed).
- **Lock ordering:** always lock the lower account id first, so A→B and B→A can't deadlock (TC-INT-02).
- **Lock the user row** before checking the daily limit, so two transfers can't both pass a $3,000 check (`enforceDailyLimit`).
- **Idempotency key:** a mobile app on a bad connection retries a transfer, and the server must not send the money twice. The client sends a unique `Idempotency-Key`; the first response is stored, and repeats get the stored response with `Idempotent-Replayed: true`. A unique DB index catches two retries arriving at the same instant (TC-INT-03).
- **Propagation:**
  - `REQUIRES_NEW` starts a separate transaction. It is used for the failed-login counter and audit entries that must survive a rollback (BUG-004).
  - `MANDATORY` means "must be called inside an existing transaction". It is used so the idempotency record commits together with the transfer, or not at all.

## 5. The testing pyramid and every tool used here

```
          E2E (Selenium/Cucumber)      few, slow, realistic
        Integration (Testcontainers)
      API (REST Assured)
    Component (Vitest + RTL)
  Unit (JUnit 5 + Mockito)             many, fast, precise
```
The idea: test each rule at the *lowest* level that can prove it. A daily-limit boundary is a unit test that runs in milliseconds, not a 10-second browser test. Use the slow levels only for what needs them: real threads plus a real database (locks), or a real browser (rendering, accessibility, user journeys).

| Tool | What it is (JS equivalent) | Where |
|---|---|---|
| **JUnit 5** | Test runner (Jest) | `backend/src/test/java/.../unit` |
| **Mockito** | Mocks (`jest.fn()`, `jest.mock`) | `when(repo.findById(1L)).thenReturn(Optional.of(acc))` |
| **AssertJ** | Fluent assertions (`expect(x).toBe(y)`) | `assertThat(balance).isEqualByComparingTo("20.00")` |
| **Spring Boot Test** | Starts the real app in the test JVM | `@SpringBootTest(webEnvironment = RANDOM_PORT)` in `ApiTestBase` |
| **REST Assured** | Supertest | `api/*ApiTest.java`, including JSON Schema validation (`matchesJsonSchemaInClasspath`) |
| **H2** | In-memory database (like SQLite `:memory:`) | Fast API tests; the app's default for laptops |
| **Testcontainers** | Starts a real PostgreSQL in Docker from the test | `integration/*IT.java`; skipped if Docker isn't available |
| **JaCoCo** | Code coverage (Istanbul/c8) | `mvnw verify` fails if service coverage < 80% |
| **Vitest + React Testing Library** | Same as Jest + RTL in a Vite project | `frontend/src/**/*.test.tsx` – query by role/label, like a user |
| **axe-core** | Automated accessibility rules (WCAG) | Vitest (`accessibility.test.tsx`) and in the real browser via Selenium |
| **Selenium 4** | Browser automation (like Playwright/Cypress, WebDriver standard) | `e2e-tests/` |
| **Page Object Model** | One class per page that hides locators | `e2e-tests/.../pages/*Page.java` – tests read like `loginPage.signIn(email, pw)` |
| **Explicit waits** | `await expect(locator).toBeVisible()` | `WebDriverWait` + `ExpectedConditions`; never `Thread.sleep`, implicit wait = 0 |
| **Cucumber** | BDD: Gherkin `Given/When/Then` in plain English | `features/*.feature` + step definitions in `steps/` |
| **TestNG** | Another runner; here it runs Cucumber scenarios **in parallel** | `RunCucumberTest` with `@DataProvider(parallel = true)` |
| **Allure** | Pretty HTML test report with steps, attachments, history | Results from API + UI combined in CI |
| **k6** | Load testing in JavaScript | `perf/k6/smoke.js` – thresholds fail CI if p95 is too slow |
| **GitHub Actions** | CI | `ci.yml` (every push), `e2e.yml` (PRs + nightly) |

## 6. Severity vs priority

- **Severity** = *how bad is the impact?* Set by QA from technical facts: crash, data loss, security, cosmetic.
- **Priority** = *how soon must we fix it?* Set with the product owner from business facts: number of users, regulation, deadlines, workarounds.

| Example | Severity | Priority |
|---|---|---|
| Transfers can move money twice | Critical | P1 – stop the release |
| Bank name misspelled on the login page | Trivial | High – brand and trust |
| Rare crash in an admin export used once a year | Major | Low |
| Screen-reader users can't activate account cards (BUG-001) | Minor (functionally) | High – legal (AODA/ACA) |

See [BUG_REPORTS.md](BUG_REPORTS.md) for four real examples from this project.

## 7. Interview questions (with answers)

**1. What's the difference between `@Controller`, `@Service` and `@Repository`?**
All three register a class as a Spring bean for dependency injection; the name documents the layer. `@RestController` also turns return values into JSON. `@Repository` also translates database exceptions into Spring's `DataAccessException` hierarchy. Business logic belongs in services so it can be tested without HTTP or a database.

**2. Why use `BigDecimal` for money instead of `double`?**
`double` is binary floating point and can't represent 0.1 exactly, so rounding errors accumulate. `BigDecimal` is exact decimal arithmetic with explicit scale and rounding mode. Construct it from strings, compare with `compareTo`, and store it as `NUMERIC(19,2)`.

**3. What does `@Transactional` do, and when does it NOT work?**
It wraps the method in a DB transaction via a Spring proxy: commit on success, rollback on a runtime exception. It does **not** apply when the method is called from inside the same class (self-invocation bypasses the proxy), on private methods, or for checked exceptions by default.

**4. How do you prevent two concurrent transfers from overdrawing an account?**
Lock the account row (`SELECT … FOR UPDATE`, i.e. a pessimistic lock) or use optimistic locking with a `@Version` column and retries. Add a DB `CHECK (balance >= 0)` as a safety net. Prove it with a concurrency test against the real database, not mocks. BankLite runs 20 parallel withdrawals in TC-INT-01.

**5. What is idempotency and why does a payments API need it?**
An operation is idempotent if repeating it has the same effect as doing it once. Networks fail after the server commits but before the client hears back, so clients retry. An `Idempotency-Key` lets the server recognise the retry and return the original result instead of moving the money again.

**6. How does JWT authentication work? What are its weaknesses?**
The server signs claims with a secret, and the client sends the token on each request, so the server is stateless. Weaknesses: tokens can't be revoked without extra state (BankLite uses a deny-list), they can be stolen through XSS if stored in JS-readable storage, and they must be short-lived. Never put secrets in the payload, because it is only encoded, not encrypted.

**7. Explain the test pyramid. Where would you test a daily transfer limit?**
Many fast unit tests, fewer API/integration tests, few E2E tests. Test the limit's boundaries ($3,000.00 allowed, $3,000.01 blocked) in unit tests, check its HTTP contract in an API test, and verify the time-zone boundary against the real DB in an integration test. A single E2E happy path is enough in the UI.

**8. What is boundary value analysis? Give an example from this project.**
Test at the edges of each valid range, because off-by-one bugs live there. Examples: amounts 0.00 / 0.01 / 10,000.00 / 10,000.01, the daily limit exactly at $3,000.00 and one cent over, and the 5th vs 6th wrong password.

**9. How do you make Selenium tests reliable (not flaky)?**
- Use explicit waits for conditions, with no sleeps and implicit wait set to 0.
- Use stable locators: ids, labels, roles, `data-testid`.
- Create fresh test data per test through the API.
- Keep tests independent so they can run in parallel.
- Use the Page Object Model so locator changes are made in one place.
- Take a screenshot on failure.
- Retry nothing silently: fix the root cause instead.

**10. What is the Page Object Model?**
A design pattern where each page or component is a class exposing user-level actions (`transfer(from, to, amount)`) and hiding locators. Tests become readable, and a UI change touches one class instead of fifty tests.

**11. Severity vs priority – give an example where they differ.**
A logo typo is low severity but high priority (brand). A crash in a rarely used admin report is high severity but low priority. Severity is impact; priority is urgency, decided with the business.

**12. Why Testcontainers instead of H2 for integration tests?**
H2 only *imitates* PostgreSQL. Locking behaviour, constraint errors, SQL dialects, time-zone handling and numeric types can differ. Testcontainers runs the real database version in Docker, so a passing test means it works in production. BUG-004 could only be reproduced this way.

**13. How would you test an API for security issues?**
- Missing, expired or tampered tokens give 401.
- Wrong role gives 403.
- IDOR: another user's resource ids give 404/403.
- Malformed input gives 400, never 500, and leaks no stack traces.
- Rate limiting and lockout.
- Security headers.
- Injection: SQL, and CSV formula injection.
- Sensitive data in responses or logs (password hashes, full account numbers).

**14. What does code coverage tell you and what doesn't it?**
It shows which lines ran during tests, so it reveals *untested* code. It doesn't prove the tests *assert* anything meaningful: 100% coverage with weak assertions is possible. Use it as a floor (a quality gate at 80% on services), alongside mutation testing or review of assertions.

**15. Walk me through what happens in CI when you push.**
- `ci.yml` builds the backend.
- It runs unit + API tests (H2), then integration tests on PostgreSQL via Testcontainers.
- JaCoCo merges coverage and enforces the gate.
- Then it type-checks, tests and builds the frontend, and builds the Docker image.
- On PRs and nightly, `e2e.yml` builds the jar, runs Selenium/Cucumber on Chrome and Firefox in parallel, runs REST Assured and a k6 smoke test, and publishes a combined Allure report. Failure screenshots are uploaded as artifacts.
- Any red step blocks the merge.
