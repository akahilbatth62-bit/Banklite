package ca.banklite.service;

import ca.banklite.exception.InvalidAmountException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Money helpers. Rules:
 * <ul>
 *   <li>Money is always BigDecimal with scale 2 (cents). double cannot represent 0.10 exactly.</li>
 *   <li>Compare with compareTo()/signum(), never equals(): new BigDecimal("1.0").equals(new BigDecimal("1.00")) is FALSE.</li>
 *   <li>When a calculation produces fractions of a cent (interest), round HALF_EVEN ("banker's rounding"),
 *       which avoids the upward bias of always rounding .5 up across millions of transactions.</li>
 * </ul>
 */
public final class Money {

    public static final int SCALE = 2;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_EVEN;

    private Money() {
    }

    /** Validates a user-supplied amount: present, > 0, at most 2 decimals. Returns it with scale 2. */
    public static BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null) {
            throw new InvalidAmountException("Amount is required");
        }
        if (amount.signum() <= 0) {
            throw new InvalidAmountException("Amount must be greater than zero");
        }
        // stripTrailingZeros so that 10.500 (scale 3) is accepted as 10.50, but 10.505 is not.
        if (amount.stripTrailingZeros().scale() > SCALE) {
            throw new InvalidAmountException("Amount can have at most 2 decimal places");
        }
        return amount.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    /** Rounds a computed value (e.g. interest) to cents using banker's rounding. */
    public static BigDecimal round(BigDecimal value) {
        return value.setScale(SCALE, ROUNDING);
    }

    public static boolean isGreaterThan(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) > 0;
    }

    public static String format(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.CANADA).format(amount);
    }
}
