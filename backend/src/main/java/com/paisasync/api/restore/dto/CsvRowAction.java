package com.paisasync.api.restore.dto;

/** Explicit per-row commit action in POST /api/v1/import/csv/commit. */
public enum CsvRowAction {
    IMPORT,
    IMPORT_ANYWAY,
    SKIP
}
