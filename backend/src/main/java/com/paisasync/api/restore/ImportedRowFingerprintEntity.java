package com.paisasync.api.restore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "imported_row_fingerprints")
public class ImportedRowFingerprintEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID id;

    @Column(name = "batch_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID batchId;

    @Column(name = "user_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID userId;

    @Column(name = "row_fingerprint", nullable = false, updatable = false, length = 64, columnDefinition = "CHAR(64)")
    private String rowFingerprint;

    @Column(name = "transaction_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID transactionId;

    protected ImportedRowFingerprintEntity() {
    }

    public ImportedRowFingerprintEntity(
            UUID id,
            UUID batchId,
            UUID userId,
            String rowFingerprint,
            UUID transactionId
    ) {
        this.id = id;
        this.batchId = batchId;
        this.userId = userId;
        this.rowFingerprint = rowFingerprint;
        this.transactionId = transactionId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBatchId() {
        return batchId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getRowFingerprint() {
        return rowFingerprint;
    }

    public UUID getTransactionId() {
        return transactionId;
    }
}
