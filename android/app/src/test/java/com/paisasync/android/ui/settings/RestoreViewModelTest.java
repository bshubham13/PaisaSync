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
import com.paisasync.android.data.remote.dto.JsonRestoreCommitRequestDto;
import com.paisasync.android.data.remote.dto.JsonRestoreCommitResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto.PreviewSummaryDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto.RestoreItemPreviewDto;
import com.paisasync.android.data.repository.ImportRepository;
import com.paisasync.android.data.repository.RequestHandle;
import com.paisasync.android.data.repository.ResultCallback;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.ArgumentCaptor;

public class RestoreViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantTaskExecutorRule = new InstantTaskExecutorRule();

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private ImportRepository repository;
    private RestoreViewModel viewModel;
    private File backupFile;

    @Before
    public void setUp() throws IOException {
        repository = mock(ImportRepository.class);
        viewModel = new RestoreViewModel(repository);
        backupFile = tempFolder.newFile("paisasync-complete-20261220.json");
    }

    @Test
    @SuppressWarnings("unchecked")
    public void startPreviewTransitionsToPreviewReady() {
        JsonRestorePreviewResponseDto preview = samplePreview(3, 10, 0, 0);
        doAnswer(invocation -> {
            ResultCallback<JsonRestorePreviewResponseDto> cb = invocation.getArgument(2);
            cb.onSuccess(preview);
            return (RequestHandle) () -> {};
        }).when(repository).previewJsonRestore(eq(backupFile), eq("backup.json"), any());

        viewModel.startPreview(backupFile, "backup.json", 1024L);

        RestoreViewModel.UiState state = viewModel.getState().getValue();
        assertNotNull(state);
        assertEquals(RestoreViewModel.Status.PREVIEW_READY, state.getStatus());
        assertEquals("backup.json", state.getFileName());
        assertEquals(1024L, state.getFileSizeBytes());
        assertEquals(3, state.getPreview().summary.createCount);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void confirmCommitPreventsDoubleTapWhileInFlight() {
        JsonRestorePreviewResponseDto preview = samplePreview(2, 0, 0, 0);
        doAnswer(invocation -> {
            ResultCallback<JsonRestorePreviewResponseDto> cb = invocation.getArgument(2);
            cb.onSuccess(preview);
            return (RequestHandle) () -> {};
        }).when(repository).previewJsonRestore(any(), any(), any());

        final ResultCallback<JsonRestoreCommitResponseDto>[] pendingCallback = new ResultCallback[1];
        doAnswer(invocation -> {
            pendingCallback[0] = invocation.getArgument(3);
            return (RequestHandle) () -> {};
        }).when(repository).commitJsonRestore(any(), any(), any(), any());

        viewModel.startPreview(backupFile, "backup.json", 512L);
        viewModel.confirmCommit();
        viewModel.confirmCommit();

        assertTrue(viewModel.isBusy());
        verify(repository, times(1)).commitJsonRestore(any(), any(), any(), any());

        JsonRestoreCommitResponseDto ok = new JsonRestoreCommitResponseDto();
        ok.batchId = "b-1";
        ok.created = new JsonRestoreCommitResponseDto.EntityCountsDto();
        ok.created.transactions = 2;
        pendingCallback[0].onSuccess(ok);

        assertFalse(viewModel.isBusy());
        assertEquals(RestoreViewModel.Status.COMMIT_SUCCESS, viewModel.getState().getValue().getStatus());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void confirmCommitBuildsDefaultSkipResolutionsForConflicts() {
        JsonRestorePreviewResponseDto preview = samplePreview(1, 0, 1, 0);
        RestoreItemPreviewDto conflict = new RestoreItemPreviewDto();
        conflict.entityType = "ACCOUNT";
        conflict.incomingId = "acc-99";
        conflict.status = "CONFLICT";
        preview.accounts = Collections.singletonList(conflict);

        doAnswer(invocation -> {
            ResultCallback<JsonRestorePreviewResponseDto> cb = invocation.getArgument(2);
            cb.onSuccess(preview);
            return (RequestHandle) () -> {};
        }).when(repository).previewJsonRestore(any(), any(), any());

        doAnswer(invocation -> (RequestHandle) () -> {})
                .when(repository).commitJsonRestore(any(), any(), any(), any());

        viewModel.startPreview(backupFile, "backup.json", 512L);
        viewModel.confirmCommit();

        ArgumentCaptor<JsonRestoreCommitRequestDto> reqCaptor =
                ArgumentCaptor.forClass(JsonRestoreCommitRequestDto.class);
        verify(repository).commitJsonRestore(any(), any(), reqCaptor.capture(), any());

        List<JsonRestoreCommitRequestDto.ConflictResolutionDto> resolutions = reqCaptor.getValue().conflictResolutions;
        assertEquals(1, resolutions.size());
        assertEquals("ACCOUNT", resolutions.get(0).entityType);
        assertEquals("acc-99", resolutions.get(0).incomingId);
        assertEquals("SKIP", resolutions.get(0).action);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void confirmCommitBlocksWhenInvalidRecordsPresent() {
        JsonRestorePreviewResponseDto preview = samplePreview(0, 0, 0, 2);
        doAnswer(invocation -> {
            ResultCallback<JsonRestorePreviewResponseDto> cb = invocation.getArgument(2);
            cb.onSuccess(preview);
            return (RequestHandle) () -> {};
        }).when(repository).previewJsonRestore(any(), any(), any());

        viewModel.startPreview(backupFile, "backup.json", 512L);
        viewModel.confirmCommit();

        verify(repository, times(0)).commitJsonRestore(any(), any(), any(), any());
        RestoreViewModel.UiState state = viewModel.getState().getValue();
        assertEquals(RestoreViewModel.Status.ERROR, state.getStatus());
        assertFalse(state.isCanRePreview());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void expiredOrStaleWorkspaceErrorEnablesRePreviewAndRePreviewReloads() {
        JsonRestorePreviewResponseDto preview = samplePreview(1, 0, 0, 0);
        doAnswer(invocation -> {
            ResultCallback<JsonRestorePreviewResponseDto> cb = invocation.getArgument(2);
            cb.onSuccess(preview);
            return (RequestHandle) () -> {};
        }).when(repository).previewJsonRestore(any(), any(), any());

        doAnswer(invocation -> {
            ResultCallback<JsonRestoreCommitResponseDto> cb = invocation.getArgument(3);
            cb.onError(new ApiError(410, "Gone", "Expired", "preview-token-expired", null));
            return (RequestHandle) () -> {};
        }).when(repository).commitJsonRestore(any(), any(), any(), any());

        viewModel.startPreview(backupFile, "backup.json", 512L);
        viewModel.confirmCommit();

        RestoreViewModel.UiState errorState = viewModel.getState().getValue();
        assertEquals(RestoreViewModel.Status.ERROR, errorState.getStatus());
        assertTrue(errorState.isCanRePreview());

        viewModel.rePreview();
        verify(repository, times(2)).previewJsonRestore(any(), any(), any());
        assertEquals(RestoreViewModel.Status.PREVIEW_READY, viewModel.getState().getValue().getStatus());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void onClearedCancelsActiveHandleAndDeletesStagedFile() {
        RequestHandle handle = mock(RequestHandle.class);
        doAnswer(invocation -> handle).when(repository).previewJsonRestore(any(), any(), any());

        viewModel.startPreview(backupFile, "backup.json", 512L);
        assertTrue(backupFile.exists());

        viewModel.onCleared();

        verify(handle).cancel();
        assertFalse(backupFile.exists());
    }

    private static JsonRestorePreviewResponseDto samplePreview(
            int create, int skip, int conflict, int invalid
    ) {
        JsonRestorePreviewResponseDto dto = new JsonRestorePreviewResponseDto();
        dto.previewToken = "tok-sample";
        dto.summary = new PreviewSummaryDto();
        dto.summary.canCommitDirectly = conflict == 0 && invalid == 0;
        dto.summary.createCount = create;
        dto.summary.skipIdenticalCount = skip;
        dto.summary.conflictCount = conflict;
        dto.summary.invalidCount = invalid;
        return dto;
    }
}
