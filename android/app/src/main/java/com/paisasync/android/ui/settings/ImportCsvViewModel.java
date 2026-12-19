package com.paisasync.android.ui.settings;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.data.remote.dto.CsvColumnMappingDto;
import com.paisasync.android.data.remote.dto.CsvImportCommitRequestDto;
import com.paisasync.android.data.remote.dto.CsvImportCommitRequestDto.CsvRowOverrideDto;
import com.paisasync.android.data.remote.dto.CsvImportCommitResponseDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewRequestDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewResponseDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewResponseDto.CsvRowPreviewDto;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.ImportRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import com.paisasync.android.domain.model.Account;
import com.paisasync.android.domain.model.Category;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** ViewModel managing SAF CSV selection, Generic mapping preview, per-row overrides, and atomic commit. */
public class ImportCsvViewModel extends ViewModel {

    public static final String ACTION_IMPORT = "IMPORT";
    public static final String ACTION_IMPORT_ANYWAY = "IMPORT_ANYWAY";
    public static final String ACTION_SKIP = "SKIP";

    public static final String STATUS_READY = "READY";
    public static final String STATUS_POSSIBLE_DUPLICATE = "POSSIBLE_DUPLICATE";
    public static final String STATUS_ALREADY_IMPORTED = "ALREADY_IMPORTED";
    public static final String STATUS_INVALID = "INVALID";

    public enum Status {
        IDLE,
        LOADING,
        PREVIEW_READY,
        COMMIT_SUCCESS,
        ERROR
    }

    public static final class RowEditState {
        public final CsvRowPreviewDto previewRow;
        public String action;
        public String classification;
        @Nullable
        public String categoryId;
        @Nullable
        public String counterpartyAccountId;
        public String merchant;

        public RowEditState(CsvRowPreviewDto previewRow) {
            this.previewRow = previewRow;
            this.action = defaultActionForStatus(previewRow.status);
            this.classification = previewRow.suggestedClassification;
            this.categoryId = previewRow.suggestedCategoryId;
            this.counterpartyAccountId = null;
            this.merchant = previewRow.suggestedMerchant != null ? previewRow.suggestedMerchant : "";
        }

        public boolean isSelectedToImport() {
            return ACTION_IMPORT.equals(action) || ACTION_IMPORT_ANYWAY.equals(action);
        }
    }

    public static final class UiState {
        private final Status status;
        @Nullable
        private final String message;
        @Nullable
        private final String fileName;
        private final long fileSizeBytes;
        @Nullable
        private final CsvImportPreviewResponseDto preview;
        @Nullable
        private final CsvImportCommitResponseDto commitResult;
        private final List<RowEditState> rows;
        private final boolean canRePreview;

        private UiState(
                Status status,
                @Nullable String message,
                @Nullable String fileName,
                long fileSizeBytes,
                @Nullable CsvImportPreviewResponseDto preview,
                @Nullable CsvImportCommitResponseDto commitResult,
                List<RowEditState> rows,
                boolean canRePreview
        ) {
            this.status = status;
            this.message = message;
            this.fileName = fileName;
            this.fileSizeBytes = fileSizeBytes;
            this.preview = preview;
            this.commitResult = commitResult;
            this.rows = rows;
            this.canRePreview = canRePreview;
        }

        public static UiState idle() {
            return new UiState(Status.IDLE, null, null, 0L, null, null, Collections.emptyList(), false);
        }

        public static UiState loading(String message, @Nullable String fileName, long fileSizeBytes) {
            return new UiState(Status.LOADING, message, fileName, fileSizeBytes, null, null, Collections.emptyList(), false);
        }

        public static UiState previewReady(
                String fileName,
                long fileSizeBytes,
                CsvImportPreviewResponseDto preview,
                List<RowEditState> rows
        ) {
            return new UiState(Status.PREVIEW_READY, null, fileName, fileSizeBytes, preview, null, rows, false);
        }

        public static UiState commitSuccess(
                String fileName,
                long fileSizeBytes,
                CsvImportCommitResponseDto result
        ) {
            return new UiState(Status.COMMIT_SUCCESS, null, fileName, fileSizeBytes, null, result, Collections.emptyList(), false);
        }

        public static UiState error(
                String message,
                @Nullable String fileName,
                long fileSizeBytes,
                boolean canRePreview
        ) {
            return new UiState(Status.ERROR, message, fileName, fileSizeBytes, null, null, Collections.emptyList(), canRePreview);
        }

        public Status getStatus() {
            return status;
        }

        @Nullable
        public String getMessage() {
            return message;
        }

        @Nullable
        public String getFileName() {
            return fileName;
        }

        public long getFileSizeBytes() {
            return fileSizeBytes;
        }

        @Nullable
        public CsvImportPreviewResponseDto getPreview() {
            return preview;
        }

