package com.paisasync.android.data.mapper;

import com.paisasync.android.data.remote.dto.AnalyticsInsightsResponseDto;
import com.paisasync.android.data.remote.dto.CategoryExpenseResponseDto;
import com.paisasync.android.data.remote.dto.FinancialOverviewResponseDto;
import com.paisasync.android.data.remote.dto.MonthlyComparisonResponseDto;
import com.paisasync.android.data.remote.dto.SpendingTrendPointResponseDto;
import com.paisasync.android.data.remote.dto.SpendingTrendResponseDto;
import com.paisasync.android.domain.model.AnalyticsInsights;
import com.paisasync.android.domain.model.CategoryExpense;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.MonthlyComparison;
import com.paisasync.android.domain.model.SpendingTrend;
import java.util.ArrayList;
import java.util.List;

public final class AnalyticsMapper {

    private AnalyticsMapper() {
    }

    public static FinancialOverview fromOverviewDto(FinancialOverviewResponseDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Financial overview response is null");
        }
        assertFiniteNullable(dto.savingsRate, "savingsRate");
        return new FinancialOverview(
                dto.incomePaise,
                dto.expensesPaise,
                dto.savingsPaise,
                dto.savingsRate,
                dto.transactionCount
        );
    }

    public static List<CategoryExpense> fromCategoryExpenseList(List<CategoryExpenseResponseDto> dtos) {
        if (dtos == null) {
            return new ArrayList<>();
        }
        List<CategoryExpense> result = new ArrayList<>(dtos.size());
        for (CategoryExpenseResponseDto dto : dtos) {
            if (dto == null) {
                throw new IllegalArgumentException("Category expense item is null");
            }
            if (isBlank(dto.categoryId) || isBlank(dto.categoryName)) {
                throw new IllegalArgumentException("Category expense item is missing required fields");
            }
            assertFinite(dto.percent, "category percent");
            result.add(new CategoryExpense(
                    dto.categoryId,
                    dto.categoryName,
                    dto.amountPaise,
                    dto.percent,
                    dto.transactionCount
            ));
        }
        return result;
    }

    public static List<MonthlyComparison> fromMonthlyList(List<MonthlyComparisonResponseDto> dtos) {
        if (dtos == null) {
            return new ArrayList<>();
        }
        List<MonthlyComparison> result = new ArrayList<>(dtos.size());
        for (MonthlyComparisonResponseDto dto : dtos) {
            if (dto == null) {
                throw new IllegalArgumentException("Monthly comparison item is null");
            }
            if (isBlank(dto.monthKey) || isBlank(dto.label)) {
                throw new IllegalArgumentException("Monthly comparison item is missing required fields");
            }
            result.add(new MonthlyComparison(
                    dto.monthKey,
                    dto.label,
                    dto.incomePaise,
                    dto.expensesPaise,
                    dto.savingsPaise
            ));
        }
        return result;
    }

    public static SpendingTrend fromTrendDto(SpendingTrendResponseDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Spending trend response is null");
        }
        if (isBlank(dto.granularity)) {
            throw new IllegalArgumentException("Spending trend granularity is required");
        }
        List<SpendingTrend.Point> points = new ArrayList<>();
        if (dto.points != null) {
            for (SpendingTrendPointResponseDto pointDto : dto.points) {
                if (pointDto == null || isBlank(pointDto.key) || isBlank(pointDto.label)) {
                    throw new IllegalArgumentException("Spending trend point is invalid");
                }
                points.add(new SpendingTrend.Point(
                        pointDto.key,
                        pointDto.label,
                        pointDto.expensesPaise,
                        pointDto.transactionCount
                ));
            }
        }
        return new SpendingTrend(dto.granularity, points);
    }

    public static AnalyticsInsights fromInsightsDto(AnalyticsInsightsResponseDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Analytics insights response is null");
        }
        AnalyticsInsights.TopCategory topCategory = null;
        if (dto.topCategory != null) {
            assertFinite(dto.topCategory.percent, "topCategory.percent");
            topCategory = new AnalyticsInsights.TopCategory(
                    dto.topCategory.categoryId,
                    dto.topCategory.categoryName,
                    dto.topCategory.amountPaise,
                    dto.topCategory.percent
            );
        }
        AnalyticsInsights.LargestExpense largestExpense = null;
        if (dto.largestExpense != null) {
            largestExpense = new AnalyticsInsights.LargestExpense(
                    dto.largestExpense.merchant,
                    dto.largestExpense.categoryId,
                    dto.largestExpense.categoryName,
                    dto.largestExpense.txDate,
                    dto.largestExpense.amountPaise
            );
        }
        AnalyticsInsights.MonthOverMonth mom = null;
        if (dto.monthOverMonth != null) {
            assertFiniteNullable(dto.monthOverMonth.deltaPercent, "monthOverMonth.deltaPercent");
            mom = new AnalyticsInsights.MonthOverMonth(
                    dto.monthOverMonth.currentMonth,
                    dto.monthOverMonth.previousMonth,
                    dto.monthOverMonth.currentExpensesPaise,
                    dto.monthOverMonth.previousExpensesPaise,
                    dto.monthOverMonth.deltaAmountPaise,
                    dto.monthOverMonth.deltaPercent
            );
        }
        return new AnalyticsInsights(
                topCategory,
                largestExpense,
                dto.averageDailySpendPaise,
                dto.activeSpendingDays,
                mom
        );
    }

    private static void assertFinite(double value, String field) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(field + " must be finite");
        }
    }

    private static void assertFiniteNullable(Double value, String field) {
        if (value != null) {
            assertFinite(value, field);
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
