package ca.banklite.unit;

import ca.banklite.service.InterestCalculator;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("unit")
class InterestCalculatorTest {

    @ParameterizedTest(name = "{0} at {1}% -> {2}/month")
    @CsvSource({
            "12000.00, 2.25, 22.50",
            "10000.00, 2.25, 18.75",
            "1000.00, 1.00, 0.83",   // 0.8333.. rounds down
            "1.00, 2.25, 0.00",      // fractions of a cent round away to zero
            "0.00, 2.25, 0.00",
            "5000.00, 0, 0.00",
            "-50.00, 2.25, 0.00",
            "333.33, 3.00, 0.83"     // 0.833325 -> 0.83
    })
    void calculatesMonthlyInterestRoundedToTheCent(String balance, String rate, String expected) {
        BigDecimal interest = InterestCalculator.monthlyInterest(new BigDecimal(balance), new BigDecimal(rate));
        assertThat(interest).isEqualByComparingTo(expected);
        assertThat(interest.scale()).isEqualTo(2);
    }
}
