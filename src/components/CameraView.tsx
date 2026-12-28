import { useEffect, useRef, useState } from 'react';
import { Camera, RefreshCw, Save, Upload } from 'lucide-react';
import type { DeviceProfile, ExperimentRecord, ImageAnalysisStats } from '../types/lab';
import { analyzeRgbaBuffer } from '../utils/optics';

interface CameraViewProps {
  selectedDevice: DeviceProfile;
  onSaveExperiment: (record: Omit<ExperimentRecord, 'id' | 'timestamp'>) => void;
}

export function CameraView({ selectedDevice, onSaveExperiment }: CameraViewProps) {
  const [facingMode, setFacingMode] = useState<'environment' | 'user'>('environment');
  const [streamActive, setStreamActive] = useState(false);
  const [cameraMessage, setCameraMessage] = useState<string>('Camera standby. Request live camera preview or upload a real test photo to run pixel-level analysis.');
  const [stats, setStats] = useState<ImageAnalysisStats | null>(null);
  const [capturedLabel, setCapturedLabel] = useState<string | null>(null);
  const [savedFeedback, setSavedFeedback] = useState<string | null>(null);

  const videoRef = useRef<HTMLVideoElement | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const stopCamera = () => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    setStreamActive(false);
  };

  useEffect(() => {
    return () => stopCamera();
  }, []);

  const startCamera = async (mode: 'environment' | 'user' = facingMode) => {
    stopCamera();
    if (!navigator.mediaDevices || typeof navigator.mediaDevices.getUserMedia !== 'function') {
      setCameraMessage('Camera API unavailable in this browser. Upload a captured photo instead.');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: { ideal: mode } },
      });
      streamRef.current = stream;
      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        await videoRef.current.play();
      }
      setStreamActive(true);
      setCameraMessage(`Live ${mode === 'environment' ? 'rear' : 'front'} camera active.`);
    } catch (err) {
      const message = err instanceof Error ? err.message : 'Permission denied or no camera hardware detected.';
      setCameraMessage(`No live camera available: ${message}. You can upload any real image captured on your Vivo Y85 to inspect luminance and focus sharpness.`);
    }
  };

  const analyzeCanvas = (label: string) => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    const imgData = ctx.getImageData(0, 0, canvas.width, canvas.height);
    const step = Math.max(1, Math.floor(Math.max(canvas.width, canvas.height) / 320));
    const result = analyzeRgbaBuffer(imgData.data, canvas.width, canvas.height, step);
    setStats(result);
    setCapturedLabel(label);
  };

  const handleCaptureFrame = () => {
    const video = videoRef.current;
    const canvas = canvasRef.current;
    if (!video || !canvas || !streamActive) return;
    const w = video.videoWidth || 640;
    const h = video.videoHeight || 480;
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.drawImage(video, 0, 0, w, h);
    analyzeCanvas(`Live ${facingMode === 'environment' ? 'rear' : 'front'} frame`);
  };

  const handleUploadImage = (file: File) => {
    const url = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () => {
      const canvas = canvasRef.current;
      if (canvas) {
        const scale = Math.min(1, 960 / Math.max(img.naturalWidth, img.naturalHeight));
        canvas.width = Math.max(1, Math.round(img.naturalWidth * scale));
        canvas.height = Math.max(1, Math.round(img.naturalHeight * scale));
        const ctx = canvas.getContext('2d');
        if (ctx) {
          ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
          analyzeCanvas(`Uploaded: ${file.name}`);
          setCameraMessage(`Analyzed real image buffer (${canvas.width}×${canvas.height}px).`);
        }
      }
      URL.revokeObjectURL(url);
    };
    img.onerror = () => {
      URL.revokeObjectURL(url);
      setCameraMessage('Could not decode image file. Please select a valid PNG or JPEG image.');
    };
    img.src = url;
  };

  const handleSwitchCamera = async () => {
    const next = facingMode === 'environment' ? 'user' : 'environment';
    setFacingMode(next);
    if (streamActive) {
      await startCamera(next);
    }
  };

  const handleSaveAnalysis = () => {
    if (!stats) return;
    onSaveExperiment({
      deviceModel: selectedDevice.name,
      module: 'Camera',
      title: `Frame Sharpness & Luminance — ${capturedLabel ?? 'Capture'}`,
      dataSource: 'Measured in Browser',
      summary: `Computed BT.709 luminance histogram, contrast floor, and Laplacian sharpness variance from real pixel data.`,
      parameters: {
        width: stats.width,
        height: stats.height,
        sampledPixels: stats.sampledPixels,
      },
      metrics: {
        meanLuminance: Number(stats.meanLuminance.toFixed(1)),
        contrastRatio: Number(stats.contrastRatio.toFixed(1)),
        sharpnessLaplacian: Number(stats.sharpnessLaplacianVariance.toFixed(1)),
      },
      physicalConstraintNote: 'Measured from real captured or uploaded image buffer; no fabricated sensor values.',
      conclusion:
        stats.sharpnessLaplacianVariance > 250
          ? 'Strong edge contrast detected (in-focus target).'
          : 'Low edge variance detected (soft focus or uniform surface).',
    });
    setSavedFeedback('Image analysis saved to Experiment History.');
    setTimeout(() => setSavedFeedback(null), 3500);
  };

  const maxBin = stats ? Math.max(1, ...stats.histogram16) : 1;

  return (
    <div className="space-y-8">
      <div className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4 border-b border-[#232336] pb-5">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-[#f1f5f9]">Camera Laboratory</h1>
          <p className="mt-1 text-sm text-[#94a3b8]">
            Live camera preview with front/rear switching or real photo upload for BT.709 luminance and Laplacian sharpness testing.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => (streamActive ? stopCamera() : startCamera())}
            className="inline-flex items-center gap-2 rounded-md bg-[#9333ea] px-3.5 py-2 text-xs font-medium text-white hover:bg-[#a855f7] whitespace-nowrap"
          >
            <Camera className="h-3.5 w-3.5" />
            {streamActive ? 'Stop Camera' : 'Start Camera'}
          </button>
          <button
            type="button"
            onClick={handleSwitchCamera}
            className="inline-flex items-center gap-2 rounded-md border border-[#32324c] bg-[#0e0e16] px-3.5 py-2 text-xs font-medium text-[#e2e8f0] hover:border-[#a855f7]/60 whitespace-nowrap"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            {facingMode === 'environment' ? 'Use Front' : 'Use Rear'}
          </button>
          <button
            type="button"
            onClick={() => fileInputRef.current?.click()}
            className="inline-flex items-center gap-2 rounded-md border border-[#32324c] bg-[#0e0e16] px-3.5 py-2 text-xs font-medium text-[#e2e8f0] hover:border-[#a855f7]/60 whitespace-nowrap"
          >
            <Upload className="h-3.5 w-3.5" />
            Upload Real Image
          </button>
          <input
            ref={fileInputRef}
            type="file"
            accept="image/*"
            className="hidden"
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (file) handleUploadImage(file);
            }}
          />
        </div>
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-12 gap-6">
        <section className="xl:col-span-7 rounded-lg border border-[#232336] bg-[#0e0e16] p-5 space-y-4">
          <div className="relative aspect-video w-full overflow-hidden rounded-md bg-[#09090f] border border-[#1d1d2d] flex items-center justify-center">
            <video
              ref={videoRef}
              playsInline
              muted
              className={`h-full w-full object-contain ${streamActive ? 'block' : 'hidden'}`}
            />
            <canvas
              ref={canvasRef}
              data-testid="camera-analysis-canvas"
              className={`h-full w-full object-contain ${!streamActive && stats ? 'block' : 'hidden'}`}
            />
            {!streamActive && !stats && (
              <div className="p-6 text-center max-w-md space-y-2">
                <Camera className="h-8 w-8 mx-auto text-[#475569]" aria-hidden="true" />
                <p className="text-sm text-[#cbd5e1]">No live camera frame loaded</p>
                <p className="text-xs text-[#64748b] leading-relaxed">{cameraMessage}</p>
              </div>
            )}
          </div>
          <div className="flex flex-wrap items-center justify-between gap-3">
            <p className="text-xs text-[#94a3b8]">{cameraMessage}</p>
            {streamActive && (
              <button
                type="button"
                onClick={handleCaptureFrame}
                className="rounded-md bg-[#1a1a28] border border-[#a855f7]/40 px-3.5 py-1.5 text-xs font-medium text-[#e9d5ff] hover:bg-[#9333ea]/25 whitespace-nowrap"
              >
                Capture & Analyze Frame
              </button>
            )}
          </div>
        </section>

        <section className="xl:col-span-5 rounded-lg border border-[#232336] bg-[#0e0e16] p-6 space-y-5">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-[#f1f5f9]">Pixel analysis readout</h2>
            {stats && (
              <button
                type="button"
                onClick={handleSaveAnalysis}
                className="inline-flex items-center gap-1.5 text-xs font-medium text-[#c084fc] hover:text-[#d8b4fe]"
              >
                <Save className="h-3.5 w-3.5" />
                Save
              </button>
            )}
          </div>
          {savedFeedback && <p className="text-xs text-emerald-300">{savedFeedback}</p>}

          {!stats ? (
            <p className="text-sm text-[#64748b] leading-relaxed">
              Capture a camera frame or upload a wall test photo to compute true BT.709 luminance distribution, contrast ratio, RGB balance, and discrete Laplacian focus variance.
            </p>
          ) : (
            <div className="space-y-5">
              <div className="grid grid-cols-3 gap-3 text-center">
                <div className="rounded-md bg-[#09090f] border border-[#1d1d2d] p-3">
                  <div className="text-[11px] text-[#64748b]">Mean Luma</div>
                  <div className="mt-1 font-mono text-base font-semibold tabular-nums text-[#f1f5f9]">
                    {stats.meanLuminance.toFixed(1)}
                  </div>
                </div>
                <div className="rounded-md bg-[#09090f] border border-[#1d1d2d] p-3">
                  <div className="text-[11px] text-[#64748b]">Contrast</div>
                  <div className="mt-1 font-mono text-base font-semibold tabular-nums text-[#f1f5f9]">
                    {stats.contrastRatio.toFixed(1)}:1
                  </div>
                </div>
                <div className="rounded-md bg-[#09090f] border border-[#1d1d2d] p-3">
                  <div className="text-[11px] text-[#64748b]">Sharpness</div>
                  <div className="mt-1 font-mono text-base font-semibold tabular-nums text-[#c084fc]">
                    {stats.sharpnessLaplacianVariance.toFixed(0)}
                  </div>
                </div>
              </div>

              <div>
                <div className="flex justify-between text-xs text-[#64748b] mb-2">
                  <span>16-bin luminance histogram</span>
                  <span className="font-mono">{stats.sampledPixels.toLocaleString()} px sampled</span>
                </div>
                <div className="flex h-28 items-end gap-1 rounded-md bg-[#09090f] border border-[#1d1d2d] p-3">
                  {stats.histogram16.map((val, idx) => (
                    <div
                      key={idx}
                      className="flex-1 bg-[#a855f7]/80 rounded-t-[2px]"
                      style={{ height: `${Math.max(4, (val / maxBin) * 100)}%` }}
                      title={`Bin ${idx}: ${val} pixels`}
                    />
                  ))}
                </div>
              </div>

              <div className="flex items-center justify-between text-xs font-mono tabular-nums text-[#94a3b8] border-t border-[#1d1d2d] pt-3">
                <span>R {stats.channelMeans.r.toFixed(0)}</span>
                <span>G {stats.channelMeans.g.toFixed(0)}</span>
                <span>B {stats.channelMeans.b.toFixed(0)}</span>
                <span>Range {stats.minLuminance.toFixed(0)}–{stats.maxLuminance.toFixed(0)}</span>
              </div>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
