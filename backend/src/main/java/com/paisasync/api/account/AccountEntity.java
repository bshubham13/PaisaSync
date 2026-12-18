package com.paisasync.api.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "accounts")
public class AccountEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID userId;

    @Column(name = "name", nullable = false, length = 40)
    private String name;

    @Column(name = "name_normalized", nullable = false, length = 40)
    private String nameNormalized;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    private AccountType type;

    @Column(name = "opening_balance_paise", nullable = false)
    private long openingBalancePaise;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AccountEntity() {
    }

    public AccountEntity(
            UUID id,
            UUID userId,
            String name,
            String nameNormalized,
            AccountType type,
            long openingBalancePaise
    ) {
        this.id = id;
        this.userId = userId;
        this.name = name;
        this.nameNormalized = nameNormalized;
        this.type = type;
        this.openingBalancePaise = openingBalancePaise;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getNameNormalized() {
        return nameNormalized;
    }

    public AccountType getType() {
        return type;
    }

    public long getOpeningBalancePaise() {
        return openingBalancePaise;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updateDetails(String name, String nameNormalized, AccountType type, long openingBalancePaise) {
        this.name = name;
        this.nameNormalized = nameNormalized;
        this.type = type;
        this.openingBalancePaise = openingBalancePaise;
    }
}
