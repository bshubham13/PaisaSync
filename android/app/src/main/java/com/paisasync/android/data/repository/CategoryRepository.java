package com.paisasync.android.data.repository;

import com.paisasync.android.data.mapper.CategoryMapper;
import com.paisasync.android.data.remote.api.CategoryApiService;
import com.paisasync.android.data.remote.dto.CategoryResponseDto;
import com.paisasync.android.data.remote.dto.CreateCategoryRequestDto;
import com.paisasync.android.data.remote.dto.RenameCategoryRequestDto;
import com.paisasync.android.domain.model.Category;
import java.util.List;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class CategoryRepository {

    private final CategoryApiService api;

    public CategoryRepository(CategoryApiService api) {
        this.api = api;
    }

    public RequestHandle listCategories(String type, boolean includeArchived, ResultCallback<List<Category>> callback) {
        Call<List<CategoryResponseDto>> call = api.listCategories(type, includeArchived);
        call.enqueue(new Callback<List<CategoryResponseDto>>() {
            @Override
            public void onResponse(Call<List<CategoryResponseDto>> c, Response<List<CategoryResponseDto>> response) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(CategoryMapper.fromDtoList(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<List<CategoryResponseDto>> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(AccountRepository.toNetworkError(t));
            }
        });
        return call::cancel;
    }

    public void createCategory(
            String name,
            String type,
            String iconKey,
            String accentClass,
            ResultCallback<Category> callback
    ) {
        api.createCategory(new CreateCategoryRequestDto(name, type, iconKey, accentClass))
                .enqueue(singleCallback(callback));
    }

    public void renameCategory(String id, String name, ResultCallback<Category> callback) {
        api.renameCategory(id, new RenameCategoryRequestDto(name)).enqueue(singleCallback(callback));
    }

    public void archiveCategory(String id, ResultCallback<Category> callback) {
        api.archiveCategory(id).enqueue(singleCallback(callback));
    }

    public void restoreCategory(String id, ResultCallback<Category> callback) {
        api.restoreCategory(id).enqueue(singleCallback(callback));
    }

    public void deleteCategory(String id, ResultCallback<Void> callback) {
        api.deleteCategory(id).enqueue(new Callback<Void>() {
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

    private Callback<CategoryResponseDto> singleCallback(ResultCallback<Category> callback) {
        return new Callback<CategoryResponseDto>() {
            @Override
            public void onResponse(Call<CategoryResponseDto> call, Response<CategoryResponseDto> response) {
                if (response.isSuccessful() && response.body() != null) {
                    try {
                        callback.onSuccess(CategoryMapper.fromDto(response.body()));
                    } catch (IllegalArgumentException ex) {
                        callback.onError(AccountRepository.toMappingError(ex));
                    }
                } else {
                    callback.onError(AccountRepository.parseError(response));
                }
            }

            @Override
            public void onFailure(Call<CategoryResponseDto> call, Throwable t) {
                callback.onError(AccountRepository.toNetworkError(t));
            }
        };
    }
}
