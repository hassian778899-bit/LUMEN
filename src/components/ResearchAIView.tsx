import { useState } from 'react';
import { FlaskConical, Loader2 } from 'lucide-react';
import type { DeviceProfile, ExperimentRecord } from '../types/lab';

interface ResearchAIViewProps {
  selectedDevice: DeviceProfile;
  experiments: ExperimentRecord[];
}

const PRESET_PROMPTS = [
  {
    mode: 'feasibility',
    label: 'Vivo Y85 Feasibility Audit',
    prompt: 'Analyze the maximum physically achievable image-projection capability of the Vivo Y85 with zero additional hardware. Clearly distinguish display luminance, rear LED flash physics, and USB/Wi-Fi receiver limits.',
  },
  {
    mode: 'optical-approaches',
    label: 'Minimal-Optics Comparison',
    prompt: 'Compare strict zero-hardware limits against the simplest possible DIY optical test (such as pinhole vs single convex lens smartphone box) using étendue and inverse-square illuminance equations.',
  },
  {
    mode: 'test-protocol',
    label: 'Next Physical Test Plan',
    prompt: 'Design a concrete, repeatable dark-room experiment protocol we should execute on a physical Vivo Y85 using the Projector Lab Android APK to replace baseline estimates with real measurements.',
  },
];

export function ResearchAIView({ selectedDevice, experiments }: ResearchAIViewProps) {
  const [prompt, setPrompt] = useState(PRESET_PROMPTS[0].prompt);
  const [mode, setMode] = useState(PRESET_PROMPTS[0].mode);
  const [loading, setLoading] = useState(false);
  const [report, setReport] = useState<string | null>(null);
  const [meta, setMeta] = useState<{ model: string; generatedAt: string } | null>(null);
  const [error, setError] = useState<string | null>(null);

  const runAnalysis = async () => {
    const trimmed = prompt.trim();
    if (!trimmed) {
      setError('Enter a research question before running analysis.');
      return;
    }
    setLoading(true);
    setError(null);
    setReport(null);

    try {
      const response = await fetch('/api/research/analyze', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          deviceName: selectedDevice.name,
          mode,
          prompt: trimmed,
          experiments: experiments.slice(0, 12),
        }),
      });
      const data = await response.json();
      if (!response.ok) {
        setError(data?.error || 'Analysis request failed.');
        return;
      }
      setReport(data.report);
      setMeta({ model: data.model, generatedAt: data.generatedAt });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Network error calling research analyzer.');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="space-y-8">
      <div className="border-b border-[#232336] pb-5">
        <h1 className="text-2xl font-semibold tracking-tight text-[#f1f5f9]">AI Research Laboratory</h1>
        <p className="mt-1 text-sm text-[#94a3b8]">
          Physics-grounded analysis of your recorded experiment logs using strict empirical honesty constraints.
        </p>
      </div>

      <div className="flex flex-wrap gap-2">
        {PRESET_PROMPTS.map((preset) => (
          <button
            key={preset.mode}
            type="button"
            onClick={() => {
              setMode(preset.mode);
              setPrompt(preset.prompt);
            }}
            className={`rounded-md px-3.5 py-1.5 text-xs font-medium border transition-colors whitespace-nowrap ${
              mode === preset.mode
                ? 'border-[#a855f7] bg-[#9333ea]/20 text-[#e9d5ff]'
                : 'border-[#232336] bg-[#0e0e16] text-[#94a3b8] hover:text-white'
            }`}
          >
            {preset.label}
          </button>
        ))}
      </div>

      <section className="rounded-lg border border-[#232336] bg-[#0e0e16] p-6 space-y-4">
        <div className="flex items-center justify-between text-xs">
          <label htmlFor="research-prompt" className="font-medium text-[#cbd5e1]">
            Research question ({selectedDevice.name} · {experiments.length} stored logs attached)
          </label>
        </div>
        <textarea
          id="research-prompt"
          rows={4}
          value={prompt}
          onChange={(e) => setPrompt(e.target.value)}
          className="w-full rounded-md border border-[#2a2a40] bg-[#09090f] px-3.5 py-2.5 text-sm text-[#f1f5f9] focus:border-[#a855f7] focus:outline-none"
          placeholder="Ask for optical limitation analysis, hardware comparison, or a physical test protocol..."
        />
        <div className="flex items-center justify-between gap-4">
          <span className="text-xs text-[#64748b]">
            Responses label theoretical estimates separately from supplied measurements.
          </span>
          <button
            type="button"
            onClick={runAnalysis}
            disabled={loading}
            className="inline-flex items-center gap-2 rounded-md bg-[#9333ea] px-4 py-2 text-sm font-medium text-white hover:bg-[#a855f7] disabled:opacity-60 whitespace-nowrap shrink-0"
          >
            {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : <FlaskConical className="h-4 w-4" />}
            {loading ? 'Analyzing...' : 'Analyze Experiments'}
          </button>
        </div>
      </section>

      {error && (
        <div className="rounded-lg border border-red-500/35 bg-red-500/10 p-4 text-sm text-red-200">
          {error}
        </div>
      )}

      {report && (
        <article className="rounded-lg border border-[#232336] bg-[#0e0e16] p-6 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[#232336] pb-3 text-xs text-[#64748b]">
            <span>Generated Research Report</span>
            {meta && (
              <span className="font-mono tabular-nums">
                {new Date(meta.generatedAt).toLocaleString()}
              </span>
            )}
          </div>
          <div className="whitespace-pre-wrap text-sm text-[#e2e8f0] leading-relaxed font-sans">
            {report}
          </div>
        </article>
      )}
    </div>
  );
}
