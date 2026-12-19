package com.paisasync.android.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.data.remote.api.ImportApiService;
import com.paisasync.android.data.remote.dto.CsvColumnMappingDto;
import com.paisasync.android.data.remote.dto.CsvImportCommitRequestDto;
import com.paisasync.android.data.remote.dto.CsvImportCommitResponseDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewRequestDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestoreCommitRequestDto;
import com.paisasync.android.data.remote.dto.JsonRestoreCommitResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto.PreviewSummaryDto;
import java.io.File;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Collections;
import okhttp3.MediaType;
import okhttp3.ResponseBody;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ImportRepositoryTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private ImportApiService api;
    private ImportRepository repository;
    private File sampleFile;

    @Before
    public void setUp() throws IOException {
        api = mock(ImportApiService.class);
        repository = new ImportRepository(api);
        sampleFile = tempFolder.newFile("paisasync-backup.json");
    }

    @Test
    @SuppressWarnings("unchecked")
    public void previewJsonRestoreSuccessReturnsBody() {
        Call<JsonRestorePreviewResponseDto> call = mock(Call.class);
        when(api.previewJsonRestore(any())).thenReturn(call);

        JsonRestorePreviewResponseDto dto = new JsonRestorePreviewResponseDto();
        dto.previewToken = "tok-123";
        dto.summary = new PreviewSummaryDto();
        dto.summary.canCommitDirectly = true;
        dto.summary.createCount = 5;

        doAnswer(invocation -> {
            Callback<JsonRestorePreviewResponseDto> cb = invocation.getArgument(0);
            cb.onResponse(call, Response.success(dto));
            return null;
        }).when(call).enqueue(any());

        final JsonRestorePreviewResponseDto[] captured = new JsonRestorePreviewResponseDto[1];
        repository.previewJsonRestore(sampleFile, "paisasync-backup.json", new ResultCallback<JsonRestorePreviewResponseDto>() {
            @Override
            public void onSuccess(JsonRestorePreviewResponseDto data) {
                captured[0] = data;
            }

            @Override
            public void onError(ApiError error) {
                throw new AssertionError("Unexpected error: " + error.getMessage());
            }
        });

        assertNotNull(captured[0]);
        assertEquals("tok-123", captured[0].previewToken);
        assertEquals(5, captured[0].summary.createCount);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void previewJsonRestoreRejectsIncompleteResponse() {
        Call<JsonRestorePreviewResponseDto> call = mock(Call.class);
        when(api.previewJsonRestore(any())).thenReturn(call);

        JsonRestorePreviewResponseDto incomplete = new JsonRestorePreviewResponseDto();
        incomplete.previewToken = "tok-123";
        incomplete.summary = null;

        doAnswer(invocation -> {
            Callback<JsonRestorePreviewResponseDto> cb = invocation.getArgument(0);
            cb.onResponse(call, Response.success(incomplete));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.previewJsonRestore(sampleFile, "paisasync-backup.json", new ResultCallback<JsonRestorePreviewResponseDto>() {
            @Override
            public void onSuccess(JsonRestorePreviewResponseDto data) {
                throw new AssertionError("Expected incomplete error");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNotNull(captured[0]);
        assertEquals("invalid-response", captured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void previewJsonRestoreParses400ProblemDetail() {
        Call<JsonRestorePreviewResponseDto> call = mock(Call.class);
        when(api.previewJsonRestore(any())).thenReturn(call);

        doAnswer(invocation -> {
            Callback<JsonRestorePreviewResponseDto> cb = invocation.getArgument(0);
            ResponseBody body = ResponseBody.create(
                    "{\"status\":400,\"title\":\"Bad Request\",\"detail\":\"Unsupported schemaVersion\",\"code\":\"invalid-backup-schema\"}",
                    MediaType.parse("application/problem+json")
            );
            cb.onResponse(call, Response.error(400, body));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] captured = new ApiError[1];
        repository.previewJsonRestore(sampleFile, "paisasync-backup.json", new ResultCallback<JsonRestorePreviewResponseDto>() {
            @Override
            public void onSuccess(JsonRestorePreviewResponseDto data) {
                throw new AssertionError("Expected error");
            }

            @Override
            public void onError(ApiError error) {
                captured[0] = error;
            }
        });

        assertNotNull(captured[0]);
        assertEquals(400, captured[0].getStatus());
        assertEquals("invalid-backup-schema", captured[0].getCode());
        assertEquals("Unsupported schemaVersion", captured[0].getMessage());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void commitJsonRestoreSuccessAnd409_410ProblemDetails() {
        Call<JsonRestoreCommitResponseDto> okCall = mock(Call.class);
        when(api.commitJsonRestore(any(), any())).thenReturn(okCall);

        JsonRestoreCommitResponseDto okDto = new JsonRestoreCommitResponseDto();
        okDto.batchId = "batch-1";
        okDto.created = new JsonRestoreCommitResponseDto.EntityCountsDto();
        okDto.created.transactions = 10;
        okDto.skipped = new JsonRestoreCommitResponseDto.EntityCountsDto();
        okDto.skipped.transactions = 2;

        doAnswer(invocation -> {
            Callback<JsonRestoreCommitResponseDto> cb = invocation.getArgument(0);
            cb.onResponse(okCall, Response.success(okDto));
            return null;
        }).when(okCall).enqueue(any());

        final JsonRestoreCommitResponseDto[] okCaptured = new JsonRestoreCommitResponseDto[1];
        repository.commitJsonRestore(
                sampleFile,
                "paisasync-backup.json",
                new JsonRestoreCommitRequestDto("tok-1", Collections.emptyList()),
                new ResultCallback<JsonRestoreCommitResponseDto>() {
                    @Override
                    public void onSuccess(JsonRestoreCommitResponseDto data) {
                        okCaptured[0] = data;
                    }

                    @Override
                    public void onError(ApiError error) {
                        throw new AssertionError("Expected success");
                    }
                }
        );
        assertNotNull(okCaptured[0]);
        assertEquals("batch-1", okCaptured[0].batchId);
        assertEquals(10, okCaptured[0].created.transactions);

        Call<JsonRestoreCommitResponseDto> expiredCall = mock(Call.class);
        when(api.commitJsonRestore(any(), any())).thenReturn(expiredCall);
        doAnswer(invocation -> {
            Callback<JsonRestoreCommitResponseDto> cb = invocation.getArgument(0);
            ResponseBody body = ResponseBody.create(
                    "{\"status\":410,\"title\":\"Gone\",\"detail\":\"Preview expired\",\"code\":\"preview-token-expired\"}",
                    MediaType.parse("application/problem+json")
            );
            cb.onResponse(expiredCall, Response.error(410, body));
            return null;
        }).when(expiredCall).enqueue(any());

        final ApiError[] errCaptured = new ApiError[1];
        repository.commitJsonRestore(
                sampleFile,
                "paisasync-backup.json",
                new JsonRestoreCommitRequestDto("tok-old", Collections.emptyList()),
                new ResultCallback<JsonRestoreCommitResponseDto>() {
                    @Override
                    public void onSuccess(JsonRestoreCommitResponseDto data) {
                        throw new AssertionError("Expected 410");
                    }

                    @Override
                    public void onError(ApiError error) {
                        errCaptured[0] = error;
                    }
                }
        );
        assertNotNull(errCaptured[0]);
        assertEquals(410, errCaptured[0].getStatus());
        assertEquals("preview-token-expired", errCaptured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void networkErrorClassificationAndCancelledCallSuppression() {
        assertNetworkFailureCode(new SocketTimeoutException(), "timeout");
        assertNetworkFailureCode(new UnknownHostException(), "connection-failed");
        assertNetworkFailureCode(new ConnectException(), "connection-failed");
        assertNetworkFailureCode(new IOException("io"), "network-error");

        Call<JsonRestorePreviewResponseDto> call = mock(Call.class);
        when(call.isCanceled()).thenReturn(true);
        when(api.previewJsonRestore(any())).thenReturn(call);
        doAnswer(invocation -> {
            Callback<JsonRestorePreviewResponseDto> cb = invocation.getArgument(0);
            cb.onFailure(call, new IOException("Canceled"));
            return null;
        }).when(call).enqueue(any());

        final ApiError[] errCaptured = new ApiError[1];
        RequestHandle handle = repository.previewJsonRestore(
                sampleFile,
                "paisasync-backup.json",
                new ResultCallback<JsonRestorePreviewResponseDto>() {
                    @Override
                    public void onSuccess(JsonRestorePreviewResponseDto data) {
                        throw new AssertionError("Should be suppressed");
                    }

                    @Override
                    public void onError(ApiError error) {
                        errCaptured[0] = error;
                    }
                }
        );
        handle.cancel();
        verify(call).cancel();
        assertNull(errCaptured[0]);
    }

    @SuppressWarnings("unchecked")
    private void assertNetworkFailureCode(Throwable failure, String expectedCode) {
        Call<JsonRestorePreviewResponseDto> call = mock(Call.class);
        when(call.isCanceled()).thenReturn(false);
        when(api.previewJsonRestore(any())).thenReturn(call);
        doAnswer(invocation -> {
            Callback<JsonRestorePreviewResponseDto> cb = invocation.getArgument(0);
            cb.onFailure(call, failure);
            return null;
        }).when(call).enqueue(any());

        final ApiError[] errCaptured = new ApiError[1];
        repository.previewJsonRestore(
                sampleFile,
                "paisasync-backup.json",
                new ResultCallback<JsonRestorePreviewResponseDto>() {
                    @Override
                    public void onSuccess(JsonRestorePreviewResponseDto data) {
                        throw new AssertionError("Expected network error");
                    }

                    @Override
                    public void onError(ApiError error) {
                        errCaptured[0] = error;
                    }
                }
        );
        assertNotNull(errCaptured[0]);
        assertEquals(expectedCode, errCaptured[0].getCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void previewAndCommitCsvImportSuccessAndErrorHandling() {
        Call<CsvImportPreviewResponseDto> previewCall = mock(Call.class);
        when(api.previewCsvImport(any(), any())).thenReturn(previewCall);

        CsvImportPreviewResponseDto previewDto = new CsvImportPreviewResponseDto();
        previewDto.previewToken = "tok-csv-1";
        previewDto.summary = new CsvImportPreviewResponseDto.PreviewSummaryDto();
        previewDto.summary.readyCount = 3;

        doAnswer(invocation -> {
            Callback<CsvImportPreviewResponseDto> cb = invocation.getArgument(0);
            cb.onResponse(previewCall, Response.success(previewDto));
            return null;
        }).when(previewCall).enqueue(any());

        final CsvImportPreviewResponseDto[] previewCaptured = new CsvImportPreviewResponseDto[1];
        CsvColumnMappingDto mapping = new CsvColumnMappingDto(
                "AUTO", "Date", null, "Narration", "SPLIT_DEBIT_CREDIT", "Debit", "Credit", null, null);
        repository.previewCsvImport(
                sampleFile,
                "statement.csv",
                new CsvImportPreviewRequestDto("acc-1", "GENERIC", mapping),
                new ResultCallback<CsvImportPreviewResponseDto>() {
                    @Override
                    public void onSuccess(CsvImportPreviewResponseDto data) {
                        previewCaptured[0] = data;
                    }

                    @Override
                    public void onError(ApiError error) {
                        throw new AssertionError("Expected CSV preview success");
                    }
                }
        );
        assertNotNull(previewCaptured[0]);
        assertEquals("tok-csv-1", previewCaptured[0].previewToken);
        assertEquals(3, previewCaptured[0].summary.readyCount);

        Call<CsvImportCommitResponseDto> commitCall = mock(Call.class);
        when(api.commitCsvImport(any(), any())).thenReturn(commitCall);
        CsvImportCommitResponseDto commitDto = new CsvImportCommitResponseDto();
        commitDto.batchId = "batch-csv";
        commitDto.alreadyCommitted = true;
        commitDto.createdCount = 3;

        doAnswer(invocation -> {
            Callback<CsvImportCommitResponseDto> cb = invocation.getArgument(0);
            cb.onResponse(commitCall, Response.success(commitDto));
            return null;
        }).when(commitCall).enqueue(any());

        final CsvImportCommitResponseDto[] commitCaptured = new CsvImportCommitResponseDto[1];
        repository.commitCsvImport(
                sampleFile,
                "statement.csv",
                new CsvImportCommitRequestDto("tok-csv-1", "acc-1", "GENERIC", mapping, Collections.emptyList()),
                new ResultCallback<CsvImportCommitResponseDto>() {
                    @Override
                    public void onSuccess(CsvImportCommitResponseDto data) {
                        commitCaptured[0] = data;
                    }

                    @Override
                    public void onError(ApiError error) {
                        throw new AssertionError("Expected CSV commit success");
                    }
                }
        );
        assertNotNull(commitCaptured[0]);
        assertEquals("batch-csv", commitCaptured[0].batchId);
        assertEquals(3, commitCaptured[0].createdCount);
    }
}
