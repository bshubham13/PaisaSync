package com.paisasync.android.ui.settings;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.paisasync.android.PaisaSyncApp;
import com.paisasync.android.R;
import com.paisasync.android.data.remote.dto.CsvColumnMappingDto;
import com.paisasync.android.data.remote.dto.CsvImportCommitResponseDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewResponseDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewResponseDto.PreviewSummaryDto;
import com.paisasync.android.databinding.FragmentImportCsvBinding;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Category;
import com.paisasync.android.ui.settings.ImportCsvViewModel.RowEditState;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Secondary Settings screen for SAF CSV statement import with preview, row overrides, and commit. */
public class ImportCsvFragment extends Fragment {

    private static final String CSV_IMPORTS_DIR = "csv_imports";
    private static final String KEY_NOTIFIED_BATCH_ID = "csv_notified_batch_id";
    private static final long MAX_CSV_BYTES = 10L * 1024L * 1024L;
    private static final int COPY_BUFFER_BYTES = 8192;

    private static final String[] DELIMITER_VALUES = {"AUTO", ",", ";", "\t"};
    private static final String[] DELIMITER_LABELS = {"Auto-detect", "Comma (,)", "Semicolon (;)", "Tab"};
    private static final String[] AMOUNT_MODE_VALUES = {"SPLIT_DEBIT_CREDIT", "SIGNED_AMOUNT", "AMOUNT_AND_DR_CR"};
    private static final String[] AMOUNT_MODE_LABELS = {"Split Debit / Credit", "Signed Amount", "Amount + Dr/Cr"};

    private FragmentImportCsvBinding binding;
    private ImportCsvViewModel viewModel;
    private CsvPreviewAdapter adapter;
    private List<Account> currentAccounts = new ArrayList<>();
    private List<Category> currentCategories = new ArrayList<>();
    @Nullable
    private String notifiedBatchId;

