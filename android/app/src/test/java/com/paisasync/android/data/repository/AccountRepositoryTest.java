package com.paisasync.android.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.data.remote.api.AccountApiService;
import com.paisasync.android.data.remote.dto.AccountResponseDto;
import com.paisasync.android.domain.model.Account;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Collections;
import java.util.List;
import okhttp3.MediaType;
import okhttp3.ResponseBody;
import org.junit.Before;
import org.junit.Test;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AccountRepositoryTest {

    private AccountApiService api;
    private AccountRepository repository;

    @Before
    public void setUp() {
        api = mock(AccountApiService.class);
        repository = new AccountRepository(api);
    }

    @Test
    public void networkErrorClassificationMapsExpectedCodes() {
        assertEquals("network-timeout", AccountRepository.toNetworkError(new SocketTimeoutException()).getCode());
        assertEquals("network-unreachable", AccountRepository.toNetworkError(new UnknownHostException()).getCode());
        assertEquals("network-connect-failed", AccountRepository.toNetworkError(new ConnectException()).getCode());
        assertEquals("network-error", AccountRepository.toNetworkError(new IOException("io")).getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void listAccountsParsesProblemDetailOnConflict() {
        Call<List<AccountResponseDto>> call = mock(Call.class);
        when(api.listAccounts()).thenReturn(call);
        doAnswer(invocation -> {
            Callback<List<AccountResponseDto>> cb = invocation.getArgument(0);
            ResponseBody body = ResponseBody.create(
                    "{\"status\":409,\"title\":\"Conflict\",\"detail\":\"Duplicate name\",\"code\":\"account-already-exists\"}",
                    MediaType.parse("application/problem+json")
            );
            cb.onResponse(call, Response.error(409, body));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> data) {
                throw new AssertionError("Expected error");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNotNull(captured[0]);
        assertEquals(409, captured[0].getStatus());
        assertEquals("account-already-exists", captured[0].getCode());
        assertEquals("Duplicate name", captured[0].getMessage());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void listAccountsReturnsMappingErrorForInvalidDto() {
        Call<List<AccountResponseDto>> call = mock(Call.class);
        when(api.listAccounts()).thenReturn(call);
        doAnswer(invocation -> {
            Callback<List<AccountResponseDto>> cb = invocation.getArgument(0);
            cb.onResponse(call, Response.success(Collections.singletonList(new AccountResponseDto())));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> data) {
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
    public void canceledListCallIgnoresFailureCallback() {
        Call<List<AccountResponseDto>> call = mock(Call.class);
        when(call.isCanceled()).thenReturn(true);
        when(api.listAccounts()).thenReturn(call);
        doAnswer(invocation -> {
            Callback<List<AccountResponseDto>> cb = invocation.getArgument(0);
            cb.onFailure(call, new SocketTimeoutException());
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> data) {
                throw new AssertionError("Should be ignored");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNull(captured[0]);
    }
}
