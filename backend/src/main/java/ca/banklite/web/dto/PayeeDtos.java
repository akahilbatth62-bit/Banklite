package ca.banklite.web.dto;

import ca.banklite.domain.BillPayment;
import ca.banklite.domain.BillPaymentStatus;
import ca.banklite.domain.Payee;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class PayeeDtos {
    private PayeeDtos() {
    }

    public record PayeeRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 40) String category,
            @NotBlank @Pattern(regexp = "\\d{5,20}", message = "Payee account number must be 5-20 digits")
            String payeeAccountNumber) {
    }

    public record PayeeResponse(Long id, String name, String category, String payeeAccountNumber) {
        public static PayeeResponse from(Payee p) {
            return new PayeeResponse(p.getId(), p.getName(), p.getCategory(), p.getPayeeAccountNumber());
        }
    }

    public record BillerSuggestion(String name, String category) {
    }

    public record BillPaymentRequest(
            @NotNull Long payeeId,
            @NotNull Long fromAccountId,
            @NotNull @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
            @Digits(integer = 13, fraction = 2, message = "Amount can have at most 2 decimal places") BigDecimal amount,
            @NotNull LocalDate scheduledDate) {
    }

    public record BillPaymentResponse(Long id, Long payeeId, String payeeName, Long fromAccountId,
                                      String fromAccountMasked, BigDecimal amount, LocalDate scheduledDate,
                                      BillPaymentStatus status, String failureReason, String referenceId,
                                      Instant createdAt, Instant processedAt) {
        public static BillPaymentResponse from(BillPayment b) {
            return new BillPaymentResponse(b.getId(), b.getPayee().getId(), b.getPayee().getName(),
                    b.getFromAccount().getId(), b.getFromAccount().getMaskedNumber(), b.getAmount(),
                    b.getScheduledDate(), b.getStatus(), b.getFailureReason(), b.getReferenceId(),
                    b.getCreatedAt(), b.getProcessedAt());
        }
    }
}
