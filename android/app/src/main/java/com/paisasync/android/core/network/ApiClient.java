package com.paisasync.android.core.network;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.paisasync.android.core.config.AppConfig;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Singleton Retrofit + OkHttp client configured for PaisaSync backend APIs. */
public final class ApiClient {

    private final Retrofit retrofit;

    public ApiClient(String baseUrl, AuthInterceptor.TokenProvider tokenProvider) {
        OkHttpClient.Builder clientBuilder = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .addInterceptor(new AuthInterceptor(tokenProvider));

        Gson gson = new GsonBuilder().create();
        this.retrofit = new Retrofit.Builder()
                .baseUrl(baseUrl.endsWith("/") ? baseUrl : baseUrl + "/")
                .client(clientBuilder.build())
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build();
    }

    public static ApiClient createDefault() {
        return new ApiClient(AppConfig.apiBaseUrl(), null);
    }

    public <T> T createService(Class<T> serviceClass) {
        return retrofit.create(serviceClass);
    }
}
