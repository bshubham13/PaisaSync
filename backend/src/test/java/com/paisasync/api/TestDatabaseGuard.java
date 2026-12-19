package com.paisasync.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;

/** Enforces that destructive integration-test cleanup runs ONLY on paisasync_junit or Testcontainers 'test'. */
final class TestDatabaseGuard {

    private static final Set<String> ALLOWED_TEST_DATABASES = Set.of("paisasync_junit", "test");

    private TestDatabaseGuard() {
    }

    static String assertIsolatedTestDatabase(JdbcTemplate jdbcTemplate) {
        String dbName = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        assertThat(dbName)
                .as("Active MySQL database must not be null")
                .isNotBlank();
        String normalized = dbName.trim().toLowerCase(Locale.ROOT);
        assertThat(normalized)
                .as("Refusing destructive test cleanup on production or demo database: " + dbName)
                .isNotEqualTo("paisasync")
                .isNotEqualTo("paisasync_test")
                .isIn(ALLOWED_TEST_DATABASES);
        return dbName;
    }

    static void cleanImportTablesIfPresent(JdbcTemplate jdbcTemplate) {
        jdbcTemplate.update("DELETE FROM import_preview_tokens");
        jdbcTemplate.update("DELETE FROM imported_row_fingerprints");
        jdbcTemplate.update("DELETE FROM import_batches");
    }
}
