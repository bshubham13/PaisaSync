package com.paisasync.android.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.data.remote.api.TransactionApiService;
import com.paisasync.android.data.remote.dto.PagedTransactionResponseDto;
import com.paisasync.android.data.remote.dto.TransactionResponseDto;
import com.paisasync.android.domain.model.TransactionPage;
import java.net.ConnectException;
import java.util.Collections;
import okhttp3.MediaType;
import okhttp3.ResponseBody;
import org.junit.Before;
import org.junit.Test;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class TransactionRepositoryTest {

    private TransactionApiService api;
    private TransactionRepository repository;

    @Before
    public void setUp() {
        api = mock(TransactionApiService.class);
        repository = new TransactionRepository(api);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void listTransactionsMapsConnectException() {
        Call<PagedTransactionResponseDto> call = mock(Call.class);
        when(api.listTransactions(any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any()))
                .thenReturn(call);
        doAnswer(invocation -> {
            Callback<PagedTransactionResponseDto> cb = invocation.getArgument(0);
            cb.onFailure(call, new ConnectException("refused"));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listTransactions(null, null, null, null, null, null, 0, 20, null,
                new ResultCallback<TransactionPage>() {
                    @Override
                    public void onSuccess(TransactionPage data) {
                        throw new AssertionError("Expected error");
                    }

                    @Override
                    public void onError(ApiError error) {
                        captured[0] = error;
                    }
                });

        assertNotNull(captured[0]);
        assertEquals("network-connect-failed", captured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void listTransactionsRejectsInvalidTransactionItem() {
        Call<PagedTransactionResponseDto> call = mock(Call.class);
        when(api.listTransactions(any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any()))
                .thenReturn(call);
        PagedTransactionResponseDto page = new PagedTransactionResponseDto();
        page.items = Collections.singletonList(new TransactionResponseDto());
        doAnswer(invocation -> {
            Callback<PagedTransactionResponseDto> cb = invocation.getArgument(0);
            cb.onResponse(call, Response.success(page));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listTransactions(null, null, null, null, null, null, 0, 20, null,
                new ResultCallback<TransactionPage>() {
                    @Override
                    public void onSuccess(TransactionPage data) {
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
    public void listTransactionsParsesBadRequestProblemDetail() {
        Call<PagedTransactionResponseDto> call = mock(Call.class);
        when(api.listTransactions(any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any()))
                .thenReturn(call);
        doAnswer(invocation -> {
            Callback<PagedTransactionResponseDto> cb = invocation.getArgument(0);
            ResponseBody body = ResponseBody.create(
                    "{\"status\":400,\"title\":\"Bad Request\",\"detail\":\"Invalid sort\",\"code\":\"invalid-parameter\"}",
                    MediaType.parse("application/problem+json")
            );
            cb.onResponse(call, Response.error(400, body));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listTransactions(null, null, null, null, null, null, 0, 20, "bad",
                new ResultCallback<TransactionPage>() {
                    @Override
                    public void onSuccess(TransactionPage data) {
                        throw new AssertionError("Expected error");
                    }

                    @Override
                    public void onError(ApiError error) {
                        captured[0] = error;
                    }
                });

        assertNotNull(captured[0]);
        assertEquals(400, captured[0].getStatus());
        assertEquals("invalid-parameter", captured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void canceledListCallIsIgnored() {
        Call<PagedTransactionResponseDto> call = mock(Call.class);
        when(call.isCanceled()).thenReturn(true);
        when(api.listTransactions(any(), any(), any(), any(), any(), any(), anyInt(), anyInt(), any()))
                .thenReturn(call);
        doAnswer(invocation -> {
            Callback<PagedTransactionResponseDto> cb = invocation.getArgument(0);
            cb.onFailure(call, new ConnectException("ignored"));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listTransactions(null, null, null, null, null, null, 0, 20, null,
                new ResultCallback<TransactionPage>() {
                    @Override
                    public void onSuccess(TransactionPage data) {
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
