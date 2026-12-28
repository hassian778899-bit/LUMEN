import type { BrowserProbeResult } from '../types/lab';

interface NavigatorWithExtras extends Navigator {
  deviceMemory?: number;
  getBattery?: () => Promise<{ level: number; charging: boolean }>;
  usb?: unknown;
}

export async function runLiveBrowserProbe(): Promise<BrowserProbeResult> {
  const nav = navigator as NavigatorWithExtras;
  let batterySupported = false;
  let batteryLevelPercent: number | null = null;
  let batteryCharging: boolean | null = null;

  if (typeof nav.getBattery === 'function') {
    try {
      const battery = await nav.getBattery();
      batterySupported = true;
      batteryLevelPercent = Math.round(battery.level * 100);
      batteryCharging = battery.charging;
    } catch {
      batterySupported = false;
    }
  }

  let videoInputCount: number | null = null;
  const cameraApiAvailable = Boolean(navigator.mediaDevices && typeof navigator.mediaDevices.getUserMedia === 'function');
  if (navigator.mediaDevices && typeof navigator.mediaDevices.enumerateDevices === 'function') {
    try {
      const devices = await navigator.mediaDevices.enumerateDevices();
      videoInputCount = devices.filter((d) => d.kind === 'videoinput').length;
    } catch {
      videoInputCount = null;
    }
  }

  return {
    probedAt: new Date().toISOString(),
    userAgent: navigator.userAgent,
    platform: navigator.platform || 'Unknown',
    screenWidth: window.screen.width,
    screenHeight: window.screen.height,
    availableWidth: window.screen.availWidth,
    availableHeight: window.screen.availHeight,
    devicePixelRatio: window.devicePixelRatio || 1,
    colorDepth: window.screen.colorDepth || 24,
    logicalCores: typeof navigator.hardwareConcurrency === 'number' ? navigator.hardwareConcurrency : null,
    deviceMemoryGb: typeof nav.deviceMemory === 'number' ? nav.deviceMemory : null,
    maxTouchPoints: navigator.maxTouchPoints || 0,
    batterySupported,
    batteryLevelPercent,
    batteryCharging,
    cameraApiAvailable,
    videoInputCount,
    screenCaptureAvailable: Boolean(navigator.mediaDevices && typeof navigator.mediaDevices.getDisplayMedia === 'function'),
    fullscreenAvailable: Boolean(document.documentElement && typeof document.documentElement.requestFullscreen === 'function'),
    webUsbAvailable: Boolean(nav.usb),
    deviceOrientationAvailable: typeof window.DeviceOrientationEvent !== 'undefined',
  };
}
