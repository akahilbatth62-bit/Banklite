package ca.banklite.exception;

import org.springframework.http.HttpStatus;

public class BusinessRuleException extends BankingException {
    public BusinessRuleException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "BUSINESS_RULE", message);
    }
}
