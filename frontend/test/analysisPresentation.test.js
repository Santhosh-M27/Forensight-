import { test } from 'node:test';
import assert from 'node:assert/strict';
import { hasCurrentAssessment, isLegacyCombined, scoringLabel, statusClass } from '../src/analysisPresentation.js';

test('incomplete analysis is not a completed assessment', () => {
  assert.equal(hasCurrentAssessment({truForAvailable:false, finalScore:null}), false);
  assert.equal(scoringLabel({truForAvailable:false}), 'Final authenticity · not available');
});
test('legacy combined scores require rerun', () => {
  const old = {truForAvailable:true, elaSupported:true, finalScore:90};
  assert.equal(isLegacyCombined(old), true);
  assert.equal(hasCurrentAssessment(old), false);
});
test('current combined and model-only assessment labels differ', () => {
  assert.equal(scoringLabel({truForAvailable:true,finalScore:90,elaSupported:true,scoringVersion:'2'}), 'Final authenticity · TruFor 75% + ELA 25%');
  assert.equal(scoringLabel({truForAvailable:true,finalScore:90,elaSupported:false}), 'Final authenticity · TruFor only');
});
test('untrusted statuses cannot inject markup or CSS classes', () => {
  assert.equal(statusClass('IN_PROGRESS'), 'in_progress');
  assert.equal(statusClass('"><img src=bad>'), 'unknown');
});
