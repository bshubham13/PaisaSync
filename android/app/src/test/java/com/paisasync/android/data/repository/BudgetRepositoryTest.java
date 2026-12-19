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
import com.paisasync.android.data.remote.api.BudgetApiService;
import com.paisasync.android.data.remote.dto.BudgetListResponseDto;
import com.paisasync.android.domain.model.BudgetList;
import java.net.SocketTimeoutException;
import okhttp3.MediaType;
import okhttp3.ResponseBody;
import org.junit.Before;
import org.junit.Test;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BudgetRepositoryTest {

    private BudgetApiService api;
    private BudgetRepository repository;

    @Before
    public void setUp() {
        api = mock(BudgetApiService.class);
        repository = new BudgetRepository(api);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void listBudgetsMapsTimeoutError() {
        Call<BudgetListResponseDto> call = mock(Call.class);
        when(api.listBudgets(eq("2026-12"))).thenReturn(call);
        doAnswer(invocation -> {
            Callback<BudgetListResponseDto> cb = invocation.getArgument(0);
            cb.onFailure(call, new SocketTimeoutException());
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listBudgets("2026-12", new ResultCallback<BudgetList>() {
            @Override
            public void onSuccess(BudgetList data) {
                throw new AssertionError("Expected error");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNotNull(captured[0]);
        assertEquals("network-timeout", captured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void listBudgetsReturnsMappingErrorWhenSummaryMissing() {
        Call<BudgetListResponseDto> call = mock(Call.class);
        when(api.listBudgets(eq("2026-12"))).thenReturn(call);
        doAnswer(invocation -> {
            Callback<BudgetListResponseDto> cb = invocation.getArgument(0);
            cb.onResponse(call, Response.success(new BudgetListResponseDto()));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listBudgets("2026-12", new ResultCallback<BudgetList>() {
            @Override
            public void onSuccess(BudgetList data) {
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
    public void listBudgetsParsesProblemDetail() {
        Call<BudgetListResponseDto> call = mock(Call.class);
        when(api.listBudgets(eq("bad"))).thenReturn(call);
        doAnswer(invocation -> {
            Callback<BudgetListResponseDto> cb = invocation.getArgument(0);
            ResponseBody body = ResponseBody.create(
                    "{\"status\":400,\"title\":\"Bad Request\",\"detail\":\"Invalid month\",\"code\":\"invalid-month\"}",
                    MediaType.parse("application/problem+json")
            );
            cb.onResponse(call, Response.error(400, body));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listBudgets("bad", new ResultCallback<BudgetList>() {
            @Override
            public void onSuccess(BudgetList data) {
                throw new AssertionError("Expected error");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNotNull(captured[0]);
        assertEquals(400, captured[0].getStatus());
        assertEquals("invalid-month", captured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void canceledListCallIsIgnored() {
        Call<BudgetListResponseDto> call = mock(Call.class);
        when(call.isCanceled()).thenReturn(true);
        when(api.listBudgets(eq("2026-12"))).thenReturn(call);
        doAnswer(invocation -> {
            Callback<BudgetListResponseDto> cb = invocation.getArgument(0);
            cb.onFailure(call, new SocketTimeoutException());
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listBudgets("2026-12", new ResultCallback<BudgetList>() {
            @Override
            public void onSuccess(BudgetList data) {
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
