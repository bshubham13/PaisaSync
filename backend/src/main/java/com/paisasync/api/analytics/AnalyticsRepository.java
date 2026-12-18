package com.paisasync.api.analytics;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Read-only SQL repository for user-scoped analytics aggregations in integer paise. */
@Repository
public class AnalyticsRepository {

    private final JdbcTemplate jdbcTemplate;

    public AnalyticsRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Returns distinct YYYY-MM month keys across all user transactions, sorted ascending. */
    public List<String> findAvailableMonths(UUID userId) {
        String sql = """
                SELECT DISTINCT DATE_FORMAT(tx_date, '%Y-%m') AS month_key
                FROM transactions
                WHERE user_id = UUID_TO_BIN(?)
                ORDER BY month_key ASC
                """;
        return jdbcTemplate.queryForList(sql, String.class, userId.toString());
    }

    public OverviewRow summarizeOverview(UUID userId, LocalDate fromDate, LocalDate toDateExclusive) {
        StringBuilder sql = new StringBuilder("""
                SELECT COALESCE(SUM(CASE WHEN classification = 'INCOME' THEN amount_paise ELSE 0 END), 0) AS income_paise,
                       COALESCE(SUM(CASE WHEN classification = 'EXPENSE' THEN amount_paise ELSE 0 END), 0) AS expenses_paise,
                       COUNT(*) AS tx_count
                FROM transactions
                WHERE user_id = UUID_TO_BIN(?)
                  AND classification IN ('INCOME', 'EXPENSE')
                """);
        List<Object> params = new ArrayList<>();
        params.add(userId.toString());
        appendDateRange(sql, params, fromDate, toDateExclusive);

        return jdbcTemplate.queryForObject(
                sql.toString(),
                (rs, rowNum) -> new OverviewRow(
                        rs.getLong("income_paise"),
                        rs.getLong("expenses_paise"),
                        rs.getLong("tx_count")
                ),
                params.toArray()
        );
    }

    public List<CategoryExpenseRow> summarizeCategoryExpenses(
            UUID userId,
            LocalDate fromDate,
            LocalDate toDateExclusive
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT BIN_TO_UUID(t.category_id) AS category_id,
                       COALESCE(c.name, 'Other') AS category_name,
                       COALESCE(SUM(t.amount_paise), 0) AS amount_paise,
                       COUNT(*) AS tx_count
                FROM transactions t
                LEFT JOIN categories c ON c.id = t.category_id
                WHERE t.user_id = UUID_TO_BIN(?)
                  AND t.classification = 'EXPENSE'
                  AND t.category_id IS NOT NULL
                """);
        List<Object> params = new ArrayList<>();
        params.add(userId.toString());
        appendDateRange(sql, params, fromDate, toDateExclusive, "t.tx_date");
        sql.append(" GROUP BY t.category_id, c.name ORDER BY amount_paise DESC, category_name ASC");

        return jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> new CategoryExpenseRow(
                        UUID.fromString(rs.getString("category_id")),
                        rs.getString("category_name"),
                        rs.getLong("amount_paise"),
                        rs.getLong("tx_count")
                ),
                params.toArray()
        );
    }

    public List<MonthlyComparisonRow> summarizeMonthlyComparison(
            UUID userId,
            LocalDate fromDate,
            LocalDate toDateExclusive
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT DATE_FORMAT(tx_date, '%Y-%m') AS month_key,
                       COALESCE(SUM(CASE WHEN classification = 'INCOME' THEN amount_paise ELSE 0 END), 0) AS income_paise,
                       COALESCE(SUM(CASE WHEN classification = 'EXPENSE' THEN amount_paise ELSE 0 END), 0) AS expenses_paise
                FROM transactions
                WHERE user_id = UUID_TO_BIN(?)
                  AND classification IN ('INCOME', 'EXPENSE')
                """);
        List<Object> params = new ArrayList<>();
        params.add(userId.toString());
        appendDateRange(sql, params, fromDate, toDateExclusive);
        sql.append(" GROUP BY DATE_FORMAT(tx_date, '%Y-%m') ORDER BY month_key ASC");

