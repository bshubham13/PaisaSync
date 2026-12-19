package com.paisasync.android.data.repository;

import com.google.gson.Gson;
import com.paisasync.android.core.network.ApiError;
import com.paisasync.android.core.network.ApiErrorParser;
import com.paisasync.android.data.remote.api.ImportApiService;
import com.paisasync.android.data.remote.dto.JsonRestoreCommitRequestDto;
import com.paisasync.android.data.remote.dto.JsonRestoreCommitResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto;
import java.io.File;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/** Repository wrapping Phase 13A JSON backup restore preview and commit APIs. */
public class ImportRepository {

    private static final MediaType JSON_MEDIA_TYPE = MediaType.parse("application/json; charset=utf-8");
    private static final Gson GSON = new Gson();

    private final ImportApiService api;

    public ImportRepository(ImportApiService api) {
        this.api = api;
    }

    public RequestHandle previewJsonRestore(
            File backupFile,
            String displayFileName,
            ResultCallback<JsonRestorePreviewResponseDto> callback
    ) {
        MultipartBody.Part filePart = buildFilePart(backupFile, displayFileName);
        Call<JsonRestorePreviewResponseDto> call = api.previewJsonRestore(filePart);
        call.enqueue(new Callback<JsonRestorePreviewResponseDto>() {
            @Override
            public void onResponse(
                    Call<JsonRestorePreviewResponseDto> c,
                    Response<JsonRestorePreviewResponseDto> response
            ) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    if (response.body().summary == null || response.body().previewToken == null) {
                        callback.onError(new ApiError(500, "Invalid Response",
                                "Server returned an incomplete preview response.", "invalid-response", null));
                        return;
                    }
                    callback.onSuccess(response.body());
                } else {
                    callback.onError(parseError(response));
                }
            }

            @Override
            public void onFailure(Call<JsonRestorePreviewResponseDto> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(toNetworkError(t));
            }
        });
        return call::cancel;
    }

    public RequestHandle commitJsonRestore(
            File backupFile,
            String displayFileName,
            JsonRestoreCommitRequestDto request,
            ResultCallback<JsonRestoreCommitResponseDto> callback
    ) {
        MultipartBody.Part filePart = buildFilePart(backupFile, displayFileName);
        RequestBody reqBody = RequestBody.create(GSON.toJson(request), JSON_MEDIA_TYPE);
        Call<JsonRestoreCommitResponseDto> call = api.commitJsonRestore(filePart, reqBody);
        call.enqueue(new Callback<JsonRestoreCommitResponseDto>() {
            @Override
            public void onResponse(
                    Call<JsonRestoreCommitResponseDto> c,
                    Response<JsonRestoreCommitResponseDto> response
            ) {
                if (c.isCanceled()) {
                    return;
                }
                if (response.isSuccessful() && response.body() != null) {
                    callback.onSuccess(response.body());
                } else {
                    callback.onError(parseError(response));
                }
            }

            @Override
            public void onFailure(Call<JsonRestoreCommitResponseDto> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                callback.onError(toNetworkError(t));
            }
        });
        return call::cancel;
    }

    private static MultipartBody.Part buildFilePart(File backupFile, String displayFileName) {
        String safeName = (displayFileName != null && !displayFileName.trim().isEmpty())
                ? displayFileName.trim()
                : "backup.json";
        RequestBody body = RequestBody.create(backupFile, JSON_MEDIA_TYPE);
        return MultipartBody.Part.createFormData("file", safeName, body);
    }

    private static ApiError parseError(Response<?> response) {
        ResponseBody errorBody = response.errorBody();
        String raw = null;
        if (errorBody != null) {
            try {
                raw = errorBody.string();
            } catch (IOException ignored) {
                raw = null;
            }
        }
        return ApiErrorParser.parse(response.code(), raw);
    }

    private static ApiError toNetworkError(Throwable t) {
        if (t instanceof SocketTimeoutException) {
            return new ApiError(0, "Request Timed Out",
                    "The server took too long to respond. Please try again.", "timeout", null);
        }
        if (t instanceof UnknownHostException || t instanceof ConnectException) {
            return new ApiError(0, "Server Unreachable",
                    "Could not reach the PaisaSync server. Check your connection.", "connection-failed", null);
        }
        return new ApiError(0, "Network Error",
                t != null && t.getMessage() != null ? t.getMessage() : "Could not connect to server.",
                "network-error", null);
    }
}

