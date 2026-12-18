package com.paisasync.android.data.repository;

import com.paisasync.android.data.mapper.BudgetMapper;
import com.paisasync.android.data.remote.api.BudgetApiService;
import com.paisasync.android.data.remote.dto.BudgetListResponseDto;
import com.paisasync.android.data.remote.dto.BudgetProgressResponseDto;
import com.paisasync.android.data.remote.dto.BudgetRequestDto;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.BudgetList;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class BudgetRepository {

    private final BudgetApiService api;

    public BudgetRepository(BudgetApiService api) {
        this.api = api;
    }

    public RequestHandle listBudgets(String month, ResultCallback<BudgetList> callback) {
        Call<BudgetListResponseDto> call = api.listBudgets(month);
        call.enqueue(new Callback<BudgetListResponseDto>() {
            @Override
            public void onResponse(Call<BudgetListResponseDto> c, Response<BudgetListResponseDto> response) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(BudgetMapper.fromListDto(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<BudgetListResponseDto> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(AccountRepository.toNetworkError(t));
            }
        });
        return call::cancel;
    }

    public void createBudget(String month, String categoryId, long limitPaise, ResultCallback<Budget> callback) {
        api.createBudget(new BudgetRequestDto(month, categoryId, limitPaise)).enqueue(singleCallback(callback));
    }

    public void updateBudget(
            String id,
            String month,
            String categoryId,
            long limitPaise,
            ResultCallback<Budget> callback
    ) {
        api.updateBudget(id, new BudgetRequestDto(month, categoryId, limitPaise)).enqueue(singleCallback(callback));
    }

    public void deleteBudget(String id, ResultCallback<Void> callback) {
        api.deleteBudget(id).enqueue(new Callback<Void>() {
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

    private Callback<BudgetProgressResponseDto> singleCallback(ResultCallback<Budget> callback) {
        return new Callback<BudgetProgressResponseDto>() {
            @Override
            public void onResponse(Call<BudgetProgressResponseDto> call, Response<BudgetProgressResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(BudgetMapper.fromDto(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<BudgetProgressResponseDto> call, Throwable t) {
                callback.onError(AccountRepository.toNetworkError(t));
            }
        };
    }
}
