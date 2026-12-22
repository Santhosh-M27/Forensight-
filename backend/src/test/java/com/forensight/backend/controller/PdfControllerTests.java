package com.forensight.backend.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import com.forensight.backend.model.ForensicReport;
import com.forensight.backend.service.*;

class PdfControllerTests {
    @Test void onlyServerOwnedReportIsRenderedAndOldPostIsRejected() throws Exception {
        var reports = mock(ForensicReportService.class);
        var pdf = mock(PdfService.class);
        var report = new ForensicReport();
        report.setEvidenceId("e1");
        when(reports.getReport("e1")).thenReturn(Optional.of(report));
        when(reports.getReport("missing")).thenReturn(Optional.empty());
        when(pdf.generateReportPdf(report)).thenReturn("%PDF-test".getBytes());
        var mvc = MockMvcBuilders.standaloneSetup(new PdfController(pdf, reports)).build();
        mvc.perform(MockMvcRequestBuilders.get("/api/pdf/report/e1"))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentType("application/pdf"));
        mvc.perform(MockMvcRequestBuilders.get("/api/pdf/report/missing"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
        mvc.perform(MockMvcRequestBuilders.post("/api/pdf/report")
                .contentType("application/json").content("{\"result\":\"AUTHENTIC\",\"originalImage\":\"untrusted\"}"))
                .andExpect(MockMvcResultMatchers.status().isNotFound());
        verify(pdf, times(1)).generateReportPdf(report);
        verifyNoMoreInteractions(pdf);
    }
    @Test void realPdfRendersStoredEvidenceAndInconclusiveResult() throws Exception {
        var storage = mock(EvidenceFileStorageService.class);
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(32, 32, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
        when(storage.readAllBytes("gridfs:original")).thenReturn(bytes.toByteArray());
        var report = new ForensicReport();
        report.setEvidenceId("synthetic-evidence");
        report.setCaseId("synthetic-case");
        report.setFileName("sample.png");
        report.setFileType("image/png");
        report.setFileSize(bytes.size());
        report.setOriginalImage("gridfs:original");
        report.setResult("INCONCLUSIVE");
        report.setRiskLevel("UNKNOWN");
        report.setExplanation("Synthetic test; no model verdict.");
        byte[] pdf = new PdfService(storage).generateReportPdf(report);
        var reader = new com.lowagie.text.pdf.PdfReader(pdf);
        try {
            assertTrue(reader.getNumberOfPages() > 0);
            var extractor = new com.lowagie.text.pdf.parser.PdfTextExtractor(reader);
            StringBuilder text = new StringBuilder();
            for (int i = 1; i <= reader.getNumberOfPages(); i++) text.append(extractor.getTextFromPage(i));
            assertTrue(text.toString().contains("INCONCLUSIVE"));
            assertTrue(text.toString().contains("Not applied (inconclusive)"));
        } finally { reader.close(); }
        verify(storage).readAllBytes("gridfs:original");
    }
}
