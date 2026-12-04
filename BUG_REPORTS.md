# BankLite – Bug Reports

Four real defects found while testing BankLite. Each one was reproduced, fixed in its own commit, and is now covered by an automated regression test. They are written in the format a QA team would use in Jira or Azure DevOps.

> **Severity vs. priority**
> - **Severity** is *technical impact*: how badly the system misbehaves (data loss, security hole, cosmetic).
> - **Priority** is *business urgency*: how soon it must be fixed, which depends on users, regulation, release dates and workarounds.
>
> They often differ. A typo in the bank's name on the login page is low severity but high priority. A crash in a hidden admin report nobody uses is high severity but low priority.

| ID | Title | Severity | Priority | Found by | Fix commit |
|---|---|---|---|---|---|
| [BUG-001](#bug-001) | Accessible names don't match visible labels (WCAG 2.5.3) | Minor | High | Selenium + axe-core E2E | `54d1ace` |
| [BUG-002](#bug-002) | Sign-out confirmation lost; next user sent to previous user's page | Major | High | Cucumber E2E scenario | `65f7c8e` |
| [BUG-003](#bug-003) | Idempotency key lets a withdrawal "replay" a deposit (no money moves, 201 returned) | Critical | Critical (P1) | Exploratory API testing | `caaa61c` |
| [BUG-004](#bug-004) | Account lockout bypassed with parallel login attempts | Critical | Critical (P1) | Testcontainers concurrency test | `0a65ed6` |

Severity scale: Critical › Major › Minor › Trivial. Priority scale: P1 Critical (fix now / block release) › High › Medium › Low.

---

<a id="bug-001"></a>
## BUG-001 – Accessible names don't match visible labels (WCAG 2.5.3 Label in Name)

| Field | Value |
|---|---|
| **Severity** | Minor: no data or money is affected, and sighted mouse users are not impacted |
| **Priority** | High: accessibility is a legal requirement for Canadian banks (AODA in Ontario, the Accessible Canada Act for federally regulated banks), and the fix is cheap |
| **Component** | Frontend – `Layout.tsx` (logo link), `DashboardPage.tsx` (account cards) |
| **Environment** | Chrome 158 headless, BankLite `main` @ `010e573` |
| **Found by** | `@a11y` Cucumber scenarios (axe-core 4.x injected through Selenium) |
| **Regression test** | `accessibility.feature` (every page), `frontend/src/test/accessibility.test.tsx` |

**Steps to reproduce**
1. Sign in as `aisha.khan@demo.banklite.ca` / `Demo123!`.
2. Run axe-core on the dashboard (or run `mvn -Pe2e -pl e2e-tests test -Dcucumber.filter.tags=@a11y`).

**Expected:** no WCAG 2.1 A/AA violations.
**Actual:** axe reports `label-content-name-mismatch`.
- The logo link shows the visible text "BankLite", but its accessible name is "BankLite home".
- Each account card shows "Everyday Chequing … $2,345.67", but its accessible name was replaced by a custom `aria-label`.

A speech-input user (Dragon, Voice Control) who says *"click Everyday Chequing"* cannot activate the card.

**Root cause:** `aria-label` was added "to be helpful", but `aria-label` *replaces* the visible text as the accessible name instead of adding to it.

**Fix:** removed the redundant `aria-label`s, so the accessible name now comes from the visible content. Rule of thumb: use `aria-label` only when there is no visible text.

---

<a id="bug-002"></a>
## BUG-002 – Sign-out confirmation lost; the next user is sent to the previous user's page

| Field | Value |
|---|---|
| **Severity** | Major: a privacy issue on shared computers (the URL of the previous user's account page is reused), plus a lost confirmation message |
| **Priority** | High: shared and family computers are common for banking customers, and "did I really sign out?" uncertainty generates support calls |
| **Component** | Frontend – `RequireAuth.tsx`, `AuthContext.tsx`, `Layout.tsx` |
| **Found by** | E2E scenario `authentication.feature › Customer signs out` (failed on its first run) |
| **Regression test** | `frontend/src/components/Layout.test.tsx` (failed on the old code, passes after the fix) + the E2E scenario |

**Steps to reproduce**
1. Sign in as customer A and open *Account details* for their chequing account (`/accounts/7`).
2. Click **Sign out**.
3. Observe the login page.
4. Sign in as customer B on the same browser tab.

**Expected:**
- Step 3 shows "You have been signed out."
- Step 4 lands on customer B's dashboard.

**Actual:**
- Step 3 shows no confirmation.
- Step 4 sends customer B to `/accounts/7`, customer A's page. The API correctly returns 404 because ownership is enforced server-side, so no data leaked, but the user sees an error page and learns which page the previous person was looking at.

**Root cause:** a race between two redirects.
1. Clearing the user in the auth context immediately re-rendered the `RequireAuth` route guard.
2. The guard redirected to `/login` with `state: { from: '/accounts/7' }` (meant for "session expired, come back here after login").
3. The `Layout`'s own `navigate('/login', { state: { loggedOut: true } })` ran too late and never took effect.

**Fix:**
- The auth context now exposes `justSignedOut`.
- After an explicit sign-out, the guard redirects to `/login` without remembering `from`, and the login page shows the confirmation.

---

<a id="bug-003"></a>
## BUG-003 – Idempotency key lets a withdrawal "replay" a deposit

| Field | Value |
|---|---|
| **Severity** | Critical: money-movement correctness. The client is told a withdrawal succeeded (201) when nothing happened, so ledgers on the client and server disagree |
| **Priority** | P1: incorrect financial responses block a release |
| **Component** | Backend – `IdempotencyService`, `TransactionController` |
| **Found by** | Exploratory API testing (session charter: "abuse the Idempotency-Key header") |
| **Regression test** | `MoneyMovementApiTest` **TC-TRF-09**, `IdempotencyServiceTest` |

**Steps to reproduce**
```http
POST /api/transactions/deposit
Idempotency-Key: abc-123
{"accountId": 1, "amount": 50.00}

POST /api/transactions/withdraw
Idempotency-Key: abc-123
{"accountId": 1, "amount": 50.00}
```

**Expected:** the second call is rejected with `422 IDEMPOTENCY_KEY_REUSED`, because the key was already used for a different request.

**Actual:**
- `201 Created` with header `Idempotent-Replayed: true`.
- The body is the *deposit's* stored response.
- The balance is unchanged: the withdrawal never happened.

**Root cause:** the request fingerprint was `SHA-256(JSON body)`. A deposit and a withdrawal can have byte-identical bodies, so they looked like a retry of the same request.

**Fix:**
- The fingerprint is now `SHA-256(operation + ":" + JSON body)`, with operation names `DEPOSIT`, `WITHDRAW` and `TRANSFER`.
- Reusing a key across operations returns 422.

**Lesson:** an idempotency key must identify *the operation and its parameters*, not just a payload.

---

<a id="bug-004"></a>
## BUG-004 – Account lockout bypassed with parallel login attempts

| Field | Value |
|---|---|
| **Severity** | Critical: defeats a security control (OWASP ASVS V2.2.1, brute-force protection) |
| **Priority** | P1: credential stuffing is the most common real-world attack on banking logins |
| **Component** | Backend – `AuthService` (now `LoginAttemptService`) |
| **Found by** | Writing the Testcontainers concurrency suite: "what else is read-modify-write?" |
| **Regression test** | `LoginLockoutConcurrencyIT` **TC-INT-12**, `AuthServiceTest` |

**Steps to reproduce**
1. Send 20 wrong-password `POST /api/auth/login` requests for the same email **in parallel** (for example from 20 threads, or with k6 at 20 VUs).
2. Send the correct password.

**Expected:**
- At most 5 attempts are evaluated, and the rest get `423 Locked`.
- The correct password is refused for 15 minutes.

**Actual:** `failed_login_attempts` ended at **1** (sometimes 2–3), the account was never locked, and the correct password worked immediately. An attacker could try unlimited passwords by sending them in parallel.

**Root cause:** a classic lost update.
- Each request did `read counter → +1 → save` in its own transaction, without a lock, so all 20 read `0` and wrote `1`.
- Unit tests with mocks could never catch this: it needs a real database and real threads.

**Fix:** a new `LoginAttemptService` records attempts as follows.
- It works in its own transaction (`REQUIRES_NEW`) and runs `SELECT … FOR UPDATE` on the user row, so attempts are serialized.
- Attempts made while the account is already locked are not counted.
- `ACCOUNT_LOCKED` is audited exactly once.

**Lesson:** "check then act" on shared state needs a lock, an atomic `UPDATE … SET n = n + 1`, or optimistic versioning. Only concurrency tests against the real database prove it.

---

### Investigated, not a bug

**Suspected:** `COALESCE(SUM(amount), 0)` in the daily-limit query might return an `Integer` on PostgreSQL and cause a `ClassCastException` for a customer's first external transfer.

**Result:**
- Hibernate infers `BigDecimal` from the `SUM` argument, so the query is fine on PostgreSQL.
- Closed as **Not a bug**. The investigation tests were kept as **TC-INT-10 / TC-INT-11** (commit `7f364e4`), because they guard a real risk.
