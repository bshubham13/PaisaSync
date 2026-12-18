package com.paisasync.android.data.remote.dto;

public class AnalyticsInsightsResponseDto {
    public TopCategoryInsightDto topCategory;
    public LargestExpenseInsightDto largestExpense;
    public long averageDailySpendPaise;
    public int activeSpendingDays;
    public MonthOverMonthInsightDto monthOverMonth;

    public static class TopCategoryInsightDto {
        public String categoryId;
        public String categoryName;
        public long amountPaise;
        public double percent;
    }

    public static class LargestExpenseInsightDto {
        public String merchant;
        public String categoryId;
        public String categoryName;
        public String txDate;
        public long amountPaise;
    }

    public static class MonthOverMonthInsightDto {
        public String currentMonth;
        public String previousMonth;
        public long currentExpensesPaise;
        public long previousExpensesPaise;
        public long deltaAmountPaise;
        public Double deltaPercent;
    }
}
