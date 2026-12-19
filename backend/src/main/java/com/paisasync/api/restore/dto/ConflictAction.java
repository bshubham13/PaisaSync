package com.paisasync.api.restore.dto;

public enum ConflictAction {
    SKIP,
    MAP_TO_EXISTING,
    RENAME_INCOMING,
    REPLACE_LIMIT
}
