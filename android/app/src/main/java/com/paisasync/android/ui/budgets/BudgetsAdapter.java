package com.paisasync.android.ui.budgets;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.paisasync.android.R;
import com.paisasync.android.core.money.MoneyFormat;
import com.paisasync.android.databinding.ItemBudgetBinding;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.Category;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** RecyclerView ListAdapter displaying server-derived monthly budget progress. */
public class BudgetsAdapter extends ListAdapter<Budget, BudgetsAdapter.BudgetViewHolder> {

    public interface BudgetActionListener {
        void onEditBudget(Budget budget);
        void onDeleteBudget(Budget budget);
    }

    private static final DiffUtil.ItemCallback<Budget> DIFF_CALLBACK = new DiffUtil.ItemCallback<Budget>() {
        @Override
        public boolean areItemsTheSame(@NonNull Budget oldItem, @NonNull Budget newItem) {
            return Objects.equals(oldItem.getId(), newItem.getId());
        }

        @Override
        public boolean areContentsTheSame(@NonNull Budget oldItem, @NonNull Budget newItem) {
            return Objects.equals(oldItem.getMonth(), newItem.getMonth())
                    && Objects.equals(oldItem.getCategoryId(), newItem.getCategoryId())
                    && oldItem.getLimitPaise() == newItem.getLimitPaise()
                    && oldItem.getSpentPaise() == newItem.getSpentPaise()
                    && oldItem.getRemainingPaise() == newItem.getRemainingPaise()
                    && Double.compare(oldItem.getPercentUsed(), newItem.getPercentUsed()) == 0
                    && Objects.equals(oldItem.getStatus(), newItem.getStatus())
                    && oldItem.getTransactionCount() == newItem.getTransactionCount();
        }
    };

    private final BudgetActionListener listener;
    private final Map<String, Category> categoryMap = new HashMap<>();

    public BudgetsAdapter(BudgetActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    public void updateCategories(List<Category> categories) {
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
    public BudgetViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemBudgetBinding binding = ItemBudgetBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new BudgetViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull BudgetViewHolder holder, int position) {
        holder.bind(getItem(position), categoryMap, listener);
    }

    static class BudgetViewHolder extends RecyclerView.ViewHolder {

        private final ItemBudgetBinding binding;

        BudgetViewHolder(ItemBudgetBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Budget budget, Map<String, Category> categoryMap, BudgetActionListener listener) {
            Context ctx = binding.getRoot().getContext();
            Category category = categoryMap.get(budget.getCategoryId());
            String categoryLabel = category == null
                    ? "Category"
                    : (category.isArchived() ? category.getName() + " (archived)" : category.getName());
            binding.budgetCategoryName.setText(categoryLabel);

            binding.budgetAmounts.setText(
                    MoneyFormat.formatPaise(budget.getSpentPaise())
                            + " / "
                            + MoneyFormat.formatPaise(budget.getLimitPaise())
            );

            int progress = (int) Math.max(0L, Math.min(100L, Math.round(budget.getPercentUsed())));
            binding.budgetProgressBar.setProgressCompat(progress, false);

            int statusColor;
            String statusLabel;
            if (Budget.STATUS_EXCEEDED.equals(budget.getStatus())) {
                statusColor = ContextCompat.getColor(ctx, R.color.ps_neg);
                statusLabel = "Exceeded";
            } else if (Budget.STATUS_WARNING.equals(budget.getStatus())) {
                statusColor = ContextCompat.getColor(ctx, R.color.ps_warn);
                statusLabel = "Warning";
            } else {
                statusColor = ContextCompat.getColor(ctx, R.color.ps_pos);
                statusLabel = "On track";
            }
            binding.budgetProgressBar.setIndicatorColor(statusColor);
            binding.budgetStatusMeta.setTextColor(statusColor);

            String remainingText = budget.getRemainingPaise() >= 0
                    ? MoneyFormat.formatPaise(budget.getRemainingPaise()) + " left"
                    : MoneyFormat.formatPaise(Math.abs(budget.getRemainingPaise())) + " over";
            long txCount = budget.getTransactionCount();
            String txLabel = txCount == 1 ? "1 expense" : txCount + " expenses";

            binding.budgetStatusMeta.setText(
                    String.format(Locale.ROOT, "%s · %.1f%% · %s · %s",
                            statusLabel, budget.getPercentUsed(), remainingText, txLabel)
            );

            binding.editBudgetBtn.setOnClickListener(v -> listener.onEditBudget(budget));
            binding.deleteBudgetBtn.setOnClickListener(v -> listener.onDeleteBudget(budget));
        }
    }
}
