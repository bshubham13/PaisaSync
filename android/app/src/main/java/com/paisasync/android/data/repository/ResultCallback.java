package com.paisasync.android.data.repository;

import com.paisasync.android.core.network.ApiError;

/** Simple async callback interface for Java repository operations. */
public interface ResultCallback<T> {
    void onSuccess(T data);

    void onError(ApiError error);
}
