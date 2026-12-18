package com.paisasync.android.data.remote.api;

import com.paisasync.android.data.remote.dto.CategoryResponseDto;
import com.paisasync.android.data.remote.dto.CreateCategoryRequestDto;
import com.paisasync.android.data.remote.dto.RenameCategoryRequestDto;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface CategoryApiService {

    @GET("api/v1/categories")
    Call<List<CategoryResponseDto>> listCategories(
            @Query("type") String type,
            @Query("includeArchived") boolean includeArchived
    );

    @GET("api/v1/categories/{id}")
    Call<CategoryResponseDto> getCategory(@Path("id") String id);

    @POST("api/v1/categories")
    Call<CategoryResponseDto> createCategory(@Body CreateCategoryRequestDto request);

    @PATCH("api/v1/categories/{id}")
    Call<CategoryResponseDto> renameCategory(@Path("id") String id, @Body RenameCategoryRequestDto request);

    @POST("api/v1/categories/{id}/archive")
    Call<CategoryResponseDto> archiveCategory(@Path("id") String id);

    @POST("api/v1/categories/{id}/restore")
    Call<CategoryResponseDto> restoreCategory(@Path("id") String id);

    @DELETE("api/v1/categories/{id}")
    Call<Void> deleteCategory(@Path("id") String id);
}
