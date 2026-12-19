package com.paisasync.android.data.repository;

import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.ApiErrorParser;
import com.paisasync.android.data.mapper.AccountMapper;
import com.paisasync.android.data.remote.api.AccountApiService;
import com.paisasync.android.data.remote.dto.AccountRequestDto;
import com.paisasync.android.data.remote.dto.AccountResponseDto;
import com.paisasync.android.domain.model.Account;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.List;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AccountRepository {

    private final AccountApiService api;

    public AccountRepository(AccountApiService api) {
        this.api = api;
    }

    public RequestHandle listAccounts(ResultCallback<List<Account>> callback) {
        Call<List<AccountResponseDto>> call = api.listAccounts();
        call.enqueue(new Callback<List<AccountResponseDto>>() {
            @Override
            public void onResponse(Call<List<AccountResponseDto>> c, Response<List<AccountResponseDto>> response) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(AccountMapper.fromDtoList(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(toMappingError(ex));
                    }
                } else {
                    callback.onError(parseError(response));
                }
            }

            @Override
            public void onFailure(Call<List<AccountResponseDto>> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(toNetworkError(t));
            }
        });
        return call::cancel;
    }

    public void createAccount(String name, String type, long openingBalancePaise, ResultCallback<Account> callback) {
        api.createAccount(new AccountRequestDto(name, type, openingBalancePaise)).enqueue(singleCallback(callback));
    }

    public void updateAccount(
            String id,
            String name,
            String type,
            long openingBalancePaise,
            ResultCallback<Account> callback
    ) {
        api.updateAccount(id, new AccountRequestDto(name, type, openingBalancePaise)).enqueue(singleCallback(callback));
    }

    public void deleteAccount(String id, ResultCallback<Void> callback) {
        api.deleteAccount(id).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess(null);
                } else {
                    callback.onError(parseError(response));
                }
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                callback.onError(toNetworkError(t));
            }
        });
    }

    private Callback<AccountResponseDto> singleCallback(ResultCallback<Account> callback) {
        return new Callback<AccountResponseDto>() {
            @Override
            public void onResponse(Call<AccountResponseDto> call, Response<AccountResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(AccountMapper.fromDto(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(toMappingError(ex));
                    }
                } else {
                    callback.onError(parseError(response));
                }
            }

            @Override
            public void onFailure(Call<AccountResponseDto> call, Throwable t) {
                callback.onError(toNetworkError(t));
            }
        };
    }

    static ApiError parseError(Response<?> response) {
        String raw = null;
        try (ResponseBody errBody = response.errorBody()) {
            if (errBody != null) {
                raw = errBody.string();
            }
        } catch (IOException ignored) {
            raw = null;
        }
        return ApiErrorParser.parse(response.code(), raw, response.message());
    }

    static ApiError toMappingError(IllegalArgumentException ex) {
        String msg = ex.getMessage() != null ? ex.getMessage() : "Invalid response from server";
        return new ApiError(0, "Invalid Response", msg, "invalid-response", null);
    }

    static ApiError toNetworkError(Throwable t) {
        String msg;
        String code;
        if (t instanceof SocketTimeoutException) {
            msg = "Server timed out. Please retry.";
            code = "network-timeout";
        } else if (t instanceof UnknownHostException) {
            msg = "Cannot resolve PaisaSync server. Check your internet connection or server URL.";
            code = "network-unreachable";
        } else if (t instanceof ConnectException) {
            msg = "Cannot connect to PaisaSync server. Ensure the backend is running.";
            code = "network-connect-failed";
        } else if (t instanceof IOException) {
            msg = "Network error communicating with PaisaSync server. Check your connection.";
            code = "network-error";
        } else {
            msg = (t != null && t.getMessage() != null) ? t.getMessage() : "Unexpected network error";
            code = "network-error";
        }
        return new ApiError(0, "Network Error", msg, code, null);
    }
}
