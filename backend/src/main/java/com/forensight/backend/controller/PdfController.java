package com.forensight.backend.controller;

import com.forensight.backend.service.ForensicReportService;
import com.forensight.backend.service.PdfService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/pdf")
public class PdfController {
    private final PdfService pdfService;
    private final ForensicReportService reports;
    public PdfController(PdfService pdfService, ForensicReportService reports) {
        this.pdfService = pdfService;
        this.reports = reports;
    }

    // Only an evidence ID is accepted. Report fields and file references come from the database.
    @GetMapping("/report/{evidenceId}")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable String evidenceId) {
        return reports.getReport(evidenceId).map(report -> ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Forensic_Report.pdf")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfService.generateReportPdf(report)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