    private final ActivityResultLauncher<String[]> openCsvLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null || !isAdded()) {
                    return;
                }
                stageAndPreviewUri(uri);
            });

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            notifiedBatchId = savedInstanceState.getString(KEY_NOTIFIED_BATCH_ID);
        } else {
            cleanupCsvImportsDir();
        }
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentImportCsvBinding.inflate(inflater, container, false);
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
                return (T) new ImportCsvViewModel(
                        app.getImportRepository(),
                        app.getAccountRepository(),
                        app.getCategoryRepository()
                );
            }
        }).get(ImportCsvViewModel.class);

        setupSpinners();

        adapter = new CsvPreviewAdapter(this::showRowEditDialog);
        binding.recyclerCsvRows.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.recyclerCsvRows.setAdapter(adapter);

        binding.btnSelectCsv.setOnClickListener(v -> {
            if (currentAccounts.isEmpty()) {
                Snackbar.make(binding.getRoot(), "Create an account before importing a CSV.", Snackbar.LENGTH_SHORT).show();
                return;
            }
            openCsvLauncher.launch(new String[]{"text/csv", "text/comma-separated-values", "application/csv", "*/*"});
        });
        binding.btnConfirmCsvImport.setOnClickListener(v -> viewModel.confirmCommit());
        binding.btnRePreviewCsv.setOnClickListener(v -> viewModel.rePreview());

        viewModel.getAccounts().observe(getViewLifecycleOwner(), accounts -> {
            currentAccounts = accounts != null ? accounts : new ArrayList<>();
            bindAccountSpinner();
            refreshAdapterIfPreviewReady();
        });
        viewModel.getCategories().observe(getViewLifecycleOwner(), cats -> {
            currentCategories = cats != null ? cats : new ArrayList<>();
            refreshAdapterIfPreviewReady();
        });
        viewModel.getValidationError().observe(getViewLifecycleOwner(), err -> {
            if (err != null && !err.isEmpty() && binding != null) {
                Snackbar.make(binding.getRoot(), err, Snackbar.LENGTH_LONG).show();
                viewModel.clearValidationError();
            }
        });
        viewModel.getState().observe(getViewLifecycleOwner(), state -> renderState(state, app));

        viewModel.loadReferenceDataIfNeeded();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (notifiedBatchId != null) {
            outState.putString(KEY_NOTIFIED_BATCH_ID, notifiedBatchId);
        }
    }

    private void setupSpinners() {
        ArrayAdapter<String> delimAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_item, DELIMITER_LABELS);
        delimAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerDelimiter.setAdapter(delimAdapter);

        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_item, AMOUNT_MODE_LABELS);
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerAmountMode.setAdapter(modeAdapter);
        binding.spinnerAmountMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                if (binding == null) {
                    return;
                }
                String mode = AMOUNT_MODE_VALUES[position];
                boolean isSplit = "SPLIT_DEBIT_CREDIT".equals(mode);
                binding.layoutSplitColumns.setVisibility(isSplit ? View.VISIBLE : View.GONE);
                binding.layoutSingleAmountColumns.setVisibility(isSplit ? View.GONE : View.VISIBLE);
                binding.tilDrCrColumn.setVisibility("AMOUNT_AND_DR_CR".equals(mode) ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void bindAccountSpinner() {
        if (binding == null) {
            return;
        }
        List<String> labels = new ArrayList<>();
        if (currentAccounts.isEmpty()) {
            labels.add("No accounts available");
        } else {
            for (Account a : currentAccounts) {
                labels.add(a.getName());
            }
        }
        ArrayAdapter<String> accAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_item, labels);
        accAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerTargetAccount.setAdapter(accAdapter);
    }

    private void stageAndPreviewUri(Uri uri) {
        String selectedAccountId = getSelectedTargetAccountId();
        if (selectedAccountId == null) {
            viewModel.reportFileReadError("Please select a target account first.");
            return;
        }

        String displayName = resolveDisplayName(uri);
        viewModel.setReadingFile(displayName);

        ContentResolver resolver = requireContext().getContentResolver();
        File stagedDir = new File(requireContext().getCacheDir(), CSV_IMPORTS_DIR);
        if (!stagedDir.exists() && !stagedDir.mkdirs()) {
            viewModel.reportFileReadError("Unable to prepare temporary file storage.");
            return;
        }
        File stagedFile = new File(stagedDir, "import-" + System.currentTimeMillis() + ".csv");

        long totalBytes = 0L;
        byte[] buffer = new byte[COPY_BUFFER_BYTES];
        try (InputStream in = resolver.openInputStream(uri);
             FileOutputStream out = new FileOutputStream(stagedFile)) {
            if (in == null) {
                deleteQuietly(stagedFile);
                viewModel.reportFileReadError("Could not open selected CSV file.");
                return;
            }
            int read;
            while ((read = in.read(buffer)) != -1) {
                totalBytes += read;
                if (totalBytes > MAX_CSV_BYTES) {
                    deleteQuietly(stagedFile);
                    viewModel.reportFileReadError("CSV file exceeds the 10 MB limit.");
                    return;
                }
                out.write(buffer, 0, read);
            }
        } catch (IOException | SecurityException ex) {
            deleteQuietly(stagedFile);
            viewModel.reportFileReadError("Failed to read selected CSV file.");
            return;
        }

        if (totalBytes == 0L) {
            deleteQuietly(stagedFile);
            viewModel.reportFileReadError("Selected CSV file is empty.");
            return;
        }

        viewModel.startPreview(stagedFile, displayName, totalBytes, selectedAccountId, buildColumnMapping());
    }

    @Nullable
    private String getSelectedTargetAccountId() {
        int pos = binding.spinnerTargetAccount.getSelectedItemPosition();
        if (pos < 0 || pos >= currentAccounts.size()) {
            return null;
        }
        return currentAccounts.get(pos).getId();
    }

    private CsvColumnMappingDto buildColumnMapping() {
        int delimPos = binding.spinnerDelimiter.getSelectedItemPosition();
        String delimiter = delimPos >= 0 && delimPos < DELIMITER_VALUES.length
                ? DELIMITER_VALUES[delimPos]
                : "AUTO";

        int modePos = binding.spinnerAmountMode.getSelectedItemPosition();
        String amountMode = modePos >= 0 && modePos < AMOUNT_MODE_VALUES.length
                ? AMOUNT_MODE_VALUES[modePos]
                : "SPLIT_DEBIT_CREDIT";

        return new CsvColumnMappingDto(
                delimiter,
                readText(binding.etDateColumn, "Date"),
                null,
                readText(binding.etNarrationColumn, "Narration"),
                amountMode,
                readText(binding.etDebitColumn, "Debit"),
                readText(binding.etCreditColumn, "Credit"),
                readText(binding.etAmountColumn, "Amount"),
                readText(binding.etDrCrColumn, "Type")
        );
    }

    private void renderState(ImportCsvViewModel.UiState state, PaisaSyncApp app) {
        if (binding == null || state == null) {
            return;
        }
        boolean busy = state.getStatus() == ImportCsvViewModel.Status.LOADING;
        binding.btnSelectCsv.setEnabled(!busy);
        binding.btnConfirmCsvImport.setEnabled(!busy);
        binding.progressBar.setVisibility(busy ? View.VISIBLE : View.GONE);
        binding.tvLoadingMessage.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (busy) {
            binding.tvLoadingMessage.setText(state.getMessage());
        }

        if (state.getFileName() != null) {
            binding.tvSelectedCsvFile.setVisibility(View.VISIBLE);
            binding.tvSelectedCsvFile.setText(String.format(
                    Locale.ENGLISH,
                    "File: %s (%.1f KB)",
                    state.getFileName(),
                    state.getFileSizeBytes() / 1024.0
            ));
        } else {
            binding.tvSelectedCsvFile.setVisibility(View.GONE);
        }

        binding.statusCard.setVisibility(View.GONE);
        binding.btnRePreviewCsv.setVisibility(View.GONE);
        binding.previewContainer.setVisibility(View.GONE);

        switch (state.getStatus()) {
            case PREVIEW_READY:
                bindPreview(state);
                break;
            case COMMIT_SUCCESS:
                bindSuccess(state.getCommitResult(), app);
                break;
            case ERROR:
                bindError(state);
                break;
            case IDLE:
            case LOADING:
                break;
        }
    }

    private void bindPreview(ImportCsvViewModel.UiState state) {
        CsvImportPreviewResponseDto p = state.getPreview();
        if (p == null || p.summary == null) {
            return;
        }
        PreviewSummaryDto s = p.summary;
        binding.previewContainer.setVisibility(View.VISIBLE);
        binding.tvPreviewSummary.setText(String.format(
                Locale.ENGLISH,
                "Total rows: %d  ·  Ignored summary: %d\n"
                        + "Ready: %d  ·  Possible duplicate: %d\n"
                        + "Already imported: %d  ·  Invalid: %d",
                s.totalDataRows,
                s.ignoredSummaryRows,
                s.readyCount,
                s.possibleDuplicateCount,
                s.alreadyImportedCount,
                s.invalidCount
        ));
        binding.tvFileAlreadyImportedNote.setVisibility(p.fileAlreadyImported ? View.VISIBLE : View.GONE);
        adapter.submitData(state.getRows(), currentCategories, currentAccounts);
    }

    private void refreshAdapterIfPreviewReady() {
        ImportCsvViewModel.UiState state = viewModel.getState().getValue();
        if (state != null && state.getStatus() == ImportCsvViewModel.Status.PREVIEW_READY) {
            adapter.submitData(state.getRows(), currentCategories, currentAccounts);
        }
    }

    private void bindSuccess(CsvImportCommitResponseDto res, PaisaSyncApp app) {
        if (res == null) {
            return;
        }
        binding.statusCard.setVisibility(View.VISIBLE);
        binding.statusCard.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.ps_pos));
        binding.tvStatusTitle.setText(res.alreadyCommitted ? "Already imported (replayed)" : "CSV import complete");
        binding.tvStatusTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.ps_pos));

        int exp = res.createdByClassification != null ? res.createdByClassification.expense : 0;
        int inc = res.createdByClassification != null ? res.createdByClassification.income : 0;
        int tfr = res.createdByClassification != null ? res.createdByClassification.transfer : 0;
        int loan = res.createdByClassification != null ? res.createdByClassification.loanReceived : 0;

        binding.tvStatusMessage.setText(String.format(
                Locale.ENGLISH,
                "Created: %d  ·  Skipped: %d\n"
                        + "Breakdown — Expense: %d, Income: %d, Transfer: %d, Loan received: %d",
                res.createdCount,
                res.skippedCount,
                exp,
                inc,
                tfr,
                loan
        ));

        if (!res.alreadyCommitted && (res.batchId == null || !res.batchId.equals(notifiedBatchId))) {
            notifiedBatchId = res.batchId;
            app.notifyRestoreCompleted();
        }
    }

    private void bindError(ImportCsvViewModel.UiState state) {
        binding.statusCard.setVisibility(View.VISIBLE);
        binding.statusCard.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.ps_neg));
        binding.tvStatusTitle.setText("CSV import failed");
        binding.tvStatusTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.ps_neg));
        binding.tvStatusMessage.setText(state.getMessage());
        binding.btnRePreviewCsv.setVisibility(state.isCanRePreview() ? View.VISIBLE : View.GONE);
    }

    private void showRowEditDialog(RowEditState row) {
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad, pad, 0);

        TextView lblAction = new TextView(requireContext());
        lblAction.setText("Action");
        container.addView(lblAction);

        Spinner spAction = new Spinner(requireContext());
        List<String> actionValues = new ArrayList<>();
        if (ImportCsvViewModel.STATUS_POSSIBLE_DUPLICATE.equals(row.previewRow.status)) {
            actionValues.add(ImportCsvViewModel.ACTION_SKIP);
            actionValues.add(ImportCsvViewModel.ACTION_IMPORT_ANYWAY);
        } else {
            actionValues.add(ImportCsvViewModel.ACTION_IMPORT);
            actionValues.add(ImportCsvViewModel.ACTION_SKIP);
        }
        spAction.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, actionValues));
        int actIdx = actionValues.indexOf(row.action);
        if (actIdx >= 0) {
            spAction.setSelection(actIdx);
        }
        container.addView(spAction);

        TextView lblClass = new TextView(requireContext());
        lblClass.setText("Classification");
        lblClass.setPadding(0, pad / 2, 0, 0);
        container.addView(lblClass);

        List<String> classValues = new ArrayList<>();
        if ("CREDIT".equals(row.previewRow.direction)) {
            classValues.add("INCOME");
            classValues.add("TRANSFER");
            classValues.add("LOAN_RECEIVED");
        } else {
            classValues.add("EXPENSE");
            classValues.add("TRANSFER");
        }
        Spinner spClass = new Spinner(requireContext());
        spClass.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, classValues));
        int clsIdx = classValues.indexOf(row.classification);
        if (clsIdx >= 0) {
            spClass.setSelection(clsIdx);
        }
        container.addView(spClass);

        TextView lblTarget = new TextView(requireContext());
        lblTarget.setPadding(0, pad / 2, 0, 0);
        container.addView(lblTarget);

        Spinner spCatOrAcc = new Spinner(requireContext());
        container.addView(spCatOrAcc);

        List<String> choiceIds = new ArrayList<>();
        Runnable populateChoices = () -> {
            choiceIds.clear();
            List<String> labels = new ArrayList<>();
            String cls = classValues.get(spClass.getSelectedItemPosition());
            if ("TRANSFER".equals(cls)) {
                lblTarget.setText("Counterparty account");
                String targetAccId = getSelectedTargetAccountId();
                for (Account a : currentAccounts) {
                    if (!a.getId().equals(targetAccId)) {
                        choiceIds.add(a.getId());
                        labels.add(a.getName());
                    }
                }
                spCatOrAcc.setVisibility(View.VISIBLE);
            } else if ("LOAN_RECEIVED".equals(cls)) {
                lblTarget.setText("Category (none for Loan received)");
                spCatOrAcc.setVisibility(View.GONE);
            } else {
                lblTarget.setText("Category");
                String expectedType = "INCOME".equals(cls) ? "income" : "expense";
                for (Category c : currentCategories) {
                    if (!c.isArchived() && expectedType.equals(c.getType())) {
                        choiceIds.add(c.getId());
                        labels.add(c.getName());
                    }
                }
                spCatOrAcc.setVisibility(View.VISIBLE);
            }
            spCatOrAcc.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, labels));
            String currentId = "TRANSFER".equals(cls) ? row.counterpartyAccountId : row.categoryId;
            int idx = currentId != null ? choiceIds.indexOf(currentId) : -1;
            if (idx >= 0) {
                spCatOrAcc.setSelection(idx);
            }
        };

        spClass.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                populateChoices.run();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        populateChoices.run();

        TextView lblMerchant = new TextView(requireContext());
        lblMerchant.setText("Merchant");
        lblMerchant.setPadding(0, pad / 2, 0, 0);
        container.addView(lblMerchant);

        EditText etMerchant = new EditText(requireContext());
        etMerchant.setText(row.merchant);
        container.addView(etMerchant);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Edit Row " + row.previewRow.rowNumber)
                .setView(container)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Apply", (d, which) -> {
                    String action = actionValues.get(spAction.getSelectedItemPosition());
                    String cls = classValues.get(spClass.getSelectedItemPosition());
                    String selectedId = spCatOrAcc.getVisibility() == View.VISIBLE
                            && spCatOrAcc.getSelectedItemPosition() >= 0
                            && spCatOrAcc.getSelectedItemPosition() < choiceIds.size()
                            ? choiceIds.get(spCatOrAcc.getSelectedItemPosition())
                            : null;
                    String catId = ("EXPENSE".equals(cls) || "INCOME".equals(cls)) ? selectedId : null;
                    String counterpartyId = "TRANSFER".equals(cls) ? selectedId : null;
                    viewModel.updateRowOverride(
                            row.previewRow.rowNumber,
                            action,
                            cls,
                            catId,
                            counterpartyId,
                            etMerchant.getText().toString()
                    );
                })
                .show();
    }

    private String resolveDisplayName(Uri uri) {
        ContentResolver resolver = requireContext().getContentResolver();
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    if (name != null && !name.trim().isEmpty()) {
                        return name.trim();
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Fall through to default name.
        }
        return "statement.csv";
    }

    private static String readText(EditText et, String fallback) {
        String s = et.getText() != null ? et.getText().toString().trim() : "";
        return s.isEmpty() ? fallback : s;
    }

    private void cleanupCsvImportsDir() {
        if (getContext() == null) {
            return;
        }
        File dir = new File(requireContext().getCacheDir(), CSV_IMPORTS_DIR);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                deleteQuietly(f);
            }
        }
    }

    private static void deleteQuietly(@Nullable File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
