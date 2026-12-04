package ca.banklite.exception;

import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends BankingException {
    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password");
    }
}
