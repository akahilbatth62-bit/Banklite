package ca.banklite.domain;

import ca.banklite.exception.AccountFrozenException;
import ca.banklite.exception.InsufficientFundsException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A bank account. Balance-changing methods live here (a "rich" domain model) so the
 * core rules - no overdraft, frozen accounts can't move money - are enforced in one place.
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_number", nullable = false, unique = true)
    private String accountNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountType type;

    private String nickname;

    /** BigDecimal, never double: 0.1 + 0.2 must equal 0.3 exactly when it's money. */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO.setScale(2);

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountStatus status = AccountStatus.ACTIVE;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id")
    private User owner;

    /** Optimistic-locking version: a second writer with a stale copy gets an error instead of a lost update. */
    @Version
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Account() {
    }

    public Account(String accountNumber, AccountType type, User owner, Instant createdAt) {
        this.accountNumber = accountNumber;
        this.type = type;
        this.owner = owner;
        this.createdAt = createdAt;
    }

    public void credit(BigDecimal amount) {
        requireActive();
        balance = balance.add(amount);
    }

    public void debit(BigDecimal amount) {
        requireActive();
        // compareTo, not equals: BigDecimal.equals also compares scale (100.0 != 100.00).
        if (balance.compareTo(amount) < 0) {
            throw new InsufficientFundsException(accountNumber);
        }
        balance = balance.subtract(amount);
    }

    public void requireActive() {
        if (status == AccountStatus.FROZEN) {
            throw new AccountFrozenException(accountNumber);
        }
    }

    public boolean isOwnedBy(Long userId) {
        return owner.getId().equals(userId);
    }

    /** "00123-4567890" -> "****7890" so other customers' account numbers are never fully exposed. */
    public String getMaskedNumber() {
        return "****" + accountNumber.substring(accountNumber.length() - 4);
    }

    public String getDisplayName() {
        return nickname != null ? nickname : (type == AccountType.CHEQUING ? "Chequing" : "Savings");
    }

    public Long getId() { return id; }
    public String getAccountNumber() { return accountNumber; }
    public AccountType getType() { return type; }
    public String getNickname() { return nickname; }
    public BigDecimal getBalance() { return balance; }
    public AccountStatus getStatus() { return status; }
    public User getOwner() { return owner; }
    public Instant getCreatedAt() { return createdAt; }

    public void setId(Long id) { this.id = id; }
    public void setNickname(String nickname) { this.nickname = nickname; }
    public void setStatus(AccountStatus status) { this.status = status; }
    /** Used by the demo-data seeder only; real code changes balances through credit/debit. */
    public void setBalance(BigDecimal balance) { this.balance = balance; }
}
