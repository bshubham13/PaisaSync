package com.paisasync.android.ui.accounts;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.paisasync.android.PaisaSyncApp;
import com.paisasync.android.core.money.MoneyFormat;
import com.paisasync.android.core.network.UiState;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.databinding.DialogAccountFormBinding;
import com.paisasync.android.databinding.FragmentAccountsBinding;
import com.paisasync.android.domain.model.Account;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Accounts list and CRUD screen backed by the PaisaSync Accounts API. */
public class AccountsFragment extends Fragment {

    private static final String[] ACCOUNT_TYPES = {"bank", "savings", "wallet", "cash"};
    private static final String[] ACCOUNT_TYPE_LABELS = {"Bank", "Savings", "Wallet", "Cash"};

    private FragmentAccountsBinding binding;
    private AccountsViewModel viewModel;
    private AccountsAdapter adapter;
    private long lastSeenRestoreGen = -1L;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentAccountsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        PaisaSyncApp app = (PaisaSyncApp) requireActivity().getApplication();
        AccountRepository repository = app.getAccountRepository();
        viewModel = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) new AccountsViewModel(repository);
            }
        }).get(AccountsViewModel.class);

        adapter = new AccountsAdapter(new AccountsAdapter.AccountActionListener() {
            @Override
            public void onEditAccount(Account account) {
                showAccountDialog(account);
            }

            @Override
            public void onDeleteAccount(Account account) {
                confirmDelete(account);
            }
        });

        binding.accountsRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.accountsRecycler.setAdapter(adapter);

        binding.swipeRefresh.setOnRefreshListener(() -> viewModel.loadAccounts());
        binding.retryButton.setOnClickListener(v -> viewModel.loadAccounts());
        binding.addAccountFab.setOnClickListener(v -> showAccountDialog(null));

        viewModel.getMutationInProgress().observe(getViewLifecycleOwner(), inFlight -> {
            if (binding != null) {
                binding.addAccountFab.setEnabled(!Boolean.TRUE.equals(inFlight));
            }
        });
        viewModel.getState().observe(getViewLifecycleOwner(), this::renderState);
        viewModel.getMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty() && binding != null) {
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
                viewModel.clearMessage();
            }
        });

        if (lastSeenRestoreGen < 0L) {
            Long currentGen = app.getRestoreGeneration().getValue();
            lastSeenRestoreGen = currentGen != null ? currentGen : 0L;
        }
        app.getRestoreGeneration().observe(getViewLifecycleOwner(), gen -> {
            if (gen != null && gen > lastSeenRestoreGen) {
                lastSeenRestoreGen = gen;
                viewModel.loadAccounts();
            }
        });

        if (viewModel.getState().getValue() == null) {
            viewModel.loadAccounts();
        }
    }

    private void renderState(UiState<List<Account>> state) {
        binding.swipeRefresh.setRefreshing(false);
        binding.loadingBar.setVisibility(View.GONE);
        binding.emptyView.setVisibility(View.GONE);
        binding.errorView.setVisibility(View.GONE);
        binding.accountsSummaryCard.setVisibility(View.GONE);

        if (state == null) {
            return;
        }
        switch (state.getStatus()) {
            case LOADING:
                binding.loadingBar.setVisibility(View.VISIBLE);
                break;
            case SUCCESS:
                List<Account> accounts = state.getData();
                int count = accounts != null ? accounts.size() : 0;
                binding.accountsSummaryCard.setVisibility(View.VISIBLE);
                binding.tvAccountsSummaryLabel.setText(
                        "Total across " + count + (count == 1 ? " account" : " accounts")
                );
                Long total = AccountsViewModel.safeSumBalances(accounts);
                binding.tvAccountsSummaryTotal.setText(
                        total != null ? MoneyFormat.formatPaise(total) : "Unavailable"
                );
                binding.accountsRecycler.setVisibility(View.VISIBLE);
                adapter.submitList(accounts);
                break;
            case EMPTY:
                binding.accountsSummaryCard.setVisibility(View.VISIBLE);
                binding.tvAccountsSummaryLabel.setText("Total across 0 accounts");
                binding.tvAccountsSummaryTotal.setText(MoneyFormat.formatPaise(0L));
                adapter.submitList(null);
                binding.accountsRecycler.setVisibility(View.GONE);
                binding.emptyView.setVisibility(View.VISIBLE);
                break;
            case ERROR:
                adapter.submitList(null);
                binding.accountsRecycler.setVisibility(View.GONE);
                binding.errorView.setVisibility(View.VISIBLE);
                binding.errorText.setText(state.getErrorMessage() != null
                        ? state.getErrorMessage()
                        : "Could not load accounts");
                break;
        }
    }

    private void showAccountDialog(@Nullable Account existing) {
        DialogAccountFormBinding dialogBinding = DialogAccountFormBinding.inflate(getLayoutInflater());
        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                ACCOUNT_TYPE_LABELS
        );
        dialogBinding.spinnerAccountType.setAdapter(typeAdapter);

        if (existing != null) {
            dialogBinding.inputAccountName.setText(existing.getName());
            int index = findTypeIndex(existing.getType());
            dialogBinding.spinnerAccountType.setSelection(index);
            dialogBinding.inputOpeningBalance.setText(formatPaiseForInput(existing.getOpeningBalancePaise()));
        }

        String title = existing == null ? "Add Account" : "Edit Account";
        String positiveLabel = existing == null ? "Add" : "Save";

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setView(dialogBinding.getRoot())
                .setNegativeButton("Cancel", null)
                .setPositiveButton(positiveLabel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            dialogBinding.layoutAccountName.setError(null);
            dialogBinding.layoutOpeningBalance.setError(null);

            String name = dialogBinding.inputAccountName.getText() != null
                    ? dialogBinding.inputAccountName.getText().toString().trim()
                    : "";
            if (name.isEmpty()) {
                dialogBinding.layoutAccountName.setError("Account name is required");
                return;
            }
            int selectedPos = dialogBinding.spinnerAccountType.getSelectedItemPosition();
            String type = (selectedPos >= 0 && selectedPos < ACCOUNT_TYPES.length)
                    ? ACCOUNT_TYPES[selectedPos]
                    : ACCOUNT_TYPES[0];
            String rawBalance = dialogBinding.inputOpeningBalance.getText() != null
                    ? dialogBinding.inputOpeningBalance.getText().toString().trim()
                    : "";
            long openingPaise;
            if (rawBalance.isEmpty()) {
                openingPaise = 0L;
            } else {
                try {
                    openingPaise = MoneyFormat.parseInrToPaise(rawBalance);
                } catch (IllegalArgumentException ex) {
                    dialogBinding.layoutOpeningBalance.setError(ex.getMessage());
                    return;
                }
            }
            if (openingPaise < 0L) {
                dialogBinding.layoutOpeningBalance.setError("Opening balance cannot be negative");
                return;
            }
            if (existing == null) {
                viewModel.createAccount(name, type, openingPaise);
            } else {
                viewModel.updateAccount(existing.getId(), name, type, openingPaise);
            }
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void confirmDelete(Account account) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete account?")
                .setMessage("Delete \"" + account.getName() + "\"? Accounts with linked transactions cannot be deleted.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> viewModel.deleteAccount(account))
                .show();
    }

    private static int findTypeIndex(String type) {
        if (type != null) {
            for (int i = 0; i < ACCOUNT_TYPES.length; i++) {
                if (ACCOUNT_TYPES[i].equalsIgnoreCase(type)) {
                    return i;
                }
            }
        }
        return 0;
    }

    private static String formatPaiseForInput(long paise) {
        if (paise % 100 == 0) {
            return String.valueOf(paise / 100);
        }
        return BigDecimal.valueOf(paise)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.UNNECESSARY)
                .toPlainString();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
