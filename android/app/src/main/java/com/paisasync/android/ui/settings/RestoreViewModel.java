package com.paisasync.android.ui.settings;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.data.remote.dto.JsonRestoreCommitRequestDto;
import com.paisasync.android.data.remote.dto.JsonRestoreCommitRequestDto.ConflictResolutionDto;
import com.paisasync.android.data.remote.dto.JsonRestoreCommitResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto.RestoreItemPreviewDto;
import com.paisasync.android.data.repository.ImportRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** ViewModel managing SAF JSON backup preview, conflict display (default SKIP), and single-commit restore. */
public class RestoreViewModel extends ViewModel {

    public enum Status {
        IDLE,
        LOADING,
        PREVIEW_READY,
        COMMIT_SUCCESS,
        ERROR
    }

    public static final class UiState {
        private final Status status;
        @Nullable
        private final String message;
        @Nullable
        private final String fileName;
        private final long fileSizeBytes;
        @Nullable
        private final JsonRestorePreviewResponseDto preview;
        @Nullable
        private final JsonRestoreCommitResponseDto commitResult;
        private final boolean canRePreview;

        private UiState(
                Status status,
                @Nullable String message,
                @Nullable String fileName,
                long fileSizeBytes,
                @Nullable JsonRestorePreviewResponseDto preview,
                @Nullable JsonRestoreCommitResponseDto commitResult,
                boolean canRePreview
        ) {
            this.status = status;
            this.message = message;
            this.fileName = fileName;
            this.fileSizeBytes = fileSizeBytes;
            this.preview = preview;
            this.commitResult = commitResult;
            this.canRePreview = canRePreview;
        }

        public static UiState idle() {
            return new UiState(Status.IDLE, null, null, 0L, null, null, false);
        }

        public static UiState loading(String message, @Nullable String fileName, long fileSizeBytes) {
            return new UiState(Status.LOADING, message, fileName, fileSizeBytes, null, null, false);
        }

        public static UiState previewReady(
                String fileName,
                long fileSizeBytes,
                JsonRestorePreviewResponseDto preview
        ) {
            return new UiState(Status.PREVIEW_READY, null, fileName, fileSizeBytes, preview, null, false);
        }

        public static UiState commitSuccess(
                String fileName,
                long fileSizeBytes,
                JsonRestoreCommitResponseDto result
        ) {
            return new UiState(Status.COMMIT_SUCCESS, null, fileName, fileSizeBytes, null, result, false);
        }

        public static UiState error(
                String message,
                @Nullable String fileName,
                long fileSizeBytes,
                boolean canRePreview
        ) {
            return new UiState(Status.ERROR, message, fileName, fileSizeBytes, null, null, canRePreview);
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
        public JsonRestorePreviewResponseDto getPreview() {
            return preview;
        }

        @Nullable
        public JsonRestoreCommitResponseDto getCommitResult() {
            return commitResult;
        }

        public boolean isCanRePreview() {
            return canRePreview;
        }
    }

    private final ImportRepository importRepository;
    private final MutableLiveData<UiState> state = new MutableLiveData<>(UiState.idle());

    @Nullable
    private File stagedFile;
    @Nullable
    private String stagedFileName;
    private long stagedFileSize;
    @Nullable
    private RequestHandle activeHandle;
    private long generation = 0L;

    public RestoreViewModel(ImportRepository importRepository) {
        this.importRepository = importRepository;
    }

    public LiveData<UiState> getState() {
        return state;
    }

    public boolean isBusy() {
        UiState current = state.getValue();
        return current != null && current.getStatus() == Status.LOADING;
    }

    public void setReadingFile(String fileName) {
        if (isBusy()) {
            return;
        }
        cancelActiveHandle();
        generation++;
        state.setValue(UiState.loading("Reading backup file…", fileName, 0L));
    }

    public void reportFileReadError(String message) {
        cancelActiveHandle();
        generation++;
        cleanupStagedFile();
        state.setValue(UiState.error(message, null, 0L, false));
    }

