package com.paisasync.android.data.remote.dto;

/** Response DTO matching backend JsonRestoreCommitResponse. */
public class JsonRestoreCommitResponseDto {
    public String batchId;
    public String fileSha256;
    public boolean alreadyCommitted;
    public EntityCountsDto created;
    public EntityCountsDto skipped;
    public EntityCountsDto resolved;

    public static class EntityCountsDto {
        public int categories;
        public int accounts;
        public int transactions;
        public int budgets;
    }
}
