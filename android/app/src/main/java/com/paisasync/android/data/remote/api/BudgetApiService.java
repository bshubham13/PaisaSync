package com.paisasync.android.data.remote.api;

import com.paisasync.android.data.remote.dto.BudgetListResponseDto;
import com.paisasync.android.data.remote.dto.BudgetProgressResponseDto;
import com.paisasync.android.data.remote.dto.BudgetRequestDto;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface BudgetApiService {

    @GET("api/v1/budgets")
    Call<BudgetListResponseDto> listBudgets(@Query("month") String month);

    @GET("api/v1/budgets/{id}")
    Call<BudgetProgressResponseDto> getBudget(@Path("id") String id);

    @POST("api/v1/budgets")
    Call<BudgetProgressResponseDto> createBudget(@Body BudgetRequestDto request);

    @PUT("api/v1/budgets/{id}")
    Call<BudgetProgressResponseDto> updateBudget(@Path("id") String id, @Body BudgetRequestDto request);

    @DELETE("api/v1/budgets/{id}")
    Call<Void> deleteBudget(@Path("id") String id);
}
