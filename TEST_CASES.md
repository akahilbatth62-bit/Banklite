# BankLite – Test Cases & Traceability

Every automated test is named after its test-case ID (for example `@DisplayName("TC-TRF-06 …")`), so a failing test in CI points straight back to a row in this document, and from there to a requirement.

**Levels:**
- **U**: unit (JUnit 5 + Mockito)
- **C**: frontend component (Vitest + RTL)
- **A**: API (REST Assured)
- **I**: integration (Testcontainers + PostgreSQL)
- **E**: UI end-to-end (Selenium + Cucumber)
- **P**: performance (k6)

**Types:**
- **Pos**: positive
- **Neg**: negative
- **Bnd**: boundary
- **Sec**: security
- **Con**: concurrency
- **A11y**: accessibility

## 1. Requirements

| Req ID | Requirement |
|---|---|
| REQ-AUTH-01 | A customer can register with email, name and a password; email is unique (case-insensitive) |
| REQ-AUTH-02 | Passwords: 8–64 characters with an uppercase letter, a lowercase letter, a digit and a special character |
| REQ-AUTH-03 | Login returns a JWT; wrong credentials give one generic message (no user enumeration) |
| REQ-AUTH-04 | 5 consecutive failed logins lock sign-in for 15 minutes |
| REQ-AUTH-05 | Logout revokes the token server-side |
| REQ-AUTH-06 | Roles CUSTOMER and ADMIN; admin endpoints and screens are admin-only |
| REQ-ACC-01 | Each customer has a chequing and a savings account with a balance; numbers are masked |
| REQ-ACC-02 | A customer can only see their own accounts (others return 404) |
| REQ-TXN-01 | Deposit and withdraw simulated money |
| REQ-TXN-02 | Amounts must be positive, at most 2 decimals and at most $10,000.00 per transaction |
| REQ-TXN-03 | Insufficient funds are blocked; balance can never go negative |
| REQ-TRF-01 | Transfer between own accounts |
| REQ-TRF-02 | Transfer to another customer by email |
| REQ-TRF-03 | Daily limit of $3,000.00 for transfers to other customers (Toronto calendar day) |
| REQ-TRF-04 | Transfers are atomic (both sides or nothing) |
| REQ-TRF-05 | Transfers require an Idempotency-Key; repeats never move money twice |
| REQ-HIS-01 | History with filters (date, type, amount) and pagination, newest first |
| REQ-HIS-02 | CSV export of the filtered history |
| REQ-BILL-01 | Manage payees (suggested billers Hydro One, Rogers, Enbridge) |
| REQ-BILL-02 | Pay a bill now or schedule a one-time future payment; cancel a scheduled payment |
| REQ-ADM-01 | Admin views customers and their accounts |
| REQ-ADM-02 | Admin freezes/unfreezes accounts; frozen accounts can't move money |
| REQ-ADM-03 | Admin views the audit log (logins, lockouts, money movement, admin actions) |
| REQ-NFR-SEC | OWASP basics: authn on every endpoint, IDOR protection, security headers, no 500s on bad input |
| REQ-NFR-A11Y | WCAG 2.1 AA on every page |
| REQ-NFR-PERF | p95 login < 800 ms, p95 transfer < 500 ms, < 1% errors under smoke load |
| REQ-NFR-DATA | Money stored as `NUMERIC(19,2)` / `BigDecimal`, banker's rounding, schema managed by Flyway |

## 2. Test cases

### Authentication & security

| ID | Title | Level | Type | Req |
|---|---|---|---|---|
| TC-AUTH-01 | Register returns 201 and the user without any password data | A, E | Pos | REQ-AUTH-01 |
| TC-AUTH-02 | Duplicate email returns 409 `EMAIL_IN_USE` (case-insensitive) | A | Neg | REQ-AUTH-01 |
| TC-AUTH-03 | Each weak-password rule rejected (data-driven) | U, A, C, E | Neg/Bnd | REQ-AUTH-02 |
| TC-AUTH-04 | Invalid email and blank names rejected with field errors | A, C | Neg | REQ-AUTH-01 |
| TC-AUTH-05 | Valid login returns a JWT | U, A, E | Pos | REQ-AUTH-03 |
| TC-AUTH-06 | Wrong password and unknown email give the same 401 message | U, A, E | Neg/Sec | REQ-AUTH-03 |
| TC-AUTH-07 | Five failed logins lock the account (423), even for the right password | U, A, E | Bnd/Sec | REQ-AUTH-04 |
| TC-AUTH-08 | A successful login resets the failure counter | U, A | Pos | REQ-AUTH-04 |
| TC-AUTH-09 | Logout revokes the token | U, A, E | Sec | REQ-AUTH-05 |
| TC-SEC-01 | Protected endpoints require a token | A | Sec | REQ-NFR-SEC |
| TC-SEC-02 | Tampered or garbage tokens are rejected | U, A | Sec | REQ-NFR-SEC |
| TC-SEC-03 | Malformed JSON body returns 400, not 500 | A | Neg | REQ-NFR-SEC |
| TC-SEC-04 | Security headers present (CSP, X-Frame-Options, nosniff…) | A | Sec | REQ-NFR-SEC |
| TC-SEC-05 | Cannot move money out of another customer's account (IDOR) | A | Sec | REQ-ACC-02 |
| TC-SEC-06 | Another customer's account, history and export return 404 | A | Sec | REQ-ACC-02 |
| TC-ADM-01 | Customers get 403 on every admin endpoint; customer can't open admin console | A, C, E | Sec | REQ-AUTH-06 |
| TC-INT-12 | 20 parallel wrong passwords: ≤ 5 evaluated, user ends up locked (**BUG-004**) | I | Con/Sec | REQ-AUTH-04 |
| TC-INT-13 | Expired revoked tokens are purged, unexpired ones kept | I | Pos | REQ-AUTH-05 |

