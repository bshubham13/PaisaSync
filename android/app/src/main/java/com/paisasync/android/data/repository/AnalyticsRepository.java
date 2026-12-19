package com.paisasync.android.data.repository;

import com.paisasync.android.data.mapper.AnalyticsMapper;
import com.paisasync.android.data.remote.api.AnalyticsApiService;
import com.paisasync.android.data.remote.dto.AnalyticsInsightsResponseDto;
import com.paisasync.android.data.remote.dto.CategoryExpenseResponseDto;
import com.paisasync.android.data.remote.dto.FinancialOverviewResponseDto;
import com.paisasync.android.data.remote.dto.MonthlyComparisonResponseDto;
import com.paisasync.android.data.remote.dto.SpendingTrendResponseDto;
import com.paisasync.android.domain.model.AnalyticsInsights;
import com.paisasync.android.domain.model.CategoryExpense;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.MonthlyComparison;
import com.paisasync.android.domain.model.SpendingTrend;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AnalyticsRepository {

    public static final String TIMEFRAME_ALL = "all";
    public static final String TIMEFRAME_3M = "3m";
    public static final String TIMEFRAME_6M = "6m";
    public static final String TIMEFRAME_12M = "12m";

    private final AnalyticsApiService api;

    public AnalyticsRepository(AnalyticsApiService api) {
        this.api = api;
    }

    public RequestHandle getAvailableMonths(ResultCallback<List<String>> callback) {
        Call<List<String>> call = api.getAvailableMonths();
        call.enqueue(new Callback<List<String>>() {
            @Override
            public void onResponse(Call<List<String>> c, Response<List<String>> response) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<List<String>> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(AccountRepository.toNetworkError(t));
            }
        });
        return call::cancel;
    }

    public RequestHandle getOverview(String timeframe, ResultCallback<FinancialOverview> callback) {
        Call<FinancialOverviewResponseDto> call = api.getOverview(safeTimeframe(timeframe));
        call.enqueue(new Callback<FinancialOverviewResponseDto>() {
            @Override
            public void onResponse(
                    Call<FinancialOverviewResponseDto> c,
                    Response<FinancialOverviewResponseDto> response
            ) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(AnalyticsMapper.fromOverviewDto(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<FinancialOverviewResponseDto> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(AccountRepository.toNetworkError(t));
            }
        });
        return call::cancel;
    }

    public RequestHandle getCategoryExpenses(String timeframe, ResultCallback<List<CategoryExpense>> callback) {
        Call<List<CategoryExpenseResponseDto>> call = api.getCategoryExpenses(safeTimeframe(timeframe));
        call.enqueue(new Callback<List<CategoryExpenseResponseDto>>() {
            @Override
            public void onResponse(
                    Call<List<CategoryExpenseResponseDto>> c,
                    Response<List<CategoryExpenseResponseDto>> response
            ) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(AnalyticsMapper.fromCategoryExpenseList(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<List<CategoryExpenseResponseDto>> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(AccountRepository.toNetworkError(t));
            }
        });
        return call::cancel;
    }

    public RequestHandle getMonthlyComparison(String timeframe, ResultCallback<List<MonthlyComparison>> callback) {
        Call<List<MonthlyComparisonResponseDto>> call = api.getMonthlyComparison(safeTimeframe(timeframe));
        call.enqueue(new Callback<List<MonthlyComparisonResponseDto>>() {
            @Override
            public void onResponse(
                    Call<List<MonthlyComparisonResponseDto>> c,
                    Response<List<MonthlyComparisonResponseDto>> response
            ) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(AnalyticsMapper.fromMonthlyList(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<List<MonthlyComparisonResponseDto>> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(AccountRepository.toNetworkError(t));
            }
        });
        return call::cancel;
    }

    public RequestHandle getSpendingTrend(String timeframe, ResultCallback<SpendingTrend> callback) {
        Call<SpendingTrendResponseDto> call = api.getSpendingTrend(safeTimeframe(timeframe));
        call.enqueue(new Callback<SpendingTrendResponseDto>() {
            @Override
            public void onResponse(
                    Call<SpendingTrendResponseDto> c,
                    Response<SpendingTrendResponseDto> response
            ) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(AnalyticsMapper.fromTrendDto(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<SpendingTrendResponseDto> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(AccountRepository.toNetworkError(t));
            }
        });
        return call::cancel;
    }

    public RequestHandle getInsights(String timeframe, ResultCallback<AnalyticsInsights> callback) {
        Call<AnalyticsInsightsResponseDto> call = api.getInsights(safeTimeframe(timeframe));
        call.enqueue(new Callback<AnalyticsInsightsResponseDto>() {
            @Override
            public void onResponse(
                    Call<AnalyticsInsightsResponseDto> c,
                    Response<AnalyticsInsightsResponseDto> response
            ) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(AnalyticsMapper.fromInsightsDto(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<AnalyticsInsightsResponseDto> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(AccountRepository.toNetworkError(t));
            }
        });
        return call::cancel;
    }

    private static String safeTimeframe(String timeframe) {
        return (timeframe == null || timeframe.trim().isEmpty()) ? TIMEFRAME_ALL : timeframe.trim();
    }
}
