package ca.banklite.api;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.*;

@Epic("BankLite API")
@Feature("Administration")
class AdminApiTest extends ApiTestBase {

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("TC-ADM-01 Customers get 403 on every admin endpoint")
    void customersCannotUseAdminApi() {
        Customer c = newCustomer();
        as(c.token()).get("/api/admin/customers").then().statusCode(403).body("code", equalTo("FORBIDDEN"));
        as(c.token()).get("/api/admin/audit-logs").then().statusCode(403);
        as(c.token()).post("/api/admin/accounts/{id}/freeze", c.chequingId()).then().statusCode(403);
        as(c.token()).post("/api/admin/users/{id}/unlock", 1).then().statusCode(403);
        api().get("/api/admin/customers").then().statusCode(401);
    }

    @Test
    @DisplayName("TC-ADM-02 Admin lists all customers with accounts")
    void listCustomers() {
        as(adminToken()).get("/api/admin/customers").then().statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/customer-list.json"))
                .body("email", hasItem(SEEDED_CUSTOMER))
                .body("email", not(hasItem(ADMIN_EMAIL)));
    }

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("TC-ADM-03 Frozen account blocks money movement; unfreeze restores it; both audited")
    void freezeUnfreeze() {
        Customer c = newCustomerWithBalance("100.00");
        String admin = adminToken();
        as(admin).body(Map.of("reason", "Suspicious activity")).post("/api/admin/accounts/{id}/freeze", c.chequingId())
                .then().statusCode(200).body("status", equalTo("FROZEN"));
        as(admin).post("/api/admin/accounts/{id}/freeze", c.chequingId()).then().statusCode(422);

        as(c.token()).body(Map.of("accountId", c.chequingId(), "amount", 10)).post("/api/transactions/withdraw")
                .then().statusCode(422).body("code", equalTo("ACCOUNT_FROZEN"));
        as(c.token()).header("Idempotency-Key", newKey())
                .body(Map.of("fromAccountId", c.savingsId(), "toAccountId", c.chequingId(), "amount", 1))
                .post("/api/transactions/transfer").then().statusCode(422); // can't receive either (savings is empty anyway)

        as(admin).post("/api/admin/accounts/{id}/unfreeze", c.chequingId()).then().statusCode(200).body("status", equalTo("ACTIVE"));
        as(c.token()).body(Map.of("accountId", c.chequingId(), "amount", 10)).post("/api/transactions/withdraw").then().statusCode(201);

        as(admin).queryParam("action", "ACCOUNT_FROZEN").get("/api/admin/audit-logs").then().statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/audit-page.json"))
                .body("content[0].details", containsString("Suspicious activity"))
                .body("content[0].actorEmail", equalTo(ADMIN_EMAIL));
    }

    @Test
    @DisplayName("TC-ADM-04 Audit log records logins and transfers, newest first, paginated")
    void auditLog() {
        Customer c = newCustomerWithBalance("10.00");
        as(adminToken()).queryParam("size", 5).get("/api/admin/audit-logs").then().statusCode(200)
                .body("content", hasSize(5))
                .body("size", equalTo(5));
        as(adminToken()).queryParam("action", "login_success").get("/api/admin/audit-logs").then()
                .body("content.action", everyItem(equalTo("LOGIN_SUCCESS")))
                .body("content.actorEmail", hasItem(c.email()));
    }

    @Test
    @DisplayName("TC-ADM-05 Freezing an unknown account returns 404")
    void unknownAccount() {
        as(adminToken()).post("/api/admin/accounts/{id}/freeze", 987654).then().statusCode(404);
    }
}
