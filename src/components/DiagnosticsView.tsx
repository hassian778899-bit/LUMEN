import { useState } from 'react';
import { Download, RefreshCw, Save } from 'lucide-react';
import type { BrowserProbeResult, DeviceProfile, ExperimentRecord } from '../types/lab';
import { DEVICE_PROFILES } from '../data/deviceProfiles';

interface DiagnosticsViewProps {
  selectedDevice: DeviceProfile;
  onSelectDevice: (id: DeviceProfile['id']) => void;
  browserProbe: BrowserProbeResult | null;
  onRunProbe: () => Promise<void>;
  onSaveExperiment: (record: Omit<ExperimentRecord, 'id' | 'timestamp'>) => void;
}

export function DiagnosticsView({
  selectedDevice,
  onSelectDevice,
  browserProbe,
  onRunProbe,
  onSaveExperiment,
}: DiagnosticsViewProps) {
  const [probing, setProbing] = useState(false);
  const [savedFeedback, setSavedFeedback] = useState<string | null>(null);

  const handleRefresh = async () => {
    setProbing(true);
    try {
      await onRunProbe();
    } finally {
      setProbing(false);
    }
  };

  const handleSaveSnapshot = () => {
    onSaveExperiment({
      deviceModel: selectedDevice.name,
      module: 'Diagnostics',
      title: `Hardware Probe Snapshot — ${selectedDevice.name}`,
      dataSource: browserProbe ? 'Measured in Browser' : 'Published Spec Sheet',
      summary: `Captured host browser capability report alongside ${selectedDevice.name} reference hardware specifications.`,
      parameters: {
        targetApiLevel: selectedDevice.apiLevel,
        usbStandard: selectedDevice.usbStandard,
      },
      metrics: {
        hostScreen: browserProbe ? `${browserProbe.screenWidth}×${browserProbe.screenHeight}` : 'Not probed',
        hostPixelRatio: browserProbe ? browserProbe.devicePixelRatio : 'N/A',
        logicalCores: browserProbe?.logicalCores ?? 'Unavailable',
        cameraDevicesDetected: browserProbe?.videoInputCount ?? 'Unavailable',
      },
      physicalConstraintNote: 'Host browser APIs reflect the device running this web page; install the native Android APK to inspect physical Vivo Y85 Camera2 and SensorManager values.',
      conclusion: `Snapshot saved for ${selectedDevice.name} capability comparison.`,
    });
    setSavedFeedback('Saved baseline report to Experiment History.');
    setTimeout(() => setSavedFeedback(null), 3500);
  };

  const handleExportJson = () => {
    const payload = {
      exportedAt: new Date().toISOString(),
      targetReferenceProfile: selectedDevice,
      liveBrowserProbe: browserProbe,
    };
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `projector-lab-diagnostics-${selectedDevice.id}.json`;
    link.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-8">
      <div className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4 border-b border-[#232336] pb-5">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-[#f1f5f9]">Hardware Diagnostics</h1>
          <p className="mt-1 text-sm text-[#94a3b8]">
            Separates live browser/device API readings from published target handset specifications.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={handleRefresh}
            disabled={probing}
            className="inline-flex items-center gap-2 rounded-md border border-[#32324c] bg-[#0e0e16] px-3.5 py-2 text-xs font-medium text-[#e2e8f0] hover:border-[#a855f7]/60 disabled:opacity-60 whitespace-nowrap"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${probing ? 'animate-spin' : ''}`} />
            {probing ? 'Probing...' : 'Re-run Browser Probe'}
          </button>
          <button
            type="button"
            onClick={handleSaveSnapshot}
            className="inline-flex items-center gap-2 rounded-md bg-[#9333ea] px-3.5 py-2 text-xs font-medium text-white hover:bg-[#a855f7] whitespace-nowrap"
          >
            <Save className="h-3.5 w-3.5" />
            Save Report
          </button>
          <button
            type="button"
            onClick={handleExportJson}
            className="inline-flex items-center gap-2 rounded-md border border-[#32324c] bg-[#0e0e16] px-3.5 py-2 text-xs font-medium text-[#e2e8f0] hover:border-[#a855f7]/60 whitespace-nowrap"
          >
            <Download className="h-3.5 w-3.5" />
            Export JSON
          </button>
        </div>
      </div>

      {savedFeedback && (
        <div className="rounded-md border border-emerald-500/30 bg-emerald-500/10 px-4 py-2.5 text-xs text-emerald-300">
          {savedFeedback}
        </div>
      )}

      {/* Device Switcher */}
      <div className="flex flex-wrap items-center gap-2">
        {DEVICE_PROFILES.map((p) => (
          <button
            key={p.id}
            type="button"
            onClick={() => onSelectDevice(p.id)}
            className={`rounded-md px-3.5 py-1.5 text-xs font-medium border transition-colors whitespace-nowrap ${
              selectedDevice.id === p.id
                ? 'border-[#a855f7] bg-[#9333ea]/20 text-[#e9d5ff]'
                : 'border-[#232336] bg-[#0e0e16] text-[#94a3b8] hover:text-white'
            }`}
          >
            {p.name}
          </button>
        ))}
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-2 gap-6">
        {/* Live Browser API Probe */}
        <section className="rounded-lg border border-[#232336] bg-[#0e0e16] p-6 space-y-4">
          <div className="flex items-center justify-between gap-2">
            <h2 className="text-base font-semibold text-[#f1f5f9]">Live host browser probe</h2>
            <span className="text-xs font-mono text-[#c084fc]">Measured in Browser</span>
          </div>
          {!browserProbe ? (
            <p className="text-sm text-[#94a3b8]">No live probe collected yet. Click &ldquo;Re-run Browser Probe&rdquo;.</p>
          ) : (
            <dl className="divide-y divide-[#1d1d2d] text-sm">
              {[
                ['Screen Resolution', `${browserProbe.screenWidth} × ${browserProbe.screenHeight} px`],
                ['Device Pixel Ratio', `${browserProbe.devicePixelRatio.toFixed(2)}×`],
                ['Color Depth', `${browserProbe.colorDepth}-bit`],
                ['Logical CPU Cores', browserProbe.logicalCores !== null ? `${browserProbe.logicalCores}` : 'Unavailable in browser'],
                ['Reported Memory', browserProbe.deviceMemoryGb !== null ? `${browserProbe.deviceMemoryGb} GB` : 'Restricted by browser'],
                ['Video Input Devices', browserProbe.videoInputCount !== null ? `${browserProbe.videoInputCount} detected` : 'Permission required'],
                ['Camera getUserMedia API', browserProbe.cameraApiAvailable ? 'Supported' : 'Unsupported'],
                ['Screen Capture API', browserProbe.screenCaptureAvailable ? 'Supported' : 'Unsupported'],
                ['WebUSB API', browserProbe.webUsbAvailable ? 'Supported' : 'Unsupported'],
                ['Battery Status API', browserProbe.batterySupported && browserProbe.batteryLevelPercent !== null ? `${browserProbe.batteryLevelPercent}% (${browserProbe.batteryCharging ? 'Charging' : 'Discharging'})` : 'Restricted by browser'],
                ['Platform', browserProbe.platform],
              ].map(([label, value]) => (
                <div key={label} className="flex items-center justify-between gap-4 py-2.5">
                  <dt className="text-[#94a3b8]">{label}</dt>
                  <dd className="font-mono text-xs tabular-nums text-[#f1f5f9] text-right">{value}</dd>
                </div>
              ))}
            </dl>
          )}
        </section>

        {/* Target Device Reference Specifications */}
        <section className="rounded-lg border border-[#232336] bg-[#0e0e16] p-6 space-y-4">
          <div className="flex items-center justify-between gap-2">
            <h2 className="text-base font-semibold text-[#f1f5f9]">{selectedDevice.name} capability report</h2>
            <span className="text-xs font-mono text-amber-300">{selectedDevice.dataProvenance}</span>
          </div>
          <dl className="divide-y divide-[#1d1d2d] text-sm">
            {[
              ['Manufacturer', selectedDevice.manufacturer],
              ['Android Version', `${selectedDevice.androidVersion} (API ${selectedDevice.apiLevel})`],
              ['Display Resolution', `${selectedDevice.displayResolution} (${selectedDevice.screenDiagonalInches}")`],
              ['Panel Architecture', selectedDevice.panelType],
              ['Brightness Class', selectedDevice.typicalBrightnessNits],
              ['Rear Cameras', selectedDevice.rearCameras],
              ['Front Camera', selectedDevice.frontCamera],
              ['Flashlight Hardware', selectedDevice.rearFlashType],
              ['Torch Strength API', selectedDevice.torchStrengthApiSupported ? 'API 33+ check required' : 'Unsupported (binary on/off)'],
              ['USB Interface', selectedDevice.usbStandard],
              ['DisplayPort Alt Mode', selectedDevice.supportsDisplayPortAltMode ? 'Supported' : 'Not Supported'],
              ['Wi-Fi Radio', selectedDevice.wifiCapability],
            ].map(([label, value]) => (
              <div key={label} className="flex items-start justify-between gap-4 py-2.5">
                <dt className="text-[#94a3b8] shrink-0">{label}</dt>
                <dd className="font-mono text-xs text-[#f1f5f9] text-right">{value}</dd>
              </div>
            ))}
          </dl>
        </section>
      </div>

      {/* Documented Constraints */}
      <section className="rounded-lg border border-[#232336] bg-[#0e0e16] p-6 space-y-3">
        <h2 className="text-base font-semibold text-[#f1f5f9]">
          Documented hardware limitations ({selectedDevice.name})
        </h2>
        <ul className="space-y-2 text-sm text-[#cbd5e1] list-disc pl-5">
          {selectedDevice.keyConstraints.map((note) => (
            <li key={note} className="leading-relaxed">{note}</li>
          ))}
        </ul>
      </section>
    </div>
  );
}
