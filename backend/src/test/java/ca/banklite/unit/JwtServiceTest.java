package ca.banklite.unit;

import ca.banklite.domain.Role;
import ca.banklite.security.JwtService;
import ca.banklite.support.TestData;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("unit")
class JwtServiceTest {

    private final JwtService jwt = new JwtService(TestData.properties(), TestData.fixedClock());

    @Test
    void issuedTokenParsesBackToTheSameUser() {
        var issued = jwt.issue(TestData.customer(7, "Kim"));
        var parsed = jwt.parse(issued.token()).orElseThrow();
        assertThat(parsed.user().id()).isEqualTo(7L);
        assertThat(parsed.user().email()).isEqualTo("kim@test.ca");
        assertThat(parsed.user().role()).isEqualTo(Role.CUSTOMER);
        assertThat(parsed.user().tokenId()).isEqualTo(issued.jti());
    }

    @Test
    void expiredTokenIsRejected() {
        var issued = jwt.issue(TestData.customer(7, "Kim"));
        JwtService later = new JwtService(TestData.properties(), Clock.offset(TestData.fixedClock(), Duration.ofMinutes(61)));
        assertThat(later.parse(issued.token())).isEmpty();
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwt.issue(TestData.customer(7, "Kim")).token();
        String[] parts = token.split("\\.");
        // Swap in a payload claiming to be someone else: the signature no longer matches.
        String forged = parts[0] + "." + parts[1].substring(0, parts[1].length() - 2) + "xx." + parts[2];
        assertThat(jwt.parse(forged)).isEmpty();
        assertThat(jwt.parse("garbage")).isEmpty();
        assertThat(jwt.parse("")).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        var other = new ca.banklite.config.BankliteProperties(TestData.ZONE,
                new ca.banklite.config.BankliteProperties.Jwt("a-completely-different-secret-0987654321!!", 60),
                null, null, null, null);
        String foreign = new JwtService(other, TestData.fixedClock()).issue(TestData.customer(7, "Kim")).token();
        assertThat(jwt.parse(foreign)).isEmpty();
    }

    @Test
    void shortSecretFailsFastAtStartup() {
        var weak = new ca.banklite.config.BankliteProperties(TestData.ZONE,
                new ca.banklite.config.BankliteProperties.Jwt("too-short", 60), null, null, null, null);
        assertThatThrownBy(() -> new JwtService(weak, TestData.fixedClock())).isInstanceOf(IllegalStateException.class);
    }
}
