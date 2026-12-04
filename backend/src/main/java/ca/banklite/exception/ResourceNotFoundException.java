package ca.banklite.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends BankingException {
    public ResourceNotFoundException(String what) {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", what + " not found");
    }
}
