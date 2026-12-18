package com.paisasync.api.analytics;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** REST controller exposing read-only financial analytics endpoints. */
@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/months")
    public List<String> getAvailableMonths() {
        return analyticsService.getAvailableMonths();
    }

    @GetMapping("/overview")
    public FinancialOverviewResponse getOverview(@RequestParam(defaultValue = "all") String timeframe) {
        return analyticsService.getOverview(timeframe);
    }

    @GetMapping("/categories")
    public List<CategoryExpenseResponse> getCategoryExpenses(@RequestParam(defaultValue = "all") String timeframe) {
        return analyticsService.getCategoryExpenses(timeframe);
    }

    @GetMapping("/monthly")
    public List<MonthlyComparisonResponse> getMonthlyComparison(@RequestParam(defaultValue = "all") String timeframe) {
        return analyticsService.getMonthlyComparison(timeframe);
    }

    @GetMapping("/trend")
    public SpendingTrendResponse getSpendingTrend(@RequestParam(defaultValue = "all") String timeframe) {
        return analyticsService.getSpendingTrend(timeframe);
    }

    @GetMapping("/insights")
    public AnalyticsInsightsResponse getInsights(@RequestParam(defaultValue = "all") String timeframe) {
        return analyticsService.getInsights(timeframe);
    }
}
