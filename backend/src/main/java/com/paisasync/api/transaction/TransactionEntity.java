package com.paisasync.api.transaction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "transactions")
public class TransactionEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "classification", nullable = false, length = 20)
    private TransactionClassification classification;

    @Enumerated(EnumType.STRING)
    @Column(name = "legacy_type", nullable = false, length = 10)
    private LegacyTransactionType legacyType;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(name = "merchant", nullable = false, length = 120)
    private String merchant;

    @Column(name = "tx_date", nullable = false)
    private LocalDate txDate;

    @Column(name = "category_id", columnDefinition = "BINARY(16)")
    private UUID categoryId;

    @Column(name = "account_id", columnDefinition = "BINARY(16)")
    private UUID accountId;

    @Column(name = "from_account_id", columnDefinition = "BINARY(16)")
    private UUID fromAccountId;

    @Column(name = "to_account_id", columnDefinition = "BINARY(16)")
    private UUID toAccountId;

    @Column(name = "description", length = 240)
    private String description;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TransactionEntity() {
    }

    public TransactionEntity(
            UUID id,
            UUID userId,
            TransactionClassification classification,
            LegacyTransactionType legacyType,
            long amountPaise,
            String merchant,
            LocalDate txDate,
            UUID categoryId,
            UUID accountId,
            UUID fromAccountId,
            UUID toAccountId,
            String description
    ) {
        this.id = id;
        this.userId = userId;
        this.classification = classification;
        this.legacyType = legacyType;
        this.amountPaise = amountPaise;
        this.merchant = merchant;
        this.txDate = txDate;
        this.categoryId = categoryId;
        this.accountId = accountId;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.description = description;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public TransactionClassification getClassification() {
        return classification;
    }

    public LegacyTransactionType getLegacyType() {
        return legacyType;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public String getMerchant() {
        return merchant;
    }

    public LocalDate getTxDate() {
        return txDate;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getFromAccountId() {
        return fromAccountId;
    }

    public UUID getToAccountId() {
        return toAccountId;
    }

    public String getDescription() {
        return description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updateDetails(
            TransactionClassification classification,
            LegacyTransactionType legacyType,
            long amountPaise,
            String merchant,
            LocalDate txDate,
            UUID categoryId,
            UUID accountId,
            UUID fromAccountId,
            UUID toAccountId,
            String description
    ) {
        this.classification = classification;
        this.legacyType = legacyType;
        this.amountPaise = amountPaise;
        this.merchant = merchant;
        this.txDate = txDate;
        this.categoryId = categoryId;
        this.accountId = accountId;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.description = description;
    }
}
