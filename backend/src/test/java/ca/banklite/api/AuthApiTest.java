package ca.banklite.api;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Severity;
import io.qameta.allure.SeverityLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Map;
import java.util.UUID;

import static io.restassured.module.jsv.JsonSchemaValidator.matchesJsonSchemaInClasspath;
import static org.hamcrest.Matchers.*;

@Epic("BankLite API")
@Feature("Authentication")
class AuthApiTest extends ApiTestBase {

    private String uniqueEmail() {
        return "auth-" + UUID.randomUUID().toString().substring(0, 8) + "@test.banklite.ca";
    }

    @Test
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("TC-AUTH-01 Register returns 201 and the user without any password data")
    void registerReturnsCreatedUser() {
        String email = uniqueEmail();
        api().body(Map.of("email", email, "password", "Str0ng!pass", "firstName", "Nia", "lastName", "Ray"))
                .post("/api/auth/register")
                .then().statusCode(201)
                .body(matchesJsonSchemaInClasspath("schemas/user.json"))
                .body("email", equalTo(email))
                .body("role", equalTo("CUSTOMER"))
                .body("$", not(hasKey("password")));
    }

    @Test
    @DisplayName("TC-AUTH-02 Duplicate email returns 409 EMAIL_IN_USE (case-insensitive)")
    void duplicateEmailRejected() {
        api().body(Map.of("email", SEEDED_CUSTOMER.toUpperCase(), "password", "Str0ng!pass", "firstName", "A", "lastName", "B"))
                .post("/api/auth/register")
                .then().statusCode(409).body(problemSchema()).body("code", equalTo("EMAIL_IN_USE"));
    }

    @ParameterizedTest(name = "TC-AUTH-03 weak password \"{0}\" rejected: {1}")
    @CsvSource(delimiter = '|', value = {
            "Sh0rt!    | at least 8",
            "alllower1! | uppercase",
            "ALLUPPER1! | lowercase",
            "NoDigits!! | digit",
            "NoSpecial12 | special"})
    void weakPasswordsRejected(String password, String message) {
        api().body(Map.of("email", uniqueEmail(), "password", password, "firstName", "A", "lastName", "B"))
                .post("/api/auth/register")
                .then().statusCode(400).body(problemSchema())
                .body("code", equalTo("VALIDATION_FAILED"))
                .body("errors.find { it.field == 'password' }.message", containsString(message));
    }

    @Test
    @DisplayName("TC-AUTH-04 Invalid email and blank names rejected with field errors")
    void invalidRegistrationFields() {
        api().body(Map.of("email", "not-an-email", "password", "Str0ng!pass", "firstName", "", "lastName", " "))
                .post("/api/auth/register")
                .then().statusCode(400)
                .body("errors.field", hasItems("email", "firstName", "lastName"));
    }

    @Test
    @Severity(SeverityLevel.BLOCKER)
    @DisplayName("TC-AUTH-05 Valid login returns a JWT")
    void loginReturnsToken() {
        api().body(Map.of("email", SEEDED_CUSTOMER, "password", DEMO_PASSWORD))
                .post("/api/auth/login")
                .then().statusCode(200)
                .body(matchesJsonSchemaInClasspath("schemas/login.json"))
                .body("user.email", equalTo(SEEDED_CUSTOMER));
    }

