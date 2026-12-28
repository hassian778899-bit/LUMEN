import test from 'node:test';
import assert from 'node:assert/strict';
import {
  calculateInverseSquareLux,
  estimateUnfocusedDisplayLux,
  evaluateTorchSafety,
  analyzeRgbaBuffer,
  serializeExperimentsToCsv,
  serializeExperimentsToMarkdown,
} from './optics';

test('inverse-square illuminance decays quadratically with distance', () => {
  assert.equal(calculateInverseSquareLux(100, 1), 100);
  assert.equal(calculateInverseSquareLux(100, 2), 25);
  assert.equal(calculateInverseSquareLux(100, 0), 0);
  assert.equal(calculateInverseSquareLux(-10, 2), 0);
});

test('unfocused smartphone display illuminance on a 1m wall is very low', () => {
  // Vivo Y85 ~6.26" screen ≈ 0.068m x 0.144m, ~450 nits
  const luxAt1m = estimateUnfocusedDisplayLux(450, 0.068, 0.144, 1.0);
  assert.ok(luxAt1m > 4 && luxAt1m < 5, `Expected ~4.4 lux, got ${luxAt1m}`);
  const luxAt2m = estimateUnfocusedDisplayLux(450, 0.068, 0.144, 2.0);
  assert.ok(Math.abs(luxAt2m - luxAt1m / 4) < 0.001);
});

test('torch safety evaluator flags excessive duration, duty cycle, temp, and low battery', () => {
  const safeRun = evaluateTorchSafety(1000, 2500, 34, 72);
  assert.equal(safeRun.safe, true);
  assert.equal(safeRun.reasons.length, 0);
  assert.ok(safeRun.dutyCyclePercent < 30);

  const unsafeRun = evaluateTorchSafety(6000, 1000, 44.5, 10);
  assert.equal(unsafeRun.safe, false);
  assert.equal(unsafeRun.reasons.length, 4);
});

test('analyzeRgbaBuffer distinguishes flat uniform frame from sharp edge frame', () => {
  // 8x8 flat gray frame
  const flat = new Uint8ClampedArray(8 * 8 * 4);
  for (let i = 0; i < flat.length; i += 4) {
    flat[i] = 128;
    flat[i + 1] = 128;
    flat[i + 2] = 128;
    flat[i + 3] = 255;
  }
  const flatStats = analyzeRgbaBuffer(flat, 8, 8);
  assert.equal(flatStats.sharpnessLaplacianVariance, 0);
  assert.equal(flatStats.contrastRatio, 1);

  // 8x8 checkerboard black/white frame
  const sharp = new Uint8ClampedArray(8 * 8 * 4);
  for (let y = 0; y < 8; y++) {
    for (let x = 0; x < 8; x++) {
      const val = (x + y) % 2 === 0 ? 255 : 0;
      const idx = (y * 8 + x) * 4;
      sharp[idx] = val;
      sharp[idx + 1] = val;
      sharp[idx + 2] = val;
      sharp[idx + 3] = 255;
    }
  }
  const sharpStats = analyzeRgbaBuffer(sharp, 8, 8);
  assert.ok(sharpStats.sharpnessLaplacianVariance > 1000);
  assert.ok(Math.abs(sharpStats.contrastRatio - 255) < 0.01);
});

test('experiment exporters emit valid CSV and Markdown', () => {
  const sample = [
    {
      id: 'exp-1',
      timestamp: '2026-12-28T01:00:00Z',
      deviceModel: 'Vivo Y85',
      module: 'Display' as const,
      title: 'ANSI "Contrast" Test',
      dataSource: 'Physical Device Entry' as const,
      summary: 'Checked contrast',
      parameters: { distanceM: 1 },
      metrics: { lux: 4.4 },
      physicalConstraintNote: 'Diffuse IPS emitter only.',
      conclusion: 'Unfocused screen cannot form crisp text on wall.',
    },
  ];
  const csv = serializeExperimentsToCsv(sample);
  assert.ok(csv.includes('"ANSI ""Contrast"" Test"'));
  const md = serializeExperimentsToMarkdown(sample);
  assert.ok(md.includes('# Projector Lab Experiment Report'));
  assert.ok(md.includes('lux: 4.4'));
});
