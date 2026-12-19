package com.paisasync.api.restore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import com.paisasync.api.restore.dto.CsvImportPreviewRequest;
import com.paisasync.api.restore.dto.CsvImportPreviewRequest.ColumnMappingDto;
import com.paisasync.api.restore.dto.CsvImportPreviewResponse;
import com.paisasync.api.restore.dto.CsvImportProfile;
import com.paisasync.api.restore.dto.CsvRowStatus;
import com.paisasync.api.transaction.LegacyTransactionType;
import com.paisasync.api.transaction.TransactionClassification;
import com.paisasync.api.transaction.TransactionEntity;
import com.paisasync.api.transaction.TransactionRepository;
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

class CsvImportPreviewServiceTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID ACCOUNT_A = UUID.fromString("30000000-0000-0000-0000-000000000001");
    private static final UUID ACCOUNT_B = UUID.fromString("30000000-0000-0000-0000-000000000002");
    private static final UUID FOOD_CAT_ID = UUID.fromString("10000000-0000-0000-0000-000000000004");

    private CurrentUserProvider userProvider;
    private AccountRepository accountRepository;
    private CategoryRepository categoryRepository;
    private TransactionRepository transactionRepository;
    private ImportBatchRepository importBatchRepository;
    private ImportedRowFingerprintRepository fingerprintRepository;
    private WorkspaceFingerprintService workspaceFingerprintService;
    private ImportPreviewTokenService tokenService;
    private CsvImportPreviewService service;

    @BeforeEach
    void setUp() {
        userProvider = mock(CurrentUserProvider.class);
        accountRepository = mock(AccountRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        transactionRepository = mock(TransactionRepository.class);
        importBatchRepository = mock(ImportBatchRepository.class);
        fingerprintRepository = mock(ImportedRowFingerprintRepository.class);
        workspaceFingerprintService = mock(WorkspaceFingerprintService.class);
        tokenService = new ImportPreviewTokenService(
                "unit-test-only-hmac-secret-at-least-32-bytes",
                Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC)
        );
        service = new CsvImportPreviewService(
                userProvider,
                accountRepository,
                categoryRepository,
                transactionRepository,
                importBatchRepository,
                fingerprintRepository,
                workspaceFingerprintService,
                tokenService,
                new CsvStatementParser(),
                new NarrationCleaner(),
                new CategorySuggestionEngine()
        );

        when(userProvider.getCurrentUserId()).thenReturn(USER_ID);
        when(workspaceFingerprintService.computeFingerprint(USER_ID)).thenReturn("ws-fp-123");
        when(categoryRepository.findVisibleCategories(USER_ID, null, false)).thenReturn(List.of(
                new CategoryEntity(FOOD_CAT_ID, null, "food_dining", "Food & Dining", "food & dining",
                        CategoryType.expense, true, false, "utensils", "bg-accent/10 text-accent")
        ));
    }

    @Test
    void rejectsUnknownOrUnownedTargetAccount() {
        when(accountRepository.findByIdAndUserId(ACCOUNT_A, USER_ID)).thenReturn(Optional.empty());

        DomainException ex = assertThrows(DomainException.class, () ->
                service.previewCsvImport(csvFile("Date,Narration,Debit,Credit\n19/12/2026,Swiggy,150,\n"),
                        genericRequest(ACCOUNT_A)));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
        verifyNoInteractions(importBatchRepository, transactionRepository);
    }

    @Test
    void handlesTwoIdenticalRowsSummaryRowsAndIssuesStatelessToken() {
        stubOwnedAccount(ACCOUNT_A);
        when(importBatchRepository.existsByUserIdAndImportTypeAndTargetAccountIdAndFileSha256AndStatusAndCreatedCountGreaterThan(
                eq(USER_ID), eq("CSV_IMPORT"), eq(ACCOUNT_A), any(), eq("COMMITTED"), eq(0)))
                .thenReturn(false);
        when(fingerprintRepository.findExistingFingerprints(eq(USER_ID), any())).thenReturn(List.of());
        when(transactionRepository.findCsvDuplicateCandidates(eq(USER_ID), eq(ACCOUNT_A), any(), any()))
                .thenReturn(List.of());

        String csv = """
                Statement Header
                Date,Narration,Debit,Credit
                ,Opening Balance,,50000
                19/12/2026,UPI/DR/111/SWIGGY/HDFC,150.00,
                19/12/2026,UPI/DR/111/SWIGGY/HDFC,150.00,
                """;
        CsvImportPreviewResponse res = service.previewCsvImport(csvFile(csv), genericRequest(ACCOUNT_A));

        assertEquals(2, res.summary().totalDataRows());
        assertEquals(2, res.summary().ignoredSummaryRows());
        assertEquals(2, res.summary().readyCount());
        assertTrue(res.summary().canCommitDirectly());
        assertEquals(CsvRowStatus.READY, res.rows().get(0).status());
        assertEquals(CsvRowStatus.READY, res.rows().get(1).status());
        assertEquals("Swiggy", res.rows().get(0).suggestedMerchant());
        assertEquals(FOOD_CAT_ID, res.rows().get(0).suggestedCategoryId());

        ImportPreviewTokenService.VerifiedToken verified = tokenService.verify(
                res.previewToken(), USER_ID, "CSV_IMPORT", res.fileSha256());
        assertEquals("ws-fp-123", verified.workspaceFingerprint());
    }

    @Test
    void distinguishesSameFileSameAccountVsDifferentAccountAndCrossFileDuplicates() {
        stubOwnedAccount(ACCOUNT_A);
        stubOwnedAccount(ACCOUNT_B);

        String csv = "Date,Narration,Debit,Credit\n19/12/2026,Swiggy Order,150.00,\n";
        MockMultipartFile file = csvFile(csv);

        // Same file + same account with created_count > 0 -> ALREADY_IMPORTED
        when(importBatchRepository.existsByUserIdAndImportTypeAndTargetAccountIdAndFileSha256AndStatusAndCreatedCountGreaterThan(
                eq(USER_ID), eq("CSV_IMPORT"), eq(ACCOUNT_A), any(), eq("COMMITTED"), eq(0)))
                .thenReturn(true);
        CsvImportPreviewResponse sameAcc = service.previewCsvImport(file, genericRequest(ACCOUNT_A));
        assertTrue(sameAcc.fileAlreadyImported());
        assertEquals(1, sameAcc.summary().alreadyImportedCount());
        assertEquals(CsvRowStatus.ALREADY_IMPORTED, sameAcc.rows().get(0).status());

        // Same file + different account -> READY
        when(importBatchRepository.existsByUserIdAndImportTypeAndTargetAccountIdAndFileSha256AndStatusAndCreatedCountGreaterThan(
                eq(USER_ID), eq("CSV_IMPORT"), eq(ACCOUNT_B), any(), eq("COMMITTED"), eq(0)))
                .thenReturn(false);
        CsvImportPreviewResponse diffAcc = service.previewCsvImport(file, genericRequest(ACCOUNT_B));
        assertFalse(diffAcc.fileAlreadyImported());
        assertEquals(1, diffAcc.summary().readyCount());
        assertEquals(CsvRowStatus.READY, diffAcc.rows().get(0).status());

        // Different file matching existing transaction -> POSSIBLE_DUPLICATE
        when(importBatchRepository.existsByUserIdAndImportTypeAndTargetAccountIdAndFileSha256AndStatusAndCreatedCountGreaterThan(
                eq(USER_ID), eq("CSV_IMPORT"), eq(ACCOUNT_A), any(), eq("COMMITTED"), eq(0)))
                .thenReturn(false);
        TransactionEntity existingTx = new TransactionEntity(
                UUID.randomUUID(), USER_ID, TransactionClassification.EXPENSE, LegacyTransactionType.debit,
                15000L, "Swiggy", LocalDate.of(2026, 12, 19), FOOD_CAT_ID, ACCOUNT_A, null, null, "Swiggy"
        );
        when(transactionRepository.findCsvDuplicateCandidates(eq(USER_ID), eq(ACCOUNT_A), any(), any()))
                .thenReturn(List.of(existingTx));

        CsvImportPreviewResponse crossFile = service.previewCsvImport(file, genericRequest(ACCOUNT_A));
        assertEquals(1, crossFile.summary().possibleDuplicateCount());
        assertFalse(crossFile.summary().canCommitDirectly());
        assertEquals(CsvRowStatus.POSSIBLE_DUPLICATE, crossFile.rows().get(0).status());
        assertNotNull(crossFile.rows().get(0).possibleDuplicateTx());
    }

    private void stubOwnedAccount(UUID accountId) {
        when(accountRepository.findByIdAndUserId(accountId, USER_ID))
                .thenReturn(Optional.of(new AccountEntity(accountId, USER_ID, "HDFC", "hdfc", AccountType.bank, 0L)));
    }

    private static CsvImportPreviewRequest genericRequest(UUID accountId) {
        return new CsvImportPreviewRequest(
                accountId,
                CsvImportProfile.GENERIC,
                new ColumnMappingDto(",", "Date", null, "Narration",
                        AmountMode.SPLIT_DEBIT_CREDIT, "Debit", "Credit", null, null)
        );
    }

    private static MockMultipartFile csvFile(String content) {
        return new MockMultipartFile("file", "statement.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }
}
