package com.paisasync.api.analytics;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.common.exception.GlobalExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = AnalyticsController.class)
@Import(GlobalExceptionHandler.class)
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnalyticsService analyticsService;

    @Test
    void exposesAllSixEndpointsWithDefaultAllTimeframe() throws Exception {
        when(analyticsService.getAvailableMonths()).thenReturn(List.of("2026-11", "2026-12"));
        when(analyticsService.getOverview("all")).thenReturn(new FinancialOverviewResponse(100_000L, 40_000L, 60_000L, 60.0, 5L));
        when(analyticsService.getCategoryExpenses("all")).thenReturn(List.of());
        when(analyticsService.getMonthlyComparison("all")).thenReturn(List.of());
        when(analyticsService.getSpendingTrend("all")).thenReturn(new SpendingTrendResponse(TrendGranularity.monthly, List.of()));
        when(analyticsService.getInsights("all")).thenReturn(new AnalyticsInsightsResponse(null, null, 0L, 0, null));

        mockMvc.perform(get("/api/v1/analytics/months"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("2026-11"));

        mockMvc.perform(get("/api/v1/analytics/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incomePaise").value(100_000))
                .andExpect(jsonPath("$.savingsRate").value(60.0));

        mockMvc.perform(get("/api/v1/analytics/categories")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/analytics/monthly")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/analytics/trend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.granularity").value("monthly"));
        mockMvc.perform(get("/api/v1/analytics/insights")).andExpect(status().isOk());

        verify(analyticsService).getOverview("all");
    }

    @Test
    void propagatesInvalidTimeframeAs400ProblemDetail() throws Exception {
        when(analyticsService.getOverview("bad"))
                .thenThrow(new DomainException(HttpStatus.BAD_REQUEST, "invalid-parameter", "Invalid timeframe"));

        mockMvc.perform(get("/api/v1/analytics/overview").param("timeframe", "bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-parameter"));
    }
}
