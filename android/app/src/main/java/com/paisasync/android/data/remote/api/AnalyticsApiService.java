package com.paisasync.android.data.remote.api;

import com.paisasync.android.data.remote.dto.AnalyticsInsightsResponseDto;
import com.paisasync.android.data.remote.dto.CategoryExpenseResponseDto;
import com.paisasync.android.data.remote.dto.FinancialOverviewResponseDto;
import com.paisasync.android.data.remote.dto.MonthlyComparisonResponseDto;
import com.paisasync.android.data.remote.dto.SpendingTrendResponseDto;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

public interface AnalyticsApiService {

    @GET("api/v1/analytics/months")
    Call<List<String>> getAvailableMonths();

    @GET("api/v1/analytics/overview")
    Call<FinancialOverviewResponseDto> getOverview(@Query("timeframe") String timeframe);

    @GET("api/v1/analytics/categories")
    Call<List<CategoryExpenseResponseDto>> getCategoryExpenses(@Query("timeframe") String timeframe);

    @GET("api/v1/analytics/monthly")
    Call<List<MonthlyComparisonResponseDto>> getMonthlyComparison(@Query("timeframe") String timeframe);

    @GET("api/v1/analytics/trend")
    Call<SpendingTrendResponseDto> getSpendingTrend(@Query("timeframe") String timeframe);

    @GET("api/v1/analytics/insights")
    Call<AnalyticsInsightsResponseDto> getInsights(@Query("timeframe") String timeframe);
}
