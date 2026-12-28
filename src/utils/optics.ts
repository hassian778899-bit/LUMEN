import type { ExperimentRecord, ImageAnalysisStats } from '../types/lab';

export const FLASH_SAFE_MAX_TEMP_C = 42;
export const FLASH_SAFE_MIN_BATTERY_PCT = 15;
export const FLASH_MAX_PULSE_MS = 5000;

/**
 * Inverse-square illuminance law: E = I / d^2 (lux = candela / meter^2).
 * Returns 0 when distance or intensity is non-positive.
 */
export function calculateInverseSquareLux(intensityCandela: number, distanceMeters: number): number {
  if (!Number.isFinite(intensityCandela) || !Number.isFinite(distanceMeters) || intensityCandela <= 0 || distanceMeters <= 0) {
    return 0;
  }
  return intensityCandela / (distanceMeters * distanceMeters);
}

/**
 * Estimates maximum diffuse surface illuminance from a Lambertian smartphone screen
 * of luminance L (cd/m²) and emitting area A (m²) at wall distance d (m) with NO lens:
 * E ≈ (L * A) / d^2. This demonstrates why raw screens produce an extremely dim unfocused wash.
 */
export function estimateUnfocusedDisplayLux(
  luminanceNits: number,
  widthMeters: number,
  heightMeters: number,
  distanceMeters: number
): number {
  if (luminanceNits <= 0 || widthMeters <= 0 || heightMeters <= 0 || distanceMeters <= 0) {
    return 0;
  }
  const areaM2 = widthMeters * heightMeters;
  const approxOnAxisCandela = luminanceNits * areaM2;
  return approxOnAxisCandela / (distanceMeters * distanceMeters);
}

export interface TorchSafetyEvaluation {
  safe: boolean;
  dutyCyclePercent: number;
  recommendedCooldownMs: number;
  reasons: string[];
}

export function evaluateTorchSafety(
  pulseDurationMs: number,
  cooldownMs: number,
  batteryTempC: number | null,
  batteryPercent: number | null
): TorchSafetyEvaluation {
  const clampedPulse = Math.max(0, pulseDurationMs);
  const clampedCooldown = Math.max(0, cooldownMs);
  const period = clampedPulse + clampedCooldown;
  const dutyCyclePercent = period > 0 ? (clampedPulse / period) * 100 : 100;
  const reasons: string[] = [];

  if (clampedPulse > FLASH_MAX_PULSE_MS) {
    reasons.push(`Pulse duration ${clampedPulse} ms exceeds ${FLASH_MAX_PULSE_MS} ms single-shot ceiling.`);
  }
  if (dutyCyclePercent > 50) {
    reasons.push(`Duty cycle ${dutyCyclePercent.toFixed(1)}% exceeds 50% safe thermal envelope.`);
  }
  if (batteryTempC !== null && batteryTempC >= FLASH_SAFE_MAX_TEMP_C) {
    reasons.push(`Battery temperature ${batteryTempC.toFixed(1)}°C is at or above ${FLASH_SAFE_MAX_TEMP_C}°C cutoff.`);
  }
  if (batteryPercent !== null && batteryPercent < FLASH_SAFE_MIN_BATTERY_PCT) {
    reasons.push(`Battery level ${batteryPercent}% is below ${FLASH_SAFE_MIN_BATTERY_PCT}% minimum threshold.`);
  }

  const recommendedCooldownMs = Math.max(1000, Math.ceil(clampedPulse * 1.5));
  return {
    safe: reasons.length === 0,
    dutyCyclePercent,
    recommendedCooldownMs,
    reasons,
  };
}

/**
 * Pure pixel buffer analyzer computing BT.709 luminance, 16-bin histogram,
 * dynamic contrast ratio, RGB channel means, and 4-neighbor Laplacian sharpness variance.
 */
