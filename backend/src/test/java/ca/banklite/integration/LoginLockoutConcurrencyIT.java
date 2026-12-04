package ca.banklite.integration;

import ca.banklite.exception.AccountLockedException;
import ca.banklite.exception.InvalidCredentialsException;
import ca.banklite.repository.UserRepository;
import ca.banklite.service.AuthService;
import ca.banklite.web.dto.AuthDtos.LoginRequest;
import ca.banklite.web.dto.AuthDtos.RegisterRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Brute-force protection must hold when an attacker fires password guesses IN PARALLEL,
 * not just one after another (BUG-004 regression).
 */
class LoginLockoutConcurrencyIT extends PostgresIntegrationTestBase {

    @Autowired AuthService authService;
    @Autowired UserRepository userRepository;

    @Test
    @DisplayName("TC-INT-12 20 parallel wrong passwords: at most 5 are evaluated before the lock, and the user ends up locked")
    void parallelGuessesCannotBypassLockout() throws Exception {
        String email = "brute-" + UUID.randomUUID().toString().substring(0, 8) + "@test.ca";
        authService.register(new RegisterRequest(email, "Right1!pass", "Bru", "Te"));

        AtomicInteger invalid = new AtomicInteger();
        AtomicInteger locked = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch gate = new CountDownLatch(1);
        for (int i = 0; i < 20; i++) {
            pool.submit(() -> {
                gate.await();
                try {
                    authService.login(new LoginRequest(email, "Wrong1!guess"));
                } catch (InvalidCredentialsException e) {
                    invalid.incrementAndGet();
                } catch (AccountLockedException e) {
                    locked.incrementAndGet();
                }
                return null;
            });
        }
        gate.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

        // Only 4 guesses may come back as "invalid password"; the 5th locks, the rest are refused.
        assertThat(invalid.get()).isLessThanOrEqualTo(4);
        assertThat(invalid.get() + locked.get()).isEqualTo(20);
        assertThat(userRepository.findByEmailIgnoreCase(email).orElseThrow().isLocked(Instant.now())).isTrue();
    }
}