        @Nullable
        public CsvImportCommitResponseDto getCommitResult() {
            return commitResult;
        }

        public List<RowEditState> getRows() {
            return rows;
        }

        public boolean isCanRePreview() {
            return canRePreview;
        }
    }

    private final ImportRepository importRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;

    private final MutableLiveData<UiState> state = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<List<Account>> accounts = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<List<Category>> categories = new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<String> validationError = new MutableLiveData<>(null);

    @Nullable
    private File stagedFile;
    @Nullable
    private String stagedFileName;
    private long stagedFileSize;
    @Nullable
    private String stagedAccountId;
    @Nullable
    private CsvColumnMappingDto stagedMapping;
    @Nullable
    private RequestHandle activeHandle;
    private long generation = 0L;
    private boolean referenceDataLoaded = false;

    public ImportCsvViewModel(
            ImportRepository importRepository,
            AccountRepository accountRepository,
            CategoryRepository categoryRepository
    ) {
        this.importRepository = importRepository;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
    }

    public LiveData<UiState> getState() {
        return state;
    }

    public LiveData<List<Account>> getAccounts() {
        return accounts;
    }

    public LiveData<List<Category>> getCategories() {
        return categories;
    }

    public LiveData<String> getValidationError() {
        return validationError;
    }

    public void clearValidationError() {
        validationError.setValue(null);
    }

    public boolean isBusy() {
        UiState current = state.getValue();
        return current != null && current.getStatus() == Status.LOADING;
    }

    public void loadReferenceDataIfNeeded() {
        if (referenceDataLoaded) {
            return;
        }
        referenceDataLoaded = true;
        reloadReferenceData();
    }

    public void reloadReferenceData() {
        accountRepository.listAccounts(new ResultCallback<List<Account>>() {
            @Override
            public void onSuccess(List<Account> data) {
                accounts.setValue(data != null ? data : Collections.emptyList());
            }

            @Override
            public void onError(ApiError error) {
                // Keep empty list; UI shows missing-accounts hint.
            }
        });
        categoryRepository.listCategories(null, false, new ResultCallback<List<Category>>() {
            @Override
            public void onSuccess(List<Category> data) {
                categories.setValue(data != null ? data : Collections.emptyList());
            }

            @Override
            public void onError(ApiError error) {
                // Keep empty list.
            }
        });
    }

    public void setReadingFile(String fileName) {
        if (isBusy()) {
            return;
        }
        cancelActiveHandle();
        generation++;
        state.setValue(UiState.loading("Reading CSV file…", fileName, 0L));
    }

    public void reportFileReadError(String message) {
        cancelActiveHandle();
        generation++;
        cleanupStagedFile();
        state.setValue(UiState.error(message, null, 0L, false));
    }

    public void startPreview(
            File csvFile,
            String fileName,
            long fileSizeBytes,
            String targetAccountId,
            CsvColumnMappingDto mapping
    ) {
        if (csvFile == null || !csvFile.exists()) {
            reportFileReadError("Selected CSV file could not be read.");
            return;
        }
        if (targetAccountId == null || targetAccountId.trim().isEmpty()) {
            state.setValue(UiState.error("Please select a target account first.", fileName, fileSizeBytes, false));
            return;
        }
        cancelActiveHandle();
        if (stagedFile != null && !stagedFile.equals(csvFile) && stagedFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            stagedFile.delete();
        }
        this.stagedFile = csvFile;
        this.stagedFileName = fileName;
        this.stagedFileSize = fileSizeBytes;
        this.stagedAccountId = targetAccountId;
        this.stagedMapping = mapping;

        final long gen = ++generation;
        state.setValue(UiState.loading("Analyzing CSV statement…", fileName, fileSizeBytes));

        CsvImportPreviewRequestDto request = new CsvImportPreviewRequestDto(targetAccountId, "GENERIC", mapping);
        activeHandle = importRepository.previewCsvImport(
                csvFile,
                fileName,
                request,
                new ResultCallback<CsvImportPreviewResponseDto>() {
                    @Override
                    public void onSuccess(CsvImportPreviewResponseDto data) {
                        if (gen != generation) {
                            return;
                        }
                        activeHandle = null;
                        List<RowEditState> rowEdits = buildInitialRowEdits(data);
                        state.setValue(UiState.previewReady(fileName, fileSizeBytes, data, rowEdits));
                    }

                    @Override
                    public void onError(ApiError error) {
                        if (gen != generation) {
                            return;
                        }
                        activeHandle = null;
                        state.setValue(UiState.error(formatError(error), fileName, fileSizeBytes, false));
                    }
                }
        );
    }

