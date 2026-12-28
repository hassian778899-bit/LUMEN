import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Bluetooth,
  Camera,
  Cast,
  ChevronRight,
  Code2,
  Cpu,
  FlaskConical,
  History,
  Home,
  Monitor,
  RefreshCw,
  Save,
  Settings,
  Trash2,
  Upload,
  Usb,
  Wifi,
  Zap,
} from 'lucide-react';
import type { AndroidFileEntry, BrowserProbeResult, ExperimentRecord } from './types/lab';
import { DEVICE_PROFILES } from './data/deviceProfiles';
import { runLiveBrowserProbe } from './utils/browserProbe';
import { loadExperiments, saveExperiments } from './utils/storage';
import {
  analyzeRgbaBuffer,
  calculateInverseSquareLux,
  estimateUnfocusedDisplayLux,
  evaluateTorchSafety,
} from './utils/optics';
import { LumenLogoSvg } from './components/LumenLogo';

type PrimaryTab = 'home' | 'connect' | 'lab' | 'history';
type MobileRoute =
  | PrimaryTab
  | 'settings'
  | 'flashlight'
  | 'camera'
  | 'display'
  | 'diagnostics'
  | 'feasibility'
  | 'android-files';

type DisplayPattern = 'bars' | 'ansi' | 'white' | 'black' | 'grid';

