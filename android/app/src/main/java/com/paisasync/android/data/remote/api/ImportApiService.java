package com.paisasync.android.data.remote.api;

import com.paisasync.android.data.remote.dto.JsonRestoreCommitResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.Part;

/** Retrofit endpoints for backend Phase 13A JSON backup restore preview and commit. */
public interface ImportApiService {

    @Multipart
    @POST("api/v1/import/json/preview")
    Call<JsonRestorePreviewResponseDto> previewJsonRestore(@Part MultipartBody.Part file);

    @Multipart
    @POST("api/v1/import/json/commit")
    Call<JsonRestoreCommitResponseDto> commitJsonRestore(
            @Part MultipartBody.Part file,
            @Part("request") RequestBody requestJson
    );
}
