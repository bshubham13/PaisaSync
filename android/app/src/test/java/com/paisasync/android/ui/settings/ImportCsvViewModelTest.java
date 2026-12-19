package com.paisasync.android.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.data.remote.dto.CsvColumnMappingDto;
import com.paisasync.android.data.remote.dto.CsvImportCommitRequestDto;
import com.paisasync.android.data.remote.dto.CsvImportCommitResponseDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewResponseDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewResponseDto.CsvRowPreviewDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewResponseDto.PreviewSummaryDto;
import com.paisasync.android.data.repository.AccountRepository;
import com.paisasync.android.data.repository.CategoryRepository;
import com.paisasync.android.data.repository.ImportRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.ArgumentCaptor;

public class ImportCsvViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private ImportRepository importRepository;
    private AccountRepository accountRepository;
    private CategoryRepository categoryRepository;
    private ImportCsvViewModel viewModel;
    private File csvFile;
    private CsvColumnMappingDto mapping;

    @Before
    public void setUp() throws IOException {
        importRepository = mock(ImportRepository.class);
        accountRepository = mock(AccountRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        viewModel = new ImportCsvViewModel(importRepository, accountRepository, categoryRepository);
        csvFile = tempFolder.newFile("statement.csv");
        mapping = new CsvColumnMappingDto("AUTO", "Date", null, "Narration",
                "SPLIT_DEBIT_CREDIT", "Debit", "Credit", null, null);
    }

    @Test
    public void rowActionSanitizationEnforcesBackendRules() {
        assertEquals("IMPORT", ImportCsvViewModel.defaultActionForStatus("READY"));
        assertEquals("SKIP", ImportCsvViewModel.defaultActionForStatus("POSSIBLE_DUPLICATE"));
        assertEquals("SKIP", ImportCsvViewModel.defaultActionForStatus("ALREADY_IMPORTED"));
        assertEquals("SKIP", ImportCsvViewModel.defaultActionForStatus("INVALID"));

        assertEquals("SKIP", ImportCsvViewModel.sanitizeActionForStatus("ALREADY_IMPORTED", "IMPORT"));
        assertEquals("SKIP", ImportCsvViewModel.sanitizeActionForStatus("INVALID", "IMPORT_ANYWAY"));
        assertEquals("IMPORT_ANYWAY", ImportCsvViewModel.sanitizeActionForStatus("POSSIBLE_DUPLICATE", "IMPORT_ANYWAY"));
        assertEquals("SKIP", ImportCsvViewModel.sanitizeActionForStatus("POSSIBLE_DUPLICATE", "IMPORT"));
        assertEquals("IMPORT", ImportCsvViewModel.sanitizeActionForStatus("READY", "IMPORT"));
        assertEquals("SKIP", ImportCsvViewModel.sanitizeActionForStatus("READY", "SKIP"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void previewInitializesRowEditsAndValidatesTransferAndLoanOverrides() {
        CsvImportPreviewResponseDto preview = samplePreview();
        doAnswer(invocation -> {
            ResultCallback<CsvImportPreviewResponseDto> cb = invocation.getArgument(3);
            cb.onSuccess(preview);
            return (RequestHandle) () -> {};
        }).when(importRepository).previewCsvImport(eq(csvFile), eq("statement.csv"), any(), any());

        viewModel.startPreview(csvFile, "statement.csv", 256L, "acc-1", mapping);

        ImportCsvViewModel.UiState state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(ImportCsvViewModel.Status.PREVIEW_READY, state.getStatus());
        assertEquals(4, state.getRows().size());
        assertEquals("IMPORT", state.getRows().get(0).action);
        assertEquals("SKIP", state.getRows().get(1).action);
        assertEquals("SKIP", state.getRows().get(2).action);
        assertEquals("SKIP", state.getRows().get(3).action);

        // LOAN_RECEIVED rejected on DEBIT row
        assertFalse(viewModel.updateRowOverride(2, "IMPORT", "LOAN_RECEIVED", null, null, "Swiggy"));
        // TRANSFER with same account rejected
        assertFalse(viewModel.updateRowOverride(2, "IMPORT", "TRANSFER", null, "acc-1", "Transfer"));
        // TRANSFER with different counterparty accepted
        assertTrue(viewModel.updateRowOverride(2, "IMPORT", "TRANSFER", null, "acc-2", "Wallet Topup"));
        // POSSIBLE_DUPLICATE toggled to IMPORT_ANYWAY
        assertTrue(viewModel.updateRowOverride(3, "IMPORT_ANYWAY", "EXPENSE", "cat-food", null, "Zomato"));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void confirmCommitPreventsDoubleTapSendsOverridesAndHandlesZeroCreated() {
        CsvImportPreviewResponseDto preview = samplePreview();
        doAnswer(invocation -> {
            ResultCallback<CsvImportPreviewResponseDto> cb = invocation.getArgument(3);
            cb.onSuccess(preview);
            return (RequestHandle) () -> {};
        }).when(importRepository).previewCsvImport(any(), any(), any(), any());

        final ResultCallback<CsvImportCommitResponseDto>[] pendingCb = new ResultCallback[1];
        doAnswer(invocation -> {
            pendingCb[0] = invocation.getArgument(3);
            return (RequestHandle) () -> {};
        }).when(importRepository).commitCsvImport(any(), any(), any(), any());

        viewModel.startPreview(csvFile, "statement.csv", 256L, "acc-1", mapping);
        viewModel.confirmCommit();
        viewModel.confirmCommit();

        assertTrue(viewModel.isBusy());
        ArgumentCaptor<CsvImportCommitRequestDto> reqCaptor =
                ArgumentCaptor.forClass(CsvImportCommitRequestDto.class);
        verify(importRepository, times(1)).commitCsvImport(any(), any(), reqCaptor.capture(), any());
        assertEquals("tok-csv", reqCaptor.getValue().previewToken);
        assertEquals("acc-1", reqCaptor.getValue().targetAccountId);
        assertEquals(2, reqCaptor.getValue().rowOverrides.size());

        CsvImportCommitResponseDto ok = new CsvImportCommitResponseDto();
        ok.batchId = "batch-csv-1";
        ok.createdCount = 0;
        ok.skippedCount = 4;
        pendingCb[0].onSuccess(ok);

        assertFalse(viewModel.isBusy());
        assertEquals(ImportCsvViewModel.Status.COMMIT_SUCCESS, viewModel.getState().getValue().getStatus());
        assertEquals(0, viewModel.getState().getValue().getCommitResult().createdCount);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void staleWorkspaceOrExpiredTokenEnablesRePreviewAndOnClearedCleansUp() {
        CsvImportPreviewResponseDto preview = samplePreview();
        doAnswer(invocation -> {
            ResultCallback<CsvImportPreviewResponseDto> cb = invocation.getArgument(3);
            cb.onSuccess(preview);
            return (RequestHandle) () -> {};
        }).when(importRepository).previewCsvImport(any(), any(), any(), any());

        doAnswer(invocation -> {
            ResultCallback<CsvImportCommitResponseDto> cb = invocation.getArgument(3);
            cb.onError(new ApiError(409, "Conflict", "Stale", "workspace-changed-since-preview", null));
            return (RequestHandle) () -> {};
        }).when(importRepository).commitCsvImport(any(), any(), any(), any());

        viewModel.startPreview(csvFile, "statement.csv", 256L, "acc-1", mapping);
        viewModel.confirmCommit();

        ImportCsvViewModel.UiState err = viewModel.getState().getValue();
        assertEquals(ImportCsvViewModel.Status.ERROR, err.getStatus());
        assertTrue(err.isCanRePreview());

        viewModel.rePreview();
        verify(importRepository, times(2)).previewCsvImport(any(), any(), any(), any());

        viewModel.onCleared();
        assertFalse(csvFile.exists());
    }

    private static CsvImportPreviewResponseDto samplePreview() {
        CsvImportPreviewResponseDto dto = new CsvImportPreviewResponseDto();
        dto.previewToken = "tok-csv";
        dto.summary = new PreviewSummaryDto();
        dto.summary.totalDataRows = 4;
        dto.summary.readyCount = 1;
        dto.summary.possibleDuplicateCount = 1;
        dto.summary.alreadyImportedCount = 1;
        dto.summary.invalidCount = 1;

        CsvRowPreviewDto r1 = row(2, "READY", "DEBIT", "EXPENSE", "cat-food", "Swiggy");
        CsvRowPreviewDto r2 = row(3, "POSSIBLE_DUPLICATE", "DEBIT", "EXPENSE", "cat-food", "Zomato");
        CsvRowPreviewDto r3 = row(4, "ALREADY_IMPORTED", "CREDIT", "INCOME", "cat-sal", "Employer");
        CsvRowPreviewDto r4 = row(5, "INVALID", "DEBIT", null, null, "Bad Row");
        r4.errors = Collections.singletonList("Invalid date");
        dto.rows = Arrays.asList(r1, r2, r3, r4);
        return dto;
    }

    private static CsvRowPreviewDto row(
            int num, String status, String dir, String cls, String catId, String merchant
    ) {
        CsvRowPreviewDto r = new CsvRowPreviewDto();
        r.rowNumber = num;
        r.txDate = "2026-12-19";
        r.direction = dir;
        r.amountPaise = 15000L;
        r.rawNarration = merchant;
        r.suggestedMerchant = merchant;
        r.suggestedDescription = merchant;
        r.suggestedClassification = cls;
        r.suggestedCategoryId = catId;
        r.status = status;
        return r;
    }
}
