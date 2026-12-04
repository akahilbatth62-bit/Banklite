package ca.banklite.api;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;

@Epic("BankLite API")
@Feature("Payees and bill payments")
class BillPaymentApiTest extends ApiTestBase {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("America/Toronto"));

    private Number addPayee(Customer c, String name) {
        return as(c.token()).body(Map.of("name", name, "category", "Utilities", "payeeAccountNumber", "1234567890"))
                .post("/api/payees").then().statusCode(201).body("name", equalTo(name)).extract().path("id");
    }

    private Map<String, Object> payment(Number payeeId, Long accountId, Object amount, LocalDate date) {
        return Map.of("payeeId", payeeId, "fromAccountId", accountId, "amount", amount, "scheduledDate", date.toString());
    }

    @Test
    @DisplayName("TC-BILL-01 Suggested billers include Hydro One, Rogers and Enbridge")
    void billers() {
        Customer c = newCustomer();
        as(c.token()).get("/api/payees/billers").then().statusCode(200).body("name", hasItems("Hydro One", "Rogers", "Enbridge Gas"));
    }

    @Test
    @DisplayName("TC-BILL-02 Add payee; duplicate and invalid payee account numbers rejected")
    void addPayee() {
        Customer c = newCustomer();
        addPayee(c, "Hydro One");
        as(c.token()).get("/api/payees").then().body("name", contains("Hydro One"));
        as(c.token()).body(Map.of("name", "hydro one", "category", "Utilities", "payeeAccountNumber", "1234567890"))
                .post("/api/payees").then().statusCode(422);
        as(c.token()).body(Map.of("name", "Rogers", "category", "Telecom", "payeeAccountNumber", "12AB"))
                .post("/api/payees").then().statusCode(400).body("errors.field", hasItem("payeeAccountNumber"));
    }

    @Test
    @DisplayName("TC-BILL-03 Payment dated today is paid immediately and appears in history")
    void payToday() {
        Customer c = newCustomerWithBalance("200.00");
        Number payee = addPayee(c, "Rogers");
        as(c.token()).body(payment(payee, c.chequingId(), 89.99, TODAY)).post("/api/bill-payments")
                .then().statusCode(201).body(matchesJsonSchemaInClasspath("schemas/bill-payment.json"))
                .body("status", equalTo("PAID"));
        assertThat(balanceOf(c, c.chequingId())).isEqualByComparingTo("110.01");
        as(c.token()).queryParam("type", "BILL_PAYMENT").get("/api/accounts/{id}/transactions", c.chequingId())
                .then().body("content[0].counterparty", startsWith("Rogers"));
    }

    @Test
    @DisplayName("TC-BILL-04 Future payment is scheduled (no money moves) and can be cancelled once")
    void scheduleAndCancel() {
        Customer c = newCustomerWithBalance("200.00");
        Number payee = addPayee(c, "Enbridge Gas");
        Number id = as(c.token()).body(payment(payee, c.chequingId(), 60, TODAY.plusDays(7))).post("/api/bill-payments")
                .then().statusCode(201).body("status", equalTo("SCHEDULED")).extract().path("id");
        assertThat(balanceOf(c, c.chequingId())).isEqualByComparingTo("200.00");

        as(c.token()).delete("/api/payees/{id}", payee).then().statusCode(422); // payee in use
        as(c.token()).post("/api/bill-payments/{id}/cancel", id).then().statusCode(200).body("status", equalTo("CANCELLED"));
        as(c.token()).post("/api/bill-payments/{id}/cancel", id).then().statusCode(422);
    }

    @Test
    @DisplayName("TC-BILL-05 Past date, insufficient funds and someone else's payee are rejected")
    void negativeCases() {
        Customer c = newCustomerWithBalance("50.00");
        Number payee = addPayee(c, "Hydro One");
        as(c.token()).body(payment(payee, c.chequingId(), 10, TODAY.minusDays(1))).post("/api/bill-payments")
                .then().statusCode(422).body("detail", containsString("past"));
        as(c.token()).body(payment(payee, c.chequingId(), 50.01, TODAY)).post("/api/bill-payments")
                .then().statusCode(422).body("code", equalTo("INSUFFICIENT_FUNDS"));
        as(c.token()).get("/api/bill-payments").then().body("$", empty()); // the failed one was rolled back

        Customer other = newCustomerWithBalance("50.00");
        as(other.token()).body(payment(payee, other.chequingId(), 10, TODAY)).post("/api/bill-payments").then().statusCode(404);
    }

    @Test
    @DisplayName("TC-BILL-06 Unused payee can be deleted")
    void deletePayee() {
        Customer c = newCustomer();
        Number payee = addPayee(c, "TELUS");
        as(c.token()).delete("/api/payees/{id}", payee).then().statusCode(204);
        as(c.token()).get("/api/payees").then().body("$", empty());
    }
}
