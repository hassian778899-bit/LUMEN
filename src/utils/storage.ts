import type { ExperimentRecord } from '../types/lab';

const STORAGE_KEY = 'projector_lab_experiments_v1';

/**
 * Initial theoretical baseline records clearly labeled as "Unverified Baseline"
 * so users can compare future physical Vivo Y85 measurements against optical physics expectations.
 * Never masquerades as measured live hardware readings.
 */
const INITIAL_BASELINE_RECORDS: ExperimentRecord[] = [
  {
    id: 'baseline-vivo-y85-display-flux',
    timestamp: '2026-12-28T00:00:00.000Z',
    deviceModel: 'Vivo Y85',
    module: 'Optical Theory',
    title: 'Unfocused IPS Display Illuminance Baseline',
    dataSource: 'Unverified Baseline',
    summary: 'Theoretical inverse-square estimate for bare 6.26" IPS LCD panel with zero external lens.',
    parameters: {
      distanceMeters: 1.0,
      assumedLuminanceNits: 450,
      externalOptics: false,
    },
    metrics: {
      theoreticalLuxAt1m: 4.41,
      theoreticalLuxAt2m: 1.1,
    },
    physicalConstraintNote: 'Lambertian display emitter without focusing optics yields an unfocused dim wash.',
    conclusion: 'Measure actual illuminance at 1 m in a dark room with the native APK + lux meter to confirm.',
  },
  {
    id: 'baseline-vivo-y85-led-slm',
    timestamp: '2026-12-28T00:05:00.000Z',
    deviceModel: 'Vivo Y85',
    module: 'Flashlight',
    title: 'Rear LED Spatial Modulation Check',
    dataSource: 'Unverified Baseline',
    summary: 'Hardware architecture check confirming single rear LED flood flash lacks SLM and imaging optics.',
    parameters: {
      androidApi: 27,
      torchStrengthApi: false,
    },
    metrics: {
      spatialResolutionPixels: '1 (uniform)',
      maxSafePulseMs: 5000,
    },
    physicalConstraintNote: 'Software cannot project images through an unmodulated diffuse LED flashlight.',
    conclusion: 'Rear LED can only serve as a timed illumination source; cannot act as an image projector.',
  },
];

export function loadExperiments(): ExperimentRecord[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return INITIAL_BASELINE_RECORDS;
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return INITIAL_BASELINE_RECORDS;
    return parsed as ExperimentRecord[];
  } catch {
    return INITIAL_BASELINE_RECORDS;
  }
}

export function saveExperiments(records: ExperimentRecord[]): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(records));
  } catch {
    // Gracefully ignore storage quota errors
  }
}
