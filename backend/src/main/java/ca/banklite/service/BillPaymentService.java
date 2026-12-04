package ca.banklite.service;

import ca.banklite.config.BankliteProperties;
import ca.banklite.domain.*;
import ca.banklite.exception.BankingException;
import ca.banklite.exception.BusinessRuleException;
import ca.banklite.exception.InvalidAmountException;
import ca.banklite.exception.ResourceNotFoundException;
import ca.banklite.repository.*;
import ca.banklite.web.dto.PayeeDtos.BillPaymentRequest;
import ca.banklite.web.dto.PayeeDtos.BillPaymentResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * One-time bill payments. A payment dated today is paid immediately; a future-dated one waits
 * for the nightly job ({@link BillPaymentScheduler}).
 */
@Service
public class BillPaymentService {

    private static final Logger log = LoggerFactory.getLogger(BillPaymentService.class);
    static final int MAX_DAYS_AHEAD = 365;

    private final BillPaymentRepository billPaymentRepository;
    private final PayeeRepository payeeRepository;
    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final AuditService auditService;
    private final BankliteProperties properties;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public BillPaymentService(BillPaymentRepository billPaymentRepository, PayeeRepository payeeRepository,
                              AccountRepository accountRepository, TransactionRepository transactionRepository,
                              AuditService auditService, BankliteProperties properties, Clock clock,
                              PlatformTransactionManager transactionManager) {
        this.billPaymentRepository = billPaymentRepository;
        this.payeeRepository = payeeRepository;
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Transactional
    public BillPaymentResponse schedule(Long userId, BillPaymentRequest request) {
        BigDecimal amount = Money.normalizeAmount(request.amount());
        if (amount.compareTo(properties.limits().maxSingleTransaction()) > 0) {
            throw new InvalidAmountException("Amount exceeds the single-transaction maximum of "
                    + Money.format(properties.limits().maxSingleTransaction()));
        }
        LocalDate today = today();
        if (request.scheduledDate().isBefore(today)) {
            throw new BusinessRuleException("Payment date cannot be in the past");
        }
        if (request.scheduledDate().isAfter(today.plusDays(MAX_DAYS_AHEAD))) {
            throw new BusinessRuleException("Payment date must be within one year");
        }
        Payee payee = payeeRepository.findByIdAndOwnerId(request.payeeId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Payee"));
        Account account = accountRepository.findByIdForUpdate(request.fromAccountId())
                .filter(a -> a.isOwnedBy(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Account"));
        account.requireActive();

        BillPayment payment = billPaymentRepository.save(new BillPayment(account.getOwner(), payee, account, amount,
                request.scheduledDate(), clock.instant()));
        if (!request.scheduledDate().isAfter(today)) {
            // Due today: pay now. If funds are short this throws and nothing is saved (rollback).
            pay(payment, account);
        }
        auditService.record(account.getOwner().getEmail(), AuditAction.BILL_PAYMENT_SCHEDULED,
                Money.format(amount) + " to " + payee.getName() + " on " + request.scheduledDate());
        return BillPaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public List<BillPaymentResponse> list(Long userId) {
        return billPaymentRepository.findByOwnerIdOrderByScheduledDateDescIdDesc(userId).stream()
                .map(BillPaymentResponse::from).toList();
    }

    @Transactional
    public BillPaymentResponse cancel(Long userId, Long paymentId) {
        BillPayment payment = billPaymentRepository.findByIdAndOwnerId(paymentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Bill payment"));
        if (payment.getStatus() != BillPaymentStatus.SCHEDULED) {
            throw new BusinessRuleException("Only scheduled payments can be cancelled");
        }
        payment.cancel();
        auditService.record(payment.getOwner().getEmail(), AuditAction.BILL_PAYMENT_CANCELLED,
                "Payment " + paymentId + " to " + payment.getPayee().getName());
        return BillPaymentResponse.from(payment);
    }

    /**
     * Processes every scheduled payment due on or before today. Each payment gets its OWN
     * transaction: one customer's insufficient funds must not undo everyone else's payments.
     *
     * @return number of payments processed (paid or failed)
     */
    public int processDuePayments() {
        List<Long> dueIds = billPaymentRepository
                .findByStatusAndScheduledDateLessThanEqualOrderByIdAsc(BillPaymentStatus.SCHEDULED, today())
                .stream().map(BillPayment::getId).toList();
        for (Long id : dueIds) {
            try {
                transactionTemplate.executeWithoutResult(status -> billPaymentRepository.findById(id)
                        .filter(p -> p.getStatus() == BillPaymentStatus.SCHEDULED)
                        .ifPresent(p -> pay(p, accountRepository.findByIdForUpdate(p.getFromAccount().getId()).orElseThrow())));
            } catch (BankingException e) {
                log.info("Bill payment {} failed: {}", id, e.getMessage());
                transactionTemplate.executeWithoutResult(status -> billPaymentRepository.findById(id)
                        .ifPresent(p -> p.markFailed(e.getMessage(), clock.instant())));
            }
        }
        return dueIds.size();
    }

    private void pay(BillPayment payment, Account lockedAccount) {
        lockedAccount.debit(payment.getAmount());
        String reference = UUID.randomUUID().toString();
        Instant now = clock.instant();
        Payee payee = payment.getPayee();
        transactionRepository.save(new Transaction(lockedAccount, TransactionType.BILL_PAYMENT, payment.getAmount(),
                lockedAccount.getBalance(), "Bill payment - " + payee.getName(),
                payee.getName() + " #" + payee.getPayeeAccountNumber(), reference, false, now));
        payment.markPaid(reference, now);
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(properties.zone()));
    }
}
