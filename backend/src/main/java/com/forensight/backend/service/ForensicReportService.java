package com.forensight.backend.service;

import com.forensight.backend.model.AnalysisResult;
import com.forensight.backend.model.ForensicReport;
import com.forensight.backend.repository.AnalysisResultRepository;
import com.forensight.backend.repository.EvidenceRepository;
import org.springframework.stereotype.Service;
import java.util.Optional;

@Service
public class ForensicReportService {
    private final EvidenceRepository evidenceRepository;
    private final AnalysisResultRepository analysisResultRepository;

    public ForensicReportService(EvidenceRepository evidenceRepository,
            AnalysisResultRepository analysisResultRepository) {
        this.evidenceRepository = evidenceRepository;
        this.analysisResultRepository = analysisResultRepository;
    }

    public Optional<ForensicReport> getReport(String evidenceId) {
        return evidenceRepository.findById(evidenceId).flatMap(evidence ->
            analysisResultRepository.findByEvidenceIdOrderByAnalyzedAtDesc(evidenceId).stream()
                .findFirst().map(analysis -> {
                    ForensicReport report = new ForensicReport();
                    report.setEvidenceId(evidence.getId());
                    report.setCaseId(evidence.getCaseId());
                    report.setFileName(evidence.getFileName());
                    report.setFileType(evidence.getFileType());
                    report.setFileSize(evidence.getFileSize());
                    report.setSha256(evidence.getSha256());
                    report.setOriginalImage(evidence.getFilePath());
                    report.setMetadata(evidence.getMetadata());
                    boolean legacy = analysis.isElaSupported() && analysis.isTruForAvailable()
                            && !AnalysisResult.CURRENT_SCORING_VERSION.equals(analysis.getScoringVersion());
                    boolean complete = analysis.hasCurrentAssessment();
                    report.setElaSupported(analysis.isElaSupported() && !legacy);
                    report.setElaImage(report.isElaSupported() ? evidence.getElaPath() : null);
                    report.setElaScore(report.isElaSupported() ? analysis.getElaScore() : null);
                    report.setElaFinding(report.isElaSupported() ? analysis.getElaFinding() : null);
                    report.setTruForAvailable(complete);
                    report.setTruforImage(complete ? evidence.getTruforPath() : null);
                    report.setTruforConfidenceImage(complete ? evidence.getTruforConfidencePath() : null);
                    report.setResult(complete ? normalize(analysis.getResult()) : "INCONCLUSIVE");
                    report.setConfidence(complete ? analysis.getConfidence() : 0);
                    report.setFinalScore(complete ? analysis.getFinalScore() : null);
                    report.setRiskLevel(complete ? analysis.getRiskLevel() : "UNKNOWN");
                    report.setAnalysisMethod(complete ? analysis.getAnalysisMethod() : "INCONCLUSIVE");
                    report.setTruForAuthenticity(complete ? analysis.getTruForAuthenticity() : null);
                    report.setTruForConfidence(complete ? analysis.getTruForConfidence() : null);
                    report.setTruForStatus(legacy ? "Legacy ELA score; re-run analysis with corrected scoring." : analysis.getTruForStatus());
                    report.setExplanation(legacy ? "This analysis predates the ELA scoring correction. Re-run before interpreting any authenticity score."
                            : complete ? analysis.getExplanation()
                            : "No complete model-assisted assessment is available. ELA and metadata, if available, are preliminary only.");
                    return report;
                }));
    }

    private String normalize(String value) {
        if ("AUTHENTIC".equalsIgnoreCase(value) || "LIKELY_AUTHENTIC".equalsIgnoreCase(value)) return "AUTHENTIC";
        if ("MANIPULATED".equalsIgnoreCase(value) || "LIKELY_MANIPULATED".equalsIgnoreCase(value)
                || "SUSPICIOUS".equalsIgnoreCase(value)) return "MANIPULATED";
        return "INCONCLUSIVE";
    }
}