### Accounts & history

| ID | Title | Level | Type | Req |
|---|---|---|---|---|
| TC-ACC-01 | List my accounts matches the JSON schema (masked numbers) | A, E | Pos | REQ-ACC-01 |
| TC-ACC-02 | Seeded customer has ~3 months of paginated history, newest first | A, E | Pos | REQ-HIS-01 |
| TC-HIS-01 | Filter by type, amount range and date range | U, A, E | Pos | REQ-HIS-01 |
| TC-HIS-02 | Invalid filters (from > to, min > max, page size > 100) return 400 | U, A | Neg/Bnd | REQ-HIS-01 |
| TC-HIS-03 | CSV export: headers, columns, attachment filename | U, A | Pos | REQ-HIS-02 |
| TC-HIS-04 | CSV cells starting with `= + - @` are neutralised (formula injection) | U | Sec | REQ-HIS-02 |
| TC-HIS-05 | Empty date range shows an empty state | E | Bnd | REQ-HIS-01 |

### Deposits, withdrawals & transfers

| ID | Title | Level | Type | Req |
|---|---|---|---|---|
| TC-TXN-01 | Deposit and withdraw update the balance exactly | U, A, E | Pos | REQ-TXN-01 |
| TC-TXN-02 | Amount 0, negative, 3 decimals, > 10,000 → 400 (data-driven) | U, A, C, E | Neg/Bnd | REQ-TXN-02 |
| TC-TXN-03 | Smallest (0.01) and largest (10,000.00) amounts accepted | A | Bnd | REQ-TXN-02 |
| TC-TXN-04 | Amount as a string or missing fields is a validation error | A | Neg | REQ-TXN-02 |
| TC-TXN-05 | Withdrawing more than the balance → 422 `INSUFFICIENT_FUNDS` | U, A, E | Neg | REQ-TXN-03 |
| TC-TXN-06 | Banker's rounding (HALF_EVEN) for interest; 2-decimal scale | U | Bnd | REQ-NFR-DATA |
| TC-TRF-01 | Transfer between own accounts | U, A, E, P | Pos | REQ-TRF-01 |
| TC-TRF-02 | Transfer to another customer by email (case-insensitive) | U, A, E | Pos | REQ-TRF-02 |
| TC-TRF-03 | Same Idempotency-Key twice = one transfer, same response, replay header | U, A | Pos | REQ-TRF-05 |
| TC-TRF-04 | Reusing a key for a different request → 422 | U, A | Neg | REQ-TRF-05 |
| TC-TRF-05 | Missing or malformed Idempotency-Key → 400 | A | Neg | REQ-TRF-05 |
| TC-TRF-06 | Daily limit: exactly $3,000.00 allowed, one more cent blocked | U, A | Bnd | REQ-TRF-03 |
| TC-TRF-07 | Single external transfer over the limit is blocked | U, A | Neg | REQ-TRF-03 |
| TC-TRF-08 | Invalid destinations: same account, both/neither, unknown email, admin, self | U, A | Neg | REQ-TRF-01/02 |
| TC-TRF-09 | Key used for a deposit can't be replayed as a withdrawal (**BUG-003**) | U, A | Neg/Sec | REQ-TRF-05 |
| TC-TRF-10 | Transfer larger than balance blocked in the UI with a clear message | E | Neg | REQ-TXN-03 |
| TC-INT-01 | 20 parallel $10 withdrawals from $100: exactly 10 succeed, never negative | I | Con | REQ-TXN-03 |
| TC-INT-02 | Opposite-direction transfers in parallel don't deadlock and conserve money | I | Con | REQ-TRF-04 |
| TC-INT-03 | 10 identical double-submits with one key move money exactly once | I | Con | REQ-TRF-05 |
| TC-INT-04 | A failing transfer rolls back completely (atomicity) | I | Neg | REQ-TRF-04 |
| TC-INT-06 | The database rejects a negative balance (CHECK constraint) | I | Neg | REQ-TXN-03 |
| TC-INT-08 | Daily-limit sum and date filters use Toronto day boundaries | I | Bnd | REQ-TRF-03 |
| TC-INT-09 | Unique index stops a duplicate idempotency key | I | Con | REQ-TRF-05 |
| TC-INT-10 | Daily-limit sum is a BigDecimal zero for a new customer | I | Bnd | REQ-TRF-03 |
| TC-INT-11 | First-ever external transfer works on PostgreSQL | I | Pos | REQ-TRF-02 |
| TC-PERF-01 | k6: 5 VUs × 30 s login + transfer within thresholds | P | Perf | REQ-NFR-PERF |

