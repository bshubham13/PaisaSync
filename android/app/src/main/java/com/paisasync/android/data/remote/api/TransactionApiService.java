package com.paisasync.android.data.remote.api;

import com.paisasync.android.data.remote.dto.PagedTransactionResponseDto;
import com.paisasync.android.data.remote.dto.TransactionRequestDto;
import com.paisasync.android.data.remote.dto.TransactionResponseDto;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface TransactionApiService {

    @GET("api/v1/transactions")
    Call<PagedTransactionResponseDto> listTransactions(
            @Query("classification") String classification,
            @Query("accountId") String accountId,
            @Query("categoryId") String categoryId,
            @Query("fromDate") String fromDate,
            @Query("toDate") String toDate,
            @Query("q") String q,
            @Query("page") int page,
            @Query("size") int size,
            @Query("sort") String sort
    );

    @GET("api/v1/transactions/{id}")
    Call<TransactionResponseDto> getTransaction(@Path("id") String id);

    @POST("api/v1/transactions")
    Call<TransactionResponseDto> createTransaction(@Body TransactionRequestDto request);

    @PUT("api/v1/transactions/{id}")
    Call<TransactionResponseDto> updateTransaction(@Path("id") String id, @Body TransactionRequestDto request);

    @DELETE("api/v1/transactions/{id}")
    Call<Void> deleteTransaction(@Path("id") String id);
}
