package com.paisasync.api.analytics;

import com.paisasync.api.analytics.AnalyticsInsightsResponse.LargestExpenseInsight;
import com.paisasync.api.analytics.AnalyticsInsightsResponse.MonthOverMonthInsight;
import com.paisasync.api.analytics.AnalyticsInsightsResponse.TopCategoryInsight;
import com.paisasync.api.analytics.AnalyticsRepository.ActiveDaysRow;
import com.paisasync.api.analytics.AnalyticsRepository.CategoryExpenseRow;
import com.paisasync.api.analytics.AnalyticsRepository.LargestExpenseRow;
import com.paisasync.api.analytics.AnalyticsRepository.MonthlyComparisonRow;
import com.paisasync.api.analytics.AnalyticsRepository.OverviewRow;
import com.paisasync.api.analytics.AnalyticsRepository.TrendRow;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only domain service providing user-scoped financial analytics in integer paise. */
@Service
@Transactional(readOnly = true)
public class AnalyticsService {

    private static final Pattern MONTH_KEY_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");
    private static final DateTimeFormatter MONTH_LABEL_FMT = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_LABEL_FMT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

    private final AnalyticsRepository analyticsRepository;
    private final CurrentUserProvider currentUserProvider;

    public AnalyticsService(AnalyticsRepository analyticsRepository, CurrentUserProvider currentUserProvider) {
        this.analyticsRepository = analyticsRepository;
        this.currentUserProvider = currentUserProvider;
    }

    public List<String> getAvailableMonths() {
        UUID userId = currentUserProvider.getCurrentUserId();
        return analyticsRepository.findAvailableMonths(userId);
    }

    public FinancialOverviewResponse getOverview(String timeframe) {
        UUID userId = currentUserProvider.getCurrentUserId();
        ResolvedTimeframe resolved = resolveTimeframe(userId, timeframe);
        if (resolved.empty()) {
            return new FinancialOverviewResponse(0L, 0L, 0L, null, 0L);
        }

        OverviewRow row = analyticsRepository.summarizeOverview(userId, resolved.fromDate(), resolved.toDateExclusive());
        long incomePaise = row.incomePaise();
        long expensesPaise = row.expensesPaise();
        long savingsPaise = incomePaise - expensesPaise;
        Double savingsRate = incomePaise > 0 ? ((double) savingsPaise / incomePaise) * 100.0 : null;

        return new FinancialOverviewResponse(incomePaise, expensesPaise, savingsPaise, savingsRate, row.transactionCount());
    }

    public List<CategoryExpenseResponse> getCategoryExpenses(String timeframe) {
        UUID userId = currentUserProvider.getCurrentUserId();
        ResolvedTimeframe resolved = resolveTimeframe(userId, timeframe);
        if (resolved.empty()) {
            return List.of();
        }

        List<CategoryExpenseRow> rows = analyticsRepository.summarizeCategoryExpenses(
                userId, resolved.fromDate(), resolved.toDateExclusive()
        );
        long totalPaise = rows.stream().mapToLong(CategoryExpenseRow::amountPaise).sum();
        if (totalPaise == 0L) {
            return List.of();
        }

        return rows.stream()
                .map(row -> new CategoryExpenseResponse(
                        row.categoryId(),
                        row.categoryName(),
                        row.amountPaise(),
                        ((double) row.amountPaise() / totalPaise) * 100.0,
                        row.transactionCount()
                ))
                .toList();
    }

    public List<MonthlyComparisonResponse> getMonthlyComparison(String timeframe) {
        UUID userId = currentUserProvider.getCurrentUserId();
        ResolvedTimeframe resolved = resolveTimeframe(userId, timeframe);
        if (resolved.empty()) {
            return List.of();
        }

        List<MonthlyComparisonRow> rows = analyticsRepository.summarizeMonthlyComparison(
                userId, resolved.fromDate(), resolved.toDateExclusive()
        );
        return rows.stream()
                .map(row -> new MonthlyComparisonResponse(
                        row.monthKey(),
                        formatMonthLabel(row.monthKey()),
                        row.incomePaise(),
                        row.expensesPaise(),
                        row.incomePaise() - row.expensesPaise()
                ))
                .toList();
    }

    public SpendingTrendResponse getSpendingTrend(String timeframe) {
        UUID userId = currentUserProvider.getCurrentUserId();
        ResolvedTimeframe resolved = resolveTimeframe(userId, timeframe);
        if (resolved.empty()) {
            TrendGranularity defaultGranularity = resolved.isExactMonth() || "3m".equals(resolved.normalized())
                    ? TrendGranularity.daily
                    : TrendGranularity.monthly;
            return new SpendingTrendResponse(defaultGranularity, List.of());
        }

        long monthsInRange = resolved.monthsInRange();
        boolean useDaily = resolved.isExactMonth() || "3m".equals(resolved.normalized()) || monthsInRange <= 2;
        TrendGranularity granularity = useDaily ? TrendGranularity.daily : TrendGranularity.monthly;

        List<TrendRow> rows = analyticsRepository.summarizeSpendingTrend(
                userId, resolved.fromDate(), resolved.toDateExclusive(), useDaily
        );
        List<SpendingTrendPointResponse> points = rows.stream()
                .map(row -> new SpendingTrendPointResponse(
                        row.key(),
                        useDaily ? formatDayLabel(row.key()) : formatMonthLabel(row.key()),
                        row.expensesPaise(),
                        row.transactionCount()
                ))
                .toList();

        return new SpendingTrendResponse(granularity, points);
    }

