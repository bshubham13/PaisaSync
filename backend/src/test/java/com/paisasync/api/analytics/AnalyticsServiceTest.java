package com.paisasync.api.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paisasync.api.analytics.AnalyticsRepository.ActiveDaysRow;
import com.paisasync.api.analytics.AnalyticsRepository.MonthlyComparisonRow;
import com.paisasync.api.analytics.AnalyticsRepository.OverviewRow;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class AnalyticsServiceTest {

    private AnalyticsRepository analyticsRepository;
    private AnalyticsService analyticsService;
    private UUID userId;

    @BeforeEach
    void setUp() {
        analyticsRepository = mock(AnalyticsRepository.class);
        CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
        userId = CurrentUserProvider.DEV_USER_ID;
        when(currentUserProvider.getCurrentUserId()).thenReturn(userId);
        analyticsService = new AnalyticsService(analyticsRepository, currentUserProvider);
    }

    @Test
    void returnsEmptyResponsesWhenNoTransactionsExist() {
        when(analyticsRepository.findAvailableMonths(userId)).thenReturn(List.of());

        FinancialOverviewResponse overview = analyticsService.getOverview("all");
        assertThat(overview.incomePaise()).isZero();
        assertThat(overview.expensesPaise()).isZero();
        assertThat(overview.savingsRate()).isNull();
        assertThat(overview.transactionCount()).isZero();

        assertThat(analyticsService.getCategoryExpenses("3m")).isEmpty();
        assertThat(analyticsService.getMonthlyComparison("6m")).isEmpty();
        assertThat(analyticsService.getSpendingTrend("3m").granularity()).isEqualTo(TrendGranularity.daily);
        assertThat(analyticsService.getSpendingTrend("all").granularity()).isEqualTo(TrendGranularity.monthly);

        AnalyticsInsightsResponse insights = analyticsService.getInsights("all");
        assertThat(insights.topCategory()).isNull();
        assertThat(insights.largestExpense()).isNull();
        assertThat(insights.averageDailySpendPaise()).isZero();
        assertThat(insights.monthOverMonth()).isNull();
    }

    @Test
    void rejectsInvalidTimeframeAndAnchorsRelativeTimeframeToLatestMonth() {
        assertThatThrownBy(() -> analyticsService.getOverview("2026-13"))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(de.getCode()).isEqualTo("invalid-parameter");
                });

        when(analyticsRepository.findAvailableMonths(userId))
                .thenReturn(List.of("2025-01", "2025-02", "2025-03", "2025-04"));
        when(analyticsRepository.summarizeOverview(eq(userId), any(), any()))
                .thenReturn(new OverviewRow(0L, 15_000L, 2L));

        FinancialOverviewResponse overview = analyticsService.getOverview("3m");
        assertThat(overview.savingsRate()).isNull();
        assertThat(overview.savingsPaise()).isEqualTo(-15_000L);

        verify(analyticsRepository).summarizeOverview(
                userId,
                LocalDate.of(2025, 2, 1),
                LocalDate.of(2025, 5, 1)
        );
    }

    @Test
    void monthOverMonthDeltaPercentIsNullWhenPreviousMonthExpensesAreZero() {
        when(analyticsRepository.findAvailableMonths(userId)).thenReturn(List.of("2026-11", "2026-12"));
        when(analyticsRepository.summarizeCategoryExpenses(eq(userId), any(), any())).thenReturn(List.of());
        when(analyticsRepository.findLargestExpense(eq(userId), any(), any())).thenReturn(Optional.empty());
        when(analyticsRepository.summarizeActiveSpendingDays(eq(userId), any(), any()))
                .thenReturn(new ActiveDaysRow(10_000L, 2));
        when(analyticsRepository.summarizeMonthlyComparison(eq(userId), any(), any()))
                .thenReturn(List.of(
                        new MonthlyComparisonRow("2026-11", 50_000L, 0L),
                        new MonthlyComparisonRow("2026-12", 50_000L, 10_000L)
                ));

        AnalyticsInsightsResponse insights = analyticsService.getInsights("all");
        assertThat(insights.averageDailySpendPaise()).isEqualTo(5_000L);
        assertThat(insights.activeSpendingDays()).isEqualTo(2);
        assertThat(insights.monthOverMonth()).isNotNull();
        assertThat(insights.monthOverMonth().deltaAmountPaise()).isEqualTo(10_000L);
        assertThat(insights.monthOverMonth().deltaPercent()).isNull();
    }
}