### Bill payments

| ID | Title | Level | Type | Req |
|---|---|---|---|---|
| TC-BILL-01 | Suggested billers include Hydro One, Rogers and Enbridge | U, A | Pos | REQ-BILL-01 |
| TC-BILL-02 | Add payee; duplicate and invalid payee account numbers rejected | U, A, E | Pos/Neg | REQ-BILL-01 |
| TC-BILL-03 | Payment dated today is paid immediately and appears in history | U, A, E | Pos | REQ-BILL-02 |
| TC-BILL-04 | Future payment is scheduled (no money moves) and can be cancelled once | U, A, E | Pos/Neg | REQ-BILL-02 |
| TC-BILL-05 | Past date, insufficient funds and someone else's payee rejected | U, A | Neg/Sec | REQ-BILL-02 |
| TC-BILL-06 | Unused payee can be deleted | U, A | Pos | REQ-BILL-01 |
| TC-BILL-07 | Nightly job pays due payments and marks unfunded ones FAILED | U | Neg | REQ-BILL-02 |

### Administration

| ID | Title | Level | Type | Req |
|---|---|---|---|---|
| TC-ADM-02 | Admin lists all customers with accounts | U, A | Pos | REQ-ADM-01 |
| TC-ADM-03 | Frozen account blocks money movement; unfreeze restores it; both audited | U, A, E | Pos/Neg | REQ-ADM-02 |
| TC-ADM-04 | Audit log records logins and transfers, newest first, paginated | A, E | Pos | REQ-ADM-03 |
| TC-ADM-05 | Freezing an unknown account → 404 | U, A | Neg | REQ-ADM-02 |

### Data & platform

| ID | Title | Level | Type | Req |
|---|---|---|---|---|
| TC-INT-05 | Flyway migrations apply on PostgreSQL; Hibernate validates the schema | I | Pos | REQ-NFR-DATA |
| TC-INT-07 | Money round-trips through NUMERIC(19,2) without precision loss | I | Bnd | REQ-NFR-DATA |
| TC-CFG-01 | Render/Heroku `postgres://` DATABASE_URL converted to JDBC | U | Pos | REQ-NFR-DATA |

### Accessibility

| ID | Title | Level | Type | Req |
|---|---|---|---|---|
| TC-A11Y-01 | Login, register and 404 pages have no axe WCAG 2.1 A/AA violations | C, E | A11y | REQ-NFR-A11Y |
| TC-A11Y-02 | Dashboard, account details, move money, bills have no violations (**BUG-001**) | C, E | A11y | REQ-NFR-A11Y |
| TC-A11Y-03 | Admin console has no violations | E | A11y | REQ-NFR-A11Y |
| TC-A11Y-04 | Invalid fields are flagged (`aria-invalid`) and errors announced (`role=alert`) | C | A11y | REQ-NFR-A11Y |
| TC-UI-01 | Sign-out shows a confirmation and forgets the previous page (**BUG-002**) | C, E | Sec | REQ-AUTH-05 |

## 3. UI end-to-end scenarios (Cucumber)

Feature files live in `e2e-tests/src/test/resources/features/`. Tags let any subset run on its own (`-Dcucumber.filter.tags="@smoke"`).

| Feature (tag) | Scenarios | Covers |
|---|---|---|
| `authentication.feature` (@auth) | Valid sign-in (@smoke) · invalid credentials (Outline) · lockout after 5 (@security) · sign out · customer blocked from admin (@security) | TC-AUTH-05/06/07, TC-UI-01, TC-ADM-01 |
| `registration.feature` (@registration) | Register → sign in → two empty accounts (@smoke) · password rules (Outline) | TC-AUTH-01/03 |
| `money-movement.feature` (@money) | Own-account transfer (@smoke) · send by email · over-balance blocked · invalid amounts (Outline) · deposit & withdraw | TC-TRF-01/02/10, TC-TXN-01/02 |
| `history.feature` (@history) | Pagination newest first (@smoke) · filter by type (Outline) · amount range · empty date range | TC-ACC-02, TC-HIS-01/05 |
| `bill-payments.feature` (@bills) | Add payee + pay today · schedule a future payment | TC-BILL-02/03/04 |
| `admin.feature` (@admin) | Freeze and unfreeze a customer's account (@smoke @security) | TC-ADM-03/04 |
| `accessibility.feature` (@a11y) | Public pages (Outline) · customer pages (Outline) · account details · admin console | TC-A11Y-01/02/03 |