    public AnalyticsInsightsResponse getInsights(String timeframe) {
        UUID userId = currentUserProvider.getCurrentUserId();
        ResolvedTimeframe resolved = resolveTimeframe(userId, timeframe);
        if (resolved.empty()) {
            return new AnalyticsInsightsResponse(null, null, 0L, 0, null);
        }

        List<CategoryExpenseResponse> categories = buildCategoryResponses(
                analyticsRepository.summarizeCategoryExpenses(userId, resolved.fromDate(), resolved.toDateExclusive())
        );
        TopCategoryInsight topCategory = categories.isEmpty()
                ? null
                : new TopCategoryInsight(
                        categories.get(0).categoryId(),
                        categories.get(0).categoryName(),
                        categories.get(0).amountPaise(),
                        categories.get(0).percent()
                );

        Optional<LargestExpenseRow> largestRow = analyticsRepository.findLargestExpense(
                userId, resolved.fromDate(), resolved.toDateExclusive()
        );
        LargestExpenseInsight largestExpense = largestRow
                .map(r -> new LargestExpenseInsight(
                        r.merchant(),
                        r.categoryId(),
                        r.categoryName(),
                        r.txDate(),
                        r.amountPaise()
                ))
                .orElse(null);

        ActiveDaysRow activeDays = analyticsRepository.summarizeActiveSpendingDays(
                userId, resolved.fromDate(), resolved.toDateExclusive()
        );
        int activeSpendingDays = activeDays.activeDays();
        long averageDailySpendPaise = activeSpendingDays > 0
                ? Math.round((double) activeDays.totalPaise() / activeSpendingDays)
                : 0L;

        List<MonthlyComparisonRow> monthly = analyticsRepository.summarizeMonthlyComparison(
                userId, resolved.fromDate(), resolved.toDateExclusive()
        );
        MonthOverMonthInsight monthOverMonth = null;
        if (monthly.size() >= 2) {
            MonthlyComparisonRow prev = monthly.get(monthly.size() - 2);
            MonthlyComparisonRow curr = monthly.get(monthly.size() - 1);
            long deltaPaise = curr.expensesPaise() - prev.expensesPaise();
            Double deltaPercent = prev.expensesPaise() > 0
                    ? ((double) deltaPaise / prev.expensesPaise()) * 100.0
                    : null;
            monthOverMonth = new MonthOverMonthInsight(
                    formatMonthLabel(curr.monthKey()),
                    formatMonthLabel(prev.monthKey()),
                    curr.expensesPaise(),
                    prev.expensesPaise(),
                    deltaPaise,
                    deltaPercent
            );
        }

        return new AnalyticsInsightsResponse(
                topCategory,
                largestExpense,
                averageDailySpendPaise,
                activeSpendingDays,
                monthOverMonth
        );
    }

    private ResolvedTimeframe resolveTimeframe(UUID userId, String rawTimeframe) {
        String normalized = rawTimeframe == null || rawTimeframe.isBlank() ? "all" : rawTimeframe.trim();

        if ("all".equals(normalized)) {
            List<String> allMonths = analyticsRepository.findAvailableMonths(userId);
            return new ResolvedTimeframe(normalized, false, allMonths.isEmpty(), null, null, allMonths.size());
        }

        if ("3m".equals(normalized) || "6m".equals(normalized) || "12m".equals(normalized)) {
            int span = switch (normalized) {
                case "3m" -> 3;
                case "6m" -> 6;
                default -> 12;
            };
            List<String> allMonths = analyticsRepository.findAvailableMonths(userId);
            if (allMonths.isEmpty()) {
                return new ResolvedTimeframe(normalized, false, true, null, null, 0);
            }
            YearMonth latest = YearMonth.parse(allMonths.get(allMonths.size() - 1));
            YearMonth start = latest.minusMonths(span - 1L);
            String startKey = start.toString();
            String latestKey = latest.toString();
            long inRange = allMonths.stream()
                    .filter(m -> m.compareTo(startKey) >= 0 && m.compareTo(latestKey) <= 0)
                    .count();
            return new ResolvedTimeframe(
                    normalized,
                    false,
                    inRange == 0,
                    start.atDay(1),
                    latest.plusMonths(1).atDay(1),
                    inRange
            );
        }

        if (MONTH_KEY_PATTERN.matcher(normalized).matches()) {
            YearMonth ym = YearMonth.parse(normalized);
            return new ResolvedTimeframe(
                    normalized,
                    true,
                    false,
                    ym.atDay(1),
                    ym.plusMonths(1).atDay(1),
                    1
            );
        }

        throw new DomainException(
                HttpStatus.BAD_REQUEST,
                "invalid-parameter",
                "Invalid timeframe '" + rawTimeframe + "'. Expected all, 3m, 6m, 12m, or YYYY-MM"
        );
    }

    private static List<CategoryExpenseResponse> buildCategoryResponses(List<CategoryExpenseRow> rows) {
        long totalPaise = rows.stream().mapToLong(CategoryExpenseRow::amountPaise).sum();
        if (totalPaise == 0L) {
            return List.of();
        }
        return rows.stream()
                .map(row -> new CategoryExpenseResponse(
                        row.categoryId(),
                        row.categoryName(),
                        row.amountPaise(),
                        ((double) row.amountPaise() / totalPaise) * 100.0,
                        row.transactionCount()
                ))
                .toList();
    }

    private static String formatMonthLabel(String monthKey) {
        return YearMonth.parse(monthKey).format(MONTH_LABEL_FMT);
    }

    private static String formatDayLabel(String isoDate) {
        return LocalDate.parse(isoDate).format(DAY_LABEL_FMT);
    }

    private record ResolvedTimeframe(
            String normalized,
            boolean isExactMonth,
            boolean empty,
            LocalDate fromDate,
            LocalDate toDateExclusive,
            long monthsInRange
    ) {
    }
}
