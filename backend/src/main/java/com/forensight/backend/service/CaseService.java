package com.forensight.backend.service;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.forensight.backend.model.Case;
import com.forensight.backend.model.Evidence;
import com.forensight.backend.repository.CaseRepository;

@Service
public class CaseService {

    private final CaseRepository caseRepository;
    private final EvidenceService evidenceService;

    public CaseService(CaseRepository caseRepository, EvidenceService evidenceService) {
        this.caseRepository = caseRepository;
        this.evidenceService = evidenceService;
    }

    public Case createCase(Case caseData) {
        if (caseData == null || caseData.getTitle() == null || caseData.getTitle().isBlank()
                || caseData.getTitle().trim().length() > 200) {
            throw new IllegalArgumentException("Case title must contain 1–200 characters.");
        }
        String description = caseData.getDescription() == null ? "" : caseData.getDescription().trim();
        if (description.length() > 4000) throw new IllegalArgumentException("Description exceeds 4000 characters.");
        String status = caseData.getStatus() == null ? "OPEN" : caseData.getStatus();
        if (!java.util.Set.of("OPEN", "IN_PROGRESS", "CLOSED").contains(status)) {
            throw new IllegalArgumentException("Invalid case status.");
        }
        return caseRepository.save(new Case(caseData.getTitle().trim(), description, status));
    }

    public List<Case> getAllCases() {
        return caseRepository.findAll();
    }

    public Optional<Case> getCaseById(String id) {
        return caseRepository.findById(id);
    }

    public void deleteCase(String id) {
        List<Evidence> evidenceItems = evidenceService.getEvidenceByCaseId(id);
        for (Evidence item : evidenceItems) {
            try {
                evidenceService.deleteEvidence(item.getId());
            } catch (IOException exception) {
                throw new IllegalStateException(
                        "Could not remove all files for evidence " + item.getId(), exception);
            }
        }
        caseRepository.deleteById(id);
    }
}
