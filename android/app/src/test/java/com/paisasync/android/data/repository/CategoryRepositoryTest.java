package com.paisasync.android.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.data.remote.api.CategoryApiService;
import com.paisasync.android.data.remote.dto.CategoryResponseDto;
import com.paisasync.android.domain.model.Category;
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

public class CategoryRepositoryTest {

    private CategoryApiService api;
    private CategoryRepository repository;

    @Before
    public void setUp() {
        api = mock(CategoryApiService.class);
        repository = new CategoryRepository(api);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void deleteCategoryParsesInUseConflict() {
        Call<Void> call = mock(Call.class);
        when(api.deleteCategory(eq("c1"))).thenReturn(call);
        doAnswer(invocation -> {
            Callback<Void> cb = invocation.getArgument(0);
            ResponseBody body = ResponseBody.create(
                    "{\"status\":409,\"title\":\"Conflict\",\"detail\":\"Category in use\",\"code\":\"category-in-use\"}",
                    MediaType.parse("application/problem+json")
            );
            cb.onResponse(call, Response.error(409, body));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.deleteCategory("c1", new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                throw new AssertionError("Expected error");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNotNull(captured[0]);
        assertEquals("category-in-use", captured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void listCategoriesMapsUnknownHostError() {
        Call<List<CategoryResponseDto>> call = mock(Call.class);
        when(api.listCategories(isNull(), eq(true))).thenReturn(call);
        doAnswer(invocation -> {
            Callback<List<CategoryResponseDto>> cb = invocation.getArgument(0);
            cb.onFailure(call, new UnknownHostException("no host"));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listCategories(null, true, new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> data) {
                throw new AssertionError("Expected error");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNotNull(captured[0]);
        assertEquals("network-unreachable", captured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void listCategoriesRejectsInvalidDto() {
        Call<List<CategoryResponseDto>> call = mock(Call.class);
        when(api.listCategories(isNull(), eq(true))).thenReturn(call);
        doAnswer(invocation -> {
            Callback<List<CategoryResponseDto>> cb = invocation.getArgument(0);
            cb.onResponse(call, Response.success(Collections.singletonList(new CategoryResponseDto())));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.listCategories(null, true, new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> data) {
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
    public void canceledListCallIsIgnored() {
        Call<List<CategoryResponseDto>> call = mock(Call.class);
        when(call.isCanceled()).thenReturn(true);
        when(api.listCategories(isNull(), eq(true))).thenReturn(call);
        doAnswer(invocation -> {
            Callback<List<CategoryResponseDto>> cb = invocation.getArgument(0);
            cb.onResponse(call, Response.success(Collections.emptyList()));
            return null;
        }).when(call).enqueue(any());

        final Boolean[] called = new Boolean[1];
        repository.listCategories(null, true, new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> data) {
                called[0] = true;
            }

            @Override
            public void onError(ApiError error) {
                called[0] = true;
            }
        });

        assertNull(called[0]);
    }
}
