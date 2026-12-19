package com.paisasync.android.domain.model;

import java.util.Collections;
import java.util.List;

/** Immutable adaptive daily/monthly EXPENSE spending trend series. */
public final class SpendingTrend {
    private final String granularity;
    private final List<Point> points;

    public SpendingTrend(String granularity, List<Point> points) {
        this.granularity = granularity;
        this.points = points != null ? Collections.unmodifiableList(points) : Collections.emptyList();
    }

    public String getGranularity() {
        return granularity;
    }

    public List<Point> getPoints() {
        return points;
    }

    public static final class Point {
        private final String key;
        private final String label;
        private final long expensesPaise;
        private final long transactionCount;

        public Point(String key, String label, long expensesPaise, long transactionCount) {
            this.key = key;
            this.label = label;
            this.expensesPaise = expensesPaise;
            this.transactionCount = transactionCount;
        }

        public String getKey() {
            return key;
        }

        public String getLabel() {
            return label;
        }

        public long getExpensesPaise() {
            return expensesPaise;
        }

        public long getTransactionCount() {
            return transactionCount;
        }
    }
}