    @Test
    @DisplayName("TC-AUTH-06 Wrong password and unknown email give the same 401 message")
    void wrongCredentialsAreIndistinguishable() {
        String wrongPw = api().body(Map.of("email", SEEDED_CUSTOMER, "password", "Wrong123!"))
                .post("/api/auth/login").then().statusCode(401).body(problemSchema())
                .body("code", equalTo("INVALID_CREDENTIALS")).extract().path("detail");
        String unknown = api().body(Map.of("email", "ghost@nowhere.ca", "password", "Wrong123!"))
                .post("/api/auth/login").then().statusCode(401).extract().path("detail");
        org.assertj.core.api.Assertions.assertThat(wrongPw).isEqualTo(unknown);
    }

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("TC-AUTH-07 Five failed logins lock the account (423), even for the right password")
    void lockoutAfterFiveFailures() {
        Customer c = newCustomer();
        for (int i = 1; i <= 4; i++) {
            api().body(Map.of("email", c.email(), "password", "Wrong123!"))
                    .post("/api/auth/login").then().statusCode(401);
        }
        api().body(Map.of("email", c.email(), "password", "Wrong123!"))
                .post("/api/auth/login").then().statusCode(423).body("code", equalTo("ACCOUNT_LOCKED"));
        api().body(Map.of("email", c.email(), "password", DEMO_PASSWORD))
                .post("/api/auth/login").then().statusCode(423);

        // ...and the admin can see it in the audit log and unlock the user
        String admin = adminToken();
        as(admin).queryParam("action", "ACCOUNT_LOCKED").get("/api/admin/audit-logs")
                .then().statusCode(200).body("content.actorEmail", hasItem(c.email()));
        Number userId = as(admin).get("/api/admin/customers").then().extract()
                .path("find { it.email == '" + c.email() + "' }.id");
        as(admin).post("/api/admin/users/{id}/unlock", userId).then().statusCode(204);
        api().body(Map.of("email", c.email(), "password", DEMO_PASSWORD)).post("/api/auth/login").then().statusCode(200);
    }

    @Test
    @DisplayName("TC-AUTH-08 A successful login resets the failure counter")
    void successResetsCounter() {
        Customer c = newCustomer();
        for (int i = 0; i < 4; i++) {
            api().body(Map.of("email", c.email(), "password", "Wrong123!")).post("/api/auth/login").then().statusCode(401);
        }
        login(c.email(), DEMO_PASSWORD);
        for (int i = 0; i < 4; i++) {
            api().body(Map.of("email", c.email(), "password", "Wrong123!")).post("/api/auth/login").then().statusCode(401);
        }
        login(c.email(), DEMO_PASSWORD); // still not locked: counter restarted after the success
    }

    @Test
    @Severity(SeverityLevel.CRITICAL)
    @DisplayName("TC-AUTH-09 Logout revokes the token")
    void logoutRevokesToken() {
        Customer c = newCustomer();
        as(c.token()).get("/api/auth/me").then().statusCode(200).body(matchesJsonSchemaInClasspath("schemas/user.json"));
        as(c.token()).post("/api/auth/logout").then().statusCode(204);
        as(c.token()).get("/api/auth/me").then().statusCode(401).body("code", equalTo("UNAUTHENTICATED"));
    }

    @Test
    @DisplayName("TC-SEC-01 Protected endpoints require a token")
    void missingTokenIs401() {
        api().get("/api/accounts").then().statusCode(401).body(problemSchema());
        api().get("/api/auth/me").then().statusCode(401);
        api().body(Map.of()).post("/api/transactions/deposit").then().statusCode(401);
    }

    @Test
    @DisplayName("TC-SEC-02 Tampered or garbage tokens are rejected")
    void tamperedTokenIs401() {
        String token = login(SEEDED_CUSTOMER, DEMO_PASSWORD);
        String tampered = token.substring(0, token.length() - 3) + (token.endsWith("A") ? "BBB" : "AAA");
        as(tampered).get("/api/accounts").then().statusCode(401);
        as("not.a.jwt").get("/api/accounts").then().statusCode(401);
        api().header("Authorization", "Basic dXNlcjpwYXNz").get("/api/accounts").then().statusCode(401);
    }

    @Test
    @DisplayName("TC-SEC-03 Malformed JSON body returns 400, not 500")
    void malformedJson() {
        api().body("{\"email\": ").post("/api/auth/login").then().statusCode(400).body("code", equalTo("BAD_REQUEST"));
    }

    @Test
    @DisplayName("TC-SEC-04 Security headers are present")
    void securityHeaders() {
        api().get("/api/auth/me").then()
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Frame-Options", "DENY")
                .header("Content-Security-Policy", containsString("frame-ancestors 'none'"));
    }
}
