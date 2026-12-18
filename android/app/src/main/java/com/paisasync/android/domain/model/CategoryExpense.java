package com.paisasync.android.domain.model;

/** Immutable category-wise EXPENSE breakdown entry. */
public final class CategoryExpense {
    private final String categoryId;
    private final String categoryName;
    private final long amountPaise;
    private final double percent;
    private final long transactionCount;

    public CategoryExpense(
            String categoryId,
            String categoryName,
            long amountPaise,
            double percent,
            long transactionCount
    ) {
        this.categoryId = categoryId;
        this.categoryName = categoryName;
        this.amountPaise = amountPaise;
        this.percent = percent;
        this.transactionCount = transactionCount;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public long getAmountPaise() {
        return amountPaise;
    }

    public double getPercent() {
        return percent;
    }

    public long getTransactionCount() {
        return transactionCount;
    }
}
