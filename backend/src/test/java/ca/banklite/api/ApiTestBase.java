package ca.banklite.api;

import io.qameta.allure.restassured.AllureRestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;

/**
 * API tests start the REAL application on a random port (H2 database, seeded demo data) and talk
 * to it over HTTP with REST Assured - exactly like a frontend or Postman would. Every request and
 * response is attached to the Allure report.
 *
 * <p>Each test creates its own fresh customers where state matters, so tests are independent and
 * can run in any order.
 */
@Tag("api")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class ApiTestBase {

    protected static final String DEMO_PASSWORD = "Demo123!";
    protected static final String ADMIN_EMAIL = "admin@banklite.ca";
    protected static final String ADMIN_PASSWORD = "Admin123!";
    protected static final String SEEDED_CUSTOMER = "aisha.khan@demo.banklite.ca";

    @LocalServerPort
    protected int port;

    protected RequestSpecification api() {
        return given().port(port).contentType(ContentType.JSON).accept(ContentType.JSON).filter(new AllureRestAssured());
    }

    protected RequestSpecification as(String token) {
        return api().header("Authorization", "Bearer " + token);
    }

    protected String login(String email, String password) {
        return api().body(Map.of("email", email, "password", password))
                .post("/api/auth/login").then().statusCode(200).extract().path("token");
    }

    protected String adminToken() {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    /** A brand-new customer with $0 chequing + savings accounts. */
    protected Customer newCustomer() {
        String email = "api-" + UUID.randomUUID().toString().substring(0, 8) + "@test.banklite.ca";
        api().body(Map.of("email", email, "password", DEMO_PASSWORD, "firstName", "Api", "lastName", "Tester"))
                .post("/api/auth/register").then().statusCode(201);
        String token = login(email, DEMO_PASSWORD);
        Response accounts = as(token).get("/api/accounts").then().statusCode(200).extract().response();
        Long chequing = accounts.jsonPath().getLong("find { it.type == 'CHEQUING' }.id");
        Long savings = accounts.jsonPath().getLong("find { it.type == 'SAVINGS' }.id");
        return new Customer(email, token, chequing, savings);
    }

    protected Customer newCustomerWithBalance(String chequingBalance) {
        Customer c = newCustomer();
        deposit(c, c.chequingId(), chequingBalance);
        return c;
    }

    protected void deposit(Customer c, Long accountId, String amount) {
        as(c.token()).body(Map.of("accountId", accountId, "amount", new BigDecimal(amount)))
                .post("/api/transactions/deposit").then().statusCode(201);
    }

    protected BigDecimal balanceOf(Customer c, Long accountId) {
        return new BigDecimal(as(c.token()).get("/api/accounts/{id}", accountId)
                .then().statusCode(200).extract().jsonPath().getString("balance"));
    }

    protected static String newKey() {
        return UUID.randomUUID().toString();
    }

    protected static org.hamcrest.Matcher<?> problemSchema() {
        return matchesJsonSchemaInClasspath("schemas/problem.json");
    }

    public record Customer(String email, String token, Long chequingId, Long savingsId) {}
}
