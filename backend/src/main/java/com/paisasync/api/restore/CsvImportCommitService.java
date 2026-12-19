package com.paisasync.api.restore;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.paisasync.api.account.AccountEntity;
import com.paisasync.api.account.AccountRepository;
import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.category.CategoryType;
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
import com.paisasync.api.restore.ImportPreviewTokenService.VerifiedToken;
import com.paisasync.api.restore.dto.CsvImportCommitRequest;
import com.paisasync.api.restore.dto.CsvImportCommitRequest.CsvRowOverride;
import com.paisasync.api.restore.dto.CsvImportCommitResponse;
import com.paisasync.api.restore.dto.CsvImportCommitResponse.ClassificationBreakdown;
import com.paisasync.api.restore.dto.CsvImportProfile;
import com.paisasync.api.restore.dto.CsvRowAction;
import com.paisasync.api.restore.dto.CsvRowStatus;
import com.paisasync.api.transaction.LegacyTransactionType;
import com.paisasync.api.transaction.TransactionClassification;
import com.paisasync.api.transaction.TransactionEntity;
import com.paisasync.api.transaction.TransactionRepository;
import com.paisasync.api.user.UserRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/** Executes atomic, user-locked, idempotent CSV statement commits verified against preview tokens. */
@Service
public class CsvImportCommitService {

    private static final String IMPORT_TYPE_CSV = "CSV_IMPORT";

    private final CurrentUserProvider currentUserProvider;
    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final ImportBatchRepository importBatchRepository;
    private final ImportedRowFingerprintRepository fingerprintRepository;
    private final ImportPreviewTokenRepository previewTokenRepository;
    private final WorkspaceFingerprintService workspaceFingerprintService;
    private final ImportPreviewTokenService tokenService;
    private final ImportTokenReplayLookup tokenReplayLookup;
    private final CsvStatementParser csvStatementParser;
    private final NarrationCleaner narrationCleaner;
    private final CategorySuggestionEngine categorySuggestionEngine;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate serializableTxTemplate;

    public CsvImportCommitService(
            CurrentUserProvider currentUserProvider,
            UserRepository userRepository,
            AccountRepository accountRepository,
            CategoryRepository categoryRepository,
            TransactionRepository transactionRepository,
            ImportBatchRepository importBatchRepository,
            ImportedRowFingerprintRepository fingerprintRepository,
            ImportPreviewTokenRepository previewTokenRepository,
            WorkspaceFingerprintService workspaceFingerprintService,
            ImportPreviewTokenService tokenService,
            ImportTokenReplayLookup tokenReplayLookup,
            CsvStatementParser csvStatementParser,
            NarrationCleaner narrationCleaner,
            CategorySuggestionEngine categorySuggestionEngine,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager
    ) {
        this.currentUserProvider = currentUserProvider;
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
        this.importBatchRepository = importBatchRepository;
        this.fingerprintRepository = fingerprintRepository;
        this.previewTokenRepository = previewTokenRepository;
        this.workspaceFingerprintService = workspaceFingerprintService;
        this.tokenService = tokenService;
        this.tokenReplayLookup = tokenReplayLookup;
        this.csvStatementParser = csvStatementParser;
        this.narrationCleaner = narrationCleaner;
        this.categorySuggestionEngine = categorySuggestionEngine;
        this.objectMapper = objectMapper;
        this.serializableTxTemplate = new TransactionTemplate(transactionManager);
        this.serializableTxTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
    }

    public CsvImportCommitResponse commitCsvImport(MultipartFile file, CsvImportCommitRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        if (request == null || request.targetAccountId() == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "missing-target-account", "targetAccountId is required");
        }

        CsvImportProfile profile = request.profile() != null ? request.profile() : CsvImportProfile.GENERIC;
        CsvColumnMapping mapping = CsvImportPreviewService.toColumnMapping(profile, request.columnMapping());
        byte[] rawBytes = CsvImportPreviewService.readFileBytes(file);
        ParsedCsvStatement parsed = csvStatementParser.parse(rawBytes, mapping);

