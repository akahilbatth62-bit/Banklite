package ca.banklite.security;

import ca.banklite.repository.RevokedTokenRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** Logged-out tokens only need to be remembered until they would have expired anyway. */
@Component
public class RevokedTokenCleanup {

    private final RevokedTokenRepository repository;
    private final Clock clock;

    public RevokedTokenCleanup(RevokedTokenRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public int purgeExpired() {
        return repository.deleteExpired(clock.instant());
    }
}
