package com.paisasync.api.restore;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.restore.dto.JsonBackupPayload;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Strict parser and validator for schemaVersion 1 PaisaSync JSON backups. */
@Component
public class JsonBackupParser {

    public static final int MAX_FILE_BYTES = 10 * 1024 * 1024;
    public static final int MAX_TRANSACTION_COUNT = 10_000;
    public static final int MAX_ENTITY_COUNT = 2_000;

    private final ObjectMapper strictMapper;

    public JsonBackupParser(ObjectMapper baseMapper) {
        this.strictMapper = baseMapper.copy()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
    }

    public ParsedBackup parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "empty-backup-file", "Backup file must not be empty");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new DomainException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "backup-file-too-large",
                    "Backup file exceeds maximum allowed size of 10 MB"
            );
        }

        byte[] rawBytes;
        try {
            rawBytes = file.getBytes();
        } catch (IOException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "unreadable-backup-file", "Could not read backup file");
        }
        if (rawBytes.length == 0) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "empty-backup-file", "Backup file must not be empty");
        }
        if (rawBytes.length > MAX_FILE_BYTES) {
            throw new DomainException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "backup-file-too-large",
                    "Backup file exceeds maximum allowed size of 10 MB"
            );
        }

        String fileSha256 = sha256Hex(rawBytes);
        String jsonText = stripUtf8Bom(new String(rawBytes, StandardCharsets.UTF_8));

        JsonBackupPayload payload;
        try {
            payload = strictMapper.readValue(jsonText, JsonBackupPayload.class);
        } catch (JsonProcessingException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "malformed-backup-json",
                    "Malformed JSON backup or unsupported field: " + ex.getOriginalMessage()
            );
        }

        if (payload == null || payload.schemaVersion() == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "missing-schema-version", "schemaVersion is required");
        }
        if (payload.schemaVersion() != 1) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "unsupported-schema-version",
                    "Unsupported schemaVersion: " + payload.schemaVersion()
            );
        }
        if (payload.currency() != null && !"INR".equalsIgnoreCase(payload.currency().trim())) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "unsupported-currency",
                    "Unsupported backup currency: " + payload.currency()
            );
        }

        int txCount = payload.transactions() == null ? 0 : payload.transactions().size();
        int accCount = payload.accounts() == null ? 0 : payload.accounts().size();
        int catCount = payload.categories() == null ? 0 : payload.categories().size();
        int budCount = payload.budgets() == null ? 0 : payload.budgets().size();

        if (txCount > MAX_TRANSACTION_COUNT) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "too-many-transactions",
                    "Backup exceeds maximum of " + MAX_TRANSACTION_COUNT + " transactions"
            );
        }
        if (accCount > MAX_ENTITY_COUNT || catCount > MAX_ENTITY_COUNT || budCount > MAX_ENTITY_COUNT) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "too-many-records",
                    "Backup exceeds maximum entity count per section (" + MAX_ENTITY_COUNT + ")"
            );
        }

        return new ParsedBackup(fileSha256, payload);
    }

    private static String stripUtf8Bom(String s) {
        return !s.isEmpty() && s.charAt(0) == '\uFEFF' ? s.substring(1) : s;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public record ParsedBackup(String fileSha256, JsonBackupPayload payload) {
    }
}
