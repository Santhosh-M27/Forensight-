// Shared rules for display of legacy and incomplete assessments.
export function hasCurrentAssessment(analysis) {
  return analysis?.truForAvailable === true && analysis.finalScore != null
    && (!analysis.elaSupported || analysis.scoringVersion === '2');
}

export function isLegacyCombined(analysis) {
  return analysis?.truForAvailable === true && analysis.elaSupported === true
    && analysis.scoringVersion !== '2';
}

export function scoringLabel(analysis) {
  if (!hasCurrentAssessment(analysis)) return 'Final authenticity · not available';
  return analysis.elaSupported ? 'Final authenticity · TruFor 75% + ELA 25%' : 'Final authenticity · TruFor only';
}

export function statusClass(status) {
  const normalized = String(status ?? '').toUpperCase();
  return ['OPEN', 'IN_PROGRESS', 'CLOSED', 'LOW', 'MEDIUM', 'HIGH', 'UNKNOWN'].includes(normalized)
    ? normalized.toLowerCase() : 'unknown';
}
