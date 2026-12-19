package com.paisasync.api.restore;

import com.paisasync.api.restore.dto.JsonRestoreCommitRequest;
import com.paisasync.api.restore.dto.JsonRestoreCommitResponse;
import com.paisasync.api.restore.dto.JsonRestorePreviewResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** REST controller for dry-run JSON backup preview and atomic restore commit. */
@RestController
@RequestMapping("/api/v1/import")
public class ImportController {

    private final JsonRestoreService jsonRestoreService;

    public ImportController(JsonRestoreService jsonRestoreService) {
        this.jsonRestoreService = jsonRestoreService;
    }

    @PostMapping(value = "/json/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JsonRestorePreviewResponse previewJsonRestore(@RequestPart("file") MultipartFile file) {
        return jsonRestoreService.previewJsonRestore(file);
    }

    @PostMapping(value = "/json/commit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JsonRestoreCommitResponse commitJsonRestore(
            @RequestPart("file") MultipartFile file,
            @Valid @RequestPart("request") JsonRestoreCommitRequest request
    ) {
        return jsonRestoreService.commitJsonRestore(file, request);
    }
}