        VerifiedToken verified = tokenService.verify(
                request.previewToken(), userId, IMPORT_TYPE_CSV, parsed.fileSha256());

        Optional<CsvImportCommitResponse> existing = tokenReplayLookup.findCommittedCsvResponse(
                verified.tokenId(), userId, parsed.fileSha256());
        if (existing.isPresent()) {
            return existing.get();
        }

        try {
            return serializableTxTemplate.execute(status ->
                    executeCommitInTx(userId, request, parsed, verified));
        } catch (DataIntegrityViolationException ex) {
            Optional<CsvImportCommitResponse> concurrentReplay = tokenReplayLookup.findCommittedCsvResponse(
                    verified.tokenId(), userId, parsed.fileSha256());
            if (concurrentReplay.isPresent()) {
                return concurrentReplay.get();
            }
            throw ex;
        }
    }

    private CsvImportCommitResponse executeCommitInTx(
            UUID userId,
            CsvImportCommitRequest request,
            ParsedCsvStatement parsed,
            VerifiedToken verified
    ) {
        userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "user-not-found", "User not found"));

        Optional<CsvImportCommitResponse> replay = tokenReplayLookup.findCommittedCsvResponse(
                verified.tokenId(), userId, parsed.fileSha256());
        if (replay.isPresent()) {
            return replay.get();
        }

        String actualFingerprint = workspaceFingerprintService.computeFingerprint(userId);
        if (!actualFingerprint.equals(verified.workspaceFingerprint())) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "workspace-changed-since-preview",
                    "Workspace data changed since preview; please run preview again"
            );
        }

        UUID targetAccountId = request.targetAccountId();
        accountRepository.findByIdAndUserId(targetAccountId, userId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND, "account-not-found", "Target account not found"));

        Map<Integer, CsvRowOverride> overrideByRow = indexOverrides(request.rowOverrides(), parsed.rows());

        // Compute file-scoped row fingerprints and date bounds
        Map<Integer, String> rowFingerprints = new HashMap<>();
        Map<RowOccurrenceKey, Integer> occurrenceCounters = new HashMap<>();
        LocalDate minDate = null;
        LocalDate maxDate = null;

        for (ParsedCsvRow row : parsed.rows()) {
            if (!row.isValid()) {
                continue;
            }
            String normNarration = CsvImportPreviewService.normalizeRawNarration(row.rawNarration());
            RowOccurrenceKey occKey = new RowOccurrenceKey(
                    row.txDate(), row.direction(), row.amountPaise(), normNarration);
            int occurrenceIndex = occurrenceCounters.merge(occKey, 1, Integer::sum);
            String fp = CsvImportPreviewService.computeRowFingerprint(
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

        boolean fileAlreadyImported = importBatchRepository
                .existsByUserIdAndImportTypeAndTargetAccountIdAndFileSha256AndStatusAndCreatedCountGreaterThan(
                        userId, IMPORT_TYPE_CSV, targetAccountId, parsed.fileSha256(), "COMMITTED", 0);

        Set<String> existingFingerprints = rowFingerprints.isEmpty()
                ? Set.of()
                : new HashSet<>(fingerprintRepository.findExistingFingerprints(userId, rowFingerprints.values()));

        Set<DuplicateLookupKey> existingDuplicates = new HashSet<>();
        if (minDate != null) {
            List<TransactionEntity> candidates = transactionRepository.findCsvDuplicateCandidates(
                    userId, targetAccountId, minDate, maxDate);
            for (TransactionEntity tx : candidates) {
                Direction txDir = CsvImportPreviewService.resolveDirectionForAccount(tx, targetAccountId);
                if (txDir != null) {
                    existingDuplicates.add(new DuplicateLookupKey(tx.getTxDate(), tx.getAmountPaise(), txDir));
                }
            }
        }

        Map<UUID, CategoryEntity> activeCategoriesById = new HashMap<>();
        List<CategoryEntity> activeCategories = categoryRepository.findVisibleCategories(userId, null, false);
        for (CategoryEntity cat : activeCategories) {
            activeCategoriesById.put(cat.getId(), cat);
        }

        Map<UUID, AccountEntity> ownedAccountsById = new HashMap<>();
        for (AccountEntity acc : accountRepository.findAllByUserIdOrderByCreatedAtAscIdAsc(userId)) {
            ownedAccountsById.put(acc.getId(), acc);
        }

        UUID batchId = UUID.randomUUID();
        List<TransactionEntity> transactionsToCreate = new ArrayList<>();
        List<ImportedRowFingerprintEntity> fingerprintsToCreate = new ArrayList<>();
        int skippedCount = 0;
        int expenseCount = 0;
        int incomeCount = 0;
        int transferCount = 0;
        int loanReceivedCount = 0;

        for (ParsedCsvRow row : parsed.rows()) {
            CsvRowOverride override = overrideByRow.get(row.rowNumber());
            CsvRowAction requestedAction = override != null ? override.action() : null;

            if (!row.isValid()) {
                if (requestedAction != CsvRowAction.SKIP) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-csv-row",
                            "Invalid CSV row " + row.rowNumber() + " must be explicitly skipped");
                }
                skippedCount++;
                continue;
            }

            String fp = rowFingerprints.get(row.rowNumber());
            boolean isAlreadyImported = fileAlreadyImported || (fp != null && existingFingerprints.contains(fp));
            boolean isPossibleDuplicate = !isAlreadyImported && existingDuplicates.contains(
                    new DuplicateLookupKey(row.txDate(), row.amountPaise(), row.direction()));

            CsvRowStatus status = isAlreadyImported
                    ? CsvRowStatus.ALREADY_IMPORTED
                    : (isPossibleDuplicate ? CsvRowStatus.POSSIBLE_DUPLICATE : CsvRowStatus.READY);

            boolean shouldImport = resolveShouldImport(row.rowNumber(), status, requestedAction);
            if (!shouldImport) {
                skippedCount++;
                continue;
            }

            CleanedNarration cleaned = narrationCleaner.clean(row.rawNarration());
            String merchant = resolveMerchant(override, cleaned.merchant(), row.rowNumber());
            String description = resolveDescription(override, cleaned.description(), row.rowNumber());

            Suggestion suggestion = categorySuggestionEngine.suggest(
                    row.direction(), cleaned.merchant(), cleaned.description());
            TransactionClassification classification = override != null && override.classification() != null
                    ? override.classification()
                    : suggestion.classification();

            TransactionEntity tx = buildTransaction(
                    userId,
                    targetAccountId,
                    row,
                    classification,
                    override,
                    suggestion,
                    activeCategories,
                    activeCategoriesById,
                    ownedAccountsById,
                    merchant,
                    description
            );
            transactionsToCreate.add(tx);
            fingerprintsToCreate.add(new ImportedRowFingerprintEntity(
                    UUID.randomUUID(), batchId, userId, fp, tx.getId()));

            switch (classification) {
                case EXPENSE -> expenseCount++;
                case INCOME -> incomeCount++;
                case TRANSFER -> transferCount++;
                case LOAN_RECEIVED -> loanReceivedCount++;
            }
        }

        int createdCount = transactionsToCreate.size();
        ImportBatchEntity batch = new ImportBatchEntity(
                batchId,
                userId,
                IMPORT_TYPE_CSV,
                targetAccountId,
                parsed.fileSha256(),
                actualFingerprint,
                "COMMITTED",
                createdCount,
                skippedCount,
                0
        );
        importBatchRepository.save(batch);

        if (!transactionsToCreate.isEmpty()) {
            transactionRepository.saveAll(transactionsToCreate);
            fingerprintRepository.saveAll(fingerprintsToCreate);
        }

        CsvImportCommitResponse response = new CsvImportCommitResponse(
                batchId,
                parsed.fileSha256(),
                targetAccountId,
                false,
                createdCount,
                skippedCount,
                new ClassificationBreakdown(expenseCount, incomeCount, transferCount, loanReceivedCount)
        );
        String responseJson = serializeResponse(response);

        previewTokenRepository.save(new ImportPreviewTokenEntity(
                verified.tokenId(),
                userId,
                IMPORT_TYPE_CSV,
                parsed.fileSha256(),
                verified.workspaceFingerprint(),
                batchId,
                responseJson,
                verified.expiresAt()
        ));

        return response;
    }

    private static Map<Integer, CsvRowOverride> indexOverrides(
            List<CsvRowOverride> overrides,
            List<ParsedCsvRow> parsedRows
    ) {
        Map<Integer, CsvRowOverride> map = new HashMap<>();
        if (overrides == null || overrides.isEmpty()) {
            return map;
        }
        Set<Integer> validRowNumbers = new HashSet<>();
        for (ParsedCsvRow r : parsedRows) {
            validRowNumbers.add(r.rowNumber());
        }
        for (CsvRowOverride ov : overrides) {
            if (ov == null || ov.rowNumber() == null) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-row-override", "rowNumber is required");
            }
            if (!validRowNumbers.contains(ov.rowNumber())) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "unknown-row-number",
                        "Override references unknown rowNumber: " + ov.rowNumber());
            }
            if (map.put(ov.rowNumber(), ov) != null) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "duplicate-row-override",
                        "Duplicate override for rowNumber: " + ov.rowNumber());
            }
        }
        return map;
    }

    private static boolean resolveShouldImport(int rowNumber, CsvRowStatus status, CsvRowAction action) {
        return switch (status) {
            case READY -> action == null || action == CsvRowAction.IMPORT || action == CsvRowAction.IMPORT_ANYWAY;
            case POSSIBLE_DUPLICATE -> {
                if (action == null || action == CsvRowAction.SKIP) {
                    yield false;
                }
                if (action == CsvRowAction.IMPORT_ANYWAY) {
                    yield true;
                }
                throw new DomainException(HttpStatus.BAD_REQUEST, "possible-duplicate-requires-explicit-action",
                        "Row " + rowNumber + " is a possible duplicate; choose IMPORT_ANYWAY or SKIP");
            }
            case ALREADY_IMPORTED -> {
                if (action == CsvRowAction.IMPORT || action == CsvRowAction.IMPORT_ANYWAY) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "already-imported-row",
                            "Row " + rowNumber + " was already imported and cannot be forced");
                }
                yield false;
            }
            case INVALID -> throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-csv-row",
                    "Invalid CSV row " + rowNumber + " cannot be imported");
        };
    }

    private static String resolveMerchant(CsvRowOverride override, String defaultMerchant, int rowNumber) {
        String candidate = override != null && override.merchant() != null
                ? override.merchant().trim()
                : defaultMerchant;
        if (candidate.isEmpty()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-merchant",
                    "Merchant must not be blank on row " + rowNumber);
        }
        if (candidate.length() > NarrationCleaner.MAX_MERCHANT_LENGTH) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-merchant",
                    "Merchant exceeds 120 characters on row " + rowNumber);
        }
        return candidate;
    }

    private static String resolveDescription(CsvRowOverride override, String defaultDescription, int rowNumber) {
        String candidate = override != null && override.description() != null
                ? override.description().trim()
                : defaultDescription;
        if (candidate != null && candidate.length() > NarrationCleaner.MAX_DESCRIPTION_LENGTH) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-description",
                    "Description exceeds 240 characters on row " + rowNumber);
        }
        return candidate;
    }

    private TransactionEntity buildTransaction(
            UUID userId,
            UUID targetAccountId,
            ParsedCsvRow row,
            TransactionClassification classification,
            CsvRowOverride override,
            Suggestion suggestion,
            List<CategoryEntity> activeCategories,
            Map<UUID, CategoryEntity> activeCategoriesById,
            Map<UUID, AccountEntity> ownedAccountsById,
            String merchant,
            String description
    ) {
        UUID txId = UUID.randomUUID();
        switch (classification) {
            case EXPENSE -> {
                if (row.direction() != Direction.DEBIT) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-classification-direction",
                            "EXPENSE requires a debit row on row " + row.rowNumber());
                }
                UUID catId = resolveValidatedCategoryId(
                        override, suggestion, CategoryType.expense, activeCategories, activeCategoriesById, row.rowNumber());
                return new TransactionEntity(
                        txId, userId, TransactionClassification.EXPENSE, LegacyTransactionType.debit,
                        row.amountPaise(), merchant, row.txDate(), catId, targetAccountId, null, null, description
                );
            }
            case INCOME -> {
                if (row.direction() != Direction.CREDIT) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-classification-direction",
                            "INCOME requires a credit row on row " + row.rowNumber());
                }
                UUID catId = resolveValidatedCategoryId(
                        override, suggestion, CategoryType.income, activeCategories, activeCategoriesById, row.rowNumber());
                return new TransactionEntity(
                        txId, userId, TransactionClassification.INCOME, LegacyTransactionType.credit,
                        row.amountPaise(), merchant, row.txDate(), catId, targetAccountId, null, null, description
                );
            }
            case TRANSFER -> {
                UUID counterpartyId = override != null ? override.counterpartyAccountId() : null;
                if (counterpartyId == null) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "missing-transfer-counterparty",
                            "TRANSFER requires counterpartyAccountId on row " + row.rowNumber());
                }
                if (counterpartyId.equals(targetAccountId)) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "same-transfer-account",
                            "TRANSFER counterpartyAccountId must differ from targetAccountId on row " + row.rowNumber());
                }
                if (!ownedAccountsById.containsKey(counterpartyId)) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-transfer-counterparty",
                            "Counterparty account not found for user on row " + row.rowNumber());
                }
                UUID fromId = row.direction() == Direction.DEBIT ? targetAccountId : counterpartyId;
                UUID toId = row.direction() == Direction.DEBIT ? counterpartyId : targetAccountId;
                return new TransactionEntity(
                        txId, userId, TransactionClassification.TRANSFER, LegacyTransactionType.debit,
                        row.amountPaise(), merchant, row.txDate(), null, null, fromId, toId, description
                );
            }
            case LOAN_RECEIVED -> {
                if (row.direction() != Direction.CREDIT) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-loan-direction",
                            "LOAN_RECEIVED is allowed only for credit rows on row " + row.rowNumber());
                }
                return new TransactionEntity(
                        txId, userId, TransactionClassification.LOAN_RECEIVED, LegacyTransactionType.credit,
                        row.amountPaise(), merchant, row.txDate(), null, targetAccountId, null, null, description
                );
            }
            default -> throw new DomainException(HttpStatus.BAD_REQUEST, "unsupported-classification",
                    "Unsupported classification on row " + row.rowNumber());
        }
    }

    private UUID resolveValidatedCategoryId(
            CsvRowOverride override,
            Suggestion suggestion,
            CategoryType expectedType,
            List<CategoryEntity> activeCategories,
            Map<UUID, CategoryEntity> activeCategoriesById,
            int rowNumber
    ) {
        UUID candidate = override != null && override.categoryId() != null
                ? override.categoryId()
                : categorySuggestionEngine.resolveActiveCategoryId(suggestion, activeCategories);

        if (candidate == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "missing-category",
                    "Category is required on row " + rowNumber);
        }
        CategoryEntity cat = activeCategoriesById.get(candidate);
        if (cat == null || cat.isArchived() || cat.getType() != expectedType) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "invalid-category",
                    "Category is invalid, archived, or mismatched type on row " + rowNumber);
        }
        return candidate;
    }

    private String serializeResponse(CsvImportCommitResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize CSV commit response", ex);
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
