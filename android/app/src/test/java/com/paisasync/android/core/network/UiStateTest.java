package com.paisasync.android.core.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class UiStateTest {

    @Test
    public void factoryMethodsPopulateExpectedFields() {
        UiState<String> loading = UiState.loading();
        assertEquals(UiState.Status.LOADING, loading.getStatus());
        assertNull(loading.getData());

        UiState<String> success = UiState.success("ok");
        assertEquals(UiState.Status.SUCCESS, success.getStatus());
        assertEquals("ok", success.getData());

        UiState<String> empty = UiState.empty();
        assertEquals(UiState.Status.EMPTY, empty.getStatus());

        UiState<String> error = UiState.error("Offline");
        assertEquals(UiState.Status.ERROR, error.getStatus());
        assertEquals("Offline", error.getErrorMessage());
    }
}
