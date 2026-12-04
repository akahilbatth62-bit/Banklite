package ca.banklite.exception;

import org.springframework.http.HttpStatus;

public class DailyLimitExceededException extends BankingException {
    public DailyLimitExceededException(java.math.BigDecimal limit, java.math.BigDecimal remaining) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "DAILY_LIMIT_EXCEEDED", "Daily transfer limit of $" + limit.toPlainString() + " exceeded. Remaining today: $" + remaining.toPlainString());
    }
}
