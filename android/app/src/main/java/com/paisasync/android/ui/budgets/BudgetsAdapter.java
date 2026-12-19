package com.paisasync.android.ui.budgets;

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
import com.paisasync.android.databinding.ItemBudgetBinding;
import com.paisasync.android.domain.model.Budget;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.ui.transactions.CategoryIconResolver;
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

            if (category != null) {
                binding.budgetIconChip.setBackgroundResource(
                        CategoryIconResolver.resolveChipBackground(category.getAccentClass())
                );
                binding.budgetIcon.setImageResource(
                        CategoryIconResolver.resolveIcon(category.getIconKey())
                );
                binding.budgetIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(
                        ctx,
                        CategoryIconResolver.resolveIconTint(category.getAccentClass())
                )));
            } else {
                binding.budgetIconChip.setBackgroundResource(R.drawable.bg_chip_muted);
                binding.budgetIcon.setImageResource(R.drawable.ic_tag);
                binding.budgetIcon.setImageTintList(
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ps_muted))
                );
            }

            long txCount = budget.getTransactionCount();
            binding.budgetExpenseCount.setText(txCount == 1 ? "1 expense" : txCount + " expenses");

            binding.budgetSpentAmount.setText(MoneyFormat.formatPaise(budget.getSpentPaise()));
            binding.budgetLimitAmount.setText("of " + MoneyFormat.formatPaise(budget.getLimitPaise()));

            double pct = Double.isFinite(budget.getPercentUsed()) && budget.getPercentUsed() >= 0
                    ? budget.getPercentUsed()
                    : 0.0;
            int progress = (int) Math.max(0L, Math.min(100L, Math.round(pct)));
            binding.budgetProgressBar.setProgressCompat(progress, false);

            int statusColor;
            int pillBgRes;
            String statusLabel;
            if (Budget.STATUS_EXCEEDED.equals(budget.getStatus())) {
                statusColor = ContextCompat.getColor(ctx, R.color.ps_neg);
                pillBgRes = R.drawable.bg_pill_neg;
                statusLabel = "Overspent";
            } else if (Budget.STATUS_WARNING.equals(budget.getStatus())) {
                statusColor = ContextCompat.getColor(ctx, R.color.ps_warn);
                pillBgRes = R.drawable.bg_pill_warn;
                statusLabel = "Near limit";
            } else {
                statusColor = ContextCompat.getColor(ctx, R.color.ps_pos);
                pillBgRes = R.drawable.bg_pill_pos;
                statusLabel = "On track";
            }
            binding.budgetStatusPill.setText(statusLabel);
            binding.budgetStatusPill.setBackgroundResource(pillBgRes);
            binding.budgetStatusPill.setTextColor(statusColor);
            binding.budgetProgressBar.setIndicatorColor(statusColor);

            boolean over = budget.getRemainingPaise() < 0;
            String remainingText = over
                    ? "Over by " + MoneyFormat.formatPaise(Math.abs(budget.getRemainingPaise()))
                    : MoneyFormat.formatPaise(budget.getRemainingPaise()) + " left";
            binding.budgetRemainingText.setText(remainingText);
            binding.budgetRemainingText.setTextColor(
                    ContextCompat.getColor(ctx, over ? R.color.ps_neg : R.color.ps_muted)
            );
            binding.budgetPercentText.setText(String.format(Locale.US, "%.1f%%", pct));

            binding.editBudgetBtn.setOnClickListener(v -> listener.onEditBudget(budget));
            binding.deleteBudgetBtn.setOnClickListener(v -> listener.onDeleteBudget(budget));
        }
    }
}
