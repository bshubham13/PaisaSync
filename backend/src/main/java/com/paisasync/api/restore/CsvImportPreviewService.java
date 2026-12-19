package com.paisasync.api.restore;

import com.paisasync.api.account.AccountRepository;
import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.csv.CategorySuggestionEngine;
import com.paisasync.api.csv.CategorySuggestionEngine.Suggestion;
import com.paisasync.api.csv.CsvColumnMapping;
import com.paisasync.api.csv.CsvStatementParser;
import com.paisasync.api.csv.NarrationCleaner;
import com.paisasync.api.csv.NarrationCleaner.CleanedNarration;
import com.paisasync.api.csv.ParsedCsvStatement;
import com.paisasync.api.csv.ParsedCsvStatement.Direction;
import com.paisasync.api.csv.ParsedCsvStatement.ParsedCsvRow;
import com.paisasync.api.restore.ImportPreviewTokenService.IssuedToken;
import com.paisasync.api.restore.dto.CsvImportPreviewRequest;
import com.paisasync.api.restore.dto.CsvImportPreviewRequest.ColumnMappingDto;
import com.paisasync.api.restore.dto.CsvImportPreviewResponse;
import com.paisasync.api.restore.dto.CsvImportPreviewResponse.CsvRowPreview;
import com.paisasync.api.restore.dto.CsvImportPreviewResponse.PossibleDuplicateTx;
import com.paisasync.api.restore.dto.CsvImportPreviewResponse.PreviewSummary;
import com.paisasync.api.restore.dto.CsvImportProfile;
import com.paisasync.api.restore.dto.CsvRowStatus;
import com.paisasync.api.transaction.TransactionClassification;
import com.paisasync.api.transaction.TransactionEntity;
import com.paisasync.api.transaction.TransactionRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Read-only CSV import preview service performing validation, narration cleanup, suggestions, and duplicate checks. */
@Service
public class CsvImportPreviewService {

    private static final String IMPORT_TYPE_CSV = "CSV_IMPORT";

    private final CurrentUserProvider currentUserProvider;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final ImportBatchRepository importBatchRepository;
    private final ImportedRowFingerprintRepository fingerprintRepository;
    private final WorkspaceFingerprintService workspaceFingerprintService;
    private final ImportPreviewTokenService tokenService;
    private final CsvStatementParser csvStatementParser;
    private final NarrationCleaner narrationCleaner;
    private final CategorySuggestionEngine categorySuggestionEngine;

    public CsvImportPreviewService(
            CurrentUserProvider currentUserProvider,
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            TransactionRepository transactionRepository,
            ImportBatchRepository importBatchRepository,
            ImportedRowFingerprintRepository fingerprintRepository,
            WorkspaceFingerprintService workspaceFingerprintService,
            ImportPreviewTokenService tokenService,
            CsvStatementParser csvStatementParser,
            NarrationCleaner narrationCleaner,
            CategorySuggestionEngine categorySuggestionEngine
    ) {
        this.currentUserProvider = currentUserProvider;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
        this.importBatchRepository = importBatchRepository;
        this.fingerprintRepository = fingerprintRepository;
        this.workspaceFingerprintService = workspaceFingerprintService;
        this.tokenService = tokenService;
        this.csvStatementParser = csvStatementParser;
        this.narrationCleaner = narrationCleaner;
        this.categorySuggestionEngine = categorySuggestionEngine;
    }

