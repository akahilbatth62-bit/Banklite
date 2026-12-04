package ca.banklite.e2e.config;

import java.time.Duration;

/**
 * All environment-specific settings in one place, read from -D system properties or env vars,
 * so the same suite runs locally, in CI, or against a deployed URL without code changes.
 */
public final class TestConfig {

    private TestConfig() {
    }

    public static String baseUrl() {
        return get("base.url", "BASE_URL", "http://localhost:8080").replaceAll("/$", "");
    }

    public static String browser() {
        return get("browser", "BROWSER", "chrome").toLowerCase();
    }

    public static boolean headless() {
        return Boolean.parseBoolean(get("headless", "HEADLESS", "true"));
    }

    /** Max time an explicit wait polls before failing. */
    public static Duration timeout() {
        return Duration.ofSeconds(Long.parseLong(get("wait.seconds", "WAIT_SECONDS", "10")));
    }

    public static final String DEMO_PASSWORD = "Demo123!";
    public static final String ADMIN_EMAIL = "admin@banklite.ca";
    public static final String ADMIN_PASSWORD = "Admin123!";

    private static String get(String property, String env, String fallback) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            value = System.getenv(env);
        }
        return value == null || value.isBlank() ? fallback : value;
    }
}
