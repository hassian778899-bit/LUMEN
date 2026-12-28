export type LabModuleId =
  | 'dashboard'
  | 'diagnostics'
  | 'flashlight'
  | 'camera'
  | 'display'
  | 'connectivity'
  | 'research-ai'
  | 'history'
  | 'android-code';

export type DataProvenance =
  | 'Measured in Browser'
  | 'Published Spec Sheet'
  | 'Physical Device Entry'
  | 'Unverified Baseline';

export interface DeviceProfile {
  id: 'vivo-y85' | 'samsung-a-series' | 'infinix-hot' | 'browser-live';
  name: string;
  manufacturer: string;
  androidVersion: string;
  apiLevel: number;
  socNote: string;
  displayResolution: string;
  displayWidth: number;
  displayHeight: number;
  panelType: string;
  screenDiagonalInches: number;
  typicalBrightnessNits: string;
  rearCameras: string;
  frontCamera: string;
  rearFlashType: string;
  torchStrengthApiSupported: boolean;
  usbStandard: string;
  supportsDisplayPortAltMode: boolean;
  wifiCapability: string;
  keyConstraints: string[];
  dataProvenance: DataProvenance;
}

export interface BrowserProbeResult {
  probedAt: string;
  userAgent: string;
  platform: string;
  screenWidth: number;
  screenHeight: number;
  availableWidth: number;
  availableHeight: number;
  devicePixelRatio: number;
  colorDepth: number;
  logicalCores: number | null;
  deviceMemoryGb: number | null;
  maxTouchPoints: number;
  batterySupported: boolean;
  batteryLevelPercent: number | null;
  batteryCharging: boolean | null;
  cameraApiAvailable: boolean;
  videoInputCount: number | null;
  screenCaptureAvailable: boolean;
  fullscreenAvailable: boolean;
  webUsbAvailable: boolean;
  deviceOrientationAvailable: boolean;
}

export interface ExperimentRecord {
  id: string;
  timestamp: string;
  deviceModel: string;
  module: 'Diagnostics' | 'Flashlight' | 'Camera' | 'Display' | 'Connectivity' | 'Optical Theory';
  title: string;
  dataSource: DataProvenance;
  summary: string;
  parameters: Record<string, string | number | boolean>;
  metrics: Record<string, string | number>;
  physicalConstraintNote: string;
  conclusion: string;
}

export interface ImageAnalysisStats {
  width: number;
  height: number;
  sampledPixels: number;
  meanLuminance: number;
  minLuminance: number;
  maxLuminance: number;
  contrastRatio: number;
  sharpnessLaplacianVariance: number;
  histogram16: number[];
  channelMeans: { r: number; g: number; b: number };
}

export interface AndroidFileEntry {
  path: string;
  name: string;
  language: string;
  category: string;
  sizeBytes: number;
  content: string;
}
