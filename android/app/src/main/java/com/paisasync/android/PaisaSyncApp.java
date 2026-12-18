package com.paisasync.android;

import android.app.Application;
import com.paisasync.android.core.network.ApiClient;
import com.paisasync.android.data.remote.api.AccountApiService;
import com.paisasync.android.data.remote.api.CategoryApiService;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.CategoryRepository;

/** Application entry point owning shared API client and repositories. */
public class PaisaSyncApp extends Application {

    private ApiClient apiClient;
    private AccountRepository accountRepository;
    private CategoryRepository categoryRepository;

    @Override
    public void onCreate() {
        super.onCreate();
        this.apiClient = ApiClient.createDefault();
        this.accountRepository = new AccountRepository(apiClient.createService(AccountApiService.class));
        this.categoryRepository = new CategoryRepository(apiClient.createService(CategoryApiService.class));
    }

    public ApiClient getApiClient() {
        return apiClient;
    }

    public AccountRepository getAccountRepository() {
        return accountRepository;
    }

    public CategoryRepository getCategoryRepository() {
        return categoryRepository;
    }
}
