package com.paisasync.api.restore;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportBatchRepository extends JpaRepository<ImportBatchEntity, UUID> {

    boolean existsByUserIdAndImportTypeAndTargetAccountIdAndFileSha256AndStatusAndCreatedCountGreaterThan(
            UUID userId,
            String importType,
            UUID targetAccountId,
            String fileSha256,
            String status,
            int minCreatedCount
    );
}
