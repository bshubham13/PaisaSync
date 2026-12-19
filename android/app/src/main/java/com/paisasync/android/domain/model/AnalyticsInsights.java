package com.paisasync.android.domain.model;

/** Immutable server-derived financial insights (nullable sub-insights preserved without fabrication). */
public final class AnalyticsInsights {
    private final TopCategory topCategory;
    private final LargestExpense largestExpense;
    private final long averageDailySpendPaise;
    private final int activeSpendingDays;
    private final MonthOverMonth monthOverMonth;

    public AnalyticsInsights(
            TopCategory topCategory,
            LargestExpense largestExpense,
            long averageDailySpendPaise,
            int activeSpendingDays,
            MonthOverMonth monthOverMonth
    ) {
        this.topCategory = topCategory;
        this.largestExpense = largestExpense;
        this.averageDailySpendPaise = averageDailySpendPaise;
        this.activeSpendingDays = activeSpendingDays;
        this.monthOverMonth = monthOverMonth;
    }

    public TopCategory getTopCategory() {
        return topCategory;
    }

    public LargestExpense getLargestExpense() {
        return largestExpense;
    }

    public long getAverageDailySpendPaise() {
        return averageDailySpendPaise;
    }

    public int getActiveSpendingDays() {
        return activeSpendingDays;
    }

    public MonthOverMonth getMonthOverMonth() {
        return monthOverMonth;
    }

    public static final class TopCategory {
        private final String categoryId;
        private final String categoryName;
        private final long amountPaise;
        private final double percent;

        public TopCategory(String categoryId, String categoryName, long amountPaise, double percent) {
            this.categoryId = categoryId;
            this.categoryName = categoryName;
            this.amountPaise = amountPaise;
            this.percent = percent;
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
    }

    public static final class LargestExpense {
        private final String merchant;
        private final String categoryId;
        private final String categoryName;
        private final String txDate;
        private final long amountPaise;

        public LargestExpense(String merchant, String categoryId, String categoryName, String txDate, long amountPaise) {
            this.merchant = merchant;
            this.categoryId = categoryId;
            this.categoryName = categoryName;
            this.txDate = txDate;
            this.amountPaise = amountPaise;
        }

        public String getMerchant() {
            return merchant;
        }

        public String getCategoryId() {
            return categoryId;
        }

        public String getCategoryName() {
            return categoryName;
        }

        public String getTxDate() {
            return txDate;
        }

        public long getAmountPaise() {
            return amountPaise;
        }
    }

    public static final class MonthOverMonth {
        private final String currentMonth;
        private final String previousMonth;
        private final long currentExpensesPaise;
        private final long previousExpensesPaise;
        private final long deltaAmountPaise;
        private final Double deltaPercent;

        public MonthOverMonth(
                String currentMonth,
                String previousMonth,
                long currentExpensesPaise,
                long previousExpensesPaise,
                long deltaAmountPaise,
                Double deltaPercent
        ) {
            this.currentMonth = currentMonth;
            this.previousMonth = previousMonth;
            this.currentExpensesPaise = currentExpensesPaise;
            this.previousExpensesPaise = previousExpensesPaise;
            this.deltaAmountPaise = deltaAmountPaise;
            this.deltaPercent = deltaPercent;
        }

        public String getCurrentMonth() {
            return currentMonth;
        }

        public String getPreviousMonth() {
            return previousMonth;
        }

        public long getCurrentExpensesPaise() {
            return currentExpensesPaise;
        }

        public long getPreviousExpensesPaise() {
            return previousExpensesPaise;
        }

        public long getDeltaAmountPaise() {
            return deltaAmountPaise;
        }

        public Double getDeltaPercent() {
            return deltaPercent;
        }
    }
}