    public void rePreview() {
        if (isBusy() || stagedFile == null || !stagedFile.exists()
                || stagedAccountId == null || stagedMapping == null) {
            return;
        }
        startPreview(
                stagedFile,
                stagedFileName != null ? stagedFileName : "statement.csv",
                stagedFileSize,
                stagedAccountId,
                stagedMapping
        );
    }

    public boolean updateRowOverride(
            int rowNumber,
            String requestedAction,
            @Nullable String classification,
            @Nullable String categoryId,
            @Nullable String counterpartyAccountId,
            @Nullable String merchant
    ) {
        UiState current = state.getValue();
        if (current == null || current.getStatus() != Status.PREVIEW_READY || current.getPreview() == null) {
            return false;
        }

        List<RowEditState> updated = new ArrayList<>(current.getRows().size());
        boolean changed = false;
        for (RowEditState row : current.getRows()) {
            if (row.previewRow.rowNumber != rowNumber) {
                updated.add(row);
                continue;
            }
            String safeAction = sanitizeActionForStatus(row.previewRow.status, requestedAction);
            if (!ACTION_SKIP.equals(safeAction)) {
                String dir = row.previewRow.direction;
                if ("LOAN_RECEIVED".equals(classification) && !"CREDIT".equals(dir)) {
                    validationError.setValue("Loan received is only allowed for credit rows.");
                    return false;
                }
                if ("TRANSFER".equals(classification) && (counterpartyAccountId == null
                        || counterpartyAccountId.equals(stagedAccountId))) {
                    validationError.setValue("Transfer requires a different counterparty account.");
                    return false;
                }
                if (("EXPENSE".equals(classification) || "INCOME".equals(classification))
                        && (categoryId == null || categoryId.trim().isEmpty())) {
                    validationError.setValue("Please choose an active category.");
                    return false;
                }
                String trimmedMerchant = merchant != null ? merchant.trim() : "";
                if (trimmedMerchant.isEmpty() || trimmedMerchant.length() > 120) {
                    validationError.setValue("Merchant must be 1 to 120 characters.");
                    return false;
                }
                row.merchant = trimmedMerchant;
            }
            row.action = safeAction;
            if (classification != null) {
                row.classification = classification;
            }
            row.categoryId = ("TRANSFER".equals(row.classification) || "LOAN_RECEIVED".equals(row.classification))
                    ? null
                    : categoryId;
            row.counterpartyAccountId = "TRANSFER".equals(row.classification) ? counterpartyAccountId : null;
            updated.add(row);
            changed = true;
        }

        if (changed) {
            state.setValue(UiState.previewReady(
                    current.getFileName() != null ? current.getFileName() : "statement.csv",
                    current.getFileSizeBytes(),
                    current.getPreview(),
                    updated
            ));
        }
        return changed;
    }

    public void confirmCommit() {
        UiState current = state.getValue();
        if (isBusy() || current == null || current.getStatus() != Status.PREVIEW_READY
                || current.getPreview() == null || stagedFile == null || !stagedFile.exists()
                || stagedAccountId == null || stagedMapping == null) {
            return;
        }

        String preflightErr = validateSelectedRows(current.getRows(), stagedAccountId);
        if (preflightErr != null) {
            validationError.setValue(preflightErr);
            return;
        }

        List<CsvRowOverrideDto> overrides = buildOverrides(current.getRows());
        CsvImportCommitRequestDto request = new CsvImportCommitRequestDto(
                current.getPreview().previewToken,
                stagedAccountId,
                "GENERIC",
                stagedMapping,
                overrides
        );

        cancelActiveHandle();
        final long gen = ++generation;
        state.setValue(UiState.loading("Importing transactions…", stagedFileName, stagedFileSize));

        activeHandle = importRepository.commitCsvImport(
                stagedFile,
                stagedFileName,
                request,
                new ResultCallback<CsvImportCommitResponseDto>() {
                    @Override
                    public void onSuccess(CsvImportCommitResponseDto data) {
                        if (gen != generation) {
                            return;
                        }
                        activeHandle = null;
                        cleanupStagedFile();
                        state.setValue(UiState.commitSuccess(stagedFileName, stagedFileSize, data));
                    }

                    @Override
                    public void onError(ApiError error) {
                        if (gen != generation) {
                            return;
                        }
                        activeHandle = null;
                        boolean canRePreview = isRePreviewableError(error)
                                && stagedFile != null && stagedFile.exists();
                        state.setValue(UiState.error(formatError(error), stagedFileName, stagedFileSize, canRePreview));
                    }
                }
        );
    }

    static String defaultActionForStatus(@Nullable String status) {
        if (STATUS_READY.equals(status)) {
            return ACTION_IMPORT;
        }
        return ACTION_SKIP;
    }

