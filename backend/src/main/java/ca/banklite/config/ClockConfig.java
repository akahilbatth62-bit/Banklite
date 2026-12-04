package ca.banklite.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * We inject a {@link Clock} instead of calling Instant.now() everywhere. In tests we swap in
 * Clock.fixed(...) so rules like "daily limit resets at midnight" are tested deterministically.
 */
@Configuration
public class ClockConfig {
    @Bean
    public Clock clock(BankliteProperties properties) {
        return Clock.system(properties.zone());
    }
}
