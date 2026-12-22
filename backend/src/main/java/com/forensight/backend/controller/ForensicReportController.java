package com.forensight.backend.controller;

import com.forensight.backend.model.ForensicReport;
import com.forensight.backend.service.ForensicReportService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/report")
public class ForensicReportController {
    private final ForensicReportService reports;
    public ForensicReportController(ForensicReportService reports) { this.reports = reports; }

    @GetMapping("/{evidenceId}")
    public ResponseEntity<ForensicReport> getReport(@PathVariable String evidenceId) {
        return reports.getReport(evidenceId).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
