package ca.banklite.api;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;

@Epic("BankLite API")
@Feature("Accounts and transaction history")
class AccountHistoryApiTest extends ApiTestBase {

    private String seededToken() {
        return login(SEEDED_CUSTOMER, DEMO_PASSWORD);
    }

    private Long seededChequing(String token) {
        return as(token).get("/api/accounts").then().extract().jsonPath().getLong("find { it.type == 'CHEQUING' }.id");
    }

    @Test
    @DisplayName("TC-ACC-01 List my accounts matches the schema")
    void listAccounts() {
        as(seededToken()).get("/api/accounts").then().statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/account-list.json"))
                .body("type", hasItems("CHEQUING", "SAVINGS"));
    }

    @Test
    @DisplayName("TC-ACC-02 Seeded customer has about 3 months of paginated history, newest first")
    void seededHistoryIsPaginated() {
        String token = seededToken();
        Long id = seededChequing(token);
        Response page0 = as(token).queryParam("size", 10).get("/api/accounts/{id}/transactions", id)
                .then().statusCode(200).body(matchesJsonSchemaInClasspath("schemas/transaction-page.json"))
                .body("content", hasSize(10)).extract().response();
        assertThat(page0.jsonPath().getInt("totalElements")).isGreaterThan(40);
        List<String> dates = page0.jsonPath().getList("content.createdAt");
        assertThat(dates).isSortedAccordingTo((a, b) -> b.compareTo(a));

        Response page1 = as(token).queryParam("size", 10).queryParam("page", 1).get("/api/accounts/{id}/transactions", id)
                .then().statusCode(200).extract().response();
        assertThat(page1.jsonPath().getList("content.id")).doesNotContainAnyElementsOf(page0.jsonPath().getList("content.id"));

        String oldest = as(token).queryParam("size", 1).queryParam("page", page0.jsonPath().getInt("totalElements") - 1)
                .get("/api/accounts/{id}/transactions", id).then().extract().path("content[0].createdAt");
        assertThat(LocalDate.parse(oldest.substring(0, 10))).isBefore(LocalDate.now().minusDays(80));
    }

    @Test
    @DisplayName("TC-HIS-01 Filter by type, amount range and date range")
    void filters() {
        String token = seededToken();
        Long id = seededChequing(token);
        as(token).queryParam("type", "BILL_PAYMENT").get("/api/accounts/{id}/transactions", id)
                .then().statusCode(200).body("content.type", everyItem(equalTo("BILL_PAYMENT")))
                .body("totalElements", greaterThan(0));
        as(token).queryParam("minAmount", 100).queryParam("maxAmount", 200).queryParam("size", 100)
                .get("/api/accounts/{id}/transactions", id)
                .then().statusCode(200).body("content.amount", everyItem(allOf(greaterThanOrEqualTo(100f), lessThanOrEqualTo(200f))));
        LocalDate from = LocalDate.now().minusDays(14);
        Response r = as(token).queryParam("from", from.toString()).queryParam("to", LocalDate.now().toString()).queryParam("size", 100)
                .get("/api/accounts/{id}/transactions", id).then().statusCode(200).extract().response();
        List<String> dates = r.jsonPath().getList("content.createdAt");
        assertThat(dates).isNotEmpty().allSatisfy(d -> assertThat(d.substring(0, 10)).isGreaterThanOrEqualTo(from.minusDays(1).toString()));
    }

    @Test
    @DisplayName("TC-HIS-02 Invalid filters return 400")
    void invalidFilters() {
        String token = seededToken();
        Long id = seededChequing(token);
        as(token).queryParam("from", "2026-03-10").queryParam("to", "2026-03-01").get("/api/accounts/{id}/transactions", id)
                .then().statusCode(400).body(problemSchema());
        as(token).queryParam("minAmount", 50).queryParam("maxAmount", 10).get("/api/accounts/{id}/transactions", id).then().statusCode(400);
        as(token).queryParam("type", "LOTTERY_WIN").get("/api/accounts/{id}/transactions", id).then().statusCode(400);
        as(token).queryParam("from", "yesterday").get("/api/accounts/{id}/transactions", id).then().statusCode(400);
        as(token).queryParam("size", 101).get("/api/accounts/{id}/transactions", id).then().statusCode(400);
        as(token).queryParam("page", -1).get("/api/accounts/{id}/transactions", id).then().statusCode(400);
    }

    @Test
    @DisplayName("TC-HIS-03 CSV export has the right headers, columns and attachment filename")
    void csvExport() {
        String token = seededToken();
        Long id = seededChequing(token);
        String csv = as(token).accept("text/csv").queryParam("type", "DEPOSIT").get("/api/accounts/{id}/transactions/export", id)
                .then().statusCode(200)
                .contentType(startsWith("text/csv"))
                .header("Content-Disposition", allOf(containsString("attachment"), containsString(".csv")))
                .extract().asString();
        String[] lines = csv.split("\r\n");
        assertThat(lines[0]).isEqualTo("Date,Type,Description,Counterparty,Amount,Balance After,Reference");
        assertThat(lines).hasSizeGreaterThan(3);
        assertThat(lines[1].split(",")[1]).isEqualTo("DEPOSIT");
    }

    @Test
    @DisplayName("TC-SEC-06 Another customer's account, history and export return 404")
    void otherCustomersAccountIsInvisible() {
        Long aishaChequing = seededChequing(seededToken());
        Customer other = newCustomer();
        as(other.token()).get("/api/accounts/{id}", aishaChequing).then().statusCode(404).body("code", equalTo("NOT_FOUND"));
        as(other.token()).get("/api/accounts/{id}/transactions", aishaChequing).then().statusCode(404);
        as(other.token()).accept("text/csv").get("/api/accounts/{id}/transactions/export", aishaChequing).then().statusCode(404);
        as(other.token()).get("/api/accounts/{id}", 999999).then().statusCode(404);
    }
}
