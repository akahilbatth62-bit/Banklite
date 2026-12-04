package ca.banklite.integration;

import ca.banklite.domain.Transaction;
import ca.banklite.domain.TransactionType;
import ca.banklite.repository.TransactionRepository;
import ca.banklite.service.TransactionQueryService;
import ca.banklite.web.dto.AccountDtos.TransactionFilter;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(IntegrationFixtures.class)
class PersistenceIT extends PostgresIntegrationTestBase {

    private static final ZoneId TORONTO = ZoneId.of("America/Toronto");

    @Autowired Flyway flyway;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionRepository transactionRepository;
    @Autowired TransactionQueryService queryService;
    @Autowired IntegrationFixtures fixtures;
    @Autowired ca.banklite.service.TransactionService transactionService;
    @Autowired ca.banklite.repository.RevokedTokenRepository revokedTokens;
    @Autowired ca.banklite.security.RevokedTokenCleanup cleanup;

    @Test
    @DisplayName("TC-INT-05 Flyway migrations apply cleanly on PostgreSQL and Hibernate validates the schema")
    void migrationsApplied() {
        assertThat(flyway.info().applied()).isNotEmpty().allSatisfy(m -> assertThat(m.getState().isApplied()).isTrue());
        assertThat(jdbc.queryForObject("select version()", String.class)).contains("PostgreSQL 16");
    }

    @Test
    @DisplayName("TC-INT-06 The database itself rejects a negative balance (CHECK constraint)")
    void negativeBalanceRejectedByDatabase() {
        var c = fixtures.customer("10.00", "0.00");
        assertThatThrownBy(() -> jdbc.update("update accounts set balance = -0.01 where id = ?", c.chequing().getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("TC-INT-07 Money round-trips through NUMERIC(19,2) without precision loss")
    void numericPrecision() {
        var c = fixtures.customer("9999999999999.99", "0.10");
        BigDecimal stored = jdbc.queryForObject("select balance + 0.20 from accounts where id = ?", BigDecimal.class, c.savings().getId());
        assertThat(stored).isEqualByComparingTo("0.30");
        assertThat(jdbc.queryForObject("select balance from accounts where id = ?", BigDecimal.class, c.chequing().getId()))
                .isEqualByComparingTo("9999999999999.99");
    }

    @Test
    @DisplayName("TC-INT-08 Daily-limit sum and date filters use Toronto day boundaries")
    void torontoDayBoundaries() {
        var c = fixtures.customer("0.00", "0.00");
        LocalDate day = LocalDate.of(2026, 1, 15);
        // 23:30 Toronto on Jan 15 = 04:30 UTC on Jan 16. It must count as Jan 15.
        Instant lateEvening = day.atTime(23, 30).atZone(TORONTO).toInstant();
        Instant nextMorning = day.plusDays(1).atTime(0, 30).atZone(TORONTO).toInstant();
        transactionRepository.saveAll(List.of(
                new Transaction(c.chequing(), TransactionType.TRANSFER_OUT, new BigDecimal("100.00"), BigDecimal.ZERO, "late", null, UUID.randomUUID().toString(), true, lateEvening),
                new Transaction(c.chequing(), TransactionType.TRANSFER_OUT, new BigDecimal("50.00"), BigDecimal.ZERO, "early", null, UUID.randomUUID().toString(), true, nextMorning)));

        Instant startOfJan16 = day.plusDays(1).atStartOfDay(TORONTO).toInstant();
        assertThat(transactionRepository.sumExternalTransfersSince(c.user().getId(), startOfJan16)).isEqualByComparingTo("50.00");

        var jan15 = queryService.history(c.user().getId(), c.chequing().getId(),
                new TransactionFilter(day, day, null, null, null), 0, 20);
        assertThat(jan15.content()).extracting("description").containsExactly("late");
    }

    @Test
    @DisplayName("TC-INT-10 Daily-limit sum is a BigDecimal zero for a customer with no transfers yet")
    void dailyLimitSumWithNoRows() {
        var c = fixtures.customer("0.00", "0.00");
        Object sum = transactionRepository.sumExternalTransfersSince(c.user().getId(), Instant.EPOCH);
        assertThat(sum).isInstanceOf(BigDecimal.class);
        assertThat((BigDecimal) sum).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("TC-INT-11 First-ever external transfer works on PostgreSQL")
    void firstExternalTransferOnPostgres() {
        var sender = fixtures.customer("100.00", "0.00");
        var recipient = fixtures.customer("0.00", "0.00");
        var response = transactionService.transfer(sender.user().getId(),
                new ca.banklite.web.dto.MoneyDtos.TransferRequest(sender.chequing().getId(), null,
                        recipient.user().getEmail(), new BigDecimal("25.00"), null), null);
        assertThat(response.external()).isTrue();
        assertThat(transactionService.remainingDailyLimit(sender.user().getId())).isEqualByComparingTo("2975.00");
    }

    @Test
    @DisplayName("TC-INT-13 Expired revoked tokens are purged, unexpired ones are kept")
    void revokedTokenCleanup() {
        revokedTokens.save(new ca.banklite.domain.RevokedToken("expired-" + UUID.randomUUID().toString().substring(0, 20), Instant.now().minusSeconds(60)));
        String keep = "valid-" + UUID.randomUUID().toString().substring(0, 20);
        revokedTokens.save(new ca.banklite.domain.RevokedToken(keep, Instant.now().plusSeconds(3600)));
        assertThat(cleanup.purgeExpired()).isGreaterThanOrEqualTo(1);
        assertThat(revokedTokens.existsById(keep)).isTrue();
    }

    @Test
    @DisplayName("TC-INT-09 Unique index stops a duplicate idempotency key at the database level")
    void idempotencyUniqueConstraint() {
        var c = fixtures.customer("0.00", "0.00");
        String sql = "insert into idempotency_records (user_id, idempotency_key, request_hash, response_body, created_at) values (?, 'dup-key-123', 'h', '{}', now())";
        jdbc.update(sql, c.user().getId());
        assertThatThrownBy(() -> jdbc.update(sql, c.user().getId())).isInstanceOf(DataIntegrityViolationException.class);
    }
}
