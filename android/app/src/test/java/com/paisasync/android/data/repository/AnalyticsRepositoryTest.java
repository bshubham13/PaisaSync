package com.paisasync.android.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.data.remote.api.AnalyticsApiService;
import com.paisasync.android.data.remote.dto.FinancialOverviewResponseDto;
import com.paisasync.android.data.remote.dto.SpendingTrendResponseDto;
import com.paisasync.android.domain.model.FinancialOverview;
import com.paisasync.android.domain.model.SpendingTrend;
import java.io.IOException;
import okhttp3.MediaType;
import okhttp3.ResponseBody;
import org.junit.Before;
import org.junit.Test;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AnalyticsRepositoryTest {

    private AnalyticsApiService api;
    private AnalyticsRepository repository;

    @Before
    public void setUp() {
        api = mock(AnalyticsApiService.class);
        repository = new AnalyticsRepository(api);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void getOverviewMapsNaNSavingsRateToInvalidResponseError() {
        Call<FinancialOverviewResponseDto> call = mock(Call.class);
        when(api.getOverview(eq("all"))).thenReturn(call);
        FinancialOverviewResponseDto bad = new FinancialOverviewResponseDto();
        bad.savingsRate = Double.NaN;
        doAnswer(invocation -> {
            Callback<FinancialOverviewResponseDto> cb = invocation.getArgument(0);
            cb.onResponse(call, Response.success(bad));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.getOverview("all", new ResultCallback<FinancialOverview>() {
            @Override
            public void onSuccess(FinancialOverview data) {
                throw new AssertionError("Expected mapping error");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNotNull(captured[0]);
        assertEquals("invalid-response", captured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void getTrendParsesServerErrorAndIOException() {
        Call<SpendingTrendResponseDto> call = mock(Call.class);
        when(api.getSpendingTrend(eq("3m"))).thenReturn(call);
        doAnswer(invocation -> {
            Callback<SpendingTrendResponseDto> cb = invocation.getArgument(0);
            ResponseBody body = ResponseBody.create(
                    "{\"status\":500,\"title\":\"Error\",\"detail\":\"Boom\",\"code\":\"internal-error\"}",
                    MediaType.parse("application/problem+json")
            );
            cb.onResponse(call, Response.error(500, body));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.getSpendingTrend("3m", new ResultCallback<SpendingTrend>() {
            @Override
            public void onSuccess(SpendingTrend data) {
                throw new AssertionError("Expected error");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNotNull(captured[0]);
        assertEquals(500, captured[0].getStatus());
        assertEquals("internal-error", captured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void canceledOverviewCallIgnoresFailure() {
        Call<FinancialOverviewResponseDto> call = mock(Call.class);
        when(call.isCanceled()).thenReturn(true);
        when(api.getOverview(eq("all"))).thenReturn(call);
        doAnswer(invocation -> {
            Callback<FinancialOverviewResponseDto> cb = invocation.getArgument(0);
            cb.onFailure(call, new IOException("ignored"));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.getOverview("all", new ResultCallback<FinancialOverview>() {
            @Override
            public void onSuccess(FinancialOverview data) {
                throw new AssertionError("Ignored");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNull(captured[0]);
    }
}
