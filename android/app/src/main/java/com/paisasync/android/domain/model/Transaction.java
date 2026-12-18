package com.paisasync.android.domain.model;

/** Immutable domain model representing a single logical transaction. */
public final class Transaction {

    public static final String EXPENSE = "EXPENSE";
    public static final String INCOME = "INCOME";
    public static final String TRANSFER = "TRANSFER";
    public static final String LOAN_RECEIVED = "LOAN_RECEIVED";

    public static final String LEGACY_DEBIT = "debit";
    public static final String LEGACY_CREDIT = "credit";

    private final String id;
    private final String classification;
    private final String legacyType;
    private final long amountPaise;
    private final String merchant;
    private final String txDate;
    private final String categoryId;
    private final String accountId;
    private final String fromAccountId;
    private final String toAccountId;
    private final String description;

    public Transaction(
            String id,
            String classification,
            String legacyType,
            long amountPaise,
            String merchant,
            String txDate,
            String categoryId,
            String accountId,
            String fromAccountId,
            String toAccountId,
            String description
    ) {
        this.id = id;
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

    /** Exact backend legacyType mapping matching TransactionClassification.defaultLegacyType(). */
    public static String defaultLegacyTypeFor(String classification) {
        if (INCOME.equals(classification) || LOAN_RECEIVED.equals(classification)) {
            return LEGACY_CREDIT;
        }
        if (EXPENSE.equals(classification) || TRANSFER.equals(classification)) {
            return LEGACY_DEBIT;
        }
        throw new IllegalArgumentException("Unsupported transaction classification: " + classification);
    }

    public String getId() {
        return id;
    }

    public String getClassification() {
        return classification;
    }

    public String getLegacyType() {
        return legacyType;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public String getMerchant() {
        return merchant;
    }

    public String getTxDate() {
        return txDate;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public String getAccountId() {
        return accountId;
    }

    public String getFromAccountId() {
        return fromAccountId;
    }

    public String getToAccountId() {
        return toAccountId;
    }

    public String getDescription() {
        return description;
    }

    public boolean isTransfer() {
        return TRANSFER.equals(classification);
    }

    public boolean isIncome() {
        return INCOME.equals(classification);
    }

    public boolean isLoanReceived() {
        return LOAN_RECEIVED.equals(classification);
    }
}
