package ca.banklite.exception;

import org.springframework.http.HttpStatus;

public class InvalidAmountException extends BankingException {
    public InvalidAmountException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", message);
    }
}
