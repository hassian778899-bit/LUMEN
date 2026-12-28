import { useMemo, useState } from 'react';
import { ArrowRight, AlertTriangle } from 'lucide-react';
import type { BrowserProbeResult, DeviceProfile, ExperimentRecord, LabModuleId } from '../types/lab';
import { DEVICE_PROFILES, OPTICAL_CONSTRAINTS_SUMMARY } from '../data/deviceProfiles';
import { calculateInverseSquareLux, estimateUnfocusedDisplayLux } from '../utils/optics';

interface DashboardViewProps {
  selectedDevice: DeviceProfile;
  onSelectDevice: (id: DeviceProfile['id']) => void;
  browserProbe: BrowserProbeResult | null;
  experiments: ExperimentRecord[];
  onNavigate: (module: LabModuleId) => void;
}

export function DashboardView({
  selectedDevice,
  onSelectDevice,
  browserProbe,
  experiments,
  onNavigate,
}: DashboardViewProps) {
  const [wallDistanceM, setWallDistanceM] = useState(1.0);

  const theoreticalFlux = useMemo(() => {
    // Typical 6.26" smartphone screen surface ≈ 0.068m x 0.144m, ~450 nits class
    const screenLux = estimateUnfocusedDisplayLux(450, 0.068, 0.144, wallDistanceM);
    // Representative ~20 candela diffuse rear smartphone LED flash (theoretical estimate)
    const ledLux = calculateInverseSquareLux(20, wallDistanceM);
    return { screenLux, ledLux };
  }, [wallDistanceM]);

  const moduleCoverage = [
    { name: 'Hardware Diagnostics', state: browserProbe ? 'Probe Ready' : 'Spec Loaded', detail: 'Camera2, sensors, display & USB APIs', target: 'diagnostics' as LabModuleId },
    { name: 'Flashlight Laboratory', state: 'Safety Interlocked', detail: 'Timed pulse ceiling & thermal cutoff', target: 'flashlight' as LabModuleId },
    { name: 'Camera Laboratory', state: browserProbe?.cameraApiAvailable ? 'API Available' : 'Upload Ready', detail: 'BT.709 histogram & Laplacian focus', target: 'camera' as LabModuleId },
    { name: 'Display Laboratory', state: 'Patterns Ready', detail: 'ANSI contrast, grid & readability targets', target: 'display' as LabModuleId },
    { name: 'Laptop Connection', state: 'LAN / ADB Ready', detail: 'No Bluetooth video streaming', target: 'connectivity' as LabModuleId },
    { name: 'Native Android APK', state: 'Kotlin / Compose', detail: 'minSdk 27 (Android 8.1 Vivo Y85)', target: 'android-code' as LabModuleId },
  ];

  // Generate clean SVG inverse-square decay curve points (0.25m to 3.0m)
  const decayPoints = useMemo(() => {
    const samples = Array.from({ length: 24 }, (_, idx) => {
      const d = 0.25 + (idx / 23) * 2.75;
      const lux = estimateUnfocusedDisplayLux(450, 0.068, 0.144, d);
      return { d, lux };
    });
    const maxLux = samples[0].lux;
    const w = 520;
    const h = 150;
    const path = samples
      .map((pt, i) => {
        const x = ((pt.d - 0.25) / 2.75) * w;
        const y = h - Math.min(1, pt.lux / maxLux) * (h - 16) - 8;
        return `${i === 0 ? 'M' : 'L'} ${x.toFixed(1)} ${y.toFixed(1)}`;
      })
      .join(' ');
    const markerX = ((wallDistanceM - 0.25) / 2.75) * w;
    const markerLux = estimateUnfocusedDisplayLux(450, 0.068, 0.144, wallDistanceM);
    const markerY = h - Math.min(1, markerLux / maxLux) * (h - 16) - 8;
    return { path, markerX, markerY, maxLux, w, h };
  }, [wallDistanceM]);

  return (
    <div className="space-y-8">
      <section className="flex flex-col gap-5 xl:flex-row xl:items-end xl:justify-between border-b border-[#232336] pb-6">
        <div className="max-w-3xl space-y-2">
          <p className="text-xs font-medium text-[#c084fc]">
            Hardware Feasibility Research · Zero Additional Optics
          </p>
          <h1 className="text-3xl sm:text-4xl font-semibold tracking-tight text-[#f1f5f9] [text-wrap:balance]">
            Smartphone optical projection laboratory
          </h1>
          <p className="text-sm sm:text-base text-[#94a3b8] leading-relaxed">
            Investigating the physical maximum capability of the Vivo Y85, Samsung Galaxy, and Infinix handsets
            using only existing LED flash, cameras, displays, sensors, and Wi-Fi/USB links.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() => onNavigate('diagnostics')}
            className="inline-flex items-center gap-2 rounded-md bg-[#9333ea] px-4 py-2 text-sm font-medium text-white hover:bg-[#a855f7] transition-colors whitespace-nowrap shrink-0"
          >
            Run Hardware Probe
            <ArrowRight className="h-4 w-4" aria-hidden="true" />
          </button>
          <button
            type="button"
            onClick={() => onNavigate('android-code')}
            className="inline-flex items-center gap-2 rounded-md border border-[#32324c] bg-[#0e0e16] px-4 py-2 text-sm font-medium text-[#e2e8f0] hover:border-[#a855f7]/60 hover:text-white transition-colors whitespace-nowrap shrink-0"
          >
            Inspect Android Project
          </button>
        </div>
      </section>

      {/* Physical Constraint Notice (flat hairline card, zero thick left border) */}
      <section
        aria-label="Physical constraint statement"
        className="rounded-lg border border-amber-500/30 bg-amber-500/[0.06] px-5 py-4 flex items-start gap-3"
      >
        <AlertTriangle className="h-5 w-5 shrink-0 text-amber-400 mt-0.5" aria-hidden="true" />
        <div className="text-sm leading-relaxed text-[#e2e8f0]">
          <span className="font-semibold text-amber-300">Physical constraint:</span>{' '}
          {OPTICAL_CONSTRAINTS_SUMMARY}
        </div>
      </section>

      {/* Target Device Selector */}
      <section className="space-y-3">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2">
          <h2 className="text-base font-semibold text-[#f1f5f9]">Target device profile</h2>
          <span className="text-xs text-[#64748b]">
            Provenance: {selectedDevice.dataProvenance}
          </span>
        </div>
        <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
          {DEVICE_PROFILES.map((profile) => {
            const active = selectedDevice.id === profile.id;
            return (
              <button
                key={profile.id}
                type="button"
                onClick={() => onSelectDevice(profile.id)}
                className={`text-left rounded-lg border p-4 transition-colors ${
                  active
                    ? 'border-[#a855f7] bg-[#9333ea]/12'
                    : 'border-[#232336] bg-[#0e0e16] hover:border-[#32324c]'
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="text-sm font-semibold text-[#f1f5f9]">{profile.name}</span>
                  <span className="font-mono text-xs tabular-nums text-[#c084fc]">
                    API {profile.apiLevel}
                  </span>
                </div>
                <p className="mt-1.5 text-xs text-[#94a3b8]">
                  {profile.androidVersion} · {profile.displayResolution}
                </p>
                <p className="mt-1 text-xs text-[#64748b] truncate">{profile.usbStandard}</p>
              </button>
            );
          })}
        </div>
      </section>

      {/* Quantitative Overview Strip */}
      <section className="grid grid-cols-2 lg:grid-cols-4 border border-[#232336] rounded-lg bg-[#0e0e16] divide-y lg:divide-y-0 lg:divide-x divide-[#232336]">
        <div className="p-5">
          <div className="text-xs text-[#64748b]">Target Resolution</div>
          <div className="mt-1.5 font-mono text-xl font-semibold tabular-nums text-[#f1f5f9]">
            {selectedDevice.displayWidth}×{selectedDevice.displayHeight}
          </div>
          <div className="mt-1 text-xs text-[#94a3b8]">{selectedDevice.panelType}</div>
        </div>
        <div className="p-5">
          <div className="text-xs text-[#64748b]">Torch Strength API</div>
          <div className="mt-1.5 font-mono text-xl font-semibold text-[#f1f5f9]">
            {selectedDevice.torchStrengthApiSupported ? 'Multi-step' : 'Binary only'}
          </div>
          <div className="mt-1 text-xs text-[#94a3b8]">
            {selectedDevice.torchStrengthApiSupported ? 'Android 13+ API' : 'Requires API 33+'}
          </div>
        </div>
        <div className="p-5">
          <div className="text-xs text-[#64748b]">DisplayPort Alt Mode</div>
          <div className="mt-1.5 font-mono text-xl font-semibold text-[#f1f5f9]">
            {selectedDevice.supportsDisplayPortAltMode ? 'Supported' : 'Unsupported'}
          </div>
          <div className="mt-1 text-xs text-[#94a3b8]">{selectedDevice.usbStandard.split('(')[0].trim()}</div>
        </div>
        <div className="p-5">
          <div className="text-xs text-[#64748b]">Recorded Runs</div>
          <div className="mt-1.5 font-mono text-xl font-semibold tabular-nums text-[#c084fc]">
            {experiments.length}
          </div>
          <div className="mt-1 text-xs text-[#94a3b8]">Local browser storage</div>
        </div>
      </section>

      {/* Split Analytical Stage: Optical Decay Model + Module Status Matrix */}
      <section className="grid grid-cols-1 xl:grid-cols-12 gap-6 items-stretch">
        <div className="xl:col-span-7 rounded-lg border border-[#232336] bg-[#0e0e16] p-6 flex flex-col justify-between gap-5">
          <div className="space-y-1">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h2 className="text-base font-semibold text-[#f1f5f9]">
                Inverse-square illuminance model
              </h2>
              <span className="text-xs font-mono text-[#64748b]">Theoretical Estimate · No Lens</span>
            </div>
            <p className="text-xs text-[#94a3b8]">
              Calculated surface illuminance from a bare ~450 cd/m² smartphone display vs. a ~20 cd diffuse rear LED flash.
            </p>
          </div>

          <div className="w-full overflow-hidden rounded-md bg-[#09090f] border border-[#1d1d2d] p-4">
            <svg viewBox={`0 0 ${decayPoints.w} ${decayPoints.h}`} className="w-full h-36" role="img" aria-label="Inverse square illuminance decay curve">
              {[0.25, 0.5, 0.75].map((fraction) => (
                <line
                  key={fraction}
                  x1={0}
                  x2={decayPoints.w}
                  y1={fraction * decayPoints.h}
                  y2={fraction * decayPoints.h}
                  stroke="#1f1f30"
                  strokeWidth="1"
                />
              ))}
              <path
                d={decayPoints.path}
                fill="none"
                stroke="#a855f7"
                strokeWidth="2"
              />
              <line
                x1={decayPoints.markerX}
                x2={decayPoints.markerX}
                y1={0}
                y2={decayPoints.h}
                stroke="#c084fc"
                strokeWidth="1"
                strokeDasharray="4 4"
              />
              <circle
                cx={decayPoints.markerX}
                cy={decayPoints.markerY}
                r="5"
                fill="#a855f7"
                stroke="#f5f3ff"
                strokeWidth="1.5"
              />
            </svg>
            <div className="mt-2 flex items-center justify-between text-[11px] font-mono text-[#64748b] tabular-nums">
              <span>0.25 m</span>
              <span>1.00 m</span>
              <span>2.00 m</span>
              <span>3.00 m</span>
            </div>
          </div>

          <div className="space-y-3">
            <div className="flex items-center justify-between text-xs">
              <label htmlFor="wall-distance-slider" className="text-[#cbd5e1] font-medium">
                Wall distance
              </label>
              <span className="font-mono tabular-nums text-[#c084fc]">
                {wallDistanceM.toFixed(2)} m
              </span>
            </div>
            <input
              id="wall-distance-slider"
              type="range"
              min="0.25"
              max="3.0"
              step="0.05"
              value={wallDistanceM}
              onChange={(e) => setWallDistanceM(Number(e.target.value))}
              className="lab-slider"
            />
            <div className="grid grid-cols-2 gap-4 pt-2 border-t border-[#232336] text-xs">
              <div>
                <div className="text-[#64748b]">Bare Display Est.</div>
                <div className="mt-0.5 font-mono text-base font-semibold tabular-nums text-[#f1f5f9]">
                  {theoreticalFlux.screenLux.toFixed(2)} lx
                </div>
              </div>
              <div>
                <div className="text-[#64748b]">Diffuse LED Est. (no image)</div>
                <div className="mt-0.5 font-mono text-base font-semibold tabular-nums text-[#f1f5f9]">
                  {theoreticalFlux.ledLux.toFixed(1)} lx
                </div>
              </div>
            </div>
          </div>
        </div>

        <div className="xl:col-span-5 rounded-lg border border-[#232336] bg-[#0e0e16] p-6 flex flex-col">
          <h2 className="text-base font-semibold text-[#f1f5f9] mb-4">Laboratory modules</h2>
          <div className="divide-y divide-[#1d1d2d] flex-1">
            {moduleCoverage.map((mod) => (
              <button
                key={mod.name}
                type="button"
                onClick={() => onNavigate(mod.target)}
                className="flex w-full items-center justify-between gap-3 py-3 text-left group hover:bg-[#141420]/60 -mx-2 px-2 rounded transition-colors"
              >
                <div className="min-w-0">
                  <div className="text-sm font-medium text-[#e2e8f0] group-hover:text-white truncate">
                    {mod.name}
                  </div>
                  <div className="text-xs text-[#64748b] truncate">{mod.detail}</div>
                </div>
                <span className="text-xs font-mono text-[#c084fc] whitespace-nowrap shrink-0">
                  {mod.state}
                </span>
              </button>
            ))}
          </div>
        </div>
      </section>

      {/* Recent Experiment Results */}
      <section className="rounded-lg border border-[#232336] bg-[#0e0e16] p-6 space-y-4">
        <div className="flex items-center justify-between gap-4">
          <h2 className="text-base font-semibold text-[#f1f5f9]">Recent experiment logs</h2>
          <button
            type="button"
            onClick={() => onNavigate('history')}
            className="text-xs font-medium text-[#c084fc] hover:text-[#d8b4fe] whitespace-nowrap"
          >
            View all history
          </button>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead>
              <tr className="border-b border-[#232336] text-xs text-[#64748b]">
                <th className="py-2 pr-4 font-medium">Experiment</th>
                <th className="py-2 px-4 font-medium">Module</th>
                <th className="py-2 px-4 font-medium">Device</th>
                <th className="py-2 px-4 font-medium">Provenance</th>
                <th className="py-2 pl-4 font-medium text-right">Date</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#1d1d2d]">
              {experiments.slice(0, 5).map((exp) => (
                <tr key={exp.id} className="hover:bg-[#141420]/50">
                  <td className="py-3 pr-4 font-medium text-[#e2e8f0]">{exp.title}</td>
                  <td className="py-3 px-4 text-[#94a3b8]">{exp.module}</td>
                  <td className="py-3 px-4 text-[#94a3b8]">{exp.deviceModel}</td>
                  <td className="py-3 px-4 text-xs text-[#c084fc]">{exp.dataSource}</td>
                  <td className="py-3 pl-4 font-mono text-xs tabular-nums text-[#64748b] text-right whitespace-nowrap">
                    {new Date(exp.timestamp).toLocaleDateString()}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
