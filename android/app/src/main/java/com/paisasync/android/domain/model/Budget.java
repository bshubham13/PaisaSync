package com.paisasync.android.domain.model;

/** Immutable domain model for a monthly expense budget with server-derived spending progress. */
public final class Budget {

    public static final String STATUS_ON_TRACK = "on_track";
    public static final String STATUS_WARNING = "warning";
    public static final String STATUS_EXCEEDED = "exceeded";

    private final String id;
    private final String month;
    private final String categoryId;
    private final long limitPaise;
    private final long spentPaise;
    private final long remainingPaise;
    private final double percentUsed;
    private final String status;
    private final long transactionCount;

    public Budget(
            String id,
            String month,
            String categoryId,
            long limitPaise,
            long spentPaise,
            long remainingPaise,
            double percentUsed,
            String status,
            long transactionCount
    ) {
        this.id = id;
        this.month = month;
        this.categoryId = categoryId;
        this.limitPaise = limitPaise;
        this.spentPaise = spentPaise;
        this.remainingPaise = remainingPaise;
        this.percentUsed = percentUsed;
        this.status = status;
        this.transactionCount = transactionCount;
    }

    public String getId() {
        return id;
    }

    public String getMonth() {
        return month;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public long getLimitPaise() {
        return limitPaise;
    }

    public long getSpentPaise() {
        return spentPaise;
    }

    public long getRemainingPaise() {
        return remainingPaise;
    }

    public double getPercentUsed() {
        return percentUsed;
    }

    public String getStatus() {
        return status;
    }

    public long getTransactionCount() {
        return transactionCount;
    }
}