export default function App() {
  const [route, setRoute] = useState<MobileRoute>('home');
  const [deviceId, setDeviceId] = useState<'vivo-y85' | 'samsung-a-series' | 'infinix-hot'>('vivo-y85');
  const [browserProbe, setBrowserProbe] = useState<BrowserProbeResult | null>(null);
  const [experiments, setExperiments] = useState<ExperimentRecord[]>(() => loadExperiments());
  const [toast, setToast] = useState<string | null>(null);

  // Flashlight state
  const [pulseMs, setPulseMs] = useState(500);
  const [tempC, setTempC] = useState(33);
  const [batteryPct, setBatteryPct] = useState(78);
  const [torchStatus, setTorchStatus] = useState('Standby · Rear LED off');

  // Camera state
  const [cameraStats, setCameraStats] = useState<{ mean: number; contrast: number; sharpness: number } | null>(null);
  const [cameraMsg, setCameraMsg] = useState('Camera permission is requested only when you start the preview.');
  const cameraCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const cameraInputRef = useRef<HTMLInputElement | null>(null);

  // Display state
  const [pattern, setPattern] = useState<DisplayPattern>('bars');
  const [brightnessPct, setBrightnessPct] = useState(100);
  const displayCanvasRef = useRef<HTMLCanvasElement | null>(null);

  // Connect state
  const [streamActive, setStreamActive] = useState(false);
  const [connectNote, setConnectNote] = useState('No laptop video stream connected.');
  const [btNote, setBtNote] = useState('Bluetooth is restricted to control/data channels — not video.');
  const streamVideoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);

  // Feasibility state
  const [distanceM, setDistanceM] = useState(1.0);

  // Android files viewer
  const [androidFiles, setAndroidFiles] = useState<AndroidFileEntry[]>([]);
  const [selectedAndroidPath, setSelectedAndroidPath] = useState<string | null>(null);

  const activeDevice = DEVICE_PROFILES.find((d) => d.id === deviceId) ?? DEVICE_PROFILES[0];

  const notify = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => setToast(null), 2600);
  };

  const refreshProbe = useCallback(async () => {
    const result = await runLiveBrowserProbe();
    setBrowserProbe(result);
  }, []);

  useEffect(() => {
    refreshProbe();
  }, [refreshProbe]);

  useEffect(() => {
    saveExperiments(experiments);
  }, [experiments]);

  useEffect(() => {
    return () => {
      if (streamRef.current) {
        streamRef.current.getTracks().forEach((t) => t.stop());
      }
    };
  }, []);

  useEffect(() => {
    if (route !== 'android-files' || androidFiles.length > 0) return;
    fetch('/api/android-files')
      .then((res) => res.json())
      .then((data) => {
        const list = (data.files ?? []) as AndroidFileEntry[];
        setAndroidFiles(list);
        const preferred = list.find((f) => f.name === 'HomeScreen.kt') ?? list[0];
        if (preferred) setSelectedAndroidPath(preferred.path);
      })
      .catch(() => {});
  }, [route, androidFiles.length]);

  useEffect(() => {
    if (route !== 'display') return;
    const canvas = displayCanvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    const w = 720;
    const h = 440;
    canvas.width = w;
    canvas.height = h;
    const c = (r: number, g: number, b: number) => {
      const f = brightnessPct / 100;
      return `rgb(${Math.round(r * f)},${Math.round(g * f)},${Math.round(b * f)})`;
    };
    if (pattern === 'white') {
      ctx.fillStyle = c(255, 255, 255);
      ctx.fillRect(0, 0, w, h);
    } else if (pattern === 'black') {
      ctx.fillStyle = '#000000';
      ctx.fillRect(0, 0, w, h);
    } else if (pattern === 'bars') {
      const colors: [number, number, number][] = [
        [255, 255, 255], [255, 255, 0], [0, 255, 255], [0, 255, 0],
        [255, 0, 255], [255, 0, 0], [0, 0, 255], [0, 0, 0],
      ];
      const bw = w / colors.length;
      colors.forEach(([r, g, b], i) => {
        ctx.fillStyle = c(r, g, b);
        ctx.fillRect(i * bw, 0, bw + 1, h);
      });
    } else if (pattern === 'ansi') {
      const cw = w / 4;
      const ch = h / 4;
      for (let r = 0; r < 4; r++) {
        for (let col = 0; col < 4; col++) {
          ctx.fillStyle = (r + col) % 2 === 0 ? c(255, 255, 255) : '#000';
          ctx.fillRect(col * cw, r * ch, cw + 1, ch + 1);
        }
      }
    } else {
      ctx.fillStyle = '#06060a';
      ctx.fillRect(0, 0, w, h);
      ctx.strokeStyle = c(168, 85, 247);
      ctx.lineWidth = 1.5;
      for (let x = 0; x <= w; x += 48) {
        ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, h); ctx.stroke();
      }
      for (let y = 0; y <= h; y += 48) {
        ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(w, y); ctx.stroke();
      }
    }
  }, [route, pattern, brightnessPct]);

  const addRecord = (rec: Omit<ExperimentRecord, 'id' | 'timestamp'>) => {
    setExperiments((prev) => [
      { ...rec, id: `lumen-${Date.now()}`, timestamp: new Date().toISOString() },
      ...prev,
    ]);
    notify('Saved to History');
  };

  const torchSafety = useMemo(
    () => evaluateTorchSafety(pulseMs, 2000, tempC, batteryPct),
    [pulseMs, tempC, batteryPct]
  );

  const luxScreen = useMemo(
    () => estimateUnfocusedDisplayLux(450, 0.068, 0.144, distanceM),
    [distanceM]
  );
  const luxLed = useMemo(() => calculateInverseSquareLux(20, distanceM), [distanceM]);

  const handleUploadPhoto = (file: File) => {
    const url = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () => {
      const canvas = cameraCanvasRef.current;
      if (canvas) {
        const scale = Math.min(1, 640 / Math.max(img.naturalWidth, img.naturalHeight));
        canvas.width = Math.max(1, Math.round(img.naturalWidth * scale));
        canvas.height = Math.max(1, Math.round(img.naturalHeight * scale));
        const ctx = canvas.getContext('2d');
        if (ctx) {
          ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
          const stats = analyzeRgbaBuffer(
            ctx.getImageData(0, 0, canvas.width, canvas.height).data,
            canvas.width,
            canvas.height,
            2
          );
          setCameraStats({
            mean: stats.meanLuminance,
            contrast: stats.contrastRatio,
            sharpness: stats.sharpnessLaplacianVariance,
          });
          setCameraMsg(`Analyzed real image (${canvas.width}×${canvas.height})`);
        }
      }
      URL.revokeObjectURL(url);
    };
    img.src = url;
  };

  const startScreenShare = async () => {
    if (!navigator.mediaDevices || typeof navigator.mediaDevices.getDisplayMedia !== 'function') {
      setConnectNote('Screen capture unavailable in this browser. Use Wi-Fi TCP receiver in the native Android APK.');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getDisplayMedia({ video: true, audio: false });
      streamRef.current = stream;
      if (streamVideoRef.current) {
        streamVideoRef.current.srcObject = stream;
        await streamVideoRef.current.play();
      }
      setStreamActive(true);
      setConnectNote('Receiving video on screen (display only — not projected onto a wall).');
    } catch {
      setConnectNote('Screen sharing was canceled or denied.');
    }
  };

  const stopScreenShare = () => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    setStreamActive(false);
    setConnectNote('Stream stopped.');
  };

  const showBottomBar = route === 'home' || route === 'connect' || route === 'lab' || route === 'history';
  const selectedAndroidFile = androidFiles.find((f) => f.path === selectedAndroidPath) ?? null;

  const SubHeader = ({ title, backTo }: { title: string; backTo: MobileRoute }) => (
    <header className="flex items-center gap-2 px-2 py-3">
      <button
        type="button"
        onClick={() => setRoute(backTo)}
        aria-label="Back"
        className="flex h-10 w-10 items-center justify-center rounded-full text-[#94a3b8] hover:bg-[#171722] hover:text-white"
      >
        <ArrowLeft className="h-5 w-5" />
      </button>
      <h1 className="text-lg font-semibold tracking-tight text-[#f4f4f8]">{title}</h1>
    </header>
  );

  return (
    <div className="min-h-screen w-full bg-[#050508] sm:py-5 sm:px-4 flex justify-center">
      {/* Portrait smartphone container — edge-to-edge on real phones, centered mobile viewport on desktop */}
      <div className="relative flex flex-col w-full sm:max-w-[420px] min-h-screen sm:min-h-[844px] sm:max-h-[900px] sm:rounded-[28px] sm:border sm:border-[#232336] bg-[#07070b] text-[#f4f4f8] overflow-hidden shadow-2xl">
        <main className="flex-1 overflow-y-auto px-4 pb-6">
          {/* HOME */}
          {route === 'home' && (
            <div className="space-y-4 pt-5">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-3">
                  <LumenLogoSvg size={40} />
                  <div>
                    <h1 className="text-xl font-semibold tracking-tight leading-none text-[#f4f4f8]">LUMEN</h1>
                    <p className="mt-1 text-xs text-[#94a3b8]">Beyond the limits of light.</p>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => setRoute('settings')}
                  aria-label="Settings"
                  className="flex h-10 w-10 items-center justify-center rounded-full text-[#94a3b8] hover:bg-[#171722] hover:text-white"
                >
                  <Settings className="h-5 w-5" />
                </button>
              </div>

              <section className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-2">
                <div className="text-[11px] font-medium text-[#94a3b8]">Target handset profile</div>
                <div className="text-base font-semibold text-[#f4f4f8]">{activeDevice.name}</div>
                <div className="text-xs text-[#94a3b8] font-mono tabular-nums">
                  API {activeDevice.apiLevel} · {activeDevice.displayResolution}
                </div>
                <div className="text-xs text-[#22c55e]">● Profile loaded · Verify on Android APK</div>
              </section>

              <section className="space-y-2">
                <h2 className="text-sm font-semibold text-[#f4f4f8]">Quick hardware tests</h2>
                <div className="grid grid-cols-4 gap-2.5">
                  {[
                    { label: 'Torch', icon: Zap, target: 'flashlight' as MobileRoute },
                    { label: 'Camera', icon: Camera, target: 'camera' as MobileRoute },
                    { label: 'Display', icon: Monitor, target: 'display' as MobileRoute },
                    { label: 'Specs', icon: Cpu, target: 'diagnostics' as MobileRoute },
                  ].map((item) => {
                    const Icon = item.icon;
                    return (
                      <button
                        key={item.label}
                        type="button"
                        onClick={() => setRoute(item.target)}
                        className="flex flex-col items-center justify-center gap-1.5 rounded-2xl border border-[#252538] bg-[#101018] py-3.5 px-2 active:scale-[0.98] hover:border-[#a855f7]/50 transition-colors"
                      >
                        <Icon className="h-5 w-5 text-[#a855f7]" />
                        <span className="text-[11px] font-medium text-[#f4f4f8]">{item.label}</span>
                      </button>
                    );
                  })}
                </div>
              </section>

              <button
                type="button"
                onClick={() => setRoute('connect')}
                className="flex w-full items-center gap-3 rounded-2xl border border-[#252538] bg-[#101018] p-4 text-left hover:border-[#a855f7]/50 transition-colors"
              >
                <Cast className="h-6 w-6 shrink-0 text-[#a855f7]" />
                <div className="min-w-0 flex-1">
                  <div className="text-sm font-semibold text-[#f4f4f8]">Connect laptop</div>
                  <div className="text-xs text-[#94a3b8]">Wi-Fi or USB tunnel. Bluetooth is control-only.</div>
                </div>
                <ChevronRight className="h-4 w-4 text-[#64748b]" />
              </button>

              <button
                type="button"
                onClick={() => setRoute('feasibility')}
                className="flex w-full items-center gap-3 rounded-2xl border border-[#252538] bg-[#101018] p-4 text-left hover:border-[#a855f7]/50 transition-colors"
              >
                <FlaskConical className="h-6 w-6 shrink-0 text-[#a855f7]" />
                <div className="min-w-0 flex-1">
                  <div className="text-sm font-semibold text-[#f4f4f8]">Optical feasibility lab</div>
                  <div className="text-xs text-[#94a3b8]">Compare video reception vs real wall projection.</div>
                </div>
                <ChevronRight className="h-4 w-4 text-[#64748b]" />
              </button>

              <section className="space-y-2.5 pt-1">
                <div className="flex items-center justify-between">
                  <h2 className="text-sm font-semibold text-[#f4f4f8]">Latest results</h2>
                  <button
                    type="button"
                    onClick={() => setRoute('history')}
                    className="text-xs font-medium text-[#a855f7]"
                  >
                    See all ({experiments.length})
                  </button>
                </div>
                {experiments.slice(0, 2).map((exp) => (
                  <div key={exp.id} className="rounded-2xl border border-[#252538] bg-[#101018] p-3.5 space-y-1">
                    <div className="text-sm font-medium text-[#f4f4f8] truncate">{exp.title}</div>
                    <div className="text-xs text-[#94a3b8]">
                      {exp.module} · {exp.dataSource}
                    </div>
                  </div>
                ))}
              </section>
            </div>
          )}

          {/* CONNECT */}
          {route === 'connect' && (
            <div className="space-y-4 pt-5">
              <div>
                <h1 className="text-xl font-semibold text-[#f4f4f8]">Connect</h1>
                <p className="mt-1 text-xs text-[#94a3b8]">Link a laptop to display video on this phone screen.</p>
              </div>

              <section className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-3">
                <div className="flex items-center gap-2 text-sm font-semibold">
                  <Wifi className="h-4 w-4 text-[#a855f7]" />
                  Wi-Fi Receiver (Recommended)
                </div>
                <p className="text-xs text-[#94a3b8]">{connectNote}</p>
                <video
                  ref={streamVideoRef}
                  playsInline
                  muted
                  className={`w-full rounded-xl border border-[#252538] bg-black aspect-video object-contain ${streamActive ? 'block' : 'hidden'}`}
                />
                <div className="flex gap-2">
                  {!streamActive ? (
                    <button
                      type="button"
                      onClick={startScreenShare}
                      className="flex-1 rounded-xl bg-[#9333ea] py-2.5 text-xs font-semibold text-white hover:bg-[#a855f7]"
                    >
                      Test Screen Receiver
                    </button>
                  ) : (
                    <button
                      type="button"
                      onClick={stopScreenShare}
                      className="flex-1 rounded-xl border border-red-500/40 bg-red-500/15 py-2.5 text-xs font-semibold text-red-200"
                    >
                      Stop Stream
                    </button>
                  )}
                </div>
              </section>

              <section className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-2">
                <div className="flex items-center gap-2 text-sm font-semibold">
                  <Usb className="h-4 w-4 text-[#a855f7]" />
                  USB Connection
                </div>
                <p className="text-xs text-[#94a3b8] leading-relaxed">
                  {activeDevice.name} lacks DisplayPort Alt Mode — {activeDevice.usbStandard}. Wired streaming uses ADB reverse:
                </p>
                <div className="rounded-lg bg-[#07070b] border border-[#232336] px-3 py-2 font-mono text-[11px] text-[#e9d5ff]">
                  adb reverse tcp:8080 tcp:8080
                </div>
              </section>

              <section className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-2">
                <div className="flex items-center gap-2 text-sm font-semibold">
                  <Bluetooth className="h-4 w-4 text-[#a855f7]" />
                  Bluetooth (Control & Data Only)
                </div>
                <p className="text-xs text-amber-300 leading-relaxed">
                  Bluetooth is not recommended for high-quality video streaming due to bandwidth limits. Use Wi-Fi or USB for video.
                </p>
                <p className="text-xs text-[#94a3b8]">{btNote}</p>
                <button
                  type="button"
                  onClick={() =>
                    setBtNote('Use the native Android APK to trigger contextual Bluetooth discovery permissions (API 27–35).')
                  }
                  className="w-full rounded-xl border border-[#32324c] py-2.5 text-xs font-medium text-[#f4f4f8]"
                >
                  Check Bluetooth Control
                </button>
              </section>
            </div>
          )}

          {/* LAB HUB */}
          {route === 'lab' && (
            <div className="space-y-3 pt-5">
              <div>
                <h1 className="text-xl font-semibold text-[#f4f4f8]">Hardware Lab</h1>
                <p className="mt-1 text-xs text-[#94a3b8]">Run individual experiments using actual device capabilities.</p>
              </div>
              {[
                { title: 'Flashlight Laboratory', desc: 'Timed LED pulses with thermal safety cutoff.', status: 'Binary on/off on API 27', icon: Zap, target: 'flashlight' as MobileRoute },
                { title: 'Camera Laboratory', desc: 'Camera permission, preview & image luminance stats.', status: browserProbe?.cameraApiAvailable ? 'Camera API ready' : 'Photo upload ready', icon: Camera, target: 'camera' as MobileRoute },
                { title: 'Display Laboratory', desc: 'Full-screen color bars, ANSI contrast & grid.', status: `${activeDevice.displayResolution}`, icon: Monitor, target: 'display' as MobileRoute },
                { title: 'Hardware Diagnostics', desc: 'Live probe vs target handset specification sheet.', status: activeDevice.name, icon: Cpu, target: 'diagnostics' as MobileRoute },
                { title: 'Optical Feasibility', desc: '4-stage projection reality check & lux decay.', status: 'Physics model', icon: FlaskConical, target: 'feasibility' as MobileRoute },
              ].map((item) => {
                const Icon = item.icon;
                return (
                  <button
                    key={item.title}
                    type="button"
                    onClick={() => setRoute(item.target)}
                    className="flex w-full items-center gap-3 rounded-2xl border border-[#252538] bg-[#101018] p-4 text-left hover:border-[#a855f7]/50"
                  >
                    <Icon className="h-5 w-5 shrink-0 text-[#a855f7]" />
                    <div className="min-w-0 flex-1 space-y-0.5">
                      <div className="text-sm font-semibold text-[#f4f4f8]">{item.title}</div>
                      <div className="text-xs text-[#94a3b8]">{item.desc}</div>
                      <div className="text-[11px] font-medium text-[#c084fc]">{item.status}</div>
                    </div>
                    <ChevronRight className="h-4 w-4 text-[#64748b]" />
                  </button>
                );
              })}
            </div>
          )}

          {/* HISTORY */}
          {route === 'history' && (
            <div className="space-y-3 pt-5">
              <div>
                <h1 className="text-xl font-semibold text-[#f4f4f8]">History</h1>
                <p className="mt-1 text-xs text-[#94a3b8]">{experiments.length} local experiment records.</p>
              </div>
              {experiments.length === 0 ? (
                <p className="text-xs text-[#64748b] py-6 text-center">No experiments recorded yet.</p>
              ) : (
                experiments.map((exp) => (
                  <div key={exp.id} className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-1.5">
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <div className="text-sm font-semibold text-[#f4f4f8]">{exp.title}</div>
                        <div className="text-[11px] text-[#c084fc]">{exp.module} · {exp.dataSource}</div>
                      </div>
                      <button
                        type="button"
                        aria-label={`Delete ${exp.title}`}
                        onClick={() => setExperiments((prev) => prev.filter((item) => item.id !== exp.id))}
                        className="p-1.5 text-[#64748b] hover:text-red-400"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                    <p className="text-xs text-[#94a3b8]">{exp.conclusion}</p>
                    <div className="text-[11px] font-mono text-[#64748b]">{new Date(exp.timestamp).toLocaleString()}</div>
                  </div>
                ))
              )}
            </div>
          )}

          {/* SETTINGS (accessible from Home) */}
          {route === 'settings' && (
            <div className="space-y-4">
              <SubHeader title="Settings" backTo="home" />
              <div className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-3">
                <div className="text-sm font-semibold">Reference target handset</div>
                <div className="space-y-2">
                  {DEVICE_PROFILES.map((d) => (
                    <button
                      key={d.id}
                      type="button"
                      onClick={() => setDeviceId(d.id as typeof deviceId)}
                      className={`w-full rounded-xl border p-3 text-left text-xs transition-colors ${
                        deviceId === d.id
                          ? 'border-[#a855f7] bg-[#9333ea]/15 text-[#f4f4f8]'
                          : 'border-[#252538] bg-[#0a0a10] text-[#94a3b8]'
                      }`}
                    >
                      <div className="font-semibold">{d.name}</div>
                      <div className="mt-0.5 text-[11px]">{d.androidVersion} · {d.displayResolution}</div>
                    </button>
                  ))}
                </div>
              </div>

              <button
                type="button"
                onClick={() => setRoute('android-files')}
                className="flex w-full items-center gap-3 rounded-2xl border border-[#252538] bg-[#101018] p-4 text-left hover:border-[#a855f7]/50"
              >
                <Code2 className="h-5 w-5 text-[#a855f7]" />
                <div className="flex-1">
                  <div className="text-sm font-semibold">Inspect Native Android Code</div>
                  <div className="text-xs text-[#94a3b8]">Browse Kotlin, Compose, Manifest & icon XML under /android.</div>
                </div>
                <ChevronRight className="h-4 w-4 text-[#64748b]" />
              </button>

              <div className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-1.5 text-xs text-[#94a3b8]">
                <div className="font-semibold text-[#f4f4f8]">LUMEN 1.0.0</div>
                <p>Safety limits: 42°C battery cutoff · 15% minimum charge · 5000 ms pulse ceiling.</p>
                <p>Scientific policy: LED flashlights cannot project full-color video via software alone.</p>
              </div>
            </div>
          )}

          {/* FLASHLIGHT */}
          {route === 'flashlight' && (
            <div className="space-y-4">
              <SubHeader title="Flashlight Lab" backTo="lab" />
              <div className="rounded-2xl border border-amber-500/30 bg-amber-500/[0.06] p-3.5 text-xs text-amber-200 leading-relaxed">
                Rear LED outputs diffuse flood light only. It cannot project video frames without an optical modulator and lens.
              </div>
              <div className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-4">
                <div className="text-xs flex justify-between">
                  <span className="text-[#94a3b8]">Pulse duration</span>
                  <span className="font-mono text-[#c084fc]">{pulseMs} ms</span>
                </div>
                <input type="range" min="50" max="6000" step="50" value={pulseMs} onChange={(e) => setPulseMs(Number(e.target.value))} className="lab-slider" />
                <div className="grid grid-cols-2 gap-3 text-xs">
                  <div>
                    <div className="flex justify-between mb-1"><span>Temp</span><span className="font-mono">{tempC}°C</span></div>
                    <input type="range" min="22" max="48" value={tempC} onChange={(e) => setTempC(Number(e.target.value))} className="lab-slider" />
                  </div>
                  <div>
                    <div className="flex justify-between mb-1"><span>Battery</span><span className="font-mono">{batteryPct}%</span></div>
                    <input type="range" min="5" max="100" value={batteryPct} onChange={(e) => setBatteryPct(Number(e.target.value))} className="lab-slider" />
                  </div>
                </div>
                <div className="text-xs font-mono text-[#e2e8f0]">
                  Verdict: {torchSafety.safe ? '● Safe' : '▲ Blocked'} · Duty {torchSafety.dutyCyclePercent.toFixed(0)}%
                </div>
                <p className="text-xs text-[#94a3b8]">{torchStatus}</p>
                <button
                  type="button"
                  disabled={!torchSafety.safe}
                  onClick={() => {
                    setTorchStatus('Web torch unavailable on this host. Run native LUMEN APK on Vivo Y85 for Camera2 torch control.');
                    addRecord({
                      deviceModel: activeDevice.name,
                      module: 'Flashlight',
                      title: `Pulse Plan (${pulseMs} ms)`,
                      dataSource: 'Unverified Baseline',
                      summary: 'Pulse envelope checked against thermal cutoff.',
                      parameters: { pulseMs, tempC, batteryPct },
                      metrics: { dutyPct: Number(torchSafety.dutyCyclePercent.toFixed(1)) },
                      physicalConstraintNote: 'Diffuse emitter only.',
                      conclusion: torchSafety.safe ? 'Safe for physical pulse test.' : 'Blocked by safety cutoff.',
                    });
                  }}
                  className="w-full rounded-xl bg-[#9333ea] py-2.5 text-xs font-semibold text-white disabled:opacity-40"
                >
                  Log Safe Pulse Plan
                </button>
              </div>
            </div>
          )}

          {/* CAMERA */}
          {route === 'camera' && (
            <div className="space-y-4">
              <SubHeader title="Camera Lab" backTo="lab" />
              <div className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-3">
                <p className="text-xs text-[#94a3b8]">{cameraMsg}</p>
                <canvas
                  ref={cameraCanvasRef}
                  className={`w-full rounded-xl border border-[#252538] bg-black ${cameraStats ? 'block' : 'hidden'}`}
                />
                {cameraStats && (
                  <div className="grid grid-cols-3 gap-2 text-center font-mono text-xs">
                    <div className="rounded-xl bg-[#07070b] p-2.5"><div className="text-[10px] text-[#64748b]">Luma</div>{cameraStats.mean.toFixed(1)}</div>
                    <div className="rounded-xl bg-[#07070b] p-2.5"><div className="text-[10px] text-[#64748b]">Contrast</div>{cameraStats.contrast.toFixed(1)}:1</div>
                    <div className="rounded-xl bg-[#07070b] p-2.5"><div className="text-[10px] text-[#64748b]">Sharp</div>{cameraStats.sharpness.toFixed(0)}</div>
                  </div>
                )}
                <button
                  type="button"
                  onClick={() => cameraInputRef.current?.click()}
                  className="flex w-full items-center justify-center gap-2 rounded-xl bg-[#9333ea] py-2.5 text-xs font-semibold text-white"
                >
                  <Upload className="h-4 w-4" />
                  Analyze Real Image
                </button>
                <input
                  ref={cameraInputRef}
                  type="file"
                  accept="image/*"
                  className="hidden"
                  onChange={(e) => {
                    const f = e.target.files?.[0];
                    if (f) handleUploadPhoto(f);
                  }}
                />
              </div>
            </div>
          )}

          {/* DISPLAY */}
          {route === 'display' && (
            <div className="space-y-4">
              <SubHeader title="Display Lab" backTo="lab" />
              <div className="flex gap-2 overflow-x-auto pb-1">
                {(['bars', 'ansi', 'white', 'black', 'grid'] as DisplayPattern[]).map((p) => (
                  <button
                    key={p}
                    type="button"
                    onClick={() => setPattern(p)}
                    className={`rounded-xl border px-3 py-1.5 text-xs font-medium capitalize whitespace-nowrap ${
                      pattern === p ? 'border-[#a855f7] bg-[#9333ea]/20 text-white' : 'border-[#252538] bg-[#101018] text-[#94a3b8]'
                    }`}
                  >
                    {p}
                  </button>
                ))}
              </div>
              <canvas ref={displayCanvasRef} className="w-full rounded-2xl border border-[#252538] bg-black" />
              <div className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-3">
                <div className="flex justify-between text-xs">
                  <span className="text-[#94a3b8]">Signal level</span>
                  <span className="font-mono text-[#c084fc]">{brightnessPct}%</span>
                </div>
                <input type="range" min="10" max="100" step="5" value={brightnessPct} onChange={(e) => setBrightnessPct(Number(e.target.value))} className="lab-slider" />
                <button
                  type="button"
                  onClick={() =>
                    addRecord({
                      deviceModel: activeDevice.name,
                      module: 'Display',
                      title: `Pattern: ${pattern.toUpperCase()} (${brightnessPct}%)`,
                      dataSource: 'Unverified Baseline',
                      summary: 'Display test pattern previewed in browser.',
                      parameters: { pattern, brightnessPct },
                      metrics: { levelPct: brightnessPct },
                      physicalConstraintNote: 'Screen output only; not a wall projection.',
                      conclusion: `Verified ${pattern} test target at ${brightnessPct}%.`,
                    })
                  }
                  className="flex w-full items-center justify-center gap-2 rounded-xl bg-[#9333ea] py-2.5 text-xs font-semibold text-white"
                >
                  <Save className="h-4 w-4" />
                  Save Display Run
                </button>
              </div>
            </div>
          )}

          {/* DIAGNOSTICS */}
          {route === 'diagnostics' && (
            <div className="space-y-4">
              <SubHeader title="Diagnostics" backTo="lab" />
              <div className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-2 text-xs">
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-sm text-[#f4f4f8]">Host browser probe</span>
                  <button type="button" onClick={refreshProbe} aria-label="Refresh probe" className="text-[#a855f7]">
                    <RefreshCw className="h-4 w-4" />
                  </button>
                </div>
                {browserProbe && (
                  <dl className="divide-y divide-[#1e1e2e]">
                    {[
                      ['Screen', `${browserProbe.screenWidth}×${browserProbe.screenHeight}px`],
                      ['Pixel ratio', `${browserProbe.devicePixelRatio}×`],
                      ['CPU cores', `${browserProbe.logicalCores ?? 'Unavailable'}`],
                      ['Video inputs', `${browserProbe.videoInputCount ?? 'Permission required'}`],
                      ['WebUSB API', browserProbe.webUsbAvailable ? 'Supported' : 'Unsupported'],
                    ].map(([k, v]) => (
                      <div key={k} className="flex justify-between py-2">
                        <dt className="text-[#94a3b8]">{k}</dt>
                        <dd className="font-mono text-[#f4f4f8]">{v}</dd>
                      </div>
                    ))}
                  </dl>
                )}
              </div>

              <div className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-2 text-xs">
                <div className="font-semibold text-sm text-[#f4f4f8]">{activeDevice.name} (Spec Sheet)</div>
                <dl className="divide-y divide-[#1e1e2e]">
                  {[
                    ['OS / API', `${activeDevice.androidVersion}`],
                    ['Panel', activeDevice.displayResolution],
                    ['USB', activeDevice.usbStandard],
                    ['DP Alt Mode', activeDevice.supportsDisplayPortAltMode ? 'Yes' : 'No'],
                    ['Torch strength', activeDevice.torchStrengthApiSupported ? 'API 33+' : 'Binary only'],
                  ].map(([k, v]) => (
                    <div key={k} className="flex justify-between gap-3 py-2">
                      <dt className="text-[#94a3b8] shrink-0">{k}</dt>
                      <dd className="font-mono text-[#f4f4f8] text-right">{v}</dd>
                    </div>
                  ))}
                </dl>
              </div>
            </div>
          )}

          {/* FEASIBILITY */}
          {route === 'feasibility' && (
            <div className="space-y-4">
              <SubHeader title="Optical Feasibility" backTo="lab" />
              <div className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-3">
                <div className="text-sm font-semibold">4-stage scientific check</div>
                {[
                  { stage: '1. Receiving video on phone', note: 'Supported via Wi-Fi / USB ADB', ok: true },
                  { stage: '2. Displaying video on screen', note: 'Supported on handset LCD/OLED', ok: true },
                  { stage: '3. Producing an optical image', note: 'Requires Spatial Light Modulator', ok: false },
                  { stage: '4. Projecting onto a wall', note: 'LED flash alone cannot project images', ok: false },
                ].map((s) => (
                  <div key={s.stage} className="border-t border-[#1e1e2e] pt-2 first:border-0 first:pt-0">
                    <div className="text-xs font-medium text-[#f4f4f8]">{s.stage}</div>
                    <div className={`text-[11px] ${s.ok ? 'text-[#22c55e]' : 'text-amber-300'}`}>{s.note}</div>
                  </div>
                ))}
              </div>
              <div className="rounded-2xl border border-[#252538] bg-[#101018] p-4 space-y-3">
                <div className="flex justify-between text-xs">
                  <span className="font-medium">Wall distance</span>
                  <span className="font-mono text-[#c084fc]">{distanceM.toFixed(2)} m</span>
                </div>
                <input type="range" min="0.25" max="3" step="0.05" value={distanceM} onChange={(e) => setDistanceM(Number(e.target.value))} className="lab-slider" />
                <div className="grid grid-cols-2 gap-3 font-mono text-xs pt-1">
                  <div className="rounded-xl bg-[#07070b] p-3">
                    <div className="text-[10px] text-[#64748b] font-sans">Bare display est.</div>
                    <div className="mt-1 text-sm text-[#f4f4f8]">{luxScreen.toFixed(2)} lx</div>
                  </div>
                  <div className="rounded-xl bg-[#07070b] p-3">
                    <div className="text-[10px] text-[#64748b] font-sans">Diffuse LED est.</div>
                    <div className="mt-1 text-sm text-[#c084fc]">{luxLed.toFixed(1)} lx</div>
                  </div>
                </div>
              </div>
            </div>
          )}

          {/* ANDROID SOURCE VIEWER */}
          {route === 'android-files' && (
            <div className="space-y-3">
              <SubHeader title="Native Android Files" backTo="settings" />
              {androidFiles.length === 0 ? (
                <p className="px-2 py-4 text-xs text-[#94a3b8]">Loading native Android source…</p>
              ) : (
                <div className="flex gap-2 overflow-x-auto pb-1">
                  {androidFiles.map((f) => (
                    <button
                      key={f.path}
                      type="button"
                      onClick={() => setSelectedAndroidPath(f.path)}
                      className={`rounded-xl border px-3 py-1.5 text-[11px] font-mono whitespace-nowrap ${
                        selectedAndroidPath === f.path
                          ? 'border-[#a855f7] bg-[#9333ea]/20 text-white'
                          : 'border-[#252538] bg-[#101018] text-[#94a3b8]'
                      }`}
                    >
                      {f.name}
                    </button>
                  ))}
                </div>
              )}
              {selectedAndroidFile && (
                <div className="rounded-2xl border border-[#252538] bg-[#0a0a10] overflow-hidden">
                  <div className="border-b border-[#232336] px-3 py-2 text-[11px] font-mono text-[#c084fc] truncate">
                    android/{selectedAndroidFile.path}
                  </div>
                  <pre className="p-3 text-[11px] font-mono leading-relaxed text-[#e2e8f0] overflow-auto max-h-[560px]">
                    <code>{selectedAndroidFile.content}</code>
                  </pre>
                </div>
              )}
            </div>
          )}
        </main>

        {/* Persistent 4-tab bottom navigation bar */}
        {showBottomBar && (
          <nav
            aria-label="Primary navigation"
            className="grid grid-cols-4 border-t border-[#232336] bg-[#0c0c14] px-2 py-2 shrink-0"
          >
            {[
              { id: 'home' as PrimaryTab, label: 'Home', icon: Home },
              { id: 'connect' as PrimaryTab, label: 'Connect', icon: Cast },
              { id: 'lab' as PrimaryTab, label: 'Lab', icon: FlaskConical },
              { id: 'history' as PrimaryTab, label: 'History', icon: History },
            ].map((tab) => {
              const Icon = tab.icon;
              const active = route === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setRoute(tab.id)}
                  aria-current={active ? 'page' : undefined}
                  className="flex flex-col items-center justify-center gap-1 py-1"
                >
                  <span
                    className={`flex h-7 w-12 items-center justify-center rounded-full transition-colors ${
                      active ? 'bg-[#a855f7]/20 text-[#c084fc]' : 'text-[#94a3b8]'
                    }`}
                  >
                    <Icon className="h-5 w-5" />
                  </span>
                  <span className={`text-[11px] font-medium ${active ? 'text-[#f4f4f8]' : 'text-[#94a3b8]'}`}>
                    {tab.label}
                  </span>
                </button>
              );
            })}
          </nav>
        )}

        {toast && (
          <div className="pointer-events-none absolute bottom-20 left-1/2 -translate-x-1/2 whitespace-nowrap rounded-full bg-[#1e1e2e] border border-[#a855f7]/40 px-4 py-1.5 text-xs text-white shadow-lg">
            {toast}
          </div>
        )}
      </div>
    </div>
  );
}
