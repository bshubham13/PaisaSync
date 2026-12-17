package com.paisasync.api.category;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<CategoryEntity, UUID> {

    @Query("""
            SELECT c FROM CategoryEntity c
            WHERE (c.builtIn = true OR c.userId = :userId)
              AND (:type IS NULL OR c.type = :type)
              AND (:includeArchived = true OR c.archived = false)
            ORDER BY c.builtIn DESC, c.name ASC
            """)
    List<CategoryEntity> findVisibleCategories(
            @Param("userId") UUID userId,
            @Param("type") CategoryType type,
            @Param("includeArchived") boolean includeArchived
    );

    @Query("""
            SELECT c FROM CategoryEntity c
            WHERE c.id = :id
              AND (c.builtIn = true OR c.userId = :userId)
            """)
    Optional<CategoryEntity> findVisibleById(@Param("id") UUID id, @Param("userId") UUID userId);

    @Query("""
            SELECT CASE WHEN COUNT(c) > 0 THEN true ELSE false END
            FROM CategoryEntity c
            WHERE c.type = :type
              AND c.nameNormalized = :nameNormalized
              AND (c.userId IS NULL OR c.userId = :userId)
              AND (:excludeId IS NULL OR c.id <> :excludeId)
            """)
    boolean existsDuplicateForUserOrBuiltIn(
            @Param("userId") UUID userId,
            @Param("type") CategoryType type,
            @Param("nameNormalized") String nameNormalized,
            @Param("excludeId") UUID excludeId
    );

    @Query(
            value = """
                    SELECT DISTINCT BIN_TO_UUID(category_id)
                    FROM (
                        SELECT category_id
                        FROM transactions
                        WHERE user_id = UUID_TO_BIN(:userId)
                          AND category_id IS NOT NULL
                        UNION
                        SELECT category_id
                        FROM budgets
                        WHERE user_id = UUID_TO_BIN(:userId)
                    ) used_cats
                    """,
            nativeQuery = true
    )
    List<String> findUsedCategoryIdsByUserId(@Param("userId") String userId);

    @Query(
            value = """
                    SELECT CASE
                        WHEN EXISTS (
                            SELECT 1 FROM transactions
                            WHERE user_id = UUID_TO_BIN(:userId)
                              AND category_id = UUID_TO_BIN(:categoryId)
                        ) OR EXISTS (
                            SELECT 1 FROM budgets
                            WHERE user_id = UUID_TO_BIN(:userId)
                              AND category_id = UUID_TO_BIN(:categoryId)
                        )
                        THEN 1
                        ELSE 0
                    END
                    """,
            nativeQuery = true
    )
    int countUsageFlag(@Param("userId") String userId, @Param("categoryId") String categoryId);
}
