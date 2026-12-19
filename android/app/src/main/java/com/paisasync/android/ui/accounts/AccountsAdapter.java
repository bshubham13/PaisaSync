package com.paisasync.android.ui.accounts;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.paisasync.android.core.money.MoneyFormat;
import com.paisasync.android.databinding.ItemAccountBinding;
import com.paisasync.android.domain.model.Account;
import java.util.Locale;
import java.util.Objects;

/** RecyclerView ListAdapter displaying user accounts with server-derived paise balances. */
public class AccountsAdapter extends ListAdapter<Account, AccountsAdapter.AccountViewHolder> {

    public interface AccountActionListener {
        void onEditAccount(Account account);
        void onDeleteAccount(Account account);
    }

    private static final DiffUtil.ItemCallback<Account> DIFF_CALLBACK = new DiffUtil.ItemCallback<Account>() {
        @Override
        public boolean areItemsTheSame(@NonNull Account oldItem, @NonNull Account newItem) {
            return Objects.equals(oldItem.getId(), newItem.getId());
        }

        @Override
        public boolean areContentsTheSame(@NonNull Account oldItem, @NonNull Account newItem) {
            return Objects.equals(oldItem.getName(), newItem.getName())
                    && Objects.equals(oldItem.getType(), newItem.getType())
                    && oldItem.getOpeningBalancePaise() == newItem.getOpeningBalancePaise()
                    && oldItem.getBalancePaise() == newItem.getBalancePaise()
                    && oldItem.getTransactionCount() == newItem.getTransactionCount();
        }
    };

    private final AccountActionListener listener;

    public AccountsAdapter(AccountActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    @NonNull
    @Override
    public AccountViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAccountBinding binding = ItemAccountBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new AccountViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull AccountViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    static class AccountViewHolder extends RecyclerView.ViewHolder {

        private final ItemAccountBinding binding;

        AccountViewHolder(ItemAccountBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Account account, AccountActionListener listener) {
            binding.accountName.setText(account.getName());
            String typeLabel = formatType(account.getType());
            long txCount = account.getTransactionCount();
            String txLabel = txCount == 1 ? "1 tx" : txCount + " tx";
            binding.accountMeta.setText(typeLabel + " · " + txLabel);
            binding.accountBalance.setText(MoneyFormat.formatPaise(account.getBalancePaise()));

            binding.editAccountBtn.setOnClickListener(v -> listener.onEditAccount(account));
            binding.deleteAccountBtn.setOnClickListener(v -> listener.onDeleteAccount(account));
        }

        private static String formatType(String type) {
            if (type == null || type.isEmpty()) {
                return "Account";
            }
            return type.substring(0, 1).toUpperCase(Locale.ROOT) + type.substring(1).toLowerCase(Locale.ROOT);
        }
    }
}
