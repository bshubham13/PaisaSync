package com.paisasync.api.restore;

import com.paisasync.api.common.exception.DomainException;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Issues and verifies stateless HMAC-SHA256 preview tokens bound to user, file SHA-256, and workspace fingerprint. */
@Service
public class ImportPreviewTokenService {

    public static final Duration TOKEN_TTL = Duration.ofMinutes(15);
    private static final int MIN_SECRET_BYTES = 32;
    private static final String HMAC_ALG = "HmacSHA256";

    private final byte[] secretBytes;
    private final Clock clock;

    public ImportPreviewTokenService(
            @Value("${IMPORT_PREVIEW_TOKEN_SECRET:${paisasync.import.preview-token-secret:}}") String secret,
            Clock clock
    ) {
        this.secretBytes = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
        this.clock = clock;
    }

    @PostConstruct
    public void validateSecretConfigured() {
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "IMPORT_PREVIEW_TOKEN_SECRET must be configured with at least 32 UTF-8 bytes");
        }
    }

    public IssuedToken issue(UUID userId, String importType, String fileSha256, String workspaceFingerprint) {
        UUID tokenId = UUID.randomUUID();
        Instant expiresAt = Instant.now(clock).plus(TOKEN_TTL);
        String payload = tokenId + "|" + userId + "|" + importType + "|" + fileSha256 + "|"
                + workspaceFingerprint + "|" + expiresAt.getEpochSecond();
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String sig = sign(encodedPayload);
        return new IssuedToken(tokenId, encodedPayload + "." + sig, expiresAt);
    }

    public VerifiedToken verify(String token, UUID expectedUserId, String expectedImportType, String expectedFileSha256) {
        if (token == null || token.isBlank()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-preview-token", "Preview token is required");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 2) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-preview-token", "Malformed preview token");
        }
        String encodedPayload = parts[0];
        String actualSig = parts[1];
        String expectedSig = sign(encodedPayload);
        if (!MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                actualSig.getBytes(StandardCharsets.UTF_8))) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-preview-token", "Invalid preview token signature");
        }

        String rawPayload;
        try {
            rawPayload = new String(Base64.getUrlDecoder().decode(encodedPayload), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-preview-token", "Malformed preview token payload");
        }

        String[] fields = rawPayload.split("\\|", -1);
        if (fields.length != 6) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-preview-token", "Malformed preview token fields");
        }

        UUID tokenId;
        UUID tokenUserId;
        Instant expiresAt;
        try {
            tokenId = UUID.fromString(fields[0]);
            tokenUserId = UUID.fromString(fields[1]);
            expiresAt = Instant.ofEpochSecond(Long.parseLong(fields[5]));
        } catch (IllegalArgumentException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-preview-token", "Invalid preview token metadata");
        }

        if (!tokenUserId.equals(expectedUserId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "preview-token-user-mismatch",
                    "Preview token does not belong to the current user");
        }
        if (!fields[2].equals(expectedImportType)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-preview-token", "Preview token type mismatch");
        }
        if (!fields[3].equals(expectedFileSha256)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "preview-file-mismatch",
                    "Uploaded file does not match the previewed file");
        }
        if (Instant.now(clock).isAfter(expiresAt)) {
            throw new DomainException(HttpStatus.GONE, "preview-token-expired",
                    "Preview token has expired; please run preview again");
        }

        return new VerifiedToken(tokenId, tokenUserId, fields[2], fields[3], fields[4], expiresAt);
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
            byte[] rawHmac = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(rawHmac);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Failed to compute HMAC signature", ex);
        }
    }

    public record IssuedToken(UUID tokenId, String token, Instant expiresAt) {
    }

    public record VerifiedToken(
            UUID tokenId,
            UUID userId,
            String importType,
            String fileSha256,
            String workspaceFingerprint,
            Instant expiresAt
    ) {
    }
}
