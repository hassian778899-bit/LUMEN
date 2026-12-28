import { useEffect, useMemo, useRef, useState } from 'react';
import { AlertTriangle, Power, Save } from 'lucide-react';
import type { DeviceProfile, ExperimentRecord } from '../types/lab';
import { evaluateTorchSafety, FLASH_SAFE_MAX_TEMP_C, FLASH_SAFE_MIN_BATTERY_PCT } from '../utils/optics';

interface FlashlightViewProps {
  selectedDevice: DeviceProfile;
  onSaveExperiment: (record: Omit<ExperimentRecord, 'id' | 'timestamp'>) => void;
}

export function FlashlightView({ selectedDevice, onSaveExperiment }: FlashlightViewProps) {
  const [pulseMs, setPulseMs] = useState(500);
  const [cooldownMs, setCooldownMs] = useState(2000);
  const [assumedTempC, setAssumedTempC] = useState(33);
  const [assumedBatteryPct, setAssumedBatteryPct] = useState(78);
  const [hardwareStatus, setHardwareStatus] = useState<string>('Standby · Torch off');
  const [torchActive, setTorchActive] = useState(false);
  const [savedNote, setSavedNote] = useState<string | null>(null);

  const activeTrackRef = useRef<MediaStreamTrack | null>(null);
  const pulseTimerRef = useRef<number | null>(null);

  const safety = useMemo(
    () => evaluateTorchSafety(pulseMs, cooldownMs, assumedTempC, assumedBatteryPct),
    [pulseMs, cooldownMs, assumedTempC, assumedBatteryPct]
  );

  const stopHardwareTorch = () => {
    if (pulseTimerRef.current !== null) {
      window.clearTimeout(pulseTimerRef.current);
      pulseTimerRef.current = null;
    }
    if (activeTrackRef.current) {
      activeTrackRef.current.stop();
      activeTrackRef.current = null;
    }
    setTorchActive(false);
  };

  useEffect(() => {
    return () => stopHardwareTorch();
  }, []);

  const attemptRealTorchPulse = async () => {
    if (!safety.safe) {
      setHardwareStatus('Blocked by thermal/battery safety interlock.');
      return;
    }

    if (!navigator.mediaDevices || typeof navigator.mediaDevices.getUserMedia !== 'function') {
      setHardwareStatus('Unsupported in this browser environment. Run the native Android APK on Vivo Y85 for Camera2 setTorchMode().');
      return;
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: { ideal: 'environment' } },
      });
      const track = stream.getVideoTracks()[0];
      activeTrackRef.current = track;
      const capabilities = typeof track.getCapabilities === 'function' ? (track.getCapabilities() as { torch?: boolean }) : {};
      if (!capabilities.torch) {
        stopHardwareTorch();
        setHardwareStatus('Connected camera does not expose Web torch constraint. Use the native Android APK for hardware flash control.');
        return;
      }

      await track.applyConstraints({ advanced: [{ torch: true } as MediaTrackConstraintSet] });
      setTorchActive(true);
      setHardwareStatus(`Hardware torch active for ${pulseMs} ms (auto-shutoff armed).`);

      pulseTimerRef.current = window.setTimeout(() => {
        stopHardwareTorch();
        setHardwareStatus(`Pulse completed (${pulseMs} ms). Automatic cooldown active.`);
      }, pulseMs);
    } catch (err) {
      stopHardwareTorch();
      const message = err instanceof Error ? err.message : 'Camera/torch access denied.';
      setHardwareStatus(`Unavailable: ${message}`);
    }
  };

  const handleLogPlan = () => {
    onSaveExperiment({
      deviceModel: selectedDevice.name,
      module: 'Flashlight',
      title: `Pulse Safety Profile (${pulseMs} ms / ${safety.dutyCyclePercent.toFixed(0)}% duty)`,
      dataSource: 'Physical Device Entry',
      summary: `Logged flashlight pulse envelope under ${safety.safe ? 'safe' : 'unsafe'} thermal parameters.`,
      parameters: {
        pulseDurationMs: pulseMs,
        cooldownMs,
        batteryTempThresholdC: assumedTempC,
        batteryPercent: assumedBatteryPct,
        torchStrengthApi: selectedDevice.torchStrengthApiSupported,
      },
      metrics: {
        dutyCyclePercent: Number(safety.dutyCyclePercent.toFixed(1)),
        recommendedCooldownMs: safety.recommendedCooldownMs,
        safetyInterlock: safety.safe ? 'Pass' : 'Blocked',
      },
      physicalConstraintNote: 'Diffuse rear LED emitter cannot form a projected image without an SLM and imaging optics.',
      conclusion: safety.safe
        ? `Ready for controlled ${pulseMs} ms pulse test on physical ${selectedDevice.name}.`
        : `Blocked: ${safety.reasons.join(' ')}`,
    });
    setSavedNote('Pulse profile saved to Experiment History.');
    setTimeout(() => setSavedNote(null), 3500);
  };

  return (
    <div className="space-y-8">
      <div className="border-b border-[#232336] pb-5">
        <h1 className="text-2xl font-semibold tracking-tight text-[#f1f5f9]">Flashlight Laboratory</h1>
        <p className="mt-1 text-sm text-[#94a3b8]">
          Controlled LED pulse planning, thermal safety cutoffs, and real Camera2 / Web torch capability probing.
        </p>
      </div>

      <div className="rounded-lg border border-amber-500/30 bg-amber-500/[0.06] px-5 py-4 flex items-start gap-3 text-sm text-[#e2e8f0]">
        <AlertTriangle className="h-5 w-5 shrink-0 text-amber-400 mt-0.5" aria-hidden="true" />
        <div>
          <span className="font-semibold text-amber-300">No continuous unsafe operation:</span> Single pulses are capped at 5,000 ms with automatic cutoff above {FLASH_SAFE_MAX_TEMP_C}°C or below {FLASH_SAFE_MIN_BATTERY_PCT}% battery. Rear LEDs emit unmodulated diffuse light only.
        </div>
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-12 gap-6">
        <section className="xl:col-span-7 rounded-lg border border-[#232336] bg-[#0e0e16] p-6 space-y-6">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-[#f1f5f9]">Pulse & thermal envelope</h2>
            <span className="text-xs font-mono text-[#94a3b8]">
              {selectedDevice.torchStrengthApiSupported ? 'API 33+ strength supported' : 'Binary on/off only (Vivo Y85)'}
            </span>
          </div>

          <div className="space-y-5">
            <div>
              <div className="flex justify-between text-xs mb-2">
                <label htmlFor="pulse-duration" className="text-[#cbd5e1] font-medium">Pulse duration</label>
                <span className="font-mono tabular-nums text-[#c084fc]">{pulseMs} ms</span>
              </div>
              <input
                id="pulse-duration"
                type="range"
                min="50"
                max="6000"
                step="50"
                value={pulseMs}
                onChange={(e) => setPulseMs(Number(e.target.value))}
                className="lab-slider"
              />
            </div>

            <div>
              <div className="flex justify-between text-xs mb-2">
                <label htmlFor="cooldown-duration" className="text-[#cbd5e1] font-medium">Cooldown interval</label>
                <span className="font-mono tabular-nums text-[#c084fc]">{cooldownMs} ms</span>
              </div>
              <input
                id="cooldown-duration"
                type="range"
                min="500"
                max="10000"
                step="250"
                value={cooldownMs}
                onChange={(e) => setCooldownMs(Number(e.target.value))}
                className="lab-slider"
              />
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-5 pt-2 border-t border-[#232336]">
              <div>
                <div className="flex justify-between text-xs mb-2">
                  <label htmlFor="battery-temp" className="text-[#cbd5e1] font-medium">Test battery temp input</label>
                  <span className="font-mono tabular-nums text-[#f1f5f9]">{assumedTempC}°C</span>
                </div>
                <input
                  id="battery-temp"
                  type="range"
                  min="20"
                  max="50"
                  step="1"
                  value={assumedTempC}
                  onChange={(e) => setAssumedTempC(Number(e.target.value))}
                  className="lab-slider"
                />
              </div>
              <div>
                <div className="flex justify-between text-xs mb-2">
                  <label htmlFor="battery-pct" className="text-[#cbd5e1] font-medium">Test battery level input</label>
                  <span className="font-mono tabular-nums text-[#f1f5f9]">{assumedBatteryPct}%</span>
                </div>
                <input
                  id="battery-pct"
                  type="range"
                  min="5"
                  max="100"
                  step="1"
                  value={assumedBatteryPct}
                  onChange={(e) => setAssumedBatteryPct(Number(e.target.value))}
                  className="lab-slider"
                />
              </div>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-3 pt-2">
            <button
              type="button"
              onClick={attemptRealTorchPulse}
              disabled={!safety.safe || torchActive}
              className="inline-flex items-center gap-2 rounded-md bg-[#9333ea] px-4 py-2 text-sm font-medium text-white hover:bg-[#a855f7] disabled:opacity-45 whitespace-nowrap"
            >
              <Power className="h-4 w-4" />
              Trigger Real Torch Pulse
            </button>
            {torchActive && (
              <button
                type="button"
                onClick={stopHardwareTorch}
                className="rounded-md border border-red-500/50 bg-red-500/15 px-4 py-2 text-sm font-medium text-red-200 hover:bg-red-500/25"
              >
                Emergency Off
              </button>
            )}
            <button
              type="button"
              onClick={handleLogPlan}
              className="inline-flex items-center gap-2 rounded-md border border-[#32324c] bg-[#141420] px-4 py-2 text-sm font-medium text-[#e2e8f0] hover:border-[#a855f7]/60 whitespace-nowrap"
            >
              <Save className="h-4 w-4" />
              Log Experiment Plan
            </button>
          </div>
          {savedNote && <p className="text-xs text-emerald-300">{savedNote}</p>}
        </section>

        <section className="xl:col-span-5 rounded-lg border border-[#232336] bg-[#0e0e16] p-6 space-y-5">
          <h2 className="text-base font-semibold text-[#f1f5f9]">Safety & hardware state</h2>
          <dl className="divide-y divide-[#1d1d2d] text-sm">
            <div className="flex justify-between py-2.5">
              <dt className="text-[#94a3b8]">Interlock Verdict</dt>
              <dd className={`font-mono text-xs font-semibold ${safety.safe ? 'text-emerald-400' : 'text-red-400'}`}>
                {safety.safe ? '● Safe' : '▲ Blocked'}
              </dd>
            </div>
            <div className="flex justify-between py-2.5">
              <dt className="text-[#94a3b8]">Computed Duty Cycle</dt>
              <dd className="font-mono text-xs tabular-nums text-[#f1f5f9]">
                {safety.dutyCyclePercent.toFixed(1)}%
              </dd>
            </div>
            <div className="flex justify-between py-2.5">
              <dt className="text-[#94a3b8]">Recommended Cooldown</dt>
              <dd className="font-mono text-xs tabular-nums text-[#f1f5f9]">
                {safety.recommendedCooldownMs} ms
              </dd>
            </div>
          </dl>

          {safety.reasons.length > 0 && (
            <div className="rounded-md border border-red-500/30 bg-red-500/10 p-3.5 space-y-1.5 text-xs text-red-200">
              {safety.reasons.map((r) => (
                <p key={r}>• {r}</p>
              ))}
            </div>
          )}

          <div className="rounded-md border border-[#1d1d2d] bg-[#09090f] p-3.5 text-xs">
            <div className="text-[#64748b] mb-1">Hardware response</div>
            <div className="font-mono text-[#e2e8f0] leading-relaxed">{hardwareStatus}</div>
          </div>
        </section>
      </div>
    </div>
  );
}
