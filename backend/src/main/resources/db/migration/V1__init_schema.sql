-- PaisaSync V1: Initial relational schema
-- UUID primary/foreign keys stored as BINARY(16); all monetary amounts stored as BIGINT paise.

CREATE TABLE users (
    id BINARY(16) NOT NULL,
    email VARCHAR(255) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE accounts (
    id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    name VARCHAR(40) NOT NULL,
    name_normalized VARCHAR(40) NOT NULL,
    type VARCHAR(16) NOT NULL,
    opening_balance_paise BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_accounts PRIMARY KEY (id),
    CONSTRAINT fk_accounts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT uq_accounts_user_name UNIQUE (user_id, name_normalized),
    CONSTRAINT chk_accounts_type CHECK (type IN ('bank', 'savings', 'wallet', 'cash')),
    CONSTRAINT chk_accounts_opening_balance CHECK (opening_balance_paise >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE categories (
    id BINARY(16) NOT NULL,
    user_id BINARY(16) NULL,
    code VARCHAR(64) NULL,
    name VARCHAR(40) NOT NULL,
    name_normalized VARCHAR(40) NOT NULL,
    type VARCHAR(16) NOT NULL,
    is_built_in BOOLEAN NOT NULL DEFAULT FALSE,
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    icon_key VARCHAR(32) NOT NULL,
    accent_class VARCHAR(64) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_categories PRIMARY KEY (id),
    CONSTRAINT fk_categories_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT uq_categories_code UNIQUE (code),
    CONSTRAINT uq_categories_user_type_name UNIQUE (user_id, type, name_normalized),
    CONSTRAINT chk_categories_type CHECK (type IN ('expense', 'income')),
    CONSTRAINT chk_categories_ownership CHECK (
        (is_built_in = TRUE AND user_id IS NULL AND code IS NOT NULL)
        OR (is_built_in = FALSE AND user_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE transactions (
    id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    classification VARCHAR(20) NOT NULL,
    legacy_type VARCHAR(10) NOT NULL,
    amount_paise BIGINT NOT NULL,
    merchant VARCHAR(120) NOT NULL,
    tx_date DATE NOT NULL,
    category_id BINARY(16) NULL,
    account_id BINARY(16) NULL,
    from_account_id BINARY(16) NULL,
    to_account_id BINARY(16) NULL,
    description VARCHAR(240) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_transactions PRIMARY KEY (id),
    CONSTRAINT fk_transactions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transactions_category FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transactions_account FOREIGN KEY (account_id) REFERENCES accounts (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transactions_from_account FOREIGN KEY (from_account_id) REFERENCES accounts (id) ON DELETE RESTRICT,
    CONSTRAINT fk_transactions_to_account FOREIGN KEY (to_account_id) REFERENCES accounts (id) ON DELETE RESTRICT,
    CONSTRAINT chk_transactions_amount CHECK (amount_paise > 0),
    CONSTRAINT chk_transactions_classification CHECK (
        classification IN ('EXPENSE', 'INCOME', 'TRANSFER', 'LOAN_RECEIVED')
    ),
    CONSTRAINT chk_transactions_legacy_type CHECK (legacy_type IN ('debit', 'credit')),
    CONSTRAINT chk_transactions_structure CHECK (
        (
            classification = 'EXPENSE'
            AND legacy_type = 'debit'
            AND category_id IS NOT NULL
            AND account_id IS NOT NULL
            AND from_account_id IS NULL
            AND to_account_id IS NULL
        )
        OR (
            classification = 'INCOME'
            AND legacy_type = 'credit'
            AND category_id IS NOT NULL
            AND account_id IS NOT NULL
            AND from_account_id IS NULL
            AND to_account_id IS NULL
        )
        OR (
            classification = 'TRANSFER'
            AND legacy_type = 'debit'
            AND category_id IS NULL
            AND account_id IS NULL
            AND from_account_id IS NOT NULL
            AND to_account_id IS NOT NULL
            AND from_account_id <> to_account_id
        )
        OR (
            classification = 'LOAN_RECEIVED'
            AND legacy_type = 'credit'
            AND category_id IS NULL
            AND account_id IS NOT NULL
            AND from_account_id IS NULL
            AND to_account_id IS NULL
        )
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_transactions_user_date ON transactions (user_id, tx_date DESC, id DESC);
CREATE INDEX idx_transactions_user_class_date ON transactions (user_id, classification, tx_date);
CREATE INDEX idx_transactions_account ON transactions (account_id);
CREATE INDEX idx_transactions_from_account ON transactions (from_account_id);
CREATE INDEX idx_transactions_to_account ON transactions (to_account_id);
CREATE INDEX idx_transactions_category ON transactions (category_id);

CREATE TABLE budgets (
    id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    month_key CHAR(7) NOT NULL,
    category_id BINARY(16) NOT NULL,
    limit_paise BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT pk_budgets PRIMARY KEY (id),
    CONSTRAINT fk_budgets_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_budgets_category FOREIGN KEY (category_id) REFERENCES categories (id) ON DELETE RESTRICT,
    CONSTRAINT uq_budgets_user_month_category UNIQUE (user_id, month_key, category_id),
    CONSTRAINT chk_budgets_month_key CHECK (month_key REGEXP '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT chk_budgets_limit CHECK (limit_paise > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_budgets_user_month ON budgets (user_id, month_key);
