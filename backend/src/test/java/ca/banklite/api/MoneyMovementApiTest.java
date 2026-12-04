package ca.banklite.api;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;

@Epic("BankLite API")
@Feature("Deposits, withdrawals and transfers")
class MoneyMovementApiTest extends ApiTestBase {

    private Map<String, Object> transfer(Long from, Long toAccount, String toEmail, Object amount) {
        Map<String, Object> body = new HashMap<>();
        body.put("fromAccountId", from);
        body.put("toAccountId", toAccount);
        body.put("toEmail", toEmail);
        body.put("amount", amount);
        return body;
    }

    @Test
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("TC-TXN-01 Deposit and withdraw update the balance exactly")
    void depositAndWithdraw() {
        Customer c = newCustomer();
        as(c.token()).body(Map.of("accountId", c.chequingId(), "amount", 100.10))
                .post("/api/transactions/deposit")
                .then().statusCode(201).body("type", equalTo("DEPOSIT")).body("balanceAfter", equalTo(100.10f));
        as(c.token()).body(Map.of("accountId", c.chequingId(), "amount", 0.20, "description", "Coffee"))
                .post("/api/transactions/withdraw")
                .then().statusCode(201).body("description", equalTo("Coffee"));
        assertThat(balanceOf(c, c.chequingId())).isEqualByComparingTo("99.90");
    }

