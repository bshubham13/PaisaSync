package com.paisasync.android.ui.settings;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.paisasync.android.PaisaSyncApp;
import com.paisasync.android.R;
import com.paisasync.android.core.export.DataExportFormatter.ExportFormat;
import com.paisasync.android.core.export.DataExportFormatter.ExportScope;
import com.paisasync.android.databinding.FragmentExportDataBinding;
import com.paisasync.android.ui.settings.ExportViewModel.ExportAction;
import com.paisasync.android.ui.settings.ExportViewModel.ExportPayload;
import com.paisasync.android.ui.settings.ExportViewModel.Status;
import com.paisasync.android.ui.settings.ExportViewModel.UiState;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.Locale;

/** Screen for exporting real PaisaSync financial data to CSV, JSON, or ZIP. */
public class ExportDataFragment extends Fragment {

    private static final String KEY_FROM_DATE = "state_from_date";
    private static final String KEY_TO_DATE = "state_to_date";
    private static final String KEY_SCOPE = "state_scope";
    private static final String KEY_FORMAT = "state_format";
    private static final String KEY_AWAITING_SAF_RESULT = "state_awaiting_saf_result";
    private static final String EXPORTS_DIR = "exports";
    private static final long STALE_SHARE_FILE_AGE_MS = 60L * 60L * 1000L;

    private FragmentExportDataBinding binding;
    private ExportViewModel viewModel;

    @Nullable
    private String fromDate;
    @Nullable
    private String toDate;
    private ExportScope selectedScope = ExportScope.COMPLETE;
    private ExportFormat selectedFormat = ExportFormat.CSV;
    private boolean awaitingSafResult = false;
    @Nullable
    private ExportPayload pendingSavePayload;

