package com.paisasync.android.core.config;

import com.paisasync.android.BuildConfig;

/** Centralized runtime configuration sourced from BuildConfig. */
public final class AppConfig {

    private AppConfig() {
    }

    public static String apiBaseUrl() {
        String url = BuildConfig.API_BASE_URL;
        return url.endsWith("/") ? url : url + "/";
    }

    public static boolean isDebug() {
        return BuildConfig.DEBUG;
    }
}
