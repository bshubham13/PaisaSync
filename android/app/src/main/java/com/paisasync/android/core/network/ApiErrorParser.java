package com.paisasync.android.core.network;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.Map;

/** Parses Spring Boot RFC 7807 ProblemDetail JSON responses into typed ApiError instances. */
public final class ApiErrorParser {

    private ApiErrorParser() {
    }

    public static ApiError parse(int httpStatus, String rawBody) {
        return parse(httpStatus, rawBody, null);
    }

    public static ApiError parse(int httpStatus, String rawBody, String fallbackMessage) {
        String safeFallback = (fallbackMessage != null && !fallbackMessage.trim().isEmpty())
                ? fallbackMessage
                : "Request failed with status " + httpStatus;

        if (rawBody == null || rawBody.trim().isEmpty()) {
            return new ApiError(httpStatus, "Request Failed", safeFallback, "request-failed", null);
        }

        try {
            JsonElement parsed = new JsonParser().parse(rawBody);
            if (!parsed.isJsonObject()) {
                return new ApiError(httpStatus, "Request Failed", safeFallback, "request-failed", null);
            }
            JsonObject obj = parsed.getAsJsonObject();
            int status = getInt(obj, "status", httpStatus);
            String title = getString(obj, "title");
            String detail = getString(obj, "detail");
            String code = getString(obj, "code");

            Map<String, String> fieldErrors = new LinkedHashMap<>();
            if (obj.has("errors") && obj.get("errors").isJsonObject()) {
                JsonObject errObj = obj.getAsJsonObject("errors");
                for (Map.Entry<String, JsonElement> entry : errObj.entrySet()) {
                    if (entry.getValue().isJsonPrimitive()) {
                        fieldErrors.put(entry.getKey(), entry.getValue().getAsString());
                    }
                }
            }

            String message = detail != null ? detail : (title != null ? title : safeFallback);
            return new ApiError(status, title, message, code, fieldErrors);
        } catch (RuntimeException ex) {
            return new ApiError(httpStatus, "Request Failed", safeFallback, "request-failed", null);
        }
    }

    private static String getString(JsonObject obj, String key) {
        if (!obj.has(key) || obj.get(key).isJsonNull() || !obj.get(key).isJsonPrimitive()) {
            return null;
        }
        String value = obj.get(key).getAsString();
        return value.trim().isEmpty() ? null : value;
    }

    private static int getInt(JsonObject obj, String key, int fallback) {
        if (!obj.has(key) || obj.get(key).isJsonNull() || !obj.get(key).isJsonPrimitive()) {
            return fallback;
        }
        try {
            return obj.get(key).getAsInt();
        } catch (RuntimeException ex) {
            return fallback;
        }
    }
}
