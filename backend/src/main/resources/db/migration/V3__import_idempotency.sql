-- PaisaSync V3: Import & restore idempotency, preview token replay, and row-fingerprint tables

CREATE TABLE import_batches (
    id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    import_type VARCHAR(16) NOT NULL,
    target_account_id BINARY(16) NULL,
    file_sha256 CHAR(64) NOT NULL,
    workspace_fingerprint CHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_count INT NOT NULL DEFAULT 0,
    skipped_count INT NOT NULL DEFAULT 0,
    conflict_resolved_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_import_batches PRIMARY KEY (id),
    CONSTRAINT fk_import_batches_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_import_batches_account FOREIGN KEY (target_account_id) REFERENCES accounts (id) ON DELETE RESTRICT,
    CONSTRAINT chk_import_batches_type CHECK (import_type IN ('JSON_RESTORE', 'CSV_IMPORT')),
    CONSTRAINT chk_import_batches_status CHECK (status IN ('COMMITTED', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_import_batches_user_sha ON import_batches (user_id, file_sha256);
CREATE INDEX idx_import_batches_user_created ON import_batches (user_id, created_at DESC);

CREATE TABLE import_preview_tokens (
    token BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    import_type VARCHAR(16) NOT NULL,
    file_sha256 CHAR(64) NOT NULL,
    workspace_fingerprint CHAR(64) NOT NULL,
    batch_id BINARY(16) NOT NULL,
    response_json LONGTEXT NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    committed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_import_preview_tokens PRIMARY KEY (token),
    CONSTRAINT fk_preview_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_preview_tokens_batch FOREIGN KEY (batch_id) REFERENCES import_batches (id) ON DELETE RESTRICT,
    CONSTRAINT chk_preview_tokens_type CHECK (import_type IN ('JSON_RESTORE', 'CSV_IMPORT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_preview_tokens_user_exp ON import_preview_tokens (user_id, expires_at);

CREATE TABLE imported_row_fingerprints (
    id BINARY(16) NOT NULL,
    batch_id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    row_fingerprint CHAR(64) NOT NULL,
    transaction_id BINARY(16) NOT NULL,
    CONSTRAINT pk_imported_row_fingerprints PRIMARY KEY (id),
    CONSTRAINT fk_imported_row_fp_batch FOREIGN KEY (batch_id) REFERENCES import_batches (id) ON DELETE RESTRICT,
    CONSTRAINT fk_imported_row_fp_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_imported_row_fp_tx FOREIGN KEY (transaction_id) REFERENCES transactions (id) ON DELETE RESTRICT,
    CONSTRAINT uq_imported_row_fp UNIQUE (user_id, row_fingerprint)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
