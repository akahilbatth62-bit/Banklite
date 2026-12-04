package ca.banklite.domain;

import jakarta.persistence.*;

import java.time.Instant;

/** A company the customer pays bills to (e.g. Hydro One) plus their customer number with that company. */
@Entity
@Table(name = "payees")
public class Payee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String category;

    @Column(name = "payee_account_number", nullable = false)
    private String payeeAccountNumber;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Payee() {
    }

    public Payee(User owner, String name, String category, String payeeAccountNumber, Instant createdAt) {
        this.owner = owner;
        this.name = name;
        this.category = category;
        this.payeeAccountNumber = payeeAccountNumber;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public User getOwner() { return owner; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public String getPayeeAccountNumber() { return payeeAccountNumber; }
    public Instant getCreatedAt() { return createdAt; }
    public void setId(Long id) { this.id = id; }
}
