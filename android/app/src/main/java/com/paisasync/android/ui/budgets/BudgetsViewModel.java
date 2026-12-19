package com.paisasync.android.ui.budgets;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.BudgetRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.BudgetList;
import com.paisasync.android.domain.model.Category;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class BudgetsViewModel extends ViewModel {

    private static final String MONTH_REGEX = "^\\d{4}-(0[1-9]|1[0-2])$";

    private final BudgetRepository budgetRepository;
    private final CategoryRepository categoryRepository;

    private final MutableLiveData<UiState<BudgetList>> state = new MutableLiveData<>();
    private final MutableLiveData<List<Category>> categories = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<String> selectedMonth = new MutableLiveData<>(currentYearMonth());
    private final MutableLiveData<Boolean> mutationInProgress = new MutableLiveData<>(false);
    private final MutableLiveData<String> message = new MutableLiveData<>();

    private long budgetLoadGeneration = 0L;
    private long categoryLoadGeneration = 0L;
    private RequestHandle activeBudgetHandle;
    private RequestHandle activeCategoryHandle;

    public BudgetsViewModel(BudgetRepository budgetRepository, CategoryRepository categoryRepository) {
        this.budgetRepository = budgetRepository;
        this.categoryRepository = categoryRepository;
    }

    public LiveData<UiState<BudgetList>> getState() {
        return state;
    }

    public LiveData<List<Category>> getCategories() {
        return categories;
    }

    public LiveData<String> getSelectedMonth() {
        return selectedMonth;
    }

    public String getCurrentMonth() {
        String current = selectedMonth.getValue();
        return isValidMonth(current) ? current : currentYearMonth();
    }

    public LiveData<String> getMessage() {
        return message;
    }

    public LiveData<Boolean> getMutationInProgress() {
        return mutationInProgress;
    }

    public boolean isMutationInProgress() {
        return Boolean.TRUE.equals(mutationInProgress.getValue());
    }

    public void clearMessage() {
        message.setValue(null);
    }

    public void restoreMonthWithoutReload(String month) {
        if (isValidMonth(month)) {
            selectedMonth.setValue(month);
        }
    }

    public void shiftMonth(int deltaMonths) {
        String shifted = addMonths(getCurrentMonth(), deltaMonths);
        if (!shifted.equals(selectedMonth.getValue())) {
            selectedMonth.setValue(shifted);
            loadBudgets();
        }
    }

    public void refreshAll() {
        loadBudgets();
        refreshCategories();
    }

    public void loadBudgets() {
        cancelHandle(activeBudgetHandle);
        activeBudgetHandle = null;
        final long requestId = ++budgetLoadGeneration;
        final String month = getCurrentMonth();
        state.setValue(UiState.loading());

        activeBudgetHandle = budgetRepository.listBudgets(month, new ResultCallback<BudgetList>() {
            @Override
            public void onSuccess(BudgetList data) {
                if (requestId != budgetLoadGeneration) {
                    return;
                }
                activeBudgetHandle = null;
                if (data == null || data.getItems().isEmpty()) {
                    state.setValue(UiState.empty());
                } else {
                    state.setValue(UiState.success(data));
                }
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != budgetLoadGeneration) {
                    return;
                }
                activeBudgetHandle = null;
                state.setValue(UiState.error(error.getMessage()));
            }
        });
    }

    /** Always loads archived categories so historical budgets resolve cleanly. */
    public void refreshCategories() {
        cancelHandle(activeCategoryHandle);
        activeCategoryHandle = null;
        final long requestId = ++categoryLoadGeneration;
        activeCategoryHandle = categoryRepository.listCategories(null, true, new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> data) {
                if (requestId != categoryLoadGeneration) {
                    return;
                }
                activeCategoryHandle = null;
                categories.setValue(data != null ? data : Collections.emptyList());
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != categoryLoadGeneration) {
                    return;
                }
                activeCategoryHandle = null;
            }
        });
    }

    public void createBudget(String month, String categoryId, long limitPaise) {
        if (!beginMutation()) {
            return;
        }
        budgetRepository.createBudget(month, categoryId, limitPaise, new ResultCallback<Budget>() {
            @Override
            public void onSuccess(Budget data) {
                endMutation();
                message.setValue("Budget added");
                refreshAll();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    public void updateBudget(String id, String month, String categoryId, long limitPaise) {
        if (!beginMutation()) {
            return;
        }
        budgetRepository.updateBudget(id, month, categoryId, limitPaise, new ResultCallback<Budget>() {
            @Override
            public void onSuccess(Budget data) {
                endMutation();
                message.setValue("Budget updated");
                refreshAll();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    public void deleteBudget(Budget budget) {
        if (!beginMutation()) {
            return;
        }
        budgetRepository.deleteBudget(budget.getId(), new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                endMutation();
                message.setValue("Budget deleted");
                refreshAll();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    private boolean beginMutation() {
        if (Boolean.TRUE.equals(mutationInProgress.getValue())) {
            return false;
        }
        mutationInProgress.setValue(true);
        return true;
    }

    private void endMutation() {
        mutationInProgress.setValue(false);
    }

    public static boolean isValidMonth(String month) {
        return month != null && month.matches(MONTH_REGEX);
    }

    public static String addMonths(String yearMonth, int deltaMonths) {
        String[] parts = yearMonth.split("-");
        int year = Integer.parseInt(parts[0]);
        int monthIndex = Integer.parseInt(parts[1]) - 1;
        int totalMonths = year * 12 + monthIndex + deltaMonths;
        int newYear = Math.floorDiv(totalMonths, 12);
        int newMonth = Math.floorMod(totalMonths, 12) + 1;
        return String.format(Locale.ROOT, "%04d-%02d", newYear, newMonth);
    }

    private static String currentYearMonth() {
        Calendar cal = Calendar.getInstance();
        return String.format(
                Locale.ROOT,
                "%04d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1
        );
    }

    private static void cancelHandle(RequestHandle handle) {
        if (handle != null) {
            handle.cancel();
        }
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        budgetLoadGeneration++;
        categoryLoadGeneration++;
        cancelHandle(activeBudgetHandle);
        cancelHandle(activeCategoryHandle);
        activeBudgetHandle = null;
        activeCategoryHandle = null;
        endMutation();
    }
}
