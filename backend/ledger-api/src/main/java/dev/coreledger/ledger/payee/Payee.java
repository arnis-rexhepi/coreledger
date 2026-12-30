package dev.coreledger.ledger.payee;

import dev.coreledger.ledger.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Someone a customer pays often, saved under a nickname that only that customer sees. */
@Entity
@Table(name = "payees")
public class Payee extends BaseEntity {

    @Column(nullable = false)
    private UUID customerId;

    @Column(nullable = false)
    private UUID accountId;

    @Column(nullable = false)
    private String nickname;

    @Column(nullable = false)
    private Instant createdAt;

    protected Payee() {}

    public Payee(UUID customerId, UUID accountId, String nickname, Instant createdAt) {
        this.customerId = customerId;
        this.accountId = accountId;
        this.nickname = nickname.trim();
        this.createdAt = createdAt;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getNickname() {
        return nickname;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
