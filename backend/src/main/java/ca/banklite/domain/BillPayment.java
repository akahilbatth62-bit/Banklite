package ca.banklite.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** A one-time bill payment scheduled for a date (today = paid immediately). */
@Entity
@Table(name = "bill_payments")
public class BillPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id")
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payee_id")
    private Payee payee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "from_account_id")
    private Account fromAccount;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "scheduled_date", nullable = false)
    private LocalDate scheduledDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BillPaymentStatus status = BillPaymentStatus.SCHEDULED;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "reference_id")
    private String referenceId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected BillPayment() {
    }

    public BillPayment(User owner, Payee payee, Account fromAccount, BigDecimal amount,
                       LocalDate scheduledDate, Instant createdAt) {
        this.owner = owner;
        this.payee = payee;
        this.fromAccount = fromAccount;
        this.amount = amount;
        this.scheduledDate = scheduledDate;
        this.createdAt = createdAt;
    }

    public void markPaid(String referenceId, Instant when) {
        this.status = BillPaymentStatus.PAID;
        this.referenceId = referenceId;
        this.processedAt = when;
    }

    public void markFailed(String reason, Instant when) {
        this.status = BillPaymentStatus.FAILED;
        this.failureReason = reason;
        this.processedAt = when;
    }

    public void cancel() {
        this.status = BillPaymentStatus.CANCELLED;
    }

    public Long getId() { return id; }
    public User getOwner() { return owner; }
    public Payee getPayee() { return payee; }
    public Account getFromAccount() { return fromAccount; }
    public BigDecimal getAmount() { return amount; }
    public LocalDate getScheduledDate() { return scheduledDate; }
    public BillPaymentStatus getStatus() { return status; }
    public String getFailureReason() { return failureReason; }
    public String getReferenceId() { return referenceId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getProcessedAt() { return processedAt; }
    public void setId(Long id) { this.id = id; }
}
