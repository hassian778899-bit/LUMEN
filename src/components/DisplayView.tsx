import { useEffect, useRef, useState } from 'react';
import { Maximize2, Save } from 'lucide-react';
import type { DeviceProfile, ExperimentRecord } from '../types/lab';

type PatternKey = 'bars' | 'checker' | 'grid' | 'grayscale' | 'text' | 'white' | 'black' | 'rgb';

const PATTERNS: { id: PatternKey; label: string; description: string }[] = [
  { id: 'bars', label: 'Color Bars', description: 'SMPTE-inspired 8-band luminance and chroma test.' },
  { id: 'checker', label: 'ANSI Contrast', description: '4×4 checkerboard for measuring panel contrast floor.' },
  { id: 'grid', label: 'Focus Grid', description: 'Orthogonal alignment grid and crosshair reticle.' },
  { id: 'grayscale', label: 'Grayscale Ramp', description: '16 discrete tonal steps checking backlight clipping.' },
  { id: 'text', label: 'Text Readability', description: 'Simulated laptop UI font sizes (10 px to 36 px).' },
  { id: 'white', label: 'Peak White', description: 'Full #FFFFFF field for max illuminance lux test.' },
  { id: 'black', label: 'Black Floor', description: 'Full #000000 field to reveal IPS backlight bleed.' },
  { id: 'rgb', label: 'RGB Primaries', description: 'Pure red, green, and blue sub-pixel split.' },
];

interface DisplayViewProps {
  selectedDevice: DeviceProfile;
  onSaveExperiment: (record: Omit<ExperimentRecord, 'id' | 'timestamp'>) => void;
}

