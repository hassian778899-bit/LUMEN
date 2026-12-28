import { useEffect, useState } from 'react';
import { Check, Copy, FileCode2, Loader2 } from 'lucide-react';
import type { AndroidFileEntry } from '../types/lab';

export function AndroidCodeView() {
  const [files, setFiles] = useState<AndroidFileEntry[]>([]);
  const [selectedPath, setSelectedPath] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    let active = true;
    fetch('/api/android-files')
      .then((res) => {
        if (!res.ok) throw new Error('Could not load Android project source files.');
        return res.json();
      })
      .then((data) => {
        if (!active) return;
        const list = (data.files ?? []) as AndroidFileEntry[];
        setFiles(list);
        const preferred = list.find((f) => f.path.endsWith('HardwareDiagnosticsService.kt')) ?? list[0];
        if (preferred) setSelectedPath(preferred.path);
      })
      .catch((err) => {
        if (!active) return;
        setError(err instanceof Error ? err.message : 'Failed to load Android files.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  const selectedFile = files.find((f) => f.path === selectedPath) ?? null;

  const handleCopy = async () => {
    if (!selectedFile) return;
    try {
      await navigator.clipboard.writeText(selectedFile.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      // Clipboard API unavailable
    }
  };

  const categories = Array.from(new Set(files.map((f) => f.category)));

  return (
    <div className="space-y-6">
      <div className="border-b border-[#232336] pb-5">
        <h1 className="text-2xl font-semibold tracking-tight text-[#f1f5f9]">Native Android Project</h1>
        <p className="mt-1 text-sm text-[#94a3b8]">
          Complete Kotlin + Jetpack Compose + Material 3 + CameraX + Room source tree located under <code className="font-mono text-[#c084fc]">/android</code> (minSdk 27 for Vivo Y85 Android 8.1).
        </p>
      </div>

      {loading && (
        <div className="flex items-center gap-2 text-sm text-[#94a3b8]">
          <Loader2 className="h-4 w-4 animate-spin" />
          Loading Android source files...
        </div>
      )}

      {error && (
        <div className="rounded-lg border border-red-500/35 bg-red-500/10 p-4 text-sm text-red-200">
          {error}
        </div>
      )}

      {!loading && !error && (
        <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-stretch">
          <aside className="xl:col-span-4 rounded-lg border border-[#232336] bg-[#0e0e16] p-4 h-[640px] overflow-y-auto space-y-4">
            {categories.map((cat) => (
              <div key={cat}>
                <div className="text-[11px] font-medium text-[#64748b] mb-1.5 px-2">{cat}</div>
                <ul className="space-y-0.5">
                  {files
                    .filter((f) => f.category === cat)
                    .map((file) => {
                      const active = file.path === selectedPath;
                      const displayLabel =
                        file.name === 'build.gradle.kts' && file.path.startsWith('app/')
                          ? 'app/build.gradle.kts'
                          : file.name;
                      return (
                        <li key={file.path}>
                          <button
                            type="button"
                            onClick={() => setSelectedPath(file.path)}
                            className={`flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-left text-xs transition-colors ${
                              active
                                ? 'bg-[#9333ea]/20 text-[#e9d5ff] border border-[#a855f7]/35'
                                : 'text-[#94a3b8] hover:text-white hover:bg-[#141420] border border-transparent'
                            }`}
                          >
                            <FileCode2 className="h-3.5 w-3.5 shrink-0 text-[#c084fc]" aria-hidden="true" />
                            <span className="font-mono truncate">{displayLabel}</span>
                          </button>
                        </li>
                      );
                    })}
                </ul>
              </div>
            ))}
          </aside>

          <section className="xl:col-span-8 rounded-lg border border-[#232336] bg-[#0e0e16] overflow-hidden flex flex-col h-[640px]">
            {selectedFile ? (
              <>
                <div className="flex items-center justify-between gap-4 border-b border-[#232336] bg-[#0b0b12] px-4 py-3 shrink-0">
                  <div className="min-w-0">
                    <div className="font-mono text-xs text-[#f1f5f9] truncate">android/{selectedFile.path}</div>
                    <div className="text-[11px] text-[#64748b] font-mono tabular-nums">
                      {selectedFile.language} · {selectedFile.sizeBytes.toLocaleString()} bytes
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={handleCopy}
                    className="inline-flex items-center gap-1.5 rounded-md border border-[#32324c] bg-[#141420] px-3 py-1.5 text-xs font-medium text-[#e2e8f0] hover:border-[#a855f7]/60 shrink-0"
                  >
                    {copied ? <Check className="h-3.5 w-3.5 text-emerald-400" /> : <Copy className="h-3.5 w-3.5" />}
                    {copied ? 'Copied' : 'Copy'}
                  </button>
                </div>
                <pre className="flex-1 overflow-auto p-4 text-xs font-mono leading-relaxed text-[#e2e8f0] bg-[#09090f]">
                  <code>{selectedFile.content}</code>
                </pre>
              </>
            ) : (
              <div className="p-8 text-sm text-[#64748b]">Select a file to inspect source code.</div>
            )}
          </section>
        </div>
      )}
    </div>
  );
}
