package ca.banklite.service;

import java.math.BigDecimal;
import java.math.MathContext;

/** Simple monthly interest for savings accounts: balance x annualRate% / 12, rounded to the cent. */
public final class InterestCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal MONTHS = BigDecimal.valueOf(12);

    private InterestCalculator() {
    }

    public static BigDecimal monthlyInterest(BigDecimal balance, BigDecimal annualRatePercent) {
        if (balance.signum() <= 0 || annualRatePercent.signum() <= 0) {
            return BigDecimal.ZERO.setScale(Money.SCALE);
        }
        // Keep full precision (DECIMAL64 = 16 digits) for the intermediate steps and round ONCE at
        // the end - rounding at every step accumulates errors.
        BigDecimal raw = balance.multiply(annualRatePercent)
                .divide(HUNDRED, MathContext.DECIMAL64)
                .divide(MONTHS, MathContext.DECIMAL64);
        return Money.round(raw);
    }
}
