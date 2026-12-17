package com.paisasync.api.account;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<AccountEntity, UUID> {

    List<AccountEntity> findAllByUserIdOrderByCreatedAtAscIdAsc(UUID userId);

    Optional<AccountEntity> findByIdAndUserId(UUID id, UUID userId);

    boolean existsByUserIdAndNameNormalized(UUID userId, String nameNormalized);

    boolean existsByUserIdAndNameNormalizedAndIdNot(UUID userId, String nameNormalized, UUID id);

    @Query(
            value = """
                    SELECT BIN_TO_UUID(acc_id) AS accountId,
                           COALESCE(SUM(delta), 0) AS netTxPaise,
                           COUNT(*) AS txCount
                    FROM (
                        SELECT account_id AS acc_id,
                               CASE
                                   WHEN classification IN ('INCOME', 'LOAN_RECEIVED') THEN amount_paise
                                   WHEN classification = 'EXPENSE' THEN -amount_paise
                                   ELSE 0
                               END AS delta
                        FROM transactions
                        WHERE user_id = UUID_TO_BIN(:userId)
                          AND account_id IS NOT NULL
                        UNION ALL
                        SELECT from_account_id AS acc_id,
                               -amount_paise AS delta
                        FROM transactions
                        WHERE user_id = UUID_TO_BIN(:userId)
                          AND classification = 'TRANSFER'
                          AND from_account_id IS NOT NULL
                        UNION ALL
                        SELECT to_account_id AS acc_id,
                               amount_paise AS delta
                        FROM transactions
                        WHERE user_id = UUID_TO_BIN(:userId)
                          AND classification = 'TRANSFER'
                          AND to_account_id IS NOT NULL
                    ) ledger
                    GROUP BY acc_id
                    """,
            nativeQuery = true
    )
    List<AccountLedgerProjection> summarizeLedgerByUserId(@Param("userId") String userId);

    @Query(
            value = """
                    SELECT COUNT(*)
                    FROM transactions
                    WHERE user_id = UUID_TO_BIN(:userId)
                      AND (
                          account_id = UUID_TO_BIN(:accountId)
                          OR from_account_id = UUID_TO_BIN(:accountId)
                          OR to_account_id = UUID_TO_BIN(:accountId)
                      )
                    """,
            nativeQuery = true
    )
    long countLinkedTransactions(@Param("userId") String userId, @Param("accountId") String accountId);

    interface AccountLedgerProjection {
        String getAccountId();

        long getNetTxPaise();

        long getTxCount();
    }
}
