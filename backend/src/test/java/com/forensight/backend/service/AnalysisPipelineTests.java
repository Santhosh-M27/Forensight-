package com.forensight.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.forensight.backend.model.*;
import com.forensight.backend.repository.*;

class AnalysisPipelineTests {
    @TempDir Path temp;
    final EvidenceRepository evidence = mock(EvidenceRepository.class);
    final AnalysisResultRepository analyses = mock(AnalysisResultRepository.class);
    final EvidenceFileStorageService storage = mock(EvidenceFileStorageService.class);
    final MetadataService metadata = mock(MetadataService.class);
    final ElaAnalysisService ela = mock(ElaAnalysisService.class);
    final TruForService truFor = mock(TruForService.class);
    final AnalysisService service = new AnalysisService(analyses, evidence, ela, metadata, truFor, storage);

    private Evidence setup(String extension) throws IOException {
        String type = extension.equals("png") ? "image/png" : "image/jpeg";
        Path image = temp.resolve("original." + extension);
        ImageIO.write(new BufferedImage(32,32,BufferedImage.TYPE_INT_RGB), extension, image.toFile());
        Evidence item = new Evidence("case", "original." + extension, type, Files.size(image), "gridfs:original", LocalDateTime.now());
        item.setId("e1");
        when(evidence.findById("e1")).thenReturn(Optional.of(item));
        when(evidence.save(any())).thenAnswer(i -> i.getArgument(0));
        when(analyses.save(any())).thenAnswer(i -> i.getArgument(0));
        when(storage.materialize(anyString(), anyString())).thenReturn(image);
        when(storage.save(any(Path.class), anyString(), anyString())).thenAnswer(i -> "gridfs:" + i.getArgument(1));
        when(metadata.extractMetadata(anyString())).thenReturn(Map.of());
        return item;
    }

    private void model() throws IOException {
        Path heatmap = Files.createFile(temp.resolve("heatmap.png"));
        Path confidence = Files.createFile(temp.resolve("confidence.png"));
        Path npz = Files.createFile(temp.resolve("file.npz"));
        when(truFor.analyzeIfConfigured(anyString(), anyString())).thenReturn(Optional.of(
                new TruForService.TruForResult(.1, .8, heatmap.toString(), confidence.toString(), npz.toString(), "Input image: 32x32; TruFor model input: 32x32; maximum side: 768px")));
    }

    @Test void suspiciousElaCannotIncreaseAuthenticity() throws IOException {
        setup("jpg");
        when(ela.analyze(anyString())).thenReturn(new ElaAnalysisService.ElaResult("SUSPICIOUS", 0, "heuristic"));
        when(ela.generateElaImage(anyString(), anyString())).thenReturn(Files.createFile(temp.resolve("ela.jpg")).toString());
        model();
        AnalysisResult result = service.analyzeEvidence("e1");
        assertEquals(67.5, result.getFinalScore(), .001);
        assertEquals("MANIPULATED", result.getResult());
        assertEquals("2", result.getScoringVersion());
        assertTrue(result.hasCurrentAssessment());
    }

    @Test void pngUsesModelOnly() throws IOException {
        setup("png");
        when(ela.analyze(anyString())).thenReturn(new ElaAnalysisService.ElaResult("UNSUPPORTED", 0, ""));
        model();
        AnalysisResult result = service.analyzeEvidence("e1");
        assertEquals(90, result.getFinalScore(), .001);
        assertNull(result.getElaScore());
        assertEquals("TRUFOR_ONLY_ELA_UNAVAILABLE", result.getAnalysisMethod());
    }

    @Test void disabledModelKeepsPartialElaWithoutVerdict() throws IOException {
        Evidence item = setup("jpg");
        when(ela.analyze(anyString())).thenReturn(new ElaAnalysisService.ElaResult("LIKELY_AUTHENTIC", .9, ""));
        when(ela.generateElaImage(anyString(), anyString())).thenReturn(Files.createFile(temp.resolve("ela.jpg")).toString());
        when(truFor.analyzeIfConfigured(anyString(), anyString())).thenReturn(Optional.empty());
        AnalysisResult result = service.analyzeEvidence("e1");
        assertEquals("INCONCLUSIVE", result.getResult());
        assertNull(result.getFinalScore());
        assertTrue(result.isElaSupported());
        assertNotNull(item.getElaPath());
        assertFalse(result.hasCurrentAssessment());
    }

    @Test void alteredEvidenceDoesNotReachModel() throws IOException {
        Evidence item = setup("jpg");
        item.setSha256("different");
        AnalysisResult result = service.analyzeEvidence("e1");
        assertEquals("INCONCLUSIVE", result.getResult());
        assertNull(result.getFinalScore());
        verify(truFor, never()).analyzeIfConfigured(anyString(), anyString());
        verifyNoInteractions(ela);
    }

    @Test void reportsSuppressLegacyCombinedScoresAndUseStoredHash() throws IOException {
        Evidence item = setup("jpg");
        item.setSha256("captured-at-upload");
        AnalysisResult old = new AnalysisResult();
        old.setResult("AUTHENTIC"); old.setFinalScore(95.0);
        old.setTruForAvailable(true); old.setElaSupported(true);
        when(analyses.findByEvidenceIdOrderByAnalyzedAtDesc("e1")).thenReturn(List.of(old));
        ForensicReport report = new ForensicReportService(evidence, analyses).getReport("e1").orElseThrow();
        assertEquals("INCONCLUSIVE", report.getResult());
        assertNull(report.getFinalScore());
        assertEquals("captured-at-upload", report.getSha256());
        assertEquals("gridfs:original", report.getOriginalImage());
        assertFalse(report.isTruForAvailable());
    }
}
