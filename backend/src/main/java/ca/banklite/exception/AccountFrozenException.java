package ca.banklite.exception;

import org.springframework.http.HttpStatus;

public class AccountFrozenException extends BankingException {
    public AccountFrozenException(String accountNumber) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "ACCOUNT_FROZEN", "Account ending " + accountNumber.substring(accountNumber.length() - 4) + " is frozen. Please contact support.");
    }
}
