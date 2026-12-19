package com.paisasync.api;

import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("mysql-local")
@EnabledIfSystemProperty(named = "spring.profiles.active", matches = ".*mysql-local.*")
class CsvImportPreviewLocalMysqlTest extends AbstractCsvImportPreviewIntegrationTest {
}