    public void startPreview(File file, String fileName, long fileSizeBytes) {
        if (file == null || !file.exists()) {
            reportFileReadError("Selected backup file could not be read.");
            return;
        }
        cancelActiveHandle();
        if (stagedFile != null && !stagedFile.equals(file) && stagedFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            stagedFile.delete();
        }
        this.stagedFile = file;
        this.stagedFileName = fileName;
        this.stagedFileSize = fileSizeBytes;

        final long gen = ++generation;
        state.setValue(UiState.loading("Analyzing backup with server…", fileName, fileSizeBytes));

        activeHandle = importRepository.previewJsonRestore(file, fileName, new ResultCallback<JsonRestorePreviewResponseDto>() {
            @Override
            public void onSuccess(JsonRestorePreviewResponseDto data) {
                if (gen != generation) {
                    return;
                }
                activeHandle = null;
                state.setValue(UiState.previewReady(fileName, fileSizeBytes, data));
            }

            @Override
            public void onError(ApiError error) {
                if (gen != generation) {
                    return;
                }
                activeHandle = null;
                state.setValue(UiState.error(formatError(error), fileName, fileSizeBytes, false));
            }
        });
    }

    public void rePreview() {
        if (isBusy() || stagedFile == null || !stagedFile.exists()) {
            return;
        }
        startPreview(stagedFile, stagedFileName != null ? stagedFileName : "backup.json", stagedFileSize);
    }

    public void confirmCommit() {
        UiState current = state.getValue();
        if (isBusy() || current == null || current.getStatus() != Status.PREVIEW_READY
                || current.getPreview() == null || stagedFile == null || !stagedFile.exists()) {
            return;
        }
        JsonRestorePreviewResponseDto preview = current.getPreview();
        if (preview.summary != null && preview.summary.invalidCount > 0) {
            state.setValue(UiState.error(
                    "Backup contains invalid records and cannot be restored.",
                    stagedFileName,
                    stagedFileSize,
                    false
            ));
            return;
        }

        List<ConflictResolutionDto> resolutions = buildDefaultSkipResolutions(preview);
        JsonRestoreCommitRequestDto request = new JsonRestoreCommitRequestDto(preview.previewToken, resolutions);

        cancelActiveHandle();
        final long gen = ++generation;
        state.setValue(UiState.loading("Restoring backup…", stagedFileName, stagedFileSize));

        activeHandle = importRepository.commitJsonRestore(
                stagedFile,
                stagedFileName,
                request,
                new ResultCallback<JsonRestoreCommitResponseDto>() {
                    @Override
                    public void onSuccess(JsonRestoreCommitResponseDto data) {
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

    static List<ConflictResolutionDto> buildDefaultSkipResolutions(JsonRestorePreviewResponseDto preview) {
        List<ConflictResolutionDto> list = new ArrayList<>();
        appendSkipConflicts(list, preview.categories);
        appendSkipConflicts(list, preview.accounts);
        appendSkipConflicts(list, preview.transactions);
        appendSkipConflicts(list, preview.budgets);
        return list;
    }

    private static void appendSkipConflicts(
            List<ConflictResolutionDto> out,
            @Nullable List<RestoreItemPreviewDto> items
    ) {
        if (items == null) {
            return;
        }
        for (RestoreItemPreviewDto item : items) {
            if ("CONFLICT".equals(item.status) && item.entityType != null && item.incomingId != null) {
                out.add(new ConflictResolutionDto(item.entityType, item.incomingId, "SKIP", null, null));
            }
        }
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
            return "Restore request failed. Please try again.";
        }
        if ("preview-token-expired".equals(error.getCode()) || error.getStatus() == 410) {
            return "Preview expired after 15 minutes. Tap Re-preview to analyze the file again.";
        }
        if ("workspace-changed-since-preview".equals(error.getCode())) {
            return "Your data changed since preview. Tap Re-preview before restoring.";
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
