package com.paisasync.android.data.mapper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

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
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class AnalyticsMapperTest {

    @Test
    public void mapsOverviewPreservingNullableSavingsRate() {
        FinancialOverviewResponseDto dto = new FinancialOverviewResponseDto();
        dto.incomePaise = 0L;
        dto.expensesPaise = 50000L;
        dto.savingsPaise = -50000L;
        dto.savingsRate = null;
        dto.transactionCount = 2L;

        FinancialOverview mapped = AnalyticsMapper.fromOverviewDto(dto);
        assertEquals(0L, mapped.getIncomePaise());
        assertEquals(50000L, mapped.getExpensesPaise());
        assertEquals(-50000L, mapped.getSavingsPaise());
        assertNull(mapped.getSavingsRate());
        assertEquals(2L, mapped.getTransactionCount());
    }

    @Test
    public void mapsCategoriesMonthlyAndTrend() {
        CategoryExpenseResponseDto cat = new CategoryExpenseResponseDto();
        cat.categoryId = "c1";
        cat.categoryName = "Food (archived)";
        cat.amountPaise = 40000L;
        cat.percent = 80.0;
        cat.transactionCount = 3L;
        List<CategoryExpense> categories = AnalyticsMapper.fromCategoryExpenseList(Collections.singletonList(cat));
        assertEquals(1, categories.size());
        assertEquals("Food (archived)", categories.get(0).getCategoryName());

        MonthlyComparisonResponseDto month = new MonthlyComparisonResponseDto();
        month.monthKey = "2026-12";
        month.label = "Dec 2026";
        month.incomePaise = 100000L;
        month.expensesPaise = 40000L;
        month.savingsPaise = 60000L;
        List<MonthlyComparison> monthly = AnalyticsMapper.fromMonthlyList(Collections.singletonList(month));
        assertEquals(60000L, monthly.get(0).getSavingsPaise());

        SpendingTrendPointResponseDto pt = new SpendingTrendPointResponseDto();
        pt.key = "2026-12-01";
        pt.label = "01 Dec";
        pt.expensesPaise = 2000L;
        pt.transactionCount = 1L;
        SpendingTrendResponseDto trendDto = new SpendingTrendResponseDto();
        trendDto.granularity = "daily";
        trendDto.points = Collections.singletonList(pt);
        SpendingTrend trend = AnalyticsMapper.fromTrendDto(trendDto);
        assertEquals("daily", trend.getGranularity());
        assertEquals(1, trend.getPoints().size());
    }

    @Test
    public void mapsInsightsPreservingNullSubInsights() {
        AnalyticsInsightsResponseDto dto = new AnalyticsInsightsResponseDto();
        dto.topCategory = null;
        dto.largestExpense = null;
        dto.averageDailySpendPaise = 0L;
        dto.activeSpendingDays = 0;
        dto.monthOverMonth = new AnalyticsInsightsResponseDto.MonthOverMonthInsightDto();
        dto.monthOverMonth.currentMonth = "2026-12";
        dto.monthOverMonth.previousMonth = "2026-11";
        dto.monthOverMonth.deltaPercent = null;

        AnalyticsInsights mapped = AnalyticsMapper.fromInsightsDto(dto);
        assertNull(mapped.getTopCategory());
        assertNull(mapped.getLargestExpense());
        assertNull(mapped.getMonthOverMonth().getDeltaPercent());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNaNSavingsRate() {
        FinancialOverviewResponseDto dto = new FinancialOverviewResponseDto();
        dto.savingsRate = Double.NaN;
        AnalyticsMapper.fromOverviewDto(dto);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNullOverviewDto() {
        AnalyticsMapper.fromOverviewDto(null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInfiniteCategoryPercent() {
        CategoryExpenseResponseDto cat = new CategoryExpenseResponseDto();
        cat.categoryId = "c1";
        cat.categoryName = "Food";
        cat.percent = Double.POSITIVE_INFINITY;
        AnalyticsMapper.fromCategoryExpenseList(Collections.singletonList(cat));
    }
}
