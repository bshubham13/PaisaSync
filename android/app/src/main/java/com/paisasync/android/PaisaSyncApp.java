package com.paisasync.android;

import android.app.Application;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.paisasync.android.core.network.ApiClient;
import com.paisasync.android.data.remote.api.AccountApiService;
import com.paisasync.android.data.remote.api.AnalyticsApiService;
import com.paisasync.android.data.remote.api.BudgetApiService;
import com.paisasync.android.data.remote.api.CategoryApiService;
import com.paisasync.android.data.remote.api.ImportApiService;
import com.paisasync.android.data.remote.api.TransactionApiService;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.AnalyticsRepository;
import com.paisasync.android.data.repository.BudgetRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.ImportRepository;
import com.paisasync.android.data.repository.TransactionRepository;

/** Application entry point owning shared API client and repositories. */
public class PaisaSyncApp extends Application {

    private ApiClient apiClient;
    private AccountRepository accountRepository;
    private CategoryRepository categoryRepository;
    private TransactionRepository transactionRepository;
    private BudgetRepository budgetRepository;
    private AnalyticsRepository analyticsRepository;
    private ImportRepository importRepository;
    private final MutableLiveData<Long> restoreGeneration = new MutableLiveData<>(0L);

    @Override
    public void onCreate() {
        super.onCreate();
        this.apiClient = ApiClient.createDefault();
        this.accountRepository = new AccountRepository(apiClient.createService(AccountApiService.class));
        this.categoryRepository = new CategoryRepository(apiClient.createService(CategoryApiService.class));
        this.transactionRepository = new TransactionRepository(apiClient.createService(TransactionApiService.class));
        this.budgetRepository = new BudgetRepository(apiClient.createService(BudgetApiService.class));
        this.analyticsRepository = new AnalyticsRepository(apiClient.createService(AnalyticsApiService.class));
        this.importRepository = new ImportRepository(apiClient.createService(ImportApiService.class));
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

    public TransactionRepository getTransactionRepository() {
        return transactionRepository;
    }

    public BudgetRepository getBudgetRepository() {
        return budgetRepository;
    }

    public AnalyticsRepository getAnalyticsRepository() {
        return analyticsRepository;
    }

    public ImportRepository getImportRepository() {
        return importRepository;
    }

    public LiveData<Long> getRestoreGeneration() {
        return restoreGeneration;
    }

    public void notifyRestoreCompleted() {
        Long current = restoreGeneration.getValue();
        restoreGeneration.setValue((current != null ? current : 0L) + 1L);
    }
}
