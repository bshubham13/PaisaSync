package com.paisasync.android.ui.settings;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.paisasync.android.R;
import com.paisasync.android.core.money.MoneyFormat;
import com.paisasync.android.data.remote.dto.CsvImportPreviewResponseDto.CsvRowPreviewDto;
import com.paisasync.android.databinding.ItemCsvPreviewRowBinding;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.ui.settings.ImportCsvViewModel.RowEditState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** RecyclerView adapter rendering parsed CSV preview rows with status, action, and edit trigger. */
public class CsvPreviewAdapter extends RecyclerView.Adapter<CsvPreviewAdapter.RowViewHolder> {

    public interface OnEditRowListener {
        void onEditRow(RowEditState row);
    }

    private final OnEditRowListener listener;
    private final List<RowEditState> items = new ArrayList<>();
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> accountNames = new HashMap<>();

    public CsvPreviewAdapter(OnEditRowListener listener) {
        this.listener = listener;
    }

    public void submitData(
            List<RowEditState> rows,
            List<Category> categories,
            List<Account> accounts
    ) {
        items.clear();
        if (rows != null) {
            items.addAll(rows);
        }
        categoryNames.clear();
        if (categories != null) {
            for (Category c : categories) {
                categoryNames.put(c.getId(), c.getName());
            }
        }
        accountNames.clear();
        if (accounts != null) {
            for (Account a : accounts) {
                accountNames.put(a.getId(), a.getName());
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public RowViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemCsvPreviewRowBinding binding = ItemCsvPreviewRowBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new RowViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull RowViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class RowViewHolder extends RecyclerView.ViewHolder {
        private final ItemCsvPreviewRowBinding b;

        RowViewHolder(ItemCsvPreviewRowBinding binding) {
            super(binding.getRoot());
            this.b = binding;
        }

        void bind(RowEditState state) {
            CsvRowPreviewDto p = state.previewRow;
            String dateText = p.txDate != null ? p.txDate : "Invalid date";
            String dirText = p.direction != null ? p.direction : "UNKNOWN";
            b.tvRowDate.setText("Row " + p.rowNumber + " · " + dateText + " · " + dirText);

            String merchant = (state.merchant != null && !state.merchant.isEmpty())
                    ? state.merchant
                    : "Unknown Merchant";
            b.tvRowMerchant.setText(merchant);
            boolean isUnknownMerchant = "Unknown Merchant".equalsIgnoreCase(merchant);
            b.tvRowMerchant.setTextColor(ContextCompat.getColor(
                    b.getRoot().getContext(),
                    isUnknownMerchant ? R.color.ps_accent : R.color.ps_foreground
            ));

            b.tvRowAmount.setText(p.amountPaise > 0 ? MoneyFormat.formatPaise(p.amountPaise) : "—");
            int amountColor = "CREDIT".equals(p.direction) ? R.color.ps_pos : R.color.ps_neg;
            b.tvRowAmount.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), amountColor));

            b.tvRowDescription.setText(p.rawNarration != null ? p.rawNarration : "");

            if (p.errors != null && !p.errors.isEmpty()) {
                b.tvRowError.setVisibility(View.VISIBLE);
                b.tvRowError.setText(String.join("; ", p.errors));
                b.tvRowError.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.ps_neg));
            } else if (p.possibleDuplicateTx != null) {
                b.tvRowError.setVisibility(View.VISIBLE);
                b.tvRowError.setText("Matches existing: " + p.possibleDuplicateTx.merchant
                        + " (" + p.possibleDuplicateTx.txDate + ")");
                b.tvRowError.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.ps_accent));
            } else {
                b.tvRowError.setVisibility(View.GONE);
            }

            bindStatusBadge(p.status);
            bindActionBadge(state.action);
            b.tvRowMeta.setText(buildMetaText(state));

            boolean editable = !ImportCsvViewModel.STATUS_ALREADY_IMPORTED.equals(p.status)
                    && !ImportCsvViewModel.STATUS_INVALID.equals(p.status);
            b.btnEditRow.setEnabled(editable);
            b.btnEditRow.setAlpha(editable ? 1.0f : 0.45f);
            b.btnEditRow.setOnClickListener(v -> {
                if (editable) {
                    listener.onEditRow(state);
                }
            });
        }

        private void bindStatusBadge(String status) {
            if (ImportCsvViewModel.STATUS_READY.equals(status)) {
                b.tvRowStatusBadge.setText("READY");
                b.tvRowStatusBadge.setBackgroundResource(R.drawable.bg_pill_pos);
                b.tvRowStatusBadge.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.ps_pos));
            } else if (ImportCsvViewModel.STATUS_POSSIBLE_DUPLICATE.equals(status)) {
                b.tvRowStatusBadge.setText("DUPLICATE?");
                b.tvRowStatusBadge.setBackgroundResource(R.drawable.bg_pill_warn);
                b.tvRowStatusBadge.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.ps_accent));
            } else if (ImportCsvViewModel.STATUS_ALREADY_IMPORTED.equals(status)) {
                b.tvRowStatusBadge.setText("IMPORTED");
                b.tvRowStatusBadge.setBackgroundResource(R.drawable.bg_pill_muted);
                b.tvRowStatusBadge.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.ps_muted));
            } else {
                b.tvRowStatusBadge.setText("INVALID");
                b.tvRowStatusBadge.setBackgroundResource(R.drawable.bg_pill_neg);
                b.tvRowStatusBadge.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.ps_neg));
            }
        }

        private void bindActionBadge(String action) {
            if (ImportCsvViewModel.ACTION_IMPORT.equals(action)
                    || ImportCsvViewModel.ACTION_IMPORT_ANYWAY.equals(action)) {
                b.tvRowActionBadge.setText(ImportCsvViewModel.ACTION_IMPORT_ANYWAY.equals(action)
                        ? "IMPORT ANYWAY"
                        : "IMPORT");
                b.tvRowActionBadge.setBackgroundResource(R.drawable.bg_pill_pos);
                b.tvRowActionBadge.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.ps_pos));
            } else {
                b.tvRowActionBadge.setText("SKIP");
                b.tvRowActionBadge.setBackgroundResource(R.drawable.bg_pill_muted);
                b.tvRowActionBadge.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.ps_muted));
            }
        }

        private String buildMetaText(RowEditState state) {
            if (state.classification == null) {
                return "Invalid row";
            }
            if ("TRANSFER".equals(state.classification)) {
                String counterparty = state.counterpartyAccountId != null
                        ? accountNames.getOrDefault(state.counterpartyAccountId, "Select account")
                        : "Select counterparty";
                return "TRANSFER → " + counterparty;
            }
            if ("LOAN_RECEIVED".equals(state.classification)) {
                return "LOAN RECEIVED";
            }
            String catName = state.categoryId != null
                    ? categoryNames.getOrDefault(state.categoryId, state.previewRow.suggestedCategoryCode)
                    : "No category";
            return state.classification + " · " + (catName != null ? catName : "");
        }
    }
}
