package ca.banklite.service;

import ca.banklite.config.BankliteProperties;
import ca.banklite.domain.*;
import ca.banklite.exception.*;
import ca.banklite.repository.AccountRepository;
import ca.banklite.repository.TransactionRepository;
import ca.banklite.repository.UserRepository;
import ca.banklite.web.dto.AccountDtos.TransactionResponse;
import ca.banklite.web.dto.MoneyDtos.CashRequest;
import ca.banklite.web.dto.MoneyDtos.TransferRequest;
import ca.banklite.web.dto.MoneyDtos.TransferResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Deposits, withdrawals and transfers.
 *
 * <p>Every public method is {@code @Transactional}: Spring opens a DB transaction before the
 * method and commits after it - or rolls EVERYTHING back if an exception escapes. That is what
 * makes a transfer atomic: the debit, the credit, both ledger lines and the idempotency record
 * are saved together or not at all. No "money left account A but never arrived in B".
 */
@Service
public class TransactionService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final IdempotencyService idempotencyService;
    private final AuditService auditService;
    private final BankliteProperties properties;
    private final Clock clock;

    public TransactionService(AccountRepository accountRepository, TransactionRepository transactionRepository,
                              UserRepository userRepository, IdempotencyService idempotencyService,
                              AuditService auditService, BankliteProperties properties, Clock clock) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
        this.idempotencyService = idempotencyService;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    public static final String OP_DEPOSIT = "deposit";
    public static final String OP_WITHDRAW = "withdraw";
    public static final String OP_TRANSFER = "transfer";

    @Transactional
    public TransactionResponse deposit(Long userId, CashRequest request, String idempotencyKey) {
        BigDecimal amount = validatedAmount(request.amount());
        Account account = lockOwned(userId, request.accountId());
        account.credit(amount);
        Transaction tx = transactionRepository.save(new Transaction(account, TransactionType.DEPOSIT, amount,
                account.getBalance(), describe(request.description(), "Deposit"), "Mobile cheque deposit",
                newReference(), false, clock.instant()));
        auditService.record(account.getOwner().getEmail(), AuditAction.DEPOSIT,
                Money.format(amount) + " to " + account.getMaskedNumber());
        TransactionResponse response = TransactionResponse.from(tx);
        idempotencyService.remember(userId, idempotencyKey, OP_DEPOSIT, request, response);
        return response;
    }

    @Transactional
    public TransactionResponse withdraw(Long userId, CashRequest request, String idempotencyKey) {
        BigDecimal amount = validatedAmount(request.amount());
        Account account = lockOwned(userId, request.accountId());
        account.debit(amount); // throws InsufficientFunds / AccountFrozen -> whole transaction rolls back
        Transaction tx = transactionRepository.save(new Transaction(account, TransactionType.WITHDRAWAL, amount,
                account.getBalance(), describe(request.description(), "Withdrawal"), "ATM withdrawal",
                newReference(), false, clock.instant()));
        auditService.record(account.getOwner().getEmail(), AuditAction.WITHDRAWAL,
                Money.format(amount) + " from " + account.getMaskedNumber());
        TransactionResponse response = TransactionResponse.from(tx);
        idempotencyService.remember(userId, idempotencyKey, OP_WITHDRAW, request, response);
        return response;
    }

    @Transactional
    public TransferResponse transfer(Long userId, TransferRequest request, String idempotencyKey) {
        BigDecimal amount = validatedAmount(request.amount());
        Long fromId = request.fromAccountId();
        Long toId = resolveDestinationId(userId, request);
        if (fromId.equals(toId)) {
            throw new BusinessRuleException("Cannot transfer to the same account");
        }

        // Lock both rows in a FIXED order (lowest id first). If transfer A->B and B->A ran at the
        // same time and each locked "its" source first, they would wait for each other forever (deadlock).
        Account first = lock(Math.min(fromId, toId));
        Account second = lock(Math.max(fromId, toId));
        Account from = first.getId().equals(fromId) ? first : second;
        Account to = from == first ? second : first;

        if (!from.isOwnedBy(userId)) {
            throw new ResourceNotFoundException("Account");
        }
        boolean external = !to.isOwnedBy(userId);
        if (external) {
            enforceDailyLimit(userId, amount);
        }

        from.debit(amount);
        to.credit(amount);

        Instant now = clock.instant();
        String reference = newReference();
        String description = describe(request.description(), external ? "Transfer to " + to.getOwner().getFirstName() : "Transfer");
        User sender = from.getOwner();
        User recipient = to.getOwner();
        transactionRepository.save(new Transaction(from, TransactionType.TRANSFER_OUT, amount, from.getBalance(),
                description, external ? recipient.getFullName() + " " + to.getMaskedNumber() : to.getDisplayName() + " " + to.getMaskedNumber(),
                reference, external, now));
        transactionRepository.save(new Transaction(to, TransactionType.TRANSFER_IN, amount, to.getBalance(),
                external ? "Transfer from " + sender.getFirstName() : description,
                external ? sender.getFullName() + " " + from.getMaskedNumber() : from.getDisplayName() + " " + from.getMaskedNumber(),
                reference, external, now));
        auditService.record(sender.getEmail(), AuditAction.TRANSFER, Money.format(amount) + " from "
                + from.getMaskedNumber() + " to " + to.getMaskedNumber() + (external ? " (" + recipient.getEmail() + ")" : "")
                + " ref " + reference);

        TransferResponse response = new TransferResponse(reference, "COMPLETED", from.getId(), to.getMaskedNumber(),
                external ? recipient.getFullName() : null, amount, from.getBalance(), external, now);
        idempotencyService.remember(userId, idempotencyKey, OP_TRANSFER, request, response);
        return response;
    }

    /** How much the customer can still send to others today. */
    @Transactional(readOnly = true)
    public BigDecimal remainingDailyLimit(Long userId) {
        BigDecimal limit = properties.limits().dailyExternalTransferLimit();
        BigDecimal used = transactionRepository.sumExternalTransfersSince(userId, startOfToday());
        return limit.subtract(used).max(BigDecimal.ZERO).setScale(Money.SCALE);
    }

    private void enforceDailyLimit(Long userId, BigDecimal amount) {
        // Lock the customer row first: otherwise two parallel transfers from DIFFERENT accounts of the
        // same customer could each see "$2,000 used" and both send $1,000, beating a $3,000 limit.
        userRepository.findByIdForUpdate(userId);
        BigDecimal limit = properties.limits().dailyExternalTransferLimit();
        BigDecimal sentToday = transactionRepository.sumExternalTransfersSince(userId, startOfToday());
        if (sentToday.add(amount).compareTo(limit) > 0) {
            throw new DailyLimitExceededException(limit.setScale(Money.SCALE),
                    limit.subtract(sentToday).max(BigDecimal.ZERO).setScale(Money.SCALE));
        }
    }

    /**
     * "Today" is the bank's local day (America/Toronto), not the server's or UTC's. A transfer at
     * 9pm in Toronto is 2am UTC the next day - using UTC would reset the limit at 7pm local time.
     */
    Instant startOfToday() {
        LocalDate today = LocalDate.now(clock.withZone(properties.zone()));
        return today.atStartOfDay(properties.zone()).toInstant();
    }

    private Long resolveDestinationId(Long userId, TransferRequest request) {
        if (request.toAccountId() != null) {
            return request.toAccountId();
        }
        User recipient = userRepository.findByEmailIgnoreCase(request.toEmail().trim())
                .filter(u -> u.getRole() == Role.CUSTOMER)
                .orElseThrow(() -> new ResourceNotFoundException("Recipient"));
        if (recipient.getId().equals(userId)) {
            throw new BusinessRuleException("Use a transfer between your own accounts instead");
        }
        return accountRepository.findIdsByOwnerAndType(recipient.getId(), AccountType.CHEQUING).stream()
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException("Recipient has no chequing account"));
    }

    private BigDecimal validatedAmount(BigDecimal raw) {
        BigDecimal amount = Money.normalizeAmount(raw);
        BigDecimal max = properties.limits().maxSingleTransaction();
        if (amount.compareTo(max) > 0) {
            throw new InvalidAmountException("Amount exceeds the single-transaction maximum of " + Money.format(max));
        }
        return amount;
    }

    /**
     * Load-and-lock in one query. Important: we must NOT load the account before locking it,
     * otherwise Hibernate would hand back the already-loaded (possibly stale) balance.
     */
    private Account lock(Long accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account"));
    }

    private Account lockOwned(Long userId, Long accountId) {
        Account account = lock(accountId);
        if (!account.isOwnedBy(userId)) {
            throw new ResourceNotFoundException("Account");
        }
        return account;
    }

    private static String describe(String description, String fallback) {
        return description == null || description.isBlank() ? fallback : description.trim();
    }

    private static String newReference() {
        return UUID.randomUUID().toString();
    }
}
