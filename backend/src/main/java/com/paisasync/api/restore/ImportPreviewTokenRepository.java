package com.paisasync.api.restore;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportPreviewTokenRepository extends JpaRepository<ImportPreviewTokenEntity, UUID> {

    Optional<ImportPreviewTokenEntity> findByTokenAndUserId(UUID token, UUID userId);
}
