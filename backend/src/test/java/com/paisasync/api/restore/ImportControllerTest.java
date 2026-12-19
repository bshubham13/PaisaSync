package com.paisasync.api.restore;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paisasync.api.common.exception.DomainException;
import com.paisasync.api.common.exception.GlobalExceptionHandler;
import com.paisasync.api.restore.dto.JsonRestoreCommitResponse;
import com.paisasync.api.restore.dto.JsonRestoreCommitResponse.EntityCounts;
import com.paisasync.api.restore.dto.JsonRestorePreviewResponse;
import com.paisasync.api.restore.dto.JsonRestorePreviewResponse.PreviewSummary;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ImportController.class)
@Import(GlobalExceptionHandler.class)
class ImportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JsonRestoreService jsonRestoreService;

    @MockitoBean
    private CsvImportPreviewService csvImportPreviewService;

    @MockitoBean
    private CsvImportCommitService csvImportCommitService;

    @Test
    void previewAndCommitReturnExpectedContractsAnd409OnStaleWorkspace() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "backup.json", MediaType.APPLICATION_JSON_VALUE,
                "{\"schemaVersion\":1}".getBytes(StandardCharsets.UTF_8));

        JsonRestorePreviewResponse preview = new JsonRestorePreviewResponse(
                "tok.sig", Instant.parse("2026-12-19T12:15:00Z"), "sha", "fp",
                new PreviewSummary(1, 1, 1, 0, 0, 0, true),
                List.of(), List.of(), List.of(), List.of());
        when(jsonRestoreService.previewJsonRestore(any())).thenReturn(preview);

        mockMvc.perform(multipart("/api/v1/import/json/preview").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previewToken").value("tok.sig"))
                .andExpect(jsonPath("$.summary.canCommitDirectly").value(true));

        UUID batchId = UUID.randomUUID();
        JsonRestoreCommitResponse commitResp = new JsonRestoreCommitResponse(
                batchId, "sha", false,
                new EntityCounts(0, 1, 0, 0),
                new EntityCounts(0, 0, 0, 0),
                new EntityCounts(0, 0, 0, 0));
        when(jsonRestoreService.commitJsonRestore(any(), any())).thenReturn(commitResp);

        MockMultipartFile reqPart = new MockMultipartFile(
                "request", "", MediaType.APPLICATION_JSON_VALUE,
                "{\"previewToken\":\"tok.sig\",\"conflictResolutions\":[]}".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/import/json/commit").file(file).file(reqPart))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batchId").value(batchId.toString()))
                .andExpect(jsonPath("$.created.accounts").value(1));

        when(jsonRestoreService.commitJsonRestore(any(), any()))
                .thenThrow(new DomainException(
                        HttpStatus.CONFLICT, "workspace-changed-since-preview", "Stale workspace"));

        mockMvc.perform(multipart("/api/v1/import/json/commit").file(file).file(reqPart))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("workspace-changed-since-preview"));
    }
}
