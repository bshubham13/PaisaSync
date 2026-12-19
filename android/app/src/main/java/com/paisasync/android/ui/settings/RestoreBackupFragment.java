package com.paisasync.android.ui.settings;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.paisasync.android.PaisaSyncApp;
import com.paisasync.android.R;
import com.paisasync.android.data.remote.dto.JsonRestoreCommitResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto.PreviewSummaryDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto.RestoreItemPreviewDto;
import com.paisasync.android.databinding.FragmentRestoreBackupBinding;
import com.paisasync.android.ui.settings.RestoreViewModel.Status;
import com.paisasync.android.ui.settings.RestoreViewModel.UiState;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Screen for selecting a PaisaSync JSON backup via SAF, previewing changes, and confirming restore. */
public class RestoreBackupFragment extends Fragment {

    private static final String IMPORTS_DIR = "imports";
    private static final long MAX_FILE_BYTES = 10L * 1024L * 1024L;
    private static final int BUFFER_SIZE = 8192;
    private static final String KEY_NOTIFIED_BATCH_ID = "state_notified_batch_id";

    private FragmentRestoreBackupBinding binding;
    private RestoreViewModel viewModel;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    @Nullable
    private String notifiedBatchId;

    private final ActivityResultLauncher<Intent> openDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                    return;
                }
                Uri uri = result.getData().getData();
                if (uri == null) {
                    viewModel.reportFileReadError("No backup file was selected.");
                    return;
                }
                stageAndPreviewUri(uri);
            });

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            notifiedBatchId = savedInstanceState.getString(KEY_NOTIFIED_BATCH_ID);
        }
        cleanupImportsDir();
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentRestoreBackupBinding.inflate(inflater, container, false);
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
                return (T) new RestoreViewModel(app.getImportRepository());
            }
        }).get(RestoreViewModel.class);

        binding.btnSelectBackup.setOnClickListener(v -> launchFilePicker());
        binding.btnConfirmRestore.setOnClickListener(v -> viewModel.confirmCommit());
        binding.btnRePreview.setOnClickListener(v -> viewModel.rePreview());

        viewModel.getState().observe(getViewLifecycleOwner(), this::renderState);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_NOTIFIED_BATCH_ID, notifiedBatchId);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        ioExecutor.shutdownNow();
    }

    private void launchFilePicker() {
        if (viewModel.isBusy()) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain"});
        try {
            openDocumentLauncher.launch(intent);
        } catch (ActivityNotFoundException ex) {
            viewModel.reportFileReadError("No file picker available on this device.");
        }
    }

    private void stageAndPreviewUri(Uri uri) {
        String displayName = resolveDisplayName(uri);
        viewModel.setReadingFile(displayName);
        final android.content.Context appContext = requireContext().getApplicationContext();

        ioExecutor.execute(() -> {
            File importsDir = new File(appContext.getCacheDir(), IMPORTS_DIR);
            if (!importsDir.exists() && !importsDir.mkdirs()) {
                postError("Could not create temporary import directory.");
                return;
            }
            File target = new File(importsDir, "restore_" + System.currentTimeMillis() + ".json");
            long totalBytes = 0L;
            boolean sawNonWhitespace = false;
            boolean startsLikeJsonObject = false;

            try (InputStream in = appContext.getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(target)) {
                if (in == null) {
                    postError("Could not open selected backup file.");
                    return;
                }
                byte[] buf = new byte[BUFFER_SIZE];
                int read;
                while ((read = in.read(buf)) != -1) {
                    totalBytes += read;
                    if (totalBytes > MAX_FILE_BYTES) {
                        deleteQuietly(target);
                        postError("Backup file exceeds the 10 MB limit.");
                        return;
                    }
                    if (!sawNonWhitespace) {
                        int start = 0;
                        if (totalBytes == read && read >= 3
                                && (buf[0] & 0xFF) == 0xEF
                                && (buf[1] & 0xFF) == 0xBB
                                && (buf[2] & 0xFF) == 0xBF) {
                            start = 3;
                        }
                        for (int i = start; i < read; i++) {
                            char ch = (char) (buf[i] & 0xFF);
                            if (!Character.isWhitespace(ch)) {
                                sawNonWhitespace = true;
                                startsLikeJsonObject = (ch == '{');
                                break;
                            }
                        }
                    }
                    out.write(buf, 0, read);
                }
                out.flush();
            } catch (IOException | SecurityException ex) {
                deleteQuietly(target);
                postError("Could not read selected file: " + ex.getMessage());
                return;
            }

            if (totalBytes == 0L || !sawNonWhitespace) {
                deleteQuietly(target);
                postError("Selected backup file is empty.");
                return;
            }
            if (!startsLikeJsonObject) {
                deleteQuietly(target);
                postError("Selected file is not a valid PaisaSync JSON backup.");
                return;
            }

            final long finalBytes = totalBytes;
            mainHandler.post(() -> {
                if (isAdded() && viewModel != null) {
                    viewModel.startPreview(target, displayName, finalBytes);
                } else {
                    deleteQuietly(target);
                }
            });
        });
    }

    private void postError(String message) {
        mainHandler.post(() -> {
            if (isAdded() && viewModel != null) {
                viewModel.reportFileReadError(message);
            }
        });
    }

    private void renderState(UiState state) {
        if (state == null || binding == null) {
            return;
        }
        boolean busy = state.getStatus() == Status.LOADING;
        binding.btnSelectBackup.setEnabled(!busy);
        binding.btnConfirmRestore.setEnabled(!busy);
        binding.btnRePreview.setEnabled(!busy);

        if (state.getFileName() != null) {
            binding.tvSelectedFile.setVisibility(View.VISIBLE);
            String sizeLabel = state.getFileSizeBytes() > 0
                    ? String.format(Locale.US, " (%.1f KB)", state.getFileSizeBytes() / 1024.0)
                    : "";
            binding.tvSelectedFile.setText("File: " + state.getFileName() + sizeLabel);
        } else {
            binding.tvSelectedFile.setVisibility(View.GONE);
        }

        binding.layoutRestoreProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        if (busy) {
            binding.tvRestoreProgress.setText(
                    state.getMessage() != null ? state.getMessage() : "Working…");
            binding.cardRestorePreview.setVisibility(View.GONE);
            binding.cardRestoreStatus.setVisibility(View.GONE);
            return;
        }

        if (state.getStatus() == Status.PREVIEW_READY && state.getPreview() != null) {
            binding.cardRestorePreview.setVisibility(View.VISIBLE);
            binding.cardRestoreStatus.setVisibility(View.GONE);
            bindPreview(state.getPreview());
            return;
        }

        binding.cardRestorePreview.setVisibility(View.GONE);

        if (state.getStatus() == Status.COMMIT_SUCCESS && state.getCommitResult() != null) {
            bindSuccess(state.getCommitResult());
            return;
        }

        if (state.getStatus() == Status.ERROR) {
            binding.cardRestoreStatus.setVisibility(View.VISIBLE);
            binding.cardRestoreStatus.setStrokeColor(
                    ContextCompat.getColor(requireContext(), R.color.ps_neg));
            binding.tvRestoreStatusTitle.setText("Restore failed");
            binding.tvRestoreStatusTitle.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.ps_neg));
            binding.tvRestoreStatusMessage.setText(
                    state.getMessage() != null ? state.getMessage() : "Could not restore backup.");
            binding.btnRePreview.setVisibility(state.isCanRePreview() ? View.VISIBLE : View.GONE);
            return;
        }

        binding.cardRestoreStatus.setVisibility(View.GONE);
    }

    private void bindPreview(JsonRestorePreviewResponseDto p) {
        PreviewSummaryDto s = p.summary;
        binding.tvPreviewCounts.setText(String.format(
                Locale.US,
                "Total: %d  ·  Valid: %d\nCreate: %d  ·  Already present (skip): %d\nConflicts (default Skip): %d  ·  Invalid: %d",
                s.totalRecords, s.validRecords, s.createCount, s.skipIdenticalCount,
                s.conflictCount, s.invalidCount
        ));

        binding.tvPreviewBreakdown.setText(String.format(
                Locale.US,
                "Accounts: %s\nCategories: %s\nTransactions: %s\nBudgets: %s",
                summarizeBucket(p.accounts),
                summarizeBucket(p.categories),
                summarizeBucket(p.transactions),
                summarizeBucket(p.budgets)
        ));

        String details = collectIssues(p);
        if (!details.isEmpty()) {
            binding.tvPreviewDetails.setVisibility(View.VISIBLE);
            binding.tvPreviewDetails.setText(details);
        } else {
            binding.tvPreviewDetails.setVisibility(View.GONE);
        }

        if (s.invalidCount > 0) {
            binding.tvDirectCommitBadge.setText("Invalid records");
            binding.tvDirectCommitBadge.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.ps_neg));
            binding.btnConfirmRestore.setEnabled(false);
        } else if (s.conflictCount > 0) {
            binding.tvDirectCommitBadge.setText("Conflicts → Skip");
            binding.tvDirectCommitBadge.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.ps_warn));
            binding.btnConfirmRestore.setEnabled(true);
        } else {
            binding.tvDirectCommitBadge.setText(
                    s.canCommitDirectly ? "Direct commit OK" : "Ready");
            binding.tvDirectCommitBadge.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.ps_pos));
            binding.btnConfirmRestore.setEnabled(true);
        }
    }

    private void bindSuccess(JsonRestoreCommitResponseDto r) {
        if (r.batchId != null && !r.batchId.equals(notifiedBatchId)) {
            notifiedBatchId = r.batchId;
            ((PaisaSyncApp) requireActivity().getApplication()).notifyRestoreCompleted();
        }
        binding.cardRestoreStatus.setVisibility(View.VISIBLE);
        binding.cardRestoreStatus.setStrokeColor(
                ContextCompat.getColor(requireContext(), R.color.ps_pos));
        binding.tvRestoreStatusTitle.setText(
                r.alreadyCommitted ? "Already restored" : "Restore complete");
        binding.tvRestoreStatusTitle.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.ps_pos));
        binding.btnRePreview.setVisibility(View.GONE);

        int cCat = r.created != null ? r.created.categories : 0;
        int cAcc = r.created != null ? r.created.accounts : 0;
        int cTx = r.created != null ? r.created.transactions : 0;
        int cBud = r.created != null ? r.created.budgets : 0;

        int sCat = r.skipped != null ? r.skipped.categories : 0;
        int sAcc = r.skipped != null ? r.skipped.accounts : 0;
        int sTx = r.skipped != null ? r.skipped.transactions : 0;
        int sBud = r.skipped != null ? r.skipped.budgets : 0;

        binding.tvRestoreStatusMessage.setText(String.format(
                Locale.US,
                "Created: %d accounts, %d categories, %d transactions, %d budgets.\nSkipped (already present / conflicts): %d accounts, %d categories, %d transactions, %d budgets.",
                cAcc, cCat, cTx, cBud, sAcc, sCat, sTx, sBud
        ));
    }

    private static String summarizeBucket(@Nullable List<RestoreItemPreviewDto> items) {
        if (items == null || items.isEmpty()) {
            return "0 in file";
        }
        int create = 0;
        int skip = 0;
        int conflict = 0;
        int invalid = 0;
        for (RestoreItemPreviewDto item : items) {
            if ("CREATE".equals(item.status)) {
                create++;
            } else if ("SKIP_IDENTICAL".equals(item.status)) {
                skip++;
            } else if ("CONFLICT".equals(item.status)) {
                conflict++;
            } else if ("INVALID".equals(item.status)) {
                invalid++;
            }
        }
        return String.format(
                Locale.US,
                "%d create · %d skip · %d conflict · %d invalid",
                create, skip, conflict, invalid
        );
    }

    private static String collectIssues(JsonRestorePreviewResponseDto p) {
        StringBuilder sb = new StringBuilder();
        int[] count = new int[]{0};
        appendIssueRows(sb, p.accounts, count);
        appendIssueRows(sb, p.categories, count);
        appendIssueRows(sb, p.transactions, count);
        appendIssueRows(sb, p.budgets, count);
        return sb.toString().trim();
    }

    private static void appendIssueRows(
            StringBuilder sb,
            @Nullable List<RestoreItemPreviewDto> items,
            int[] shown
    ) {
        if (items == null) {
            return;
        }
        for (RestoreItemPreviewDto item : items) {
            if (!"CONFLICT".equals(item.status) && !"INVALID".equals(item.status)) {
                continue;
            }
            if (shown[0] >= 8) {
                if (shown[0] == 8) {
                    sb.append("…more items omitted.\n");
                    shown[0]++;
                }
                return;
            }
            shown[0]++;
            sb.append("[").append(item.status).append("] ")
                    .append(item.entityType != null ? item.entityType : "")
                    .append(" ")
                    .append(item.label != null ? item.label : item.incomingId)
                    .append(": ")
                    .append(item.reason != null ? item.reason : "Needs review")
                    .append("\n");
        }
    }

    private String resolveDisplayName(Uri uri) {
        try (Cursor cursor = requireContext().getContentResolver()
                .query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    if (name != null && !name.trim().isEmpty()) {
                        return name.trim();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "backup.json";
    }

    private void cleanupImportsDir() {
        if (getContext() == null) {
            return;
        }
        File dir = new File(requireContext().getCacheDir(), IMPORTS_DIR);
        if (!dir.exists() || !dir.isDirectory()) {
            return;
        }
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
}

