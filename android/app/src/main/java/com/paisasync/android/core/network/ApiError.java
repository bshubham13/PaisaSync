package com.paisasync.android.core.network;

import java.util.Collections;
import java.util.Map;

/** Exception representing an RFC 7807 ProblemDetail or network failure. */
public class ApiError extends RuntimeException {

    private final int status;
    private final String title;
    private final String code;
    private final Map<String, String> fieldErrors;

    public ApiError(int status, String title, String message, String code, Map<String, String> fieldErrors) {
        super(message);
        this.status = status;
        this.title = title != null ? title : "Request Failed";
        this.code = code != null ? code : "request-failed";
        this.fieldErrors = fieldErrors != null
                ? Collections.unmodifiableMap(fieldErrors)
                : Collections.emptyMap();
    }

    public int getStatus() {
        return status;
    }

    public String getTitle() {
        return title;
    }

    public String getCode() {
        return code;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
