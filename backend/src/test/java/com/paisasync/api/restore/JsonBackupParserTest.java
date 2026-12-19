package com.paisasync.api.restore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paisasync.api.common.exception.DomainException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class JsonBackupParserTest {

    private final JsonBackupParser parser = new JsonBackupParser(new ObjectMapper());

    @Test
    void parsesValidSchemaV1WithDerivedFieldsAndUtf8Bom() {
        String json = "\uFEFF" + """
                {
                  "schemaVersion": 1,
                  "exportedAt": "2026-12-19T12:00:00Z",
                  "snapshotConsistency": "best-effort-multi-endpoint",
                  "currency": "INR",
                  "filters": { "scope": "complete", "fromDate": null, "toDate": null },
                  "accounts": [
                    {
                      "id": "30000000-0000-0000-0000-000000000001",
                      "name": "Bank",
                      "type": "bank",
                      "openingBalancePaise": 10000,
                      "balancePaise": 99999,
                      "transactionCount": 42
                    }
                  ],
                  "categories": [],
                  "budgets": [],
                  "transactions": []
                }
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file", "backup.json", "application/json", json.getBytes(StandardCharsets.UTF_8));
        var parsed = parser.parse(file);
        assertThat(parsed.payload().schemaVersion()).isEqualTo(1);
        assertThat(parsed.payload().accounts()).hasSize(1);
        assertThat(parsed.fileSha256()).hasSize(64);
    }

    @Test
    void rejectsUnknownFieldsAndUnsupportedSchemaVersion() {
        String unknownField = """
                { "schemaVersion": 1, "unexpectedProp": true }
                """;
        MockMultipartFile f1 = new MockMultipartFile(
                "file", "bad.json", "application/json", unknownField.getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> parser.parse(f1))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("unsupported field");

        String v2 = """
                { "schemaVersion": 2 }
                """;
        MockMultipartFile f2 = new MockMultipartFile(
                "file", "v2.json", "application/json", v2.getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> parser.parse(f2))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Unsupported schemaVersion");
    }

    @Test
    void rejectsOversizedFile() {
        byte[] huge = new byte[JsonBackupParser.MAX_FILE_BYTES + 1];
        MockMultipartFile file = new MockMultipartFile("file", "huge.json", "application/json", huge);
        assertThatThrownBy(() -> parser.parse(file))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("10 MB");
    }
}
