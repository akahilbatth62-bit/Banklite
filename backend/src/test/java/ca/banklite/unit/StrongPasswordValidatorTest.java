package ca.banklite.unit;

import ca.banklite.web.validation.StrongPasswordValidator;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("unit")
class StrongPasswordValidatorTest {

    @ParameterizedTest(name = "\"{0}\" -> {1}")
    @CsvSource(delimiter = '|', value = {
            "Ab1!xyz  | at least 8 characters",   // 7 chars + trailing spaces trimmed by CsvSource -> 7
            "abcdefg1! | uppercase",
            "ABCDEFG1! | lowercase",
            "Abcdefgh! | digit",
            "Abcdefgh1 | special character"
    })
    void reportsTheFirstBrokenRule(String password, String expectedMessagePart) {
        assertThat(StrongPasswordValidator.firstViolation(password)).hasValueSatisfying(
                msg -> assertThat(msg).contains(expectedMessagePart));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Demo123!", "Abcdef1!", "Correct-Horse-Battery-9"})
    void acceptsStrongPasswords(String password) {
        assertThat(StrongPasswordValidator.firstViolation(password)).isEmpty();
    }

    @org.junit.jupiter.api.Test
    void boundaryLengths() {
        assertThat(StrongPasswordValidator.firstViolation("Aa1!" + "x".repeat(60))).isEmpty();      // 64
        assertThat(StrongPasswordValidator.firstViolation("Aa1!" + "x".repeat(61))).isPresent();    // 65
        assertThat(StrongPasswordValidator.firstViolation(null)).isPresent();
    }
}
