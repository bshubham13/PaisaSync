package com.paisasync.android.core.network;

import java.io.IOException;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Future-ready authentication interceptor slot.
 * Currently forwards requests unchanged until backend authentication is introduced.
 */
public class AuthInterceptor implements Interceptor {

    public interface TokenProvider {
        String getAccessToken();
    }

    private final TokenProvider tokenProvider;

    public AuthInterceptor(TokenProvider tokenProvider) {
        this.tokenProvider = tokenProvider;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request original = chain.request();
        String token = tokenProvider != null ? tokenProvider.getAccessToken() : null;
        if (token == null || token.trim().isEmpty()) {
            return chain.proceed(original);
        }
        Request authenticated = original.newBuilder()
                .header("Authorization", "Bearer " + token.trim())
                .build();
        return chain.proceed(authenticated);
    }
}