    @ParameterizedTest(name = "TC-TXN-02 amount {0} -> 400 {1}")
    @CsvSource({"0, VALIDATION_FAILED", "-10, VALIDATION_FAILED", "0.001, VALIDATION_FAILED",
            "10.999, VALIDATION_FAILED", "10000.01, INVALID_AMOUNT"})
    void invalidAmountsRejected(String amount, String code) {
        Customer c = newCustomer();
        as(c.token()).body(Map.of("accountId", c.chequingId(), "amount", new BigDecimal(amount)))
                .post("/api/transactions/deposit")
                .then().statusCode(400).body(problemSchema()).body("code", equalTo(code));
        assertThat(balanceOf(c, c.chequingId())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("TC-TXN-03 Boundary: smallest (0.01) and largest (10000.00) amounts are accepted")
    void boundaryAmountsAccepted() {
        Customer c = newCustomer();
        deposit(c, c.chequingId(), "0.01");
        deposit(c, c.chequingId(), "10000.00");
        assertThat(balanceOf(c, c.chequingId())).isEqualByComparingTo("10000.01");
    }

    @Test
    @DisplayName("TC-TXN-04 Amount as a string or missing fields is a validation error")
    void wrongTypes() {
        Customer c = newCustomer();
        as(c.token()).body(Map.of("accountId", c.chequingId(), "amount", "ten dollars"))
                .post("/api/transactions/deposit").then().statusCode(400);
        as(c.token()).body(Map.of("amount", 10)).post("/api/transactions/deposit")
                .then().statusCode(400).body("errors.field", hasItem("accountId"));
    }

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("TC-TXN-05 Withdrawing more than the balance returns 422 INSUFFICIENT_FUNDS")
    void insufficientFunds() {
        Customer c = newCustomerWithBalance("50.00");
        as(c.token()).body(Map.of("accountId", c.chequingId(), "amount", 50.01))
                .post("/api/transactions/withdraw")
                .then().statusCode(422).body(problemSchema()).body("code", equalTo("INSUFFICIENT_FUNDS"));
        assertThat(balanceOf(c, c.chequingId())).isEqualByComparingTo("50.00");
    }

    @Test
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("TC-TRF-01 Transfer between own accounts")
    void ownTransfer() {
        Customer c = newCustomerWithBalance("500.00");
        as(c.token()).header("Idempotency-Key", newKey())
                .body(transfer(c.chequingId(), c.savingsId(), null, 125.75))
                .post("/api/transactions/transfer")
                .then().statusCode(201)
                .body(matchesJsonSchemaInClasspath("schemas/transfer.json"))
                .body("external", equalTo(false))
                .body("fromBalanceAfter", equalTo(374.25f));
        assertThat(balanceOf(c, c.savingsId())).isEqualByComparingTo("125.75");
    }

    @Test
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("TC-TRF-02 Transfer to another customer by email (case-insensitive)")
    void transferByEmail() {
        Customer sender = newCustomerWithBalance("300.00");
        Customer recipient = newCustomer();
        as(sender.token()).header("Idempotency-Key", newKey())
                .body(transfer(sender.chequingId(), null, recipient.email().toUpperCase(), 40))
                .post("/api/transactions/transfer")
                .then().statusCode(201).body("external", equalTo(true)).body("recipientName", equalTo("Api Tester"));
        assertThat(balanceOf(recipient, recipient.chequingId())).isEqualByComparingTo("40.00");

        // both sides see the transfer, linked by the same reference id
        String outRef = as(sender.token()).queryParam("type", "TRANSFER_OUT")
                .get("/api/accounts/{id}/transactions", sender.chequingId()).then().extract().path("content[0].referenceId");
        String inRef = as(recipient.token()).queryParam("type", "TRANSFER_IN")
                .get("/api/accounts/{id}/transactions", recipient.chequingId()).then().extract().path("content[0].referenceId");
        assertThat(outRef).isEqualTo(inRef);
    }

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("TC-TRF-03 Same Idempotency-Key twice = one transfer, same response, replay header")
    void idempotentReplay() {
        Customer c = newCustomerWithBalance("100.00");
        String key = newKey();
        var body = transfer(c.chequingId(), c.savingsId(), null, 30);
        String first = as(c.token()).header("Idempotency-Key", key).body(body).post("/api/transactions/transfer")
                .then().statusCode(201).header("Idempotent-Replayed", "false").extract().path("referenceId");
        String second = as(c.token()).header("Idempotency-Key", key).body(body).post("/api/transactions/transfer")
                .then().statusCode(201).header("Idempotent-Replayed", "true").extract().path("referenceId");

        assertThat(second).isEqualTo(first);
        assertThat(balanceOf(c, c.chequingId())).isEqualByComparingTo("70.00"); // debited once only
    }

    @Test
    @DisplayName("TC-TRF-04 Reusing a key for a different request returns 422")
    void keyReuseWithDifferentBody() {
        Customer c = newCustomerWithBalance("100.00");
        String key = newKey();
        as(c.token()).header("Idempotency-Key", key).body(transfer(c.chequingId(), c.savingsId(), null, 10))
                .post("/api/transactions/transfer").then().statusCode(201);
        as(c.token()).header("Idempotency-Key", key).body(transfer(c.chequingId(), c.savingsId(), null, 99))
                .post("/api/transactions/transfer").then().statusCode(422).body("code", equalTo("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("TC-TRF-09 A key used for a deposit cannot be replayed as a withdrawal (BUG-003 regression)")
    void keyIsScopedToTheOperation() {
        Customer c = newCustomerWithBalance("100.00");
        String key = newKey();
        var body = Map.of("accountId", c.chequingId(), "amount", 40);
        as(c.token()).header("Idempotency-Key", key).body(body).post("/api/transactions/deposit")
                .then().statusCode(201).body("type", equalTo("DEPOSIT"));
        // identical JSON body, same key, DIFFERENT operation: must not be treated as a retry
        as(c.token()).header("Idempotency-Key", key).body(body).post("/api/transactions/withdraw")
                .then().statusCode(422).body("code", equalTo("IDEMPOTENCY_KEY_REUSED"));
        assertThat(balanceOf(c, c.chequingId())).isEqualByComparingTo("140.00");
    }

    @Test
    @DisplayName("TC-TRF-05 Missing or malformed Idempotency-Key returns 400")
    void idempotencyKeyRequired() {
        Customer c = newCustomerWithBalance("100.00");
        as(c.token()).body(transfer(c.chequingId(), c.savingsId(), null, 10))
                .post("/api/transactions/transfer").then().statusCode(400).body(problemSchema());
        as(c.token()).header("Idempotency-Key", "bad key!").body(transfer(c.chequingId(), c.savingsId(), null, 10))
                .post("/api/transactions/transfer").then().statusCode(400);
    }

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("TC-TRF-06 Daily limit: exactly $3,000.00 allowed, one more cent blocked")
    void dailyLimitBoundary() {
        Customer sender = newCustomerWithBalance("5000.00");
        Customer recipient = newCustomer();
        as(sender.token()).header("Idempotency-Key", newKey())
                .body(transfer(sender.chequingId(), null, recipient.email(), new BigDecimal("3000.00")))
                .post("/api/transactions/transfer").then().statusCode(201);
        as(sender.token()).get("/api/accounts/limits").then().body("remainingDailyExternalTransfer", equalTo(0.0f));

        as(sender.token()).header("Idempotency-Key", newKey())
                .body(transfer(sender.chequingId(), null, recipient.email(), new BigDecimal("0.01")))
                .post("/api/transactions/transfer").then().statusCode(422).body("code", equalTo("DAILY_LIMIT_EXCEEDED"));

        // own-account transfers are not limited
        as(sender.token()).header("Idempotency-Key", newKey())
                .body(transfer(sender.chequingId(), sender.savingsId(), null, new BigDecimal("1500.00")))
                .post("/api/transactions/transfer").then().statusCode(201);
    }

    @Test
    @DisplayName("TC-TRF-07 Single external transfer over the limit is blocked")
    void overLimitInOneGo() {
        Customer sender = newCustomerWithBalance("5000.00");
        Customer recipient = newCustomer();
        as(sender.token()).header("Idempotency-Key", newKey())
                .body(transfer(sender.chequingId(), null, recipient.email(), new BigDecimal("3000.01")))
                .post("/api/transactions/transfer").then().statusCode(422)
                .body("detail", containsString("Remaining today: $3000.00"));
    }

    @Test
    @DisplayName("TC-TRF-08 Invalid destinations: same account, both/neither target, unknown email, admin, own email")
    void invalidDestinations() {
        Customer c = newCustomerWithBalance("100.00");
        as(c.token()).header("Idempotency-Key", newKey()).body(transfer(c.chequingId(), c.chequingId(), null, 1))
                .post("/api/transactions/transfer").then().statusCode(422).body("code", equalTo("BUSINESS_RULE"));
        as(c.token()).header("Idempotency-Key", newKey()).body(transfer(c.chequingId(), c.savingsId(), "x@y.ca", 1))
                .post("/api/transactions/transfer").then().statusCode(400);
        as(c.token()).header("Idempotency-Key", newKey()).body(transfer(c.chequingId(), null, null, 1))
                .post("/api/transactions/transfer").then().statusCode(400);
        as(c.token()).header("Idempotency-Key", newKey()).body(transfer(c.chequingId(), null, "nobody@nowhere.ca", 1))
                .post("/api/transactions/transfer").then().statusCode(404);
        as(c.token()).header("Idempotency-Key", newKey()).body(transfer(c.chequingId(), null, ADMIN_EMAIL, 1))
                .post("/api/transactions/transfer").then().statusCode(404);
        as(c.token()).header("Idempotency-Key", newKey()).body(transfer(c.chequingId(), null, c.email(), 1))
                .post("/api/transactions/transfer").then().statusCode(422);
        assertThat(balanceOf(c, c.chequingId())).isEqualByComparingTo("100.00");
    }

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("TC-SEC-05 Cannot move money out of another customer's account (IDOR)")
    void cannotUseSomeoneElsesAccount() {
        Customer victim = newCustomerWithBalance("1000.00");
        Customer attacker = newCustomer();
        as(attacker.token()).header("Idempotency-Key", newKey())
                .body(transfer(victim.chequingId(), attacker.chequingId(), null, 500))
                .post("/api/transactions/transfer").then().statusCode(404);
        as(attacker.token()).body(Map.of("accountId", victim.chequingId(), "amount", 10))
                .post("/api/transactions/withdraw").then().statusCode(404);
        assertThat(balanceOf(victim, victim.chequingId())).isEqualByComparingTo("1000.00");
    }
}
