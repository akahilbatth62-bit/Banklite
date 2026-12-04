package ca.banklite.domain;

/** Every money movement is recorded as one (or for transfers, two) of these entries. */
public enum TransactionType {
    DEPOSIT, WITHDRAWAL, TRANSFER_IN, TRANSFER_OUT, BILL_PAYMENT, INTEREST;

    /** True when this entry takes money out of the account. */
    public boolean isDebit() {
        return this == WITHDRAWAL || this == TRANSFER_OUT || this == BILL_PAYMENT;
    }
}
