package com.paisasync.android.data.remote.api;

import com.paisasync.android.data.remote.dto.AccountRequestDto;
import com.paisasync.android.data.remote.dto.AccountResponseDto;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;

public interface AccountApiService {

    @GET("api/v1/accounts")
    Call<List<AccountResponseDto>> listAccounts();

    @GET("api/v1/accounts/{id}")
    Call<AccountResponseDto> getAccount(@Path("id") String id);

    @POST("api/v1/accounts")
    Call<AccountResponseDto> createAccount(@Body AccountRequestDto request);

    @PUT("api/v1/accounts/{id}")
    Call<AccountResponseDto> updateAccount(@Path("id") String id, @Body AccountRequestDto request);

    @DELETE("api/v1/accounts/{id}")
    Call<Void> deleteAccount(@Path("id") String id);
}
