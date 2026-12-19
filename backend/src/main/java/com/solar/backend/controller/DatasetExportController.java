package com.solar.backend.controller;

import com.solar.backend.service.DatasetExportService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/inspections/feedback")
public class DatasetExportController {

    private final DatasetExportService exportService;

    public DatasetExportController(DatasetExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping("/dataset")
    public ResponseEntity<StreamingResponseBody> dataset() {
        StreamingResponseBody body = out -> exportService.writeZip(out);
        return ResponseEntity.ok()
                .header("Content-Type", "application/zip")
                .header("Content-Disposition", "attachment; filename=axela-yolo-dataset.zip")
                .body(body);
    }
}
