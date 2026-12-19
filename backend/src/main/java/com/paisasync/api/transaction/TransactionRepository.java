package com.paisasync.api.transaction;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository
        extends JpaRepository<TransactionEntity, UUID>, JpaSpecificationExecutor<TransactionEntity> {

    Optional<TransactionEntity> findByIdAndUserId(UUID id, UUID userId);

    List<TransactionEntity> findAllByUserIdOrderByIdAsc(UUID userId);

    @Query("""
            SELECT t FROM TransactionEntity t
            WHERE t.userId = :userId
              AND t.txDate BETWEEN :minDate AND :maxDate
              AND (
                    t.accountId = :accountId
                    OR (t.classification = com.paisasync.api.transaction.TransactionClassification.TRANSFER
                        AND (t.fromAccountId = :accountId OR t.toAccountId = :accountId))
              )
            ORDER BY t.txDate ASC, t.id ASC
            """)
    List<TransactionEntity> findCsvDuplicateCandidates(
            @Param("userId") UUID userId,
            @Param("accountId") UUID accountId,
            @Param("minDate") LocalDate minDate,
            @Param("maxDate") LocalDate maxDate
    );
}
