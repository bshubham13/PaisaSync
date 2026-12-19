package com.paisasync.android.ui.accounts;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.Account;
import java.util.List;

public class AccountsViewModel extends ViewModel {

    private final AccountRepository repository;
    private final MutableLiveData<UiState<List<Account>>> state = new MutableLiveData<>();
    private final MutableLiveData<String> message = new MutableLiveData<>();
    private final MutableLiveData<Boolean> mutationInProgress = new MutableLiveData<>(false);

    private long activeLoadGeneration = 0L;
    private RequestHandle activeLoadHandle;

    public AccountsViewModel(AccountRepository repository) {
        this.repository = repository;
    }

    public LiveData<UiState<List<Account>>> getState() {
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

    public void clearMessage() {
        message.setValue(null);
    }

    public static Long safeSumBalances(List<Account> accounts) {
        if (accounts == null) {
            return 0L;
        }
        long total = 0L;
        for (Account account : accounts) {
            try {
                total = Math.addExact(total, account.getBalancePaise());
            } catch (ArithmeticException ex) {
                return null;
            }
        }
        return total;
    }

    public void loadAccounts() {
        cancelActiveLoad();
        final long requestId = ++activeLoadGeneration;
        state.setValue(UiState.loading());
        activeLoadHandle = repository.listAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> data) {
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

    public void createAccount(String name, String type, long openingBalancePaise) {
        if (!beginMutation()) {
            return;
        }
        repository.createAccount(name, type, openingBalancePaise, new ResultCallback<Account>() {
            @Override
            public void onSuccess(Account data) {
                endMutation();
                message.setValue(data.getName() + " added");
                loadAccounts();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    public void updateAccount(String id, String name, String type, long openingBalancePaise) {
        if (!beginMutation()) {
            return;
        }
        repository.updateAccount(id, name, type, openingBalancePaise, new ResultCallback<Account>() {
            @Override
            public void onSuccess(Account data) {
                endMutation();
                message.setValue(data.getName() + " updated");
                loadAccounts();
            }

            @Override
            public void onError(ApiError error) {
                endMutation();
                message.setValue(error.getMessage());
            }
        });
    }

    public void deleteAccount(Account account) {
        if (!beginMutation()) {
            return;
        }
        repository.deleteAccount(account.getId(), new ResultCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                endMutation();
                message.setValue(account.getName() + " deleted");
                loadAccounts();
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
