package ca.banklite.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;

/**
 * Type-safe view of the {@code banklite.*} settings in application.yml. Spring binds the YAML
 * (and env vars) into this record at startup and fails fast if a value has the wrong type.
 */
@ConfigurationProperties(prefix = "banklite")
public record BankliteProperties(
        ZoneId zone,
        Jwt jwt,
        Security security,
        Limits limits,
        Seed seed,
        Cors cors) {

    public record Jwt(String secret, long expirationMinutes) {}

    public record Security(int maxFailedLogins, long lockoutMinutes) {}

    public record Limits(BigDecimal dailyExternalTransferLimit, BigDecimal maxSingleTransaction) {}

    public record Seed(boolean enabled) {}

    public record Cors(List<String> allowedOrigins) {}
}
