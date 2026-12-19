package com.paisasync.api.restore.dto;

/** Preview classification status for a parsed bank CSV transaction row. */
public enum CsvRowStatus {
    READY,
    ALREADY_IMPORTED,
    POSSIBLE_DUPLICATE,
    INVALID
}
