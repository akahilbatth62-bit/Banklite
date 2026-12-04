package ca.banklite.domain;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * JWTs are stateless, so "logout" needs a deny-list: the token's id (jti) is stored here
 * until the token would have expired anyway.
 */
@Entity
@Table(name = "revoked_tokens")
public class RevokedToken {

    @Id
    private String jti;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected RevokedToken() {
    }

    public RevokedToken(String jti, Instant expiresAt) {
        this.jti = jti;
        this.expiresAt = expiresAt;
    }

    public String getJti() { return jti; }
    public Instant getExpiresAt() { return expiresAt; }
}
