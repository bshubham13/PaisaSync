package com.paisasync.android.ui.settings;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.Category;
import java.util.List;

public class CategoriesViewModel extends ViewModel {

    public static final String TYPE_EXPENSE = "expense";
    public static final String TYPE_INCOME = "income";

    private final CategoryRepository repository;
    private final MutableLiveData<UiState<List<Category>>> state = new MutableLiveData<>();
    private final MutableLiveData<String> message = new MutableLiveData<>();
    private final MutableLiveData<String> selectedType = new MutableLiveData<>(TYPE_EXPENSE);
    private final MutableLiveData<Boolean> mutationInProgress = new MutableLiveData<>(false);

    private long activeLoadGeneration = 0L;
    private RequestHandle activeLoadHandle;

    public CategoriesViewModel(CategoryRepository repository) {
        this.repository = repository;
    }

    public LiveData<UiState<List<Category>>> getState() {
        return state;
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

    public LiveData<String> getSelectedType() {
        return selectedType;
    }

    public String getCurrentType() {
        String current = selectedType.getValue();
        return TYPE_INCOME.equals(current) ? TYPE_INCOME : TYPE_EXPENSE;
    }

    public void setSelectedType(String type) {
        String normalized = TYPE_INCOME.equalsIgnoreCase(type) ? TYPE_INCOME : TYPE_EXPENSE;
        if (!normalized.equals(selectedType.getValue())) {
            selectedType.setValue(normalized);
        }
    }

    public void clearMessage() {
        message.setValue(null);
    }

    /** Loads all categories including archived so historical records always resolve. */
    public void loadCategories() {
        cancelActiveLoad();
        final long requestId = ++activeLoadGeneration;
        state.setValue(UiState.loading());
        activeLoadHandle = repository.listCategories(null, true, new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> data) {
                if (requestId != activeLoadGeneration) {
                    return;
                }
                activeLoadHandle = null;
                if (data == null || data.isEmpty()) {
                    state.setValue(UiState.empty());
                } else {
                    state.setValue(UiState.success(data));
                }
            }

            @Override
            public void onError(ApiError error) {
                if (requestId != activeLoadGeneration) {
                    return;
                }
                activeLoadHandle = null;
                state.setValue(UiState.error(error.getMessage()));
            }
        });
    }

    public void createCategory(String name, String type) {
        if (!beginMutation()) {
            return;
        }
        repository.createCategory(name, type, null, null, new ResultCallback<Category>() {
            @Override
            public void onSuccess(Category data) {
                endMutation();
                message.setValue(data.getName() + " added");
                loadCategories();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    public void renameCategory(String id, String name) {
        if (!beginMutation()) {
            return;
        }
        repository.renameCategory(id, name, new ResultCallback<Category>() {
            @Override
            public void onSuccess(Category data) {
                endMutation();
                message.setValue(data.getName() + " updated");
                loadCategories();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    public void archiveCategory(Category category) {
        if (!beginMutation()) {
            return;
        }
        repository.archiveCategory(category.getId(), new ResultCallback<Category>() {
            @Override
            public void onSuccess(Category data) {
                endMutation();
                message.setValue(data.getName() + " archived");
                loadCategories();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    public void restoreCategory(Category category) {
        if (!beginMutation()) {
            return;
        }
        repository.restoreCategory(category.getId(), new ResultCallback<Category>() {
            @Override
            public void onSuccess(Category data) {
                endMutation();
                message.setValue(data.getName() + " restored");
                loadCategories();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    public void deleteCategory(Category category) {
        if (!beginMutation()) {
            return;
        }
        repository.deleteCategory(category.getId(), new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                endMutation();
                message.setValue(category.getName() + " deleted");
                loadCategories();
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

    private void cancelActiveLoad() {
        if (activeLoadHandle != null) {
            RequestHandle handle = activeLoadHandle;
            activeLoadHandle = null;
            handle.cancel();
        }
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        activeLoadGeneration++;
        cancelActiveLoad();
        endMutation();
    }
}
