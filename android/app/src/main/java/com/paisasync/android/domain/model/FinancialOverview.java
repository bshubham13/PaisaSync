package com.paisasync.android.domain.model;

/** Immutable server-derived financial overview (INCOME and EXPENSE only). */
public final class FinancialOverview {
    private final long incomePaise;
    private final long expensesPaise;
    private final long savingsPaise;
    private final Double savingsRate;
    private final long transactionCount;

    public FinancialOverview(
            long incomePaise,
            long expensesPaise,
            long savingsPaise,
            Double savingsRate,
            long transactionCount
    ) {
        this.incomePaise = incomePaise;
        this.expensesPaise = expensesPaise;
        this.savingsPaise = savingsPaise;
        this.savingsRate = savingsRate;
        this.transactionCount = transactionCount;
    }

    public long getIncomePaise() {
        return incomePaise;
    }

    public long getExpensesPaise() {
        return expensesPaise;
    }

    public long getSavingsPaise() {
        return savingsPaise;
    }

    public Double getSavingsRate() {
        return savingsRate;
    }

    public long getTransactionCount() {
        return transactionCount;
    }
}
