package ca.banklite.domain;

/** Sensitive actions we always write to the audit log (regulators and fraud teams ask "who did what, when"). */
public enum AuditAction {
    REGISTER, LOGIN_SUCCESS, LOGIN_FAILED, LOGIN_BLOCKED, ACCOUNT_LOCKED, LOGOUT,
    DEPOSIT, WITHDRAWAL, TRANSFER, PAYEE_ADDED, PAYEE_REMOVED,
    BILL_PAYMENT_SCHEDULED, BILL_PAYMENT_CANCELLED,
    ACCOUNT_FROZEN, ACCOUNT_UNFROZEN, USER_UNLOCKED
}
