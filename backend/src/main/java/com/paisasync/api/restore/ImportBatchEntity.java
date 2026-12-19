package com.paisasync.api.restore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "import_batches")
public class ImportBatchEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID userId;

    @Column(name = "import_type", nullable = false, length = 16)
    private String importType;

    @Column(name = "target_account_id", columnDefinition = "BINARY(16)")
    private UUID targetAccountId;

    @Column(name = "file_sha256", nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String fileSha256;

    @Column(name = "workspace_fingerprint", nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String workspaceFingerprint;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "created_count", nullable = false)
    private int createdCount;

    @Column(name = "skipped_count", nullable = false)
    private int skippedCount;

    @Column(name = "conflict_resolved_count", nullable = false)
    private int conflictResolvedCount;

    @Column(name = "created_at", nullable = false, updatable = false, insertable = false)
    private Instant createdAt;

    protected ImportBatchEntity() {
    }

    public ImportBatchEntity(
            UUID id,
            UUID userId,
            String importType,
            UUID targetAccountId,
            String fileSha256,
            String workspaceFingerprint,
            String status,
            int createdCount,
            int skippedCount,
            int conflictResolvedCount
    ) {
        this.id = id;
        this.userId = userId;
        this.importType = importType;
        this.targetAccountId = targetAccountId;
        this.fileSha256 = fileSha256;
        this.workspaceFingerprint = workspaceFingerprint;
        this.status = status;
        this.createdCount = createdCount;
        this.skippedCount = skippedCount;
        this.conflictResolvedCount = conflictResolvedCount;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getImportType() {
        return importType;
    }

    public UUID getTargetAccountId() {
        return targetAccountId;
    }

    public String getFileSha256() {
        return fileSha256;
    }

    public String getWorkspaceFingerprint() {
        return workspaceFingerprint;
    }

    public String getStatus() {
        return status;
    }

    public int getCreatedCount() {
        return createdCount;
    }

    public int getSkippedCount() {
        return skippedCount;
    }

    public int getConflictResolvedCount() {
        return conflictResolvedCount;
    }
}
