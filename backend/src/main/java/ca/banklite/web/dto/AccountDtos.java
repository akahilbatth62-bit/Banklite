package ca.banklite.web.dto;

import ca.banklite.domain.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

public final class AccountDtos {
    private AccountDtos() {
    }

    public record AccountResponse(Long id, String accountNumber, AccountType type, String displayName,
                                  BigDecimal balance, AccountStatus status, Instant createdAt) {
        public static AccountResponse from(Account a) {
            return new AccountResponse(a.getId(), a.getAccountNumber(), a.getType(), a.getDisplayName(),
                    a.getBalance(), a.getStatus(), a.getCreatedAt());
        }
    }

    public record TransactionResponse(Long id, Long accountId, TransactionType type, BigDecimal amount,
                                      BigDecimal balanceAfter, String description, String counterparty,
                                      String referenceId, Instant createdAt) {
        public static TransactionResponse from(Transaction t) {
            return new TransactionResponse(t.getId(), t.getAccount().getId(), t.getType(), t.getAmount(),
                    t.getBalanceAfter(), t.getDescription(), t.getCounterparty(), t.getReferenceId(), t.getCreatedAt());
        }
    }

    /** Query-string filters for the history screen; every field is optional. */
    public record TransactionFilter(LocalDate from, LocalDate to, TransactionType type,
                                    BigDecimal minAmount, BigDecimal maxAmount) {
    }

    /** Our own stable page shape (Spring's Page JSON is not guaranteed stable across versions). */
    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
        public static <E, T> PageResponse<T> from(org.springframework.data.domain.Page<E> page, Function<E, T> mapper) {
            return new PageResponse<>(page.getContent().stream().map(mapper).toList(),
                    page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
