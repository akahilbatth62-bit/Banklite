package ca.banklite.exception;

import org.springframework.http.HttpStatus;

public class AccountLockedException extends BankingException {
    public AccountLockedException() {
        super(HttpStatus.LOCKED, "ACCOUNT_LOCKED", "Too many failed attempts. Your sign-in is locked for 15 minutes.");
    }
}
