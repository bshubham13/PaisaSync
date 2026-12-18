package com.paisasync.api.transaction;

/** Financial classification of a transaction matching the database CHECK constraint. */
public enum TransactionClassification {
    EXPENSE,
    INCOME,
    TRANSFER,
    LOAN_RECEIVED;

    public LegacyTransactionType defaultLegacyType() {
        return switch (this) {
            case EXPENSE, TRANSFER -> LegacyTransactionType.debit;
            case INCOME, LOAN_RECEIVED -> LegacyTransactionType.credit;
        };
    }
}
