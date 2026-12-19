package com.paisasync.api.restore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "import_preview_tokens")
public class ImportPreviewTokenEntity {

    @Id
    @Column(name = "token", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID token;

    @Column(name = "user_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID userId;

    @Column(name = "import_type", nullable = false, length = 16)
    private String importType;

    @Column(name = "file_sha256", nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String fileSha256;

    @Column(name = "workspace_fingerprint", nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String workspaceFingerprint;

    @Column(name = "batch_id", nullable = false, updatable = false, columnDefinition = "BINARY(16)")
    private UUID batchId;

    @Column(name = "response_json", nullable = false, columnDefinition = "LONGTEXT")
    private String responseJson;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "committed_at", nullable = false, updatable = false, insertable = false)
    private Instant committedAt;

    protected ImportPreviewTokenEntity() {
    }

    public ImportPreviewTokenEntity(
            UUID token,
            UUID userId,
            String importType,
            String fileSha256,
            String workspaceFingerprint,
            UUID batchId,
            String responseJson,
            Instant expiresAt
    ) {
        this.token = token;
        this.userId = userId;
        this.importType = importType;
        this.fileSha256 = fileSha256;
        this.workspaceFingerprint = workspaceFingerprint;
        this.batchId = batchId;
        this.responseJson = responseJson;
        this.expiresAt = expiresAt;
    }

    public UUID getToken() {
        return token;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getFileSha256() {
        return fileSha256;
    }

    public UUID getBatchId() {
        return batchId;
    }

    public String getResponseJson() {
        return responseJson;
    }
}