    static String sanitizeActionForStatus(@Nullable String status, @Nullable String requestedAction) {
        if (STATUS_ALREADY_IMPORTED.equals(status) || STATUS_INVALID.equals(status)) {
            return ACTION_SKIP;
        }
        if (STATUS_POSSIBLE_DUPLICATE.equals(status)) {
            return ACTION_IMPORT_ANYWAY.equals(requestedAction) ? ACTION_IMPORT_ANYWAY : ACTION_SKIP;
        }
        return ACTION_SKIP.equals(requestedAction) ? ACTION_SKIP : ACTION_IMPORT;
    }

    static List<RowEditState> buildInitialRowEdits(CsvImportPreviewResponseDto preview) {
        if (preview == null || preview.rows == null) {
            return Collections.emptyList();
        }
        List<RowEditState> list = new ArrayList<>(preview.rows.size());
        for (CsvRowPreviewDto row : preview.rows) {
            list.add(new RowEditState(row));
        }
        return list;
    }

    @Nullable
    static String validateSelectedRows(List<RowEditState> rows, String targetAccountId) {
        for (RowEditState row : rows) {
            if (!row.isSelectedToImport()) {
                continue;
            }
            if (STATUS_INVALID.equals(row.previewRow.status) || STATUS_ALREADY_IMPORTED.equals(row.previewRow.status)) {
                return "Row " + row.previewRow.rowNumber + " cannot be imported.";
            }
            if ("TRANSFER".equals(row.classification)) {
                if (row.counterpartyAccountId == null || row.counterpartyAccountId.equals(targetAccountId)) {
                    return "Row " + row.previewRow.rowNumber + " requires a different counterparty account for transfer.";
                }
            } else if ("LOAN_RECEIVED".equals(row.classification)) {
                if (!"CREDIT".equals(row.previewRow.direction)) {
                    return "Row " + row.previewRow.rowNumber + " cannot be Loan received because it is a debit.";
                }
            } else if (row.categoryId == null || row.categoryId.trim().isEmpty()) {
                return "Row " + row.previewRow.rowNumber + " requires a category.";
            }
            if (row.merchant == null || row.merchant.trim().isEmpty() || row.merchant.trim().length() > 120) {
                return "Row " + row.previewRow.rowNumber + " requires a valid merchant name.";
            }
        }
        return null;
    }

    static List<CsvRowOverrideDto> buildOverrides(List<RowEditState> rows) {
        List<CsvRowOverrideDto> overrides = new ArrayList<>();
        for (RowEditState row : rows) {
            CsvRowPreviewDto p = row.previewRow;
            boolean isInvalid = STATUS_INVALID.equals(p.status);
            boolean isDup = STATUS_POSSIBLE_DUPLICATE.equals(p.status);
            boolean actionChanged = !Objects.equals(row.action, defaultActionForStatus(p.status));
            boolean classChanged = !Objects.equals(row.classification, p.suggestedClassification);
            boolean catChanged = !Objects.equals(row.categoryId, p.suggestedCategoryId);
            boolean merchantChanged = !Objects.equals(row.merchant, p.suggestedMerchant);
            boolean hasCounterparty = row.counterpartyAccountId != null;

            if (isInvalid || isDup || actionChanged || classChanged || catChanged || merchantChanged || hasCounterparty) {
                overrides.add(new CsvRowOverrideDto(
                        p.rowNumber,
                        row.action,
                        isInvalid ? null : row.classification,
                        isInvalid ? null : row.categoryId,
                        isInvalid ? null : row.counterpartyAccountId,
                        isInvalid ? null : row.merchant,
                        null
                ));
            }
        }
        return overrides;
    }

    private static boolean isRePreviewableError(@Nullable ApiError error) {
        if (error == null) {
            return false;
        }
        String code = error.getCode();
        return error.getStatus() == 409 || error.getStatus() == 410
                || "preview-token-expired".equals(code)
                || "workspace-changed-since-preview".equals(code)
                || "concurrent-modification".equals(code);
    }

    private static String formatError(@Nullable ApiError error) {
        if (error == null) {
            return "CSV import request failed. Please try again.";
        }
        if ("preview-token-expired".equals(error.getCode()) || error.getStatus() == 410) {
            return "Preview expired after 15 minutes. Tap Re-preview to analyze the CSV again.";
        }
        if ("workspace-changed-since-preview".equals(error.getCode())) {
            return "Your data changed since preview. Tap Re-preview before importing.";
        }
        return error.getMessage() != null && !error.getMessage().isEmpty()
                ? error.getMessage()
                : error.getTitle();
    }

    private void cancelActiveHandle() {
        if (activeHandle != null) {
            activeHandle.cancel();
            activeHandle = null;
        }
    }

    private void cleanupStagedFile() {
        if (stagedFile != null && stagedFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            stagedFile.delete();
        }
        stagedFile = null;
    }

    @Override
    protected void onCleared() {
        generation++;
        cancelActiveHandle();
        cleanupStagedFile();
        super.onCleared();
    }
}
