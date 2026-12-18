package com.paisasync.android.domain.model;

/** Immutable monthly income vs. expense comparison point. */
public final class MonthlyComparison {
    private final String monthKey;
    private final String label;
    private final long incomePaise;
    private final long expensesPaise;
    private final long savingsPaise;

    public MonthlyComparison(
            String monthKey,
            String label,
            long incomePaise,
            long expensesPaise,
            long savingsPaise
    ) {
        this.monthKey = monthKey;
        this.label = label;
        this.incomePaise = incomePaise;
        this.expensesPaise = expensesPaise;
        this.savingsPaise = savingsPaise;
    }

    public String getMonthKey() {
        return monthKey;
    }

    public String getLabel() {
        return label;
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
}
