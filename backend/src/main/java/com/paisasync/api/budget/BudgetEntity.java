package com.paisasync.api.budget;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "budgets")
public class BudgetEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID userId;

    @Column(name = "month_key", nullable = false, length = 7, columnDefinition = "CHAR(7)")
    private String monthKey;

    @Column(name = "category_id", nullable = false, columnDefinition = "BINARY(16)")
    private UUID categoryId;

    @Column(name = "limit_paise", nullable = false)
    private long limitPaise;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BudgetEntity() {
    }

    public BudgetEntity(UUID id, UUID userId, String monthKey, UUID categoryId, long limitPaise) {
        this.id = id;
        this.userId = userId;
        this.monthKey = monthKey;
        this.categoryId = categoryId;
        this.limitPaise = limitPaise;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getMonthKey() {
        return monthKey;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public long getLimitPaise() {
        return limitPaise;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updateDetails(String monthKey, UUID categoryId, long limitPaise) {
        this.monthKey = monthKey;
        this.categoryId = categoryId;
        this.limitPaise = limitPaise;
    }
}