        return jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> new MonthlyComparisonRow(
                        rs.getString("month_key"),
                        rs.getLong("income_paise"),
                        rs.getLong("expenses_paise")
                ),
                params.toArray()
        );
    }

    public List<TrendRow> summarizeSpendingTrend(
            UUID userId,
            LocalDate fromDate,
            LocalDate toDateExclusive,
            boolean daily
    ) {
        String keyExpr = daily ? "DATE_FORMAT(tx_date, '%Y-%m-%d')" : "DATE_FORMAT(tx_date, '%Y-%m')";
        StringBuilder sql = new StringBuilder("SELECT ")
                .append(keyExpr)
                .append("""
                         AS point_key,
                               COALESCE(SUM(amount_paise), 0) AS expenses_paise,
                               COUNT(*) AS tx_count
                        FROM transactions
                        WHERE user_id = UUID_TO_BIN(?)
                          AND classification = 'EXPENSE'
                        """);
        List<Object> params = new ArrayList<>();
        params.add(userId.toString());
        appendDateRange(sql, params, fromDate, toDateExclusive);
        sql.append(" GROUP BY ").append(keyExpr).append(" ORDER BY point_key ASC");

        return jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> new TrendRow(
                        rs.getString("point_key"),
                        rs.getLong("expenses_paise"),
                        rs.getLong("tx_count")
                ),
                params.toArray()
        );
    }

    public Optional<LargestExpenseRow> findLargestExpense(
            UUID userId,
            LocalDate fromDate,
            LocalDate toDateExclusive
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT t.merchant,
                       BIN_TO_UUID(t.category_id) AS category_id,
                       COALESCE(c.name, 'Other') AS category_name,
                       t.tx_date,
                       t.amount_paise
                FROM transactions t
                LEFT JOIN categories c ON c.id = t.category_id
                WHERE t.user_id = UUID_TO_BIN(?)
                  AND t.classification = 'EXPENSE'
                  AND t.category_id IS NOT NULL
                """);
        List<Object> params = new ArrayList<>();
        params.add(userId.toString());
        appendDateRange(sql, params, fromDate, toDateExclusive, "t.tx_date");
        sql.append(" ORDER BY t.amount_paise DESC, t.tx_date DESC, t.id DESC LIMIT 1");

        List<LargestExpenseRow> rows = jdbcTemplate.query(
                sql.toString(),
                (rs, rowNum) -> new LargestExpenseRow(
                        rs.getString("merchant"),
                        UUID.fromString(rs.getString("category_id")),
                        rs.getString("category_name"),
                        rs.getDate("tx_date").toLocalDate(),
                        rs.getLong("amount_paise")
                ),
                params.toArray()
        );
        return rows.stream().findFirst();
    }

    public ActiveDaysRow summarizeActiveSpendingDays(
            UUID userId,
            LocalDate fromDate,
            LocalDate toDateExclusive
    ) {
        StringBuilder sql = new StringBuilder("""
                SELECT COALESCE(SUM(amount_paise), 0) AS total_paise,
                       COUNT(DISTINCT tx_date) AS active_days
                FROM transactions
                WHERE user_id = UUID_TO_BIN(?)
                  AND classification = 'EXPENSE'
                  AND category_id IS NOT NULL
                """);
        List<Object> params = new ArrayList<>();
        params.add(userId.toString());
        appendDateRange(sql, params, fromDate, toDateExclusive);

        return jdbcTemplate.queryForObject(
                sql.toString(),
                (rs, rowNum) -> new ActiveDaysRow(
                        rs.getLong("total_paise"),
                        rs.getInt("active_days")
                ),
                params.toArray()
        );
    }

    private static void appendDateRange(
            StringBuilder sql,
            List<Object> params,
            LocalDate fromDate,
            LocalDate toDateExclusive
    ) {
        appendDateRange(sql, params, fromDate, toDateExclusive, "tx_date");
    }

    private static void appendDateRange(
            StringBuilder sql,
            List<Object> params,
            LocalDate fromDate,
            LocalDate toDateExclusive,
            String column
    ) {
        if (fromDate != null) {
            sql.append(" AND ").append(column).append(" >= ?");
            params.add(Date.valueOf(fromDate));
        }
        if (toDateExclusive != null) {
            sql.append(" AND ").append(column).append(" < ?");
            params.add(Date.valueOf(toDateExclusive));
        }
    }

    public record OverviewRow(long incomePaise, long expensesPaise, long transactionCount) {
    }

    public record CategoryExpenseRow(UUID categoryId, String categoryName, long amountPaise, long transactionCount) {
    }

    public record MonthlyComparisonRow(String monthKey, long incomePaise, long expensesPaise) {
    }

    public record TrendRow(String key, long expensesPaise, long transactionCount) {
    }

    public record LargestExpenseRow(
            String merchant,
            UUID categoryId,
            String categoryName,
            LocalDate txDate,
            long amountPaise
    ) {
    }

    public record ActiveDaysRow(long totalPaise, int activeDays) {
    }
}
