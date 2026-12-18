package com.paisasync.android.data.repository;

/** Handle for cancelling an in-flight repository request. */
public interface RequestHandle {
    void cancel();
}
