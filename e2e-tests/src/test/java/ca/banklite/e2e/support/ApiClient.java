package ca.banklite.e2e.support;

import ca.banklite.e2e.config.TestConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;

/**
 * Test-data setup through the REST API. Best practice: only the behaviour under test goes through
 * the slow UI; preconditions ("a customer with $500") are created via fast API calls. Every
 * scenario gets its OWN fresh customer, so scenarios are independent and re-runnable.
 */
public final class ApiClient {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ObjectMapper JSON = new ObjectMapper();

    private ApiClient() {
    }

    public record Customer(String email, String password, String firstName, String lastName,
                           long userId, long chequingId, long savingsId) {
        public String fullName() { return firstName + " " + lastName; }
    }

    public static Customer createCustomer(String firstName) {
        String email = "e2e-" + UUID.randomUUID().toString().substring(0, 8) + "@test.banklite.ca";
        JsonNode user = call("POST", "/api/auth/register", null,
                Map.of("email", email, "password", TestConfig.DEMO_PASSWORD, "firstName", firstName, "lastName", "Tester"), 201);
        String token = token(email, TestConfig.DEMO_PASSWORD);
        JsonNode accounts = call("GET", "/api/accounts", token, null, 200);
        long chequing = 0;
        long savings = 0;
        for (JsonNode a : accounts) {
            if ("CHEQUING".equals(a.get("type").asText())) chequing = a.get("id").asLong();
            else savings = a.get("id").asLong();
        }
        return new Customer(email, TestConfig.DEMO_PASSWORD, firstName, "Tester", user.get("id").asLong(), chequing, savings);
    }

    public static void deposit(Customer c, long accountId, String amount) {
        call("POST", "/api/transactions/deposit", token(c.email(), c.password()),
                Map.of("accountId", accountId, "amount", amount), 201);
    }

    public static void unfreezeIfFrozen(long accountId) {
        String admin = token(TestConfig.ADMIN_EMAIL, TestConfig.ADMIN_PASSWORD);
        try {
            call("POST", "/api/admin/accounts/" + accountId + "/unfreeze", admin, null, 200);
        } catch (IllegalStateException ignored) {
            // already active - nothing to clean up
        }
    }

    public static String token(String email, String password) {
        return call("POST", "/api/auth/login", null, Map.of("email", email, "password", password), 200).get("token").asText();
    }

    private static JsonNode call(String method, String path, String token, Object body, int expectedStatus) {
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(TestConfig.baseUrl() + path))
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", UUID.randomUUID().toString());
            if (token != null) {
                request.header("Authorization", "Bearer " + token);
            }
            request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
            HttpResponse<String> response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != expectedStatus) {
                throw new IllegalStateException(method + " " + path + " -> " + response.statusCode() + ": " + response.body());
            }
            return response.body().isEmpty() ? JSON.createObjectNode() : JSON.readTree(response.body());
        } catch (IOException e) {
            throw new IllegalStateException("API call failed: " + method + " " + path, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