export function DisplayView({ selectedDevice, onSaveExperiment }: DisplayViewProps) {
  const [pattern, setPattern] = useState<PatternKey>('bars');
  const [brightnessPct, setBrightnessPct] = useState(100);
  const [savedFeedback, setSavedFeedback] = useState<string | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const stageRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const w = 1280;
    const h = 720;
    canvas.width = w;
    canvas.height = h;
    ctx.clearRect(0, 0, w, h);

    const scaleColor = (r: number, g: number, b: number) => {
      const f = brightnessPct / 100;
      return `rgb(${Math.round(r * f)}, ${Math.round(g * f)}, ${Math.round(b * f)})`;
    };

    if (pattern === 'white') {
      ctx.fillStyle = scaleColor(255, 255, 255);
      ctx.fillRect(0, 0, w, h);
    } else if (pattern === 'black') {
      ctx.fillStyle = '#000000';
      ctx.fillRect(0, 0, w, h);
    } else if (pattern === 'bars') {
      const bars: [number, number, number][] = [
        [255, 255, 255],
        [255, 255, 0],
        [0, 255, 255],
        [0, 255, 0],
        [255, 0, 255],
        [255, 0, 0],
        [0, 0, 255],
        [0, 0, 0],
      ];
      const bw = w / bars.length;
      bars.forEach(([r, g, b], i) => {
        ctx.fillStyle = scaleColor(r, g, b);
        ctx.fillRect(i * bw, 0, bw + 1, h);
      });
    } else if (pattern === 'checker') {
      const cols = 4;
      const rows = 4;
      const cw = w / cols;
      const ch = h / rows;
      for (let r = 0; r < rows; r++) {
        for (let c = 0; c < cols; c++) {
          ctx.fillStyle = (r + c) % 2 === 0 ? scaleColor(255, 255, 255) : '#000000';
          ctx.fillRect(c * cw, r * ch, cw + 1, ch + 1);
        }
      }
    } else if (pattern === 'grid') {
      ctx.fillStyle = '#050508';
      ctx.fillRect(0, 0, w, h);
      ctx.strokeStyle = scaleColor(168, 85, 247);
      ctx.lineWidth = 1.5;
      for (let x = 0; x <= w; x += 64) {
        ctx.beginPath();
        ctx.moveTo(x, 0);
        ctx.lineTo(x, h);
        ctx.stroke();
      }
      for (let y = 0; y <= h; y += 64) {
        ctx.beginPath();
        ctx.moveTo(0, y);
        ctx.lineTo(w, y);
        ctx.stroke();
      }
      ctx.strokeStyle = scaleColor(255, 255, 255);
      ctx.lineWidth = 2;
      ctx.beginPath();
      ctx.arc(w / 2, h / 2, 160, 0, Math.PI * 2);
      ctx.stroke();
      ctx.beginPath();
      ctx.moveTo(w / 2 - 220, h / 2);
      ctx.lineTo(w / 2 + 220, h / 2);
      ctx.moveTo(w / 2, h / 2 - 220);
      ctx.lineTo(w / 2, h / 2 + 220);
      ctx.stroke();
    } else if (pattern === 'grayscale') {
      const steps = 16;
      const sw = w / steps;
      for (let i = 0; i < steps; i++) {
        const v = Math.round((i / (steps - 1)) * 255);
        ctx.fillStyle = scaleColor(v, v, v);
        ctx.fillRect(i * sw, 0, sw + 1, h);
      }
    } else if (pattern === 'rgb') {
      const w3 = w / 3;
      ctx.fillStyle = scaleColor(255, 0, 0);
      ctx.fillRect(0, 0, w3 + 1, h);
      ctx.fillStyle = scaleColor(0, 255, 0);
      ctx.fillRect(w3, 0, w3 + 1, h);
      ctx.fillStyle = scaleColor(0, 0, 255);
      ctx.fillRect(w3 * 2, 0, w3 + 1, h);
    } else if (pattern === 'text') {
      ctx.fillStyle = '#000000';
      ctx.fillRect(0, 0, w, h);
      ctx.fillStyle = scaleColor(255, 255, 255);
      ctx.textBaseline = 'top';
      const sizes = [12, 16, 20, 28, 36, 48];
      let y = 56;
      sizes.forEach((sz) => {
        ctx.font = `600 ${sz}px "Plus Jakarta Sans", sans-serif`;
        ctx.fillText(`${sz}px — The quick brown fox reads laptop UI code: 1520×720`, 56, y);
        y += sz * 1.9;
      });
    }
  }, [pattern, brightnessPct]);

  const handleFullscreen = async () => {
    const el = stageRef.current;
    if (!el || typeof el.requestFullscreen !== 'function') return;
    try {
      if (document.fullscreenElement) {
        await document.exitFullscreen();
      } else {
        await el.requestFullscreen();
      }
    } catch {
      // Ignore fullscreen denial in restricted iframes
    }
  };

  const handleLogPatternTest = () => {
    const meta = PATTERNS.find((p) => p.id === pattern)!;
    onSaveExperiment({
      deviceModel: selectedDevice.name,
      module: 'Display',
      title: `Display Pattern — ${meta.label} (${brightnessPct}%)`,
      dataSource: 'Physical Device Entry',
      summary: `Prepared ${meta.label} optical calibration pattern at ${brightnessPct}% software output level.`,
      parameters: {
        pattern: meta.id,
        softwareLevelPercent: brightnessPct,
        targetResolution: selectedDevice.displayResolution,
      },
      metrics: {
        canvasWidth: 1280,
        canvasHeight: 720,
      },
      physicalConstraintNote: 'Software brightness scaling alters pixel values only; set physical phone brightness to 100% when measuring panel output.',
      conclusion: `Pattern ready for lux/contrast measurement on ${selectedDevice.name}.`,
    });
    setSavedFeedback(`Logged "${meta.label}" display calibration session.`);
    setTimeout(() => setSavedFeedback(null), 3500);
  };

  const activeMeta = PATTERNS.find((p) => p.id === pattern)!;

  return (
    <div className="space-y-8">
      <div className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4 border-b border-[#232336] pb-5">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-[#f1f5f9]">Display Laboratory</h1>
          <p className="mt-1 text-sm text-[#94a3b8]">
            Full-screen optical test patterns for luminance, contrast floor, pixel grid, and readability verification.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={handleFullscreen}
            className="inline-flex items-center gap-2 rounded-md border border-[#32324c] bg-[#0e0e16] px-3.5 py-2 text-xs font-medium text-[#e2e8f0] hover:border-[#a855f7]/60 whitespace-nowrap"
          >
            <Maximize2 className="h-3.5 w-3.5" />
            Toggle Fullscreen
          </button>
          <button
            type="button"
            onClick={handleLogPatternTest}
            className="inline-flex items-center gap-2 rounded-md bg-[#9333ea] px-3.5 py-2 text-xs font-medium text-white hover:bg-[#a855f7] whitespace-nowrap"
          >
            <Save className="h-3.5 w-3.5" />
            Log Display Run
          </button>
        </div>
      </div>

      {savedFeedback && (
        <div className="rounded-md border border-emerald-500/30 bg-emerald-500/10 px-4 py-2.5 text-xs text-emerald-300">
          {savedFeedback}
        </div>
      )}

      <div className="flex flex-wrap gap-2" role="tablist" aria-label="Optical display test patterns">
        {PATTERNS.map((item) => (
          <button
            key={item.id}
            type="button"
            role="tab"
            aria-selected={pattern === item.id}
            onClick={() => setPattern(item.id)}
            className={`rounded-md px-3.5 py-1.5 text-xs font-medium border transition-colors whitespace-nowrap ${
              pattern === item.id
                ? 'border-[#a855f7] bg-[#9333ea]/22 text-[#e9d5ff]'
                : 'border-[#232336] bg-[#0e0e16] text-[#94a3b8] hover:text-white'
            }`}
          >
            {item.label}
          </button>
        ))}
      </div>

      <div ref={stageRef} className="rounded-lg border border-[#232336] bg-black overflow-hidden">
        <canvas
          ref={canvasRef}
          data-testid="display-pattern-canvas"
          className="w-full h-auto aspect-video block"
        />
      </div>

      <div className="grid grid-cols-1 md:grid-cols-2 gap-6 rounded-lg border border-[#232336] bg-[#0e0e16] p-6">
        <div className="space-y-3">
          <div className="flex items-center justify-between text-xs">
            <label htmlFor="brightness-scale" className="text-[#cbd5e1] font-medium">
              Pattern signal attenuation
            </label>
            <span className="font-mono tabular-nums text-[#c084fc]">{brightnessPct}%</span>
          </div>
          <input
            id="brightness-scale"
            type="range"
            min="10"
            max="100"
            step="5"
            value={brightnessPct}
            onChange={(e) => setBrightnessPct(Number(e.target.value))}
            className="lab-slider"
          />
          <p className="text-xs text-[#64748b]">{activeMeta.description}</p>
        </div>

        <dl className="divide-y divide-[#1d1d2d] text-xs">
          <div className="flex justify-between py-2">
            <dt className="text-[#94a3b8]">Test Canvas Resolution</dt>
            <dd className="font-mono tabular-nums text-[#f1f5f9]">1280 × 720 px</dd>
          </div>
          <div className="flex justify-between py-2">
            <dt className="text-[#94a3b8]">Target Device Panel</dt>
            <dd className="font-mono text-[#f1f5f9]">{selectedDevice.displayResolution} · {selectedDevice.panelType}</dd>
          </div>
          <div className="flex justify-between py-2">
            <dt className="text-[#94a3b8]">Brightness Reference</dt>
            <dd className="font-mono text-[#f1f5f9]">{selectedDevice.typicalBrightnessNits}</dd>
          </div>
        </dl>
      </div>
    </div>
  );
}
