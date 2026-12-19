package com.paisasync.api.restore;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.restore.dto.CsvImportCommitResponse;
import com.paisasync.api.restore.dto.JsonRestoreCommitResponse;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Reads committed preview-token responses in an independent read-only transaction for safe retry handling. */
@Component
public class ImportTokenReplayLookup {

    private final ImportPreviewTokenRepository tokenRepository;
    private final ObjectMapper objectMapper;

    public ImportTokenReplayLookup(ImportPreviewTokenRepository tokenRepository, ObjectMapper objectMapper) {
        this.tokenRepository = tokenRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public Optional<JsonRestoreCommitResponse> findCommittedResponse(
            UUID tokenId,
            UUID userId,
            String expectedFileSha256
    ) {
        return findAndValidateToken(tokenId, userId, expectedFileSha256).map(entity -> {
            try {
                JsonRestoreCommitResponse stored = objectMapper.readValue(
                        entity.getResponseJson(), JsonRestoreCommitResponse.class);
                return new JsonRestoreCommitResponse(
                        stored.batchId(),
                        stored.fileSha256(),
                        true,
                        stored.created(),
                        stored.skipped(),
                        stored.resolved()
                );
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("Failed to deserialize stored commit response", ex);
            }
        });
    }

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public Optional<CsvImportCommitResponse> findCommittedCsvResponse(
            UUID tokenId,
            UUID userId,
            String expectedFileSha256
    ) {
        return findAndValidateToken(tokenId, userId, expectedFileSha256).map(entity -> {
            try {
                CsvImportCommitResponse stored = objectMapper.readValue(
                        entity.getResponseJson(), CsvImportCommitResponse.class);
                return new CsvImportCommitResponse(
                        stored.batchId(),
                        stored.fileSha256(),
                        stored.targetAccountId(),
                        true,
                        stored.createdCount(),
                        stored.skippedCount(),
                        stored.createdByClassification()
                );
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("Failed to deserialize stored CSV commit response", ex);
            }
        });
    }

    private Optional<ImportPreviewTokenEntity> findAndValidateToken(
            UUID tokenId,
            UUID userId,
            String expectedFileSha256
    ) {
        return tokenRepository.findByTokenAndUserId(tokenId, userId).map(entity -> {
            if (!entity.getFileSha256().equals(expectedFileSha256)) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "preview-file-mismatch",
                        "Uploaded file does not match the previewed file"
                );
            }
            return entity;
        });
    }
}
