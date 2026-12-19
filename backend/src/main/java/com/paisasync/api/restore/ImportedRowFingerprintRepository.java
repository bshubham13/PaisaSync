package com.paisasync.api.restore;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImportedRowFingerprintRepository extends JpaRepository<ImportedRowFingerprintEntity, UUID> {

    @Query("""
            SELECT f.rowFingerprint FROM ImportedRowFingerprintEntity f
            WHERE f.userId = :userId
              AND f.rowFingerprint IN :fingerprints
            """)
    List<String> findExistingFingerprints(
            @Param("userId") UUID userId,
            @Param("fingerprints") Collection<String> fingerprints
    );
}
