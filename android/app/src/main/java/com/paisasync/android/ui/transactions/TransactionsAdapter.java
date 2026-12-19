package com.paisasync.android.ui.transactions;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.paisasync.android.R;
import com.paisasync.android.core.money.MoneyFormat;
import com.paisasync.android.databinding.ItemTransactionBinding;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.domain.model.Transaction;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** RecyclerView ListAdapter rendering all four PaisaSync transaction classifications. */
public class TransactionsAdapter extends ListAdapter<Transaction, TransactionsAdapter.TransactionViewHolder> {

    public interface TransactionActionListener {
        void onEditTransaction(Transaction transaction);
        void onDeleteTransaction(Transaction transaction);
    }

    private static final DiffUtil.ItemCallback<Transaction> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<Transaction>() {
                @Override
                public boolean areItemsTheSame(@NonNull Transaction oldItem, @NonNull Transaction newItem) {
                    return Objects.equals(oldItem.getId(), newItem.getId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull Transaction oldItem, @NonNull Transaction newItem) {
                    return Objects.equals(oldItem.getClassification(), newItem.getClassification())
                            && Objects.equals(oldItem.getLegacyType(), newItem.getLegacyType())
                            && oldItem.getAmountPaise() == newItem.getAmountPaise()
                            && Objects.equals(oldItem.getMerchant(), newItem.getMerchant())
                            && Objects.equals(oldItem.getTxDate(), newItem.getTxDate())
                            && Objects.equals(oldItem.getCategoryId(), newItem.getCategoryId())
                            && Objects.equals(oldItem.getAccountId(), newItem.getAccountId())
                            && Objects.equals(oldItem.getFromAccountId(), newItem.getFromAccountId())
                            && Objects.equals(oldItem.getToAccountId(), newItem.getToAccountId())
                            && Objects.equals(oldItem.getDescription(), newItem.getDescription());
                }
            };

    private final TransactionActionListener listener;
    private final Map<String, Account> accountMap = new HashMap<>();
    private final Map<String, Category> categoryMap = new HashMap<>();

    public TransactionsAdapter(TransactionActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    public void updateLookups(List<Account> accounts, List<Category> categories) {
        accountMap.clear();
        if (accounts != null) {
            for (Account account : accounts) {
                accountMap.put(account.getId(), account);
            }
        }
        categoryMap.clear();
        if (categories != null) {
            for (Category category : categories) {
                categoryMap.put(category.getId(), category);
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TransactionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemTransactionBinding binding = ItemTransactionBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new TransactionViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull TransactionViewHolder holder, int position) {
        holder.bind(getItem(position), accountMap, categoryMap, listener);
    }

    static class TransactionViewHolder extends RecyclerView.ViewHolder {

        private final ItemTransactionBinding binding;

        TransactionViewHolder(ItemTransactionBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(
                Transaction tx,
                Map<String, Account> accountMap,
                Map<String, Category> categoryMap,
                TransactionActionListener listener
        ) {
            Context ctx = binding.getRoot().getContext();
            String formattedAmount = MoneyFormat.formatPaise(tx.getAmountPaise());

            if (tx.isTransfer()) {
                String fromName = resolveAccountName(accountMap, tx.getFromAccountId());
                String toName = resolveAccountName(accountMap, tx.getToAccountId());
                String title = tx.getMerchant() != null && !tx.getMerchant().isEmpty()
                        ? tx.getMerchant()
                        : fromName + " → " + toName;
                binding.txMerchant.setText(title);
                binding.txMeta.setText(tx.getTxDate() + " · Transfer · " + fromName + " → " + toName);
                binding.txAmount.setText(formattedAmount);
                binding.txAmount.setTextColor(ContextCompat.getColor(ctx, R.color.ps_info));
                bindIconChip(ctx, R.drawable.bg_chip_info, R.drawable.ic_arrow_left_right, R.color.ps_info);
            } else if (tx.isLoanReceived()) {
                String accName = resolveAccountName(accountMap, tx.getAccountId());
                binding.txMerchant.setText(tx.getMerchant());
                binding.txMeta.setText(tx.getTxDate() + " · Loan received · " + accName);
                binding.txAmount.setText("+" + formattedAmount);
                binding.txAmount.setTextColor(ContextCompat.getColor(ctx, R.color.ps_info));
                bindIconChip(ctx, R.drawable.bg_chip_info, R.drawable.ic_landmark, R.color.ps_info);
            } else if (tx.isIncome()) {
                String accName = resolveAccountName(accountMap, tx.getAccountId());
                String catLabel = resolveCategoryLabel(categoryMap, tx.getCategoryId());
                binding.txMerchant.setText(tx.getMerchant());
                binding.txMeta.setText(tx.getTxDate() + " · " + catLabel + " · " + accName);
                binding.txAmount.setText("+" + formattedAmount);
                binding.txAmount.setTextColor(ContextCompat.getColor(ctx, R.color.ps_pos));
                bindCategoryChip(ctx, categoryMap.get(tx.getCategoryId()), true);
            } else {
                String accName = resolveAccountName(accountMap, tx.getAccountId());
                String catLabel = resolveCategoryLabel(categoryMap, tx.getCategoryId());
                binding.txMerchant.setText(tx.getMerchant());
                binding.txMeta.setText(tx.getTxDate() + " · " + catLabel + " · " + accName);
                binding.txAmount.setText("-" + formattedAmount);
                binding.txAmount.setTextColor(ContextCompat.getColor(ctx, R.color.ps_neg));
                bindCategoryChip(ctx, categoryMap.get(tx.getCategoryId()), false);
            }

            binding.editTxBtn.setOnClickListener(v -> listener.onEditTransaction(tx));
            binding.deleteTxBtn.setOnClickListener(v -> listener.onDeleteTransaction(tx));
        }

        private void bindCategoryChip(Context ctx, Category cat, boolean isIncome) {
            if (cat != null) {
                bindIconChip(
                        ctx,
                        CategoryIconResolver.resolveChipBackground(cat.getAccentClass()),
                        CategoryIconResolver.resolveIcon(cat.getIconKey()),
                        CategoryIconResolver.resolveIconTint(cat.getAccentClass())
                );
            } else {
                bindIconChip(
                        ctx,
                        isIncome ? R.drawable.bg_chip_pos : R.drawable.bg_chip_neg,
                        isIncome ? R.drawable.ic_arrow_down_to_line : R.drawable.ic_arrow_up_from_line,
                        isIncome ? R.color.ps_pos : R.color.ps_neg
                );
            }
        }

        private void bindIconChip(Context ctx, int bgRes, int iconRes, int tintColorRes) {
            binding.txIconChip.setBackgroundResource(bgRes);
            binding.txIcon.setImageResource(iconRes);
            binding.txIcon.setImageTintList(
                    ColorStateList.valueOf(ContextCompat.getColor(ctx, tintColorRes))
            );
        }

        private static String resolveAccountName(Map<String, Account> map, String accountId) {
            if (accountId == null) {
                return "Unknown account";
            }
            Account account = map.get(accountId);
            return account != null ? account.getName() : "Account";
        }

        private static String resolveCategoryLabel(Map<String, Category> map, String categoryId) {
            if (categoryId == null) {
                return "Uncategorized";
            }
            Category category = map.get(categoryId);
            if (category == null) {
                return "Category";
            }
            return category.isArchived() ? category.getName() + " (archived)" : category.getName();
        }
    }
}
