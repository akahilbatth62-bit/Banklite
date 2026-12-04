package ca.banklite.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * An immutable ledger line. We never update or delete these - corrections would be new entries,
 * which is how real banks keep an auditable history.
 */
@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id")
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionType type;

    /** Always positive; {@link #type} says whether it is money in or out. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    private String description;

    /** Free-text "other side": masked account number, payee name, etc. */
    private String counterparty;

    /** Both legs of a transfer share one reference id, so they can be matched up. */
    @Column(name = "reference_id", nullable = false)
    private String referenceId;

    /** True for transfers to another customer - these count toward the daily limit. */
    @Column(name = "external_transfer", nullable = false)
    private boolean externalTransfer;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Transaction() {
    }

    public Transaction(Account account, TransactionType type, BigDecimal amount, BigDecimal balanceAfter,
                       String description, String counterparty, String referenceId,
                       boolean externalTransfer, Instant createdAt) {
        this.account = account;
        this.type = type;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.description = description;
        this.counterparty = counterparty;
        this.referenceId = referenceId;
        this.externalTransfer = externalTransfer;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Account getAccount() { return account; }
    public TransactionType getType() { return type; }
    public BigDecimal getAmount() { return amount; }
    public BigDecimal getBalanceAfter() { return balanceAfter; }
    public String getDescription() { return description; }
    public String getCounterparty() { return counterparty; }
    public String getReferenceId() { return referenceId; }
    public boolean isExternalTransfer() { return externalTransfer; }
    public Instant getCreatedAt() { return createdAt; }
}
