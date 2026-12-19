package com.paisasync.android.data.remote.api;

import com.paisasync.android.data.remote.dto.CsvImportCommitResponseDto;
import com.paisasync.android.data.remote.dto.CsvImportPreviewResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestoreCommitResponseDto;
import com.paisasync.android.data.remote.dto.JsonRestorePreviewResponseDto;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.Part;

/** Retrofit endpoints for backend Phase 13A JSON backup restore and Phase 13B CSV import APIs. */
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

    @Multipart
    @POST("api/v1/import/csv/preview")
    Call<CsvImportPreviewResponseDto> previewCsvImport(
            @Part MultipartBody.Part file,
            @Part("request") RequestBody requestJson
    );

    @Multipart
    @POST("api/v1/import/csv/commit")
    Call<CsvImportCommitResponseDto> commitCsvImport(
            @Part MultipartBody.Part file,
            @Part("request") RequestBody requestJson
    );
}