    @Transactional(readOnly = true)
    public CsvImportPreviewResponse previewCsvImport(MultipartFile file, CsvImportPreviewRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        if (request == null || request.targetAccountId() == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "missing-target-account", "targetAccountId is required");
        }
        UUID targetAccountId = request.targetAccountId();
        accountRepository.findByIdAndUserId(targetAccountId, userId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND, "account-not-found", "Target account not found"));

        CsvImportProfile profile = request.profile() != null ? request.profile() : CsvImportProfile.GENERIC;
        CsvColumnMapping mapping = toColumnMapping(profile, request.columnMapping());

        byte[] rawBytes = readFileBytes(file);
        ParsedCsvStatement parsed = csvStatementParser.parse(rawBytes, mapping);

        // Compute file-scoped row fingerprints for valid rows
        Map<Integer, String> rowFingerprints = new HashMap<>();
        Map<RowOccurrenceKey, Integer> occurrenceCounters = new HashMap<>();
        LocalDate minDate = null;
        LocalDate maxDate = null;

        for (ParsedCsvRow row : parsed.rows()) {
            if (!row.isValid()) {
                continue;
            }
            String normNarration = normalizeRawNarration(row.rawNarration());
            RowOccurrenceKey occKey = new RowOccurrenceKey(
                    row.txDate(), row.direction(), row.amountPaise(), normNarration);
            int occurrenceIndex = occurrenceCounters.merge(occKey, 1, Integer::sum);
            String fp = computeRowFingerprint(
                    userId, targetAccountId, parsed.fileSha256(),
                    row.txDate(), row.direction(), row.amountPaise(), normNarration, occurrenceIndex);
            rowFingerprints.put(row.rowNumber(), fp);

            if (minDate == null || row.txDate().isBefore(minDate)) {
                minDate = row.txDate();
            }
            if (maxDate == null || row.txDate().isAfter(maxDate)) {
                maxDate = row.txDate();
            }
        }

        // Stage A: exact file + account check (only batches that created >= 1 tx) and row fingerprint membership
        boolean fileAlreadyImported = importBatchRepository
                .existsByUserIdAndImportTypeAndTargetAccountIdAndFileSha256AndStatusAndCreatedCountGreaterThan(
                        userId, IMPORT_TYPE_CSV, targetAccountId, parsed.fileSha256(), "COMMITTED", 0);

        Set<String> existingFingerprints = rowFingerprints.isEmpty()
                ? Set.of()
                : new HashSet<>(fingerprintRepository.findExistingFingerprints(userId, rowFingerprints.values()));

        // Stage B: cross-file / manual duplicate lookup
        Map<DuplicateLookupKey, TransactionEntity> duplicateCandidates = new HashMap<>();
        if (minDate != null) {
            List<TransactionEntity> candidates = transactionRepository.findCsvDuplicateCandidates(
                    userId, targetAccountId, minDate, maxDate);
            for (TransactionEntity tx : candidates) {
                Direction txDir = resolveDirectionForAccount(tx, targetAccountId);
                if (txDir != null) {
                    DuplicateLookupKey key = new DuplicateLookupKey(tx.getTxDate(), tx.getAmountPaise(), txDir);
                    duplicateCandidates.putIfAbsent(key, tx);
                }
            }
        }

        List<CategoryEntity> activeCategories = categoryRepository.findVisibleCategories(userId, null, false);
        List<CsvRowPreview> rowPreviews = new ArrayList<>(parsed.rows().size());

        int readyCount = 0;
        int alreadyImportedCount = 0;
        int possibleDuplicateCount = 0;
        int invalidCount = 0;

        for (ParsedCsvRow row : parsed.rows()) {
            CleanedNarration cleaned = narrationCleaner.clean(row.rawNarration());
            if (!row.isValid()) {
                invalidCount++;
                rowPreviews.add(new CsvRowPreview(
                        row.rowNumber(),
                        row.txDate(),
                        row.direction(),
                        row.amountPaise(),
                        row.rawNarration(),
                        cleaned.merchant(),
                        cleaned.description(),
                        null,
                        null,
                        null,
                        CsvRowStatus.INVALID,
                        null,
                        row.errors()
                ));
                continue;
            }

            Suggestion suggestion = categorySuggestionEngine.suggest(
                    row.direction(), cleaned.merchant(), cleaned.description());
            UUID categoryId = categorySuggestionEngine.resolveActiveCategoryId(suggestion, activeCategories);

            String fp = rowFingerprints.get(row.rowNumber());
            boolean isRowAlreadyImported = fileAlreadyImported || (fp != null && existingFingerprints.contains(fp));

            CsvRowStatus status;
            PossibleDuplicateTx dupTx = null;
            if (isRowAlreadyImported) {
                status = CsvRowStatus.ALREADY_IMPORTED;
                alreadyImportedCount++;
            } else {
                TransactionEntity match = duplicateCandidates.get(
                        new DuplicateLookupKey(row.txDate(), row.amountPaise(), row.direction()));
                if (match != null) {
                    status = CsvRowStatus.POSSIBLE_DUPLICATE;
                    dupTx = new PossibleDuplicateTx(
                            match.getId(),
                            match.getTxDate(),
                            match.getAmountPaise(),
                            match.getMerchant(),
                            match.getClassification()
                    );
                    possibleDuplicateCount++;
                } else {
                    status = CsvRowStatus.READY;
                    readyCount++;
                }
            }

            rowPreviews.add(new CsvRowPreview(
                    row.rowNumber(),
                    row.txDate(),
                    row.direction(),
                    row.amountPaise(),
                    row.rawNarration(),
                    cleaned.merchant(),
                    cleaned.description(),
                    suggestion.classification(),
                    categoryId,
                    suggestion.categoryCode(),
                    status,
                    dupTx,
                    List.of()
            ));
        }

        String workspaceFingerprint = workspaceFingerprintService.computeFingerprint(userId);
        IssuedToken issuedToken = tokenService.issue(
                userId, IMPORT_TYPE_CSV, parsed.fileSha256(), workspaceFingerprint);

        PreviewSummary summary = new PreviewSummary(
                parsed.rows().size(),
                parsed.ignoredSummaryRows(),
                readyCount,
                alreadyImportedCount,
                possibleDuplicateCount,
                invalidCount,
                invalidCount == 0 && possibleDuplicateCount == 0
        );

        return new CsvImportPreviewResponse(
                issuedToken.token(),
                issuedToken.expiresAt(),
                parsed.fileSha256(),
                workspaceFingerprint,
                targetAccountId,
                profile,
                String.valueOf(parsed.detectedDelimiter()),
                parsed.headerRowNumber(),
                fileAlreadyImported,
                summary,
                List.copyOf(rowPreviews)
        );
    }

    static byte[] readFileBytes(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "empty-csv-file", "CSV file must not be empty");
        }
        if (file.getSize() > CsvStatementParser.DEFAULT_MAX_FILE_BYTES) {
            throw new DomainException(HttpStatus.PAYLOAD_TOO_LARGE, "csv-file-too-large",
                    "CSV file exceeds maximum allowed size");
        }
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "unreadable-csv-file", "Could not read CSV file");
        }
    }

    static CsvColumnMapping toColumnMapping(CsvImportProfile profile, ColumnMappingDto dto) {
        if (profile == CsvImportProfile.GENERIC) {
            if (dto == null) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "missing-column-mapping",
                        "columnMapping is required for GENERIC profile");
            }
            return new CsvColumnMapping(
                    parseDelimiter(dto.delimiter()),
                    dto.dateColumn(),
                    dto.dateFormat(),
                    dto.narrationColumn(),
                    dto.amountMode(),
                    dto.debitColumn(),
                    dto.creditColumn(),
                    dto.amountColumn(),
                    dto.drCrColumn()
            );
        }
        throw new DomainException(HttpStatus.BAD_REQUEST, "unsupported-csv-profile",
                "Unsupported CSV profile: " + profile);
    }

    private static Character parseDelimiter(String raw) {
        if (raw == null || raw.isBlank() || "AUTO".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        String trimmed = raw.trim();
        if (",".equals(trimmed)) {
            return ',';
        }
        if (";".equals(trimmed)) {
            return ';';
        }
        if ("\t".equals(raw) || "\\t".equals(trimmed) || "TAB".equalsIgnoreCase(trimmed)) {
            return '\t';
        }
        throw new DomainException(HttpStatus.BAD_REQUEST, "unsupported-delimiter",
                "Unsupported delimiter: " + raw);
    }

    static Direction resolveDirectionForAccount(TransactionEntity tx, UUID targetAccountId) {
        if (tx.getClassification() == TransactionClassification.TRANSFER) {
            if (targetAccountId.equals(tx.getFromAccountId())) {
                return Direction.DEBIT;
            }
            if (targetAccountId.equals(tx.getToAccountId())) {
                return Direction.CREDIT;
            }
            return null;
        }
        return switch (tx.getLegacyType()) {
            case debit -> Direction.DEBIT;
            case credit -> Direction.CREDIT;
        };
    }

    static String normalizeRawNarration(String raw) {
        return raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
    }

    static String computeRowFingerprint(
            UUID userId,
            UUID targetAccountId,
            String fileSha256,
            LocalDate txDate,
            Direction direction,
            long amountPaise,
            String normalizedNarration,
            int occurrenceIndex
    ) {
        String payload = userId + "|" + targetAccountId + "|" + fileSha256 + "|"
                + txDate + "|" + direction.name() + "|" + amountPaise + "|"
                + normalizedNarration + "|" + occurrenceIndex;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    private record RowOccurrenceKey(
            LocalDate txDate,
            Direction direction,
            long amountPaise,
            String normalizedNarration
    ) {
    }

    private record DuplicateLookupKey(
            LocalDate txDate,
            long amountPaise,
            Direction direction
    ) {
    }
}