export function analyzeRgbaBuffer(
  data: Uint8ClampedArray | number[],
  width: number,
  height: number,
  step = 1
): ImageAnalysisStats {
  const safeStep = Math.max(1, Math.floor(step));
  const sampleW = Math.max(1, Math.floor(width / safeStep));
  const sampleH = Math.max(1, Math.floor(height / safeStep));
  const lumaGrid = new Float64Array(sampleW * sampleH);
  const histogram16 = new Array<number>(16).fill(0);

  let sumL = 0;
  let sumR = 0;
  let sumG = 0;
  let sumB = 0;
  let minL = 255;
  let maxL = 0;
  let count = 0;

  for (let sy = 0; sy < sampleH; sy++) {
    const y = Math.min(height - 1, sy * safeStep);
    for (let sx = 0; sx < sampleW; sx++) {
      const x = Math.min(width - 1, sx * safeStep);
      const offset = (y * width + x) * 4;
      const r = data[offset] ?? 0;
      const g = data[offset + 1] ?? 0;
      const b = data[offset + 2] ?? 0;
      const luma = 0.2126 * r + 0.7152 * g + 0.0722 * b;
      lumaGrid[sy * sampleW + sx] = luma;

      sumL += luma;
      sumR += r;
      sumG += g;
      sumB += b;
      if (luma < minL) minL = luma;
      if (luma > maxL) maxL = luma;

      const bin = Math.min(15, Math.max(0, Math.floor(luma / 16)));
      histogram16[bin]++;
      count++;
    }
  }

  let lapSum = 0;
  let lapSqSum = 0;
  let lapCount = 0;
  for (let sy = 1; sy < sampleH - 1; sy++) {
    for (let sx = 1; sx < sampleW - 1; sx++) {
      const idx = sy * sampleW + sx;
      const lap =
        lumaGrid[idx - 1] +
        lumaGrid[idx + 1] +
        lumaGrid[idx - sampleW] +
        lumaGrid[idx + sampleW] -
        4 * lumaGrid[idx];
      lapSum += lap;
      lapSqSum += lap * lap;
      lapCount++;
    }
  }

  const lapMean = lapCount > 0 ? lapSum / lapCount : 0;
  const lapVariance = lapCount > 0 ? Math.max(0, lapSqSum / lapCount - lapMean * lapMean) : 0;
  const contrastRatio = count > 0 ? maxL / Math.max(1, minL) : 1;

  return {
    width,
    height,
    sampledPixels: count,
    meanLuminance: count > 0 ? sumL / count : 0,
    minLuminance: count > 0 ? minL : 0,
    maxLuminance: count > 0 ? maxL : 0,
    contrastRatio,
    sharpnessLaplacianVariance: lapVariance,
    histogram16,
    channelMeans: {
      r: count > 0 ? sumR / count : 0,
      g: count > 0 ? sumG / count : 0,
      b: count > 0 ? sumB / count : 0,
    },
  };
}

export function serializeExperimentsToCsv(records: ExperimentRecord[]): string {
  const escape = (val: string) => `"${val.replace(/"/g, '""')}"`;
  const headers = ['ID', 'Timestamp', 'Device', 'Module', 'Title', 'Data Source', 'Metrics', 'Conclusion'];
  const rows = records.map((r) => [
    escape(r.id),
    escape(r.timestamp),
    escape(r.deviceModel),
    escape(r.module),
    escape(r.title),
    escape(r.dataSource),
    escape(Object.entries(r.metrics).map(([k, v]) => `${k}=${v}`).join('; ')),
    escape(r.conclusion),
  ].join(','));
  return [headers.join(','), ...rows].join('\n');
}

export function serializeExperimentsToMarkdown(records: ExperimentRecord[]): string {
  const lines = [
    '# Projector Lab Experiment Report',
    '',
    `Generated: ${new Date().toISOString()}`,
    `Records: ${records.length}`,
    '',
    '> Physical Constraint: Ordinary smartphone LED flashlights lack a Spatial Light Modulator and imaging optics. No unverified projection is claimed.',
    '',
  ];
  for (const r of records) {
    lines.push(`## ${r.title}`);
    lines.push(`- **Module**: ${r.module}`);
    lines.push(`- **Device**: ${r.deviceModel}`);
    lines.push(`- **Data Source**: ${r.dataSource}`);
    lines.push(`- **Timestamp**: ${r.timestamp}`);
    const metricsList = Object.entries(r.metrics)
      .map(([k, v]) => `${k}: ${v}`)
      .join(' · ');
    if (metricsList) lines.push(`- **Measurements**: ${metricsList}`);
    lines.push(`- **Conclusion**: ${r.conclusion}`);
    lines.push(`- **Constraint Note**: ${r.physicalConstraintNote}`);
    lines.push('');
  }
  return lines.join('\n');
}
