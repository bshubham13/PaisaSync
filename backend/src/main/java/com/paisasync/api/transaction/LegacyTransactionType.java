package com.paisasync.api.transaction;

/** Legacy account-level direction matching the database CHECK constraint. */
public enum LegacyTransactionType {
    debit,
    credit;

    public TransactionClassification defaultClassification() {
        return this == credit ? TransactionClassification.INCOME : TransactionClassification.EXPENSE;
    }
}