    private final ActivityResultLauncher<Intent> saveDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                awaitingSafResult = false;
                ExportPayload payload = pendingSavePayload;
                pendingSavePayload = null;
                if (payload == null && viewModel != null) {
                    UiState current = viewModel.getState().getValue();
                    if (current != null) {
                        payload = current.getPayload();
                    }
                }
                if (payload == null) {
                    return;
                }
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                    viewModel.consumePayload("Save cancelled.");
                    return;
                }
                Uri uri = result.getData().getData();
                if (uri == null) {
                    viewModel.reportDeliveryError("No destination file was selected.");
                    return;
                }
                writePayloadToUri(uri, payload);
            });

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            fromDate = savedInstanceState.getString(KEY_FROM_DATE);
            toDate = savedInstanceState.getString(KEY_TO_DATE);
            String scopeName = savedInstanceState.getString(KEY_SCOPE);
            if (scopeName != null) {
                try {
                    selectedScope = ExportScope.valueOf(scopeName);
                } catch (IllegalArgumentException ignored) {
                    selectedScope = ExportScope.COMPLETE;
                }
            }
            String formatName = savedInstanceState.getString(KEY_FORMAT);
            if (formatName != null) {
                try {
                    selectedFormat = ExportFormat.valueOf(formatName);
                } catch (IllegalArgumentException ignored) {
                    selectedFormat = ExportFormat.CSV;
                }
            }
            awaitingSafResult = savedInstanceState.getBoolean(KEY_AWAITING_SAF_RESULT, false);
        }
        cleanupStaleShareFiles(STALE_SHARE_FILE_AGE_MS);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentExportDataBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        PaisaSyncApp app = (PaisaSyncApp) requireActivity().getApplication();
        viewModel = new ViewModelProvider(this, new ViewModelProvider.Factory() {
            @NonNull
            @Override
            @SuppressWarnings("unchecked")
            public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
                return (T) new ExportViewModel(
                        app.getAccountRepository(),
                        app.getCategoryRepository(),
                        app.getBudgetRepository(),
                        app.getTransactionRepository()
                );
            }
        }).get(ExportViewModel.class);

        restoreChipSelections();
        updateScopeAndFormatUi();
        updateDateButtonsUi();

        binding.chipGroupScope.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            selectedScope = scopeForChipId(checkedIds.get(0));
            updateScopeAndFormatUi();
        });

        binding.chipGroupFormat.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                return;
            }
            selectedFormat = formatForChipId(checkedIds.get(0));
            updateScopeAndFormatUi();
        });

        binding.btnFromDate.setOnClickListener(v -> showDatePicker(true));
        binding.btnToDate.setOnClickListener(v -> showDatePicker(false));
        binding.btnClearDates.setOnClickListener(v -> {
            fromDate = null;
            toDate = null;
            updateDateButtonsUi();
        });

        binding.btnSaveExport.setOnClickListener(v -> triggerExport(ExportAction.SAVE));
        binding.btnShareExport.setOnClickListener(v -> triggerExport(ExportAction.SHARE));

        viewModel.getState().observe(getViewLifecycleOwner(), this::renderState);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_FROM_DATE, fromDate);
        outState.putString(KEY_TO_DATE, toDate);
        outState.putString(KEY_SCOPE, selectedScope.name());
        outState.putString(KEY_FORMAT, selectedFormat.name());
        outState.putBoolean(KEY_AWAITING_SAF_RESULT, awaitingSafResult);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private void restoreChipSelections() {
        int scopeChipId;
        switch (selectedScope) {
            case TRANSACTIONS:
                scopeChipId = R.id.chipScopeTransactions;
                break;
            case ACCOUNTS:
                scopeChipId = R.id.chipScopeAccounts;
                break;
            case CATEGORIES:
                scopeChipId = R.id.chipScopeCategories;
                break;
            case BUDGETS:
                scopeChipId = R.id.chipScopeBudgets;
                break;
            case COMPLETE:
            default:
                scopeChipId = R.id.chipScopeComplete;
                break;
        }
        binding.chipGroupScope.check(scopeChipId);

        int formatChipId = selectedFormat == ExportFormat.JSON
                ? R.id.chipFormatJson
                : R.id.chipFormatCsv;
        binding.chipGroupFormat.check(formatChipId);
    }

    private ExportScope scopeForChipId(int chipId) {
        if (chipId == R.id.chipScopeTransactions) {
            return ExportScope.TRANSACTIONS;
        }
        if (chipId == R.id.chipScopeAccounts) {
            return ExportScope.ACCOUNTS;
        }
        if (chipId == R.id.chipScopeCategories) {
            return ExportScope.CATEGORIES;
        }
        if (chipId == R.id.chipScopeBudgets) {
            return ExportScope.BUDGETS;
        }
        return ExportScope.COMPLETE;
    }

    private ExportFormat formatForChipId(int chipId) {
        return chipId == R.id.chipFormatJson ? ExportFormat.JSON : ExportFormat.CSV;
    }

    private void updateScopeAndFormatUi() {
        boolean supportsDateRange = selectedScope == ExportScope.COMPLETE
                || selectedScope == ExportScope.TRANSACTIONS;
        binding.cardDateRange.setVisibility(supportsDateRange ? View.VISIBLE : View.GONE);

        switch (selectedScope) {
            case COMPLETE:
                binding.tvScopeNote.setText(
                        "Exports all transactions (with optional date filter), accounts, categories (including archived), and budgets.");
                break;
            case TRANSACTIONS:
                binding.tvScopeNote.setText(
                        "Exports expenses, income, transfers, and loans with account names, category names, and archived flags.");
                break;
            case ACCOUNTS:
                binding.tvScopeNote.setText(
                        "Exports all accounts with server-derived balances, opening balances, and transaction counts.");
                break;
            case CATEGORIES:
                binding.tvScopeNote.setText(
                        "Exports all built-in and custom categories, including archived categories.");
                break;
            case BUDGETS:
                binding.tvScopeNote.setText(
                        "Exports all monthly budgets with backend-derived spent, remaining, and status values.");
                break;
        }

        if (selectedFormat == ExportFormat.JSON) {
            binding.tvFormatNote.setText(
                    "Exports a single structured JSON file (schemaVersion 1) preserving exact integer paise values.");
        } else if (selectedScope == ExportScope.COMPLETE) {
            binding.tvFormatNote.setText(
                    "Exports a .zip archive containing transactions.csv, accounts.csv, categories.csv, and budgets.csv (UTF-8 with BOM).");
        } else {
            binding.tvFormatNote.setText(
                    "Exports an RFC-4180 UTF-8 CSV (with BOM) containing plain decimal INR and exact integer paise columns.");
        }
    }

    private void updateDateButtonsUi() {
        binding.btnFromDate.setText(fromDate == null ? "From: Any" : "From: " + fromDate);
        binding.btnToDate.setText(toDate == null ? "To: Any" : "To: " + toDate);
        binding.btnClearDates.setVisibility(
                (fromDate != null || toDate != null) ? View.VISIBLE : View.GONE
        );
    }

    private void showDatePicker(boolean isFrom) {
        String existing = isFrom ? fromDate : toDate;
        LocalDate initial = LocalDate.now();
        if (existing != null) {
            try {
                initial = LocalDate.parse(existing);
            } catch (Exception ignored) {
                initial = LocalDate.now();
            }
        }
        DatePickerDialog dialog = new DatePickerDialog(
                requireContext(),
                (view, year, month, dayOfMonth) -> {
                    String formatted = String.format(
                            Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth);
                    if (isFrom) {
                        fromDate = formatted;
                    } else {
                        toDate = formatted;
                    }
                    updateDateButtonsUi();
                },
                initial.getYear(),
                initial.getMonthValue() - 1,
                initial.getDayOfMonth()
        );
        dialog.show();
    }

    private void triggerExport(ExportAction action) {
        viewModel.startExport(selectedScope, selectedFormat, fromDate, toDate, action);
    }

    private void renderState(UiState state) {
        if (state == null || binding == null) {
            return;
        }
        boolean isLoading = state.getStatus() == Status.LOADING;
        binding.btnSaveExport.setEnabled(!isLoading);
        binding.btnShareExport.setEnabled(!isLoading);
        binding.btnFromDate.setEnabled(!isLoading);
        binding.btnToDate.setEnabled(!isLoading);
        binding.btnClearDates.setEnabled(!isLoading);

        if (isLoading) {
            binding.layoutExportProgress.setVisibility(View.VISIBLE);
            binding.tvExportProgress.setText(
                    state.getMessage() != null ? state.getMessage() : "Preparing export…");
            binding.cardExportStatus.setVisibility(View.GONE);
            return;
        }

        binding.layoutExportProgress.setVisibility(View.GONE);

        if (state.getStatus() == Status.ERROR) {
            binding.cardExportStatus.setVisibility(View.VISIBLE);
            binding.cardExportStatus.setStrokeColor(
                    ContextCompat.getColor(requireContext(), R.color.ps_neg));
            binding.tvExportStatusTitle.setText("Export failed");
            binding.tvExportStatusTitle.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.ps_neg));
            binding.tvExportStatusMessage.setText(
                    state.getMessage() != null ? state.getMessage() : "Could not complete export.");
            return;
        }

        if (state.getStatus() == Status.SUCCESS) {
            ExportPayload payload = state.getPayload();
            if (payload != null) {
                if (payload.getAction() == ExportAction.SAVE && awaitingSafResult) {
                    binding.cardExportStatus.setVisibility(View.GONE);
                    return;
                }
                deliverPayload(payload);
                return;
            }
            binding.cardExportStatus.setVisibility(View.VISIBLE);
            binding.cardExportStatus.setStrokeColor(
                    ContextCompat.getColor(requireContext(), R.color.ps_pos));
            binding.tvExportStatusTitle.setText("Export ready");
            binding.tvExportStatusTitle.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.ps_pos));
            binding.tvExportStatusMessage.setText(
                    state.getMessage() != null ? state.getMessage() : "Export completed.");
            return;
        }

        binding.cardExportStatus.setVisibility(View.GONE);
    }

    private void deliverPayload(ExportPayload payload) {
        if (payload.getAction() == ExportAction.SAVE) {
            pendingSavePayload = payload;
            awaitingSafResult = true;
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(payload.getMimeType());
            intent.putExtra(Intent.EXTRA_TITLE, payload.getFileName());
            try {
                saveDocumentLauncher.launch(intent);
            } catch (ActivityNotFoundException ex) {
                pendingSavePayload = null;
                awaitingSafResult = false;
                viewModel.reportDeliveryError("No file manager available to save this file.");
            }
        } else {
            sharePayload(payload);
        }
    }

    private void writePayloadToUri(Uri uri, ExportPayload payload) {
        try (OutputStream out = requireContext().getContentResolver().openOutputStream(uri)) {
            if (out == null) {
                viewModel.reportDeliveryError("Could not open destination file for writing.");
                return;
            }
            out.write(payload.getBytes());
            out.flush();
            viewModel.consumePayload(
                    "Saved " + payload.getFileName() + " (" + payload.getSummary() + ").");
        } catch (IOException | SecurityException ex) {
            viewModel.reportDeliveryError("Could not write file: " + ex.getMessage());
        }
    }

    private void sharePayload(ExportPayload payload) {
        cleanupStaleShareFiles(0L);
        File exportsDir = new File(requireContext().getCacheDir(), EXPORTS_DIR);
        if (!exportsDir.exists() && !exportsDir.mkdirs()) {
            viewModel.reportDeliveryError("Could not create temporary export directory.");
            return;
        }
        File outFile = new File(exportsDir, payload.getFileName());
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(payload.getBytes());
            fos.flush();
        } catch (IOException ex) {
            if (outFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outFile.delete();
            }
            viewModel.reportDeliveryError("Could not write temporary share file.");
            return;
        }

        try {
            String authority = requireContext().getPackageName() + ".fileprovider";
            Uri contentUri = FileProvider.getUriForFile(requireContext(), authority, outFile);
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType(payload.getMimeType());
            shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, payload.getFileName());
            shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(shareIntent, "Share PaisaSync export"));
            viewModel.consumePayload(
                    "Ready to share " + payload.getFileName() + " (" + payload.getSummary() + ").");
        } catch (IllegalArgumentException | ActivityNotFoundException ex) {
            if (outFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outFile.delete();
            }
            viewModel.reportDeliveryError("Could not launch share sheet.");
        }
    }

    private void cleanupStaleShareFiles(long maxAgeMs) {
        if (getContext() == null) {
            return;
        }
        File exportsDir = new File(requireContext().getCacheDir(), EXPORTS_DIR);
        if (!exportsDir.exists() || !exportsDir.isDirectory()) {
            return;
        }
        File[] files = exportsDir.listFiles();
        if (files == null) {
            return;
        }
        long now = System.currentTimeMillis();
        for (File file : files) {
            if (maxAgeMs <= 0L || (now - file.lastModified()) > maxAgeMs) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }
}
