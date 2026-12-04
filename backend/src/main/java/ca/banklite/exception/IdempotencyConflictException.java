package ca.banklite.exception;

import org.springframework.http.HttpStatus;

public class IdempotencyConflictException extends BankingException {
    public IdempotencyConflictException() {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED", "This Idempotency-Key was already used for a different request");
    }
}
