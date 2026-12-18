package com.paisasync.api.budget;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BudgetRepository extends JpaRepository<BudgetEntity, UUID> {

    List<BudgetEntity> findAllByUserIdAndMonthKeyOrderByCategoryIdAsc(UUID userId, String monthKey);

    List<BudgetEntity> findAllByUserIdOrderByMonthKeyDescCategoryIdAsc(UUID userId);

    Optional<BudgetEntity> findByIdAndUserId(UUID id, UUID userId);

    boolean existsByUserIdAndMonthKeyAndCategoryId(UUID userId, String monthKey, UUID categoryId);

    boolean existsByUserIdAndMonthKeyAndCategoryIdAndIdNot(UUID userId, String monthKey, UUID categoryId, UUID id);

    @Query(
            value = """
                    SELECT DATE_FORMAT(tx_date, '%Y-%m') AS monthKey,
                           BIN_TO_UUID(category_id) AS categoryId,
                           COALESCE(SUM(amount_paise), 0) AS spentPaise,
                           COUNT(*) AS txCount
                    FROM transactions
                    WHERE user_id = UUID_TO_BIN(:userId)
                      AND classification = 'EXPENSE'
                      AND category_id IS NOT NULL
                      AND (:monthKey IS NULL OR DATE_FORMAT(tx_date, '%Y-%m') = :monthKey)
                    GROUP BY DATE_FORMAT(tx_date, '%Y-%m'), category_id
                    """,
            nativeQuery = true
    )
    List<ExpenseAggregateProjection> summarizeExpensesByMonthAndCategory(
            @Param("userId") String userId,
            @Param("monthKey") String monthKey
    );

    interface ExpenseAggregateProjection {
        String getMonthKey();

        String getCategoryId();

        long getSpentPaise();

        long getTxCount();
    }
}
