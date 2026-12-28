import { useEffect, useRef, useState } from 'react';
import { MonitorUp, StopCircle } from 'lucide-react';
import type { DeviceProfile } from '../types/lab';

interface ConnectivityViewProps {
  selectedDevice: DeviceProfile;
}

export function ConnectivityView({ selectedDevice }: ConnectivityViewProps) {
  const [capturing, setCapturing] = useState(false);
  const [message, setMessage] = useState(
    'No laptop stream active. Start real browser display capture to verify frame rendering and measured inter-frame timing on this viewport.'
  );
  const [stats, setStats] = useState({ frames: 0, fps: 0, lastDeltaMs: 0, width: 0, height: 0 });
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const rafRef = useRef<number | null>(null);

  const stopCapture = () => {
    if (rafRef.current !== null) {
      cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    setCapturing(false);
  };

  useEffect(() => {
    return () => stopCapture();
  }, []);

  const startRealScreenCapture = async () => {
    if (!navigator.mediaDevices || typeof navigator.mediaDevices.getDisplayMedia !== 'function') {
      setMessage('Display capture API is unavailable in this browser context. On Android, use LaptopReceiverService over local Wi-Fi or adb reverse USB.');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getDisplayMedia({
        video: { frameRate: { ideal: 30, max: 60 } },
        audio: false,
      });
      streamRef.current = stream;
      const track = stream.getVideoTracks()[0];
      track.addEventListener('ended', () => {
        stopCapture();
        setMessage('Laptop screen share ended.');
      });

      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        await videoRef.current.play();
      }
      setCapturing(true);
      setMessage('Receiving real display stream on viewport (screen display only — not projected onto a wall).');

      let frames = 0;
      let lastTs = performance.now();
      let windowStart = lastTs;
      let windowFrames = 0;

      const tick = (now: number) => {
        if (!streamRef.current) return;
        const video = videoRef.current;
        if (video && video.readyState >= 2) {
          frames++;
          windowFrames++;
          const delta = Math.max(1, now - lastTs);
          lastTs = now;
          const elapsed = now - windowStart;
          if (elapsed >= 500) {
            const fps = (windowFrames * 1000) / elapsed;
            windowFrames = 0;
            windowStart = now;
            setStats({
              frames,
              fps,
              lastDeltaMs: delta,
              width: video.videoWidth,
              height: video.videoHeight,
            });
          }
        }
        rafRef.current = requestAnimationFrame(tick);
      };
      rafRef.current = requestAnimationFrame(tick);
    } catch (err) {
      const errMsg = err instanceof Error ? err.message : 'Screen share canceled or denied.';
      setMessage(`Stream not started: ${errMsg}`);
    }
  };

  return (
    <div className="space-y-8">
      <div className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4 border-b border-[#232336] pb-5">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-[#f1f5f9]">Laptop Connection</h1>
          <p className="mt-1 text-sm text-[#94a3b8]">
            Separate laptop sender & Android receiver architecture prioritizing local Wi-Fi and USB ADB tunneling.
          </p>
        </div>
        <div className="flex items-center gap-2">
          {!capturing ? (
            <button
              type="button"
              onClick={startRealScreenCapture}
              className="inline-flex items-center gap-2 rounded-md bg-[#9333ea] px-4 py-2 text-xs font-medium text-white hover:bg-[#a855f7] whitespace-nowrap"
            >
              <MonitorUp className="h-3.5 w-3.5" />
              Test Real Screen Capture
            </button>
          ) : (
            <button
              type="button"
              onClick={stopCapture}
              className="inline-flex items-center gap-2 rounded-md border border-red-500/40 bg-red-500/15 px-4 py-2 text-xs font-medium text-red-200 hover:bg-red-500/25 whitespace-nowrap"
            >
              <StopCircle className="h-3.5 w-3.5" />
              Stop Stream
            </button>
          )}
        </div>
      </div>

      {/* Live receiver viewport */}
      <section className="rounded-lg border border-[#232336] bg-[#0e0e16] p-5 space-y-4">
        <div className="aspect-video w-full overflow-hidden rounded-md bg-[#09090f] border border-[#1d1d2d] flex items-center justify-center">
          <video ref={videoRef} playsInline muted className={`h-full w-full object-contain ${capturing ? 'block' : 'hidden'}`} />
          {!capturing && (
            <div className="max-w-md p-6 text-center space-y-2">
              <p className="text-sm font-medium text-[#cbd5e1]">Receiver Standby — Zero Fake Frames</p>
              <p className="text-xs text-[#64748b] leading-relaxed">{message}</p>
            </div>
          )}
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 border-t border-[#232336] pt-4 text-xs">
          <div>
            <div className="text-[#64748b]">Measured Resolution</div>
            <div className="mt-0.5 font-mono text-sm tabular-nums text-[#f1f5f9]">
              {capturing && stats.width > 0 ? `${stats.width}×${stats.height}` : '—'}
            </div>
          </div>
          <div>
            <div className="text-[#64748b]">Measured Rate</div>
            <div className="mt-0.5 font-mono text-sm tabular-nums text-[#c084fc]">
              {capturing ? `${stats.fps.toFixed(1)} fps` : '—'}
            </div>
          </div>
          <div>
            <div className="text-[#64748b]">Frame Interval</div>
            <div className="mt-0.5 font-mono text-sm tabular-nums text-[#f1f5f9]">
              {capturing ? `${stats.lastDeltaMs.toFixed(1)} ms` : '—'}
            </div>
          </div>
          <div>
            <div className="text-[#64748b]">Received Frames</div>
            <div className="mt-0.5 font-mono text-sm tabular-nums text-[#f1f5f9]">
              {stats.frames}
            </div>
          </div>
        </div>
      </section>

      {/* Protocol Evaluation Matrix */}
      <section className="grid grid-cols-1 md:grid-cols-3 gap-5">
        <div className="rounded-lg border border-[#a855f7]/35 bg-[#0e0e16] p-5 space-y-2">
          <div className="flex items-center justify-between text-xs">
            <span className="font-semibold text-[#e9d5ff]">Local Wi-Fi (LAN)</span>
            <span className="font-mono text-[#c084fc]">Primary</span>
          </div>
          <p className="text-xs text-[#94a3b8] leading-relaxed">
            Laptop sender pushes length-prefixed JPEG/H.264 frames over TCP/WebRTC directly to Android <code className="text-[#e2e8f0]">LaptopReceiverService</code> on port 8080 without internet round-trips.
          </p>
        </div>

        <div className="rounded-lg border border-[#232336] bg-[#0e0e16] p-5 space-y-2">
          <div className="flex items-center justify-between text-xs">
            <span className="font-semibold text-[#f1f5f9]">USB ADB Reverse</span>
            <span className="font-mono text-[#94a3b8]">Secondary</span>
          </div>
          <p className="text-xs text-[#94a3b8] leading-relaxed">
            Because {selectedDevice.name} lacks DisplayPort Alt Mode ({selectedDevice.usbStandard}), wired video uses <code className="text-[#e2e8f0]">adb reverse tcp:8080 tcp:8080</code> for deterministic low-jitter data transport.
          </p>
        </div>

        <div className="rounded-lg border border-[#232336] bg-[#0e0e16] p-5 space-y-2">
          <div className="flex items-center justify-between text-xs">
            <span className="font-semibold text-[#f1f5f9]">Bluetooth</span>
            <span className="font-mono text-amber-300">Excluded</span>
          </div>
          <p className="text-xs text-[#94a3b8] leading-relaxed">
            Classic Bluetooth bandwidth (~1–2 Mbps practical ceiling) cannot sustain readable laptop screen video at usable frame rates. Reserved strictly for optional control signals only.
          </p>
        </div>
      </section>
    </div>
  );
}
