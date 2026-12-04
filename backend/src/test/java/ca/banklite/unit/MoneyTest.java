package ca.banklite.unit;

import ca.banklite.exception.InvalidAmountException;
import ca.banklite.service.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("unit")
@DisplayName("Money rules")
class MoneyTest {

    @ParameterizedTest(name = "{0} is normalised to {1}")
    @CsvSource({"10, 10.00", "10.5, 10.50", "0.01, 0.01", "10.500, 10.50", "9999999.99, 9999999.99"})
    void normalisesValidAmountsToTwoDecimals(String input, String expected) {
        BigDecimal result = Money.normalizeAmount(new BigDecimal(input));
        assertThat(result).isEqualByComparingTo(expected);
        assertThat(result.scale()).isEqualTo(2);
    }

    @ParameterizedTest(name = "rejects {0}")
    @ValueSource(strings = {"0", "0.00", "-0.01", "-100", "10.005", "0.001"})
    void rejectsZeroNegativeAndSubCentAmounts(String input) {
        assertThatThrownBy(() -> Money.normalizeAmount(new BigDecimal(input)))
                .isInstanceOf(InvalidAmountException.class);
    }

    @Test
    void rejectsNullAmount() {
        assertThatThrownBy(() -> Money.normalizeAmount(null)).isInstanceOf(InvalidAmountException.class)
                .hasMessageContaining("required");
    }

    @ParameterizedTest(name = "banker''s rounding: {0} -> {1}")
    @CsvSource({"2.345, 2.34", "2.355, 2.36", "2.3450001, 2.35", "-2.345, -2.34", "0.005, 0.00", "0.015, 0.02"})
    void roundsHalfEven(String input, String expected) {
        assertThat(Money.round(new BigDecimal(input))).isEqualByComparingTo(expected);
    }

    @Test
    @DisplayName("BigDecimal is exact where double is not: 0.1 + 0.2 == 0.3")
    void bigDecimalIsExact() {
        assertThat(0.1 + 0.2).isNotEqualTo(0.3); // the reason we never use double for money
        assertThat(new BigDecimal("0.1").add(new BigDecimal("0.2"))).isEqualByComparingTo("0.3");
    }

    @Test
    @DisplayName("compareTo ignores scale, equals does not")
    void compareVsEquals() {
        assertThat(new BigDecimal("100.0").equals(new BigDecimal("100.00"))).isFalse();
        assertThat(Money.isGreaterThan(new BigDecimal("100.01"), new BigDecimal("100.0"))).isTrue();
        assertThat(Money.isGreaterThan(new BigDecimal("100.00"), new BigDecimal("100"))).isFalse();
    }

    @Test
    void formatsAsCanadianDollars() {
        assertThat(Money.format(new BigDecimal("1234.5"))).isEqualTo("$1,234.50");
    }
}
