package com.paisasync.android.core.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ApiErrorParserTest {

    @Test
    public void parsesRfc7807ProblemDetailWithFieldErrors() {
        String json = "{"
                + "\"title\":\"Validation Failed\","
                + "\"status\":400,"
                + "\"detail\":\"Request validation failed\","
                + "\"code\":\"validation-failed\","
                + "\"errors\":{\"name\":\"Account name is required\"}"
                + "}";

        ApiError error = ApiErrorParser.parse(400, json, "Fallback");
        assertEquals(400, error.getStatus());
        assertEquals("Validation Failed", error.getTitle());
        assertEquals("Request validation failed", error.getMessage());
        assertEquals("validation-failed", error.getCode());
        assertEquals("Account name is required", error.getFieldErrors().get("name"));
    }

    @Test
    public void fallsBackSafelyOnEmptyOrMalformedBody() {
        ApiError empty = ApiErrorParser.parse(503, "", "Service Unavailable");
        assertEquals(503, empty.getStatus());
        assertEquals("Service Unavailable", empty.getMessage());
        assertEquals("request-failed", empty.getCode());
        assertTrue(empty.getFieldErrors().isEmpty());

        ApiError bad = ApiErrorParser.parse(500, "{not-json", "Server Error");
        assertEquals(500, bad.getStatus());
        assertEquals("Server Error", bad.getMessage());
    }
}
