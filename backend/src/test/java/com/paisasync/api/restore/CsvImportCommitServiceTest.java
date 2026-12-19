package com.paisasync.api.restore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paisasync.api.account.AccountEntity;
import com.paisasync.api.account.AccountRepository;
import com.paisasync.api.account.AccountType;
import com.paisasync.api.category.CategoryEntity;
import com.paisasync.api.category.CategoryRepository;
import com.paisasync.api.category.CategoryType;
import com.paisasync.api.common.config.CurrentUserProvider;
import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.csv.CategorySuggestionEngine;
import com.paisasync.api.csv.CsvColumnMapping.AmountMode;
import com.paisasync.api.csv.CsvStatementParser;
import com.paisasync.api.csv.NarrationCleaner;
import com.paisasync.api.restore.dto.CsvImportCommitRequest;
import com.paisasync.api.restore.dto.CsvImportCommitRequest.CsvRowOverride;
import com.paisasync.api.restore.dto.CsvImportPreviewRequest.ColumnMappingDto;
import com.paisasync.api.restore.dto.CsvImportProfile;
import com.paisasync.api.restore.dto.CsvRowAction;
import com.paisasync.api.transaction.LegacyTransactionType;
import com.paisasync.api.transaction.TransactionClassification;
import com.paisasync.api.transaction.TransactionEntity;
import com.paisasync.api.transaction.TransactionRepository;
import com.paisasync.api.user.UserEntity;
import com.paisasync.api.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

class CsvImportCommitServiceTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ACCOUNT_A = UUID.fromString("30000000-0000-0000-0000-000000000001");
    private static final UUID FOOD_CAT_ID = UUID.fromString("10000000-0000-0000-0000-000000000004");
    private static final UUID ARCHIVED_CAT_ID = UUID.fromString("10000000-0000-0000-0000-000000000099");

    private CurrentUserProvider userProvider;
    private UserRepository userRepository;
    private AccountRepository accountRepository;
    private CategoryRepository categoryRepository;
    private TransactionRepository transactionRepository;
    private ImportBatchRepository importBatchRepository;
    private ImportedRowFingerprintRepository fingerprintRepository;
    private ImportPreviewTokenRepository previewTokenRepository;
    private WorkspaceFingerprintService workspaceFingerprintService;
    private ImportPreviewTokenService tokenService;
    private ImportTokenReplayLookup tokenReplayLookup;
    private CsvImportCommitService service;

    @BeforeEach
    void setUp() {
        userProvider = mock(CurrentUserProvider.class);
        userRepository = mock(UserRepository.class);
        accountRepository = mock(AccountRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        transactionRepository = mock(TransactionRepository.class);
        importBatchRepository = mock(ImportBatchRepository.class);
        fingerprintRepository = mock(ImportedRowFingerprintRepository.class);
        previewTokenRepository = mock(ImportPreviewTokenRepository.class);
        workspaceFingerprintService = mock(WorkspaceFingerprintService.class);
        tokenService = new ImportPreviewTokenService(
                "unit-test-only-hmac-secret-at-least-32-bytes",
                Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC)
        );
        tokenReplayLookup = mock(ImportTokenReplayLookup.class);
        PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);
        when(txManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        service = new CsvImportCommitService(
                userProvider,
                userRepository,
                accountRepository,
                categoryRepository,
                transactionRepository,
                importBatchRepository,
                fingerprintRepository,
                previewTokenRepository,
                workspaceFingerprintService,
                tokenService,
                tokenReplayLookup,
                new CsvStatementParser(),
                new NarrationCleaner(),
                new CategorySuggestionEngine(),
                new ObjectMapper(),
                txManager
        );

        when(userProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(new UserEntity(USER_ID, "dev@paisasync.local", "Dev")));
        when(accountRepository.findByIdAndUserId(ACCOUNT_A, USER_ID))
                .thenReturn(Optional.of(new AccountEntity(ACCOUNT_A, USER_ID, "HDFC", "hdfc", AccountType.bank, 0L)));
        when(accountRepository.findAllByUserIdOrderByCreatedAtAscIdAsc(USER_ID))
                .thenReturn(List.of(new AccountEntity(ACCOUNT_A, USER_ID, "HDFC", "hdfc", AccountType.bank, 0L)));
        when(categoryRepository.findVisibleCategories(USER_ID, null, false)).thenReturn(List.of(
                new CategoryEntity(FOOD_CAT_ID, null, "food_dining", "Food & Dining", "food & dining",
                        CategoryType.expense, true, false, "utensils", "bg-accent/10 text-accent")
        ));
        when(workspaceFingerprintService.computeFingerprint(USER_ID)).thenReturn("ws-fp-1");
        when(tokenReplayLookup.findCommittedCsvResponse(any(), eq(USER_ID), any())).thenReturn(Optional.empty());
    }

    @Test
    void rejectsExpiredTokenDifferentFileAndStaleWorkspace() {
        String csv = "Date,Narration,Debit,Credit\n19/12/2026,Swiggy,150,\n";
        MockMultipartFile file = csvFile(csv);
        String sha = new CsvStatementParser().parse(csv.getBytes(StandardCharsets.UTF_8),
                new com.paisasync.api.csv.CsvColumnMapping(',', "Date", null, "Narration",
                        AmountMode.SPLIT_DEBIT_CREDIT, "Debit", "Credit", null, null)).fileSha256();

        // Different file
        String tokenForFileA = tokenService.issue(USER_ID, "CSV_IMPORT", sha, "ws-fp-1").token();
        MockMultipartFile fileB = csvFile("Date,Narration,Debit,Credit\n19/12/2026,Zomato,200,\n");
        DomainException mismatch = assertThrows(DomainException.class, () ->
                service.commitCsvImport(fileB, commitReq(tokenForFileA, List.of())));
        assertEquals(HttpStatus.BAD_REQUEST, mismatch.getStatus());

        // Expired token -> 410
        ImportPreviewTokenService expiredService = new ImportPreviewTokenService(
                "unit-test-only-hmac-secret-at-least-32-bytes",
                Clock.fixed(Instant.parse("2026-12-20T01:00:00Z"), ZoneOffset.UTC));
        String oldToken = tokenService.issue(USER_ID, "CSV_IMPORT", sha, "ws-fp-1").token();
        assertThrows(DomainException.class, () ->
                expiredService.verify(oldToken, USER_ID, "CSV_IMPORT", sha));

        // Stale workspace -> 409
        when(workspaceFingerprintService.computeFingerprint(USER_ID)).thenReturn("ws-fp-CHANGED");
        DomainException stale = assertThrows(DomainException.class, () ->
                service.commitCsvImport(file, commitReq(tokenForFileA, List.of())));
        assertEquals(HttpStatus.CONFLICT, stale.getStatus());
    }

    @Test
    void rejectsInvalidRowWithoutSkipForcedAlreadyImportedAndBadOverrides() {
        String csv = "Date,Narration,Debit,Credit\n19/12/2026,Swiggy,150,\n";
        MockMultipartFile file = csvFile(csv);
        String sha = new CsvStatementParser().parse(csv.getBytes(StandardCharsets.UTF_8),
                new com.paisasync.api.csv.CsvColumnMapping(',', "Date", null, "Narration",
                        AmountMode.SPLIT_DEBIT_CREDIT, "Debit", "Credit", null, null)).fileSha256();
        String token = tokenService.issue(USER_ID, "CSV_IMPORT", sha, "ws-fp-1").token();

        // Forced ALREADY_IMPORTED
        when(importBatchRepository.existsByUserIdAndImportTypeAndTargetAccountIdAndFileSha256AndStatusAndCreatedCountGreaterThan(
                USER_ID, "CSV_IMPORT", ACCOUNT_A, sha, "COMMITTED", 0)).thenReturn(true);
        DomainException forcedAlready = assertThrows(DomainException.class, () ->
                service.commitCsvImport(file, commitReq(token, List.of(
                        new CsvRowOverride(2, CsvRowAction.IMPORT, null, null, null, null, null)))));
        assertEquals("already-imported-row", forcedAlready.getCode());

        // Reset fileAlreadyImported, test POSSIBLE_DUPLICATE with IMPORT (instead of IMPORT_ANYWAY)
        when(importBatchRepository.existsByUserIdAndImportTypeAndTargetAccountIdAndFileSha256AndStatusAndCreatedCountGreaterThan(
                USER_ID, "CSV_IMPORT", ACCOUNT_A, sha, "COMMITTED", 0)).thenReturn(false);
        when(transactionRepository.findCsvDuplicateCandidates(eq(USER_ID), eq(ACCOUNT_A), any(), any()))
                .thenReturn(List.of(new TransactionEntity(
                        UUID.randomUUID(), USER_ID, TransactionClassification.EXPENSE, LegacyTransactionType.debit,
                        15000L, "Swiggy", LocalDate.of(2026, 12, 19), FOOD_CAT_ID, ACCOUNT_A, null, null, "Swiggy")));
        DomainException dupImport = assertThrows(DomainException.class, () ->
                service.commitCsvImport(file, commitReq(token, List.of(
                        new CsvRowOverride(2, CsvRowAction.IMPORT, null, null, null, null, null)))));
        assertEquals("possible-duplicate-requires-explicit-action", dupImport.getCode());

        // Reset duplicates, test LOAN_RECEIVED on DEBIT and archived/unknown category
        when(transactionRepository.findCsvDuplicateCandidates(eq(USER_ID), eq(ACCOUNT_A), any(), any()))
                .thenReturn(List.of());
        DomainException loanOnDebit = assertThrows(DomainException.class, () ->
                service.commitCsvImport(file, commitReq(token, List.of(
                        new CsvRowOverride(2, CsvRowAction.IMPORT, TransactionClassification.LOAN_RECEIVED,
                                null, null, null, null)))));
        assertEquals("invalid-loan-direction", loanOnDebit.getCode());

        DomainException badCategory = assertThrows(DomainException.class, () ->
                service.commitCsvImport(file, commitReq(token, List.of(
                        new CsvRowOverride(2, CsvRowAction.IMPORT, TransactionClassification.EXPENSE,
                                ARCHIVED_CAT_ID, null, null, null)))));
        assertEquals("invalid-category", badCategory.getCode());
    }

    private static CsvImportCommitRequest commitReq(String token, List<CsvRowOverride> overrides) {
        return new CsvImportCommitRequest(
                token,
                ACCOUNT_A,
                CsvImportProfile.GENERIC,
                new ColumnMappingDto(",", "Date", null, "Narration",
                        AmountMode.SPLIT_DEBIT_CREDIT, "Debit", "Credit", null, null),
                overrides
        );
    }

    private static MockMultipartFile csvFile(String content) {
        return new MockMultipartFile("file", "statement.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }
}
