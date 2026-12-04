package ca.banklite.support;

import ca.banklite.config.BankliteProperties;
import ca.banklite.domain.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;

/** Builders for unit tests: entities with ids, without a database. */
public final class TestData {

    public static final ZoneId ZONE = ZoneId.of("America/Toronto");
    /** Thursday 2026-03-12 14:00 Toronto time - a fixed "now" so tests never depend on the real clock. */
    public static final Instant NOW = ZonedDateTime.of(2026, 3, 12, 14, 0, 0, 0, ZONE).toInstant();

    private TestData() {
    }

    public static Clock fixedClock() {
        return Clock.fixed(NOW, ZONE);
    }

    public static BankliteProperties properties() {
        return new BankliteProperties(ZONE,
                new BankliteProperties.Jwt("unit-test-secret-unit-test-secret-1234567890", 60),
                new BankliteProperties.Security(5, 15),
                new BankliteProperties.Limits(new BigDecimal("3000.00"), new BigDecimal("10000.00")),
                new BankliteProperties.Seed(false),
                new BankliteProperties.Cors(List.of("http://localhost:5173")));
    }

    public static User customer(long id, String first) {
        User u = new User(first.toLowerCase() + "@test.ca", "$2a$10$hash", first, "Tester", Role.CUSTOMER, NOW);
        u.setId(id);
        return u;
    }

    public static Account account(long id, User owner, AccountType type, String balance) {
        Account a = new Account(String.format("00412-%07d", id), type, owner, NOW);
        a.setId(id);
        a.setBalance(new BigDecimal(balance));
        return a;
    }
}
