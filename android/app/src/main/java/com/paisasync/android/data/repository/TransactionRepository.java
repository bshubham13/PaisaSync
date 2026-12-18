package com.paisasync.android.data.repository;

import com.paisasync.android.data.mapper.TransactionMapper;
import com.paisasync.android.data.remote.api.TransactionApiService;
import com.paisasync.android.data.remote.dto.PagedTransactionResponseDto;
import com.paisasync.android.data.remote.dto.TransactionRequestDto;
import com.paisasync.android.data.remote.dto.TransactionResponseDto;
import com.paisasync.android.domain.model.Transaction;
import com.paisasync.android.domain.model.TransactionPage;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class TransactionRepository {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final String DEFAULT_SORT = "txDate,desc";

    private final TransactionApiService api;

    public TransactionRepository(TransactionApiService api) {
        this.api = api;
    }

    public RequestHandle listTransactions(
            String classification,
            String accountId,
            String categoryId,
            String fromDate,
            String toDate,
            String query,
            int page,
            int size,
            String sort,
            ResultCallback<TransactionPage> callback
    ) {
        Call<PagedTransactionResponseDto> call = api.listTransactions(
                classification,
                accountId,
                categoryId,
                fromDate,
                toDate,
                query,
                page,
                size,
                sort != null ? sort : DEFAULT_SORT
        );
        call.enqueue(new Callback<PagedTransactionResponseDto>() {
            @Override
            public void onResponse(
                    Call<PagedTransactionResponseDto> c,
                    Response<PagedTransactionResponseDto> response
            ) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(TransactionMapper.fromPageDto(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<PagedTransactionResponseDto> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(AccountRepository.toNetworkError(t));
            }
        });
        return call::cancel;
    }

    public void createTransaction(TransactionRequestDto request, ResultCallback<Transaction> callback) {
        api.createTransaction(request).enqueue(singleCallback(callback));
    }

    public void updateTransaction(String id, TransactionRequestDto request, ResultCallback<Transaction> callback) {
        api.updateTransaction(id, request).enqueue(singleCallback(callback));
    }

    public void deleteTransaction(String id, ResultCallback<Void> callback) {
        api.deleteTransaction(id).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(Call<Void> call, Response<Void> response) {
                if (response.isSuccessful()) {
                    callback.onSuccess(null);
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<Void> call, Throwable t) {
                callback.onError(AccountRepository.toNetworkError(t));
            }
        });
    }

    private Callback<TransactionResponseDto> singleCallback(ResultCallback<Transaction> callback) {
        return new Callback<TransactionResponseDto>() {
            @Override
            public void onResponse(Call<TransactionResponseDto> call, Response<TransactionResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(TransactionMapper.fromDto(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<TransactionResponseDto> call, Throwable t) {
                callback.onError(AccountRepository.toNetworkError(t));
            }
        };
    }
}
