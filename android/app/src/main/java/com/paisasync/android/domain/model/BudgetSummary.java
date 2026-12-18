package com.paisasync.android.domain.model;

/** Immutable server-derived aggregate summary across monthly budget items. */
public final class BudgetSummary {
    private final long totalLimitPaise;
    private final long totalSpentPaise;
    private final long totalRemainingPaise;
    private final double percentUsed;
    private final int warningCount;
    private final int exceededCount;

    public BudgetSummary(
            long totalLimitPaise,
            long totalSpentPaise,
            long totalRemainingPaise,
            double percentUsed,
            int warningCount,
            int exceededCount
    ) {
        this.totalLimitPaise = totalLimitPaise;
        this.totalSpentPaise = totalSpentPaise;
        this.totalRemainingPaise = totalRemainingPaise;
        this.percentUsed = percentUsed;
        this.warningCount = warningCount;
        this.exceededCount = exceededCount;
    }

    public long getTotalLimitPaise() {
        return totalLimitPaise;
    }

    public long getTotalSpentPaise() {
        return totalSpentPaise;
    }

    public long getTotalRemainingPaise() {
        return totalRemainingPaise;
    }

    public double getPercentUsed() {
        return percentUsed;
    }

    public int getWarningCount() {
        return warningCount;
    }

    public int getExceededCount() {
        return exceededCount;
    }
}
