package ca.banklite.exception;

import org.springframework.http.HttpStatus;

public class EmailAlreadyUsedException extends BankingException {
    public EmailAlreadyUsedException() {
        super(HttpStatus.CONFLICT, "EMAIL_IN_USE", "An account with this email already exists");
    }
}
