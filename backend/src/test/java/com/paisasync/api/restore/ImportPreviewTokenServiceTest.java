package com.paisasync.api.restore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paisasync.api.common.exception.DomainException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ImportPreviewTokenServiceTest {

    private static final String TEST_SECRET = UUID.randomUUID() + "-" + UUID.randomUUID();

    @Test
    void missingOrShortSecretFailsFast() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-19T12:00:00Z"), ZoneOffset.UTC);
        ImportPreviewTokenService empty = new ImportPreviewTokenService("", clock);
        assertThatThrownBy(empty::validateSecretConfigured)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 UTF-8 bytes");

        ImportPreviewTokenService tooShort = new ImportPreviewTokenService("short-secret", clock);
        assertThatThrownBy(tooShort::validateSecretConfigured)
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void issuesVerifiesAndRejectsTamperedOrExpiredTokens() {
        Instant now = Instant.parse("2026-12-19T12:00:00Z");
        ImportPreviewTokenService service = new ImportPreviewTokenService(
                TEST_SECRET, Clock.fixed(now, ZoneOffset.UTC));
        service.validateSecretConfigured();

        UUID userId = UUID.randomUUID();
        var issued = service.issue(userId, "JSON_RESTORE", "sha-abc", "fp-123");
        var verified = service.verify(issued.token(), userId, "JSON_RESTORE", "sha-abc");
        assertThat(verified.tokenId()).isEqualTo(issued.tokenId());
        assertThat(verified.workspaceFingerprint()).isEqualTo("fp-123");

        // Tampered signature
        assertThatThrownBy(() -> service.verify(issued.token() + "x", userId, "JSON_RESTORE", "sha-abc"))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // Wrong user
        assertThatThrownBy(() -> service.verify(issued.token(), UUID.randomUUID(), "JSON_RESTORE", "sha-abc"))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

        // Wrong file hash
        assertThatThrownBy(() -> service.verify(issued.token(), userId, "JSON_RESTORE", "sha-other"))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // Expired token
        ImportPreviewTokenService expiredClockService = new ImportPreviewTokenService(
                TEST_SECRET, Clock.fixed(now.plusSeconds(901), ZoneOffset.UTC));
        assertThatThrownBy(() -> expiredClockService.verify(issued.token(), userId, "JSON_RESTORE", "sha-abc"))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getStatus())
                .isEqualTo(HttpStatus.GONE);
    }
}
