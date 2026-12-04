package ca.banklite.exception;

import org.springframework.http.HttpStatus;

public class BadRequestException extends BankingException {
    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, "BAD_REQUEST", message);
    }
}
