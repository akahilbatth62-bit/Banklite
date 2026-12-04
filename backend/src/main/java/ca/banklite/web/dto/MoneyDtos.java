package ca.banklite.web.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;

public final class MoneyDtos {
    private MoneyDtos() {
    }

    /**
     * Deposit or withdrawal. @Digits(fraction = 2) rejects "10.005" at the edge of the system,
     * before any business code runs ("validate at the boundary").
     */
    public record CashRequest(
            @NotNull Long accountId,
            @NotNull @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
            @Digits(integer = 13, fraction = 2, message = "Amount can have at most 2 decimal places") BigDecimal amount,
            @Size(max = 140) String description) {
    }

    /** Transfer to one of my accounts (toAccountId) OR to another customer (toEmail) - exactly one. */
    public record TransferRequest(
            @NotNull Long fromAccountId,
            Long toAccountId,
            @Email @Size(max = 255) String toEmail,
            @NotNull @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
            @Digits(integer = 13, fraction = 2, message = "Amount can have at most 2 decimal places") BigDecimal amount,
            @Size(max = 140) String description) {

        @AssertTrue(message = "Provide exactly one of toAccountId or toEmail")
        public boolean isExactlyOneDestination() {
            boolean hasAccount = toAccountId != null;
            boolean hasEmail = toEmail != null && !toEmail.isBlank();
            return hasAccount ^ hasEmail;
        }
    }

    public record TransferResponse(String referenceId, String status, Long fromAccountId, String toAccount,
                                   String recipientName, BigDecimal amount, BigDecimal fromBalanceAfter,
                                   boolean external, Instant createdAt) {
    }
}