**Total:** 39 scenario executions per browser, run on Chrome and Firefox.

## 4. Traceability matrix

| Requirement | Unit | Component | API | Integration | E2E | Perf | Status |
|---|---|---|---|---|---|---|---|
| REQ-AUTH-01 | – | ✔ | TC-AUTH-01/02/04 | – | ✔ | – | ✅ Covered |
| REQ-AUTH-02 | StrongPasswordValidatorTest | ✔ | TC-AUTH-03 | – | ✔ | – | ✅ Covered |
| REQ-AUTH-03 | AuthServiceTest, JwtServiceTest | ✔ | TC-AUTH-05/06 | – | ✔ | ✔ | ✅ Covered |
| REQ-AUTH-04 | AuthServiceTest | – | TC-AUTH-07/08 | TC-INT-12 | ✔ | – | ✅ Covered |
| REQ-AUTH-05 | AuthServiceTest | ✔ | TC-AUTH-09 | TC-INT-13 | ✔ | – | ✅ Covered |
| REQ-AUTH-06 | – | ✔ (RequireAuth) | TC-ADM-01 | – | ✔ | – | ✅ Covered |
| REQ-ACC-01 | AccountTest | ✔ | TC-ACC-01 | – | ✔ | – | ✅ Covered |
| REQ-ACC-02 | TransactionServiceTest | – | TC-SEC-05/06 | – | – | – | ✅ Covered |
| REQ-TXN-01 | TransactionServiceTest | – | TC-TXN-01 | – | ✔ | – | ✅ Covered |
| REQ-TXN-02 | MoneyTest | ✔ | TC-TXN-02/03/04 | – | ✔ | – | ✅ Covered |
| REQ-TXN-03 | AccountTest, TransactionServiceTest | – | TC-TXN-05 | TC-INT-01/06 | ✔ | – | ✅ Covered |
| REQ-TRF-01 | TransactionServiceTest | ✔ | TC-TRF-01/08 | – | ✔ | ✔ | ✅ Covered |
| REQ-TRF-02 | TransactionServiceTest | – | TC-TRF-02/08 | TC-INT-11 | ✔ | – | ✅ Covered |
| REQ-TRF-03 | TransactionServiceTest | – | TC-TRF-06/07 | TC-INT-08/10 | – | – | ✅ Covered |
| REQ-TRF-04 | – | – | – | TC-INT-02/04 | – | – | ✅ Covered |
| REQ-TRF-05 | IdempotencyServiceTest | – | TC-TRF-03/04/05/09 | TC-INT-03/09 | – | ✔ | ✅ Covered |
| REQ-HIS-01 | TransactionQueryServiceTest | ✔ | TC-ACC-02, TC-HIS-01/02 | TC-INT-08 | ✔ | – | ✅ Covered |
| REQ-HIS-02 | CsvUtilsTest, TransactionQueryServiceTest | – | TC-HIS-03 | – | – | – | ✅ Covered |
| REQ-BILL-01 | AdminAndPayeeServiceTest | – | TC-BILL-01/02/06 | – | ✔ | – | ✅ Covered |
| REQ-BILL-02 | BillPaymentServiceTest | – | TC-BILL-03/04/05 | – | ✔ | – | ✅ Covered |
| REQ-ADM-01 | AdminAndPayeeServiceTest | – | TC-ADM-02 | – | – | – | ✅ Covered |
| REQ-ADM-02 | AdminAndPayeeServiceTest | – | TC-ADM-03/05 | – | ✔ | – | ✅ Covered |
| REQ-ADM-03 | – | – | TC-ADM-04 | – | ✔ | – | ✅ Covered |
| REQ-NFR-SEC | JwtServiceTest, CsvUtilsTest | – | TC-SEC-01…06 | – | ✔ | – | ✅ Covered |
| REQ-NFR-A11Y | – | accessibility.test.tsx | – | – | @a11y | – | ✅ Covered |
| REQ-NFR-PERF | – | – | – | – | – | smoke.js | ✅ Covered |
| REQ-NFR-DATA | MoneyTest, InterestCalculatorTest | – | – | TC-INT-05/07 | – | – | ✅ Covered |

**Known gaps:** no E2E check of CSV download content (the API covers it), and no test of the multi-day expiry of the idempotency record (not implemented: records are kept). See the README's *Future improvements*.
