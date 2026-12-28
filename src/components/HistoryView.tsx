import { useMemo, useState } from 'react';
import { Download, Plus, Trash2 } from 'lucide-react';
import type { DeviceProfile, ExperimentRecord } from '../types/lab';
import { serializeExperimentsToCsv, serializeExperimentsToMarkdown } from '../utils/optics';

interface HistoryViewProps {
  selectedDevice: DeviceProfile;
  experiments: ExperimentRecord[];
  onSaveExperiment: (record: Omit<ExperimentRecord, 'id' | 'timestamp'>) => void;
  onDeleteExperiment: (id: string) => void;
}

export function HistoryView({
  selectedDevice,
  experiments,
  onSaveExperiment,
  onDeleteExperiment,
}: HistoryViewProps) {
  const [filterModule, setFilterModule] = useState<string>('All');
  const [compareIds, setCompareIds] = useState<string[]>([]);
  const [showAddForm, setShowAddForm] = useState(false);

  const [newTitle, setNewTitle] = useState('');
  const [newModule, setNewModule] = useState<ExperimentRecord['module']>('Display');
  const [newLux, setNewLux] = useState('');
  const [newDistance, setNewDistance] = useState('1.0');
  const [newConclusion, setNewConclusion] = useState('');
  const [formError, setFormError] = useState<string | null>(null);

  const modules = ['All', 'Diagnostics', 'Flashlight', 'Camera', 'Display', 'Connectivity', 'Optical Theory'];

  const filtered = useMemo(() => {
    if (filterModule === 'All') return experiments;
    return experiments.filter((e) => e.module === filterModule);
  }, [experiments, filterModule]);

  const comparedRecords = useMemo(
    () => experiments.filter((e) => compareIds.includes(e.id)),
    [experiments, compareIds]
  );

  const toggleCompare = (id: string) => {
    setCompareIds((prev) => {
      if (prev.includes(id)) return prev.filter((item) => item !== id);
      if (prev.length >= 3) return [...prev.slice(1), id];
      return [...prev, id];
    });
  };

  const downloadFile = (content: string, filename: string, mime: string) => {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    link.click();
    URL.revokeObjectURL(url);
  };

  const handleSubmitPhysicalEntry = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newTitle.trim() || !newConclusion.trim()) {
      setFormError('Enter both an experiment title and empirical conclusion.');
      return;
    }
    setFormError(null);
    const metrics: Record<string, string | number> = {};
    if (newLux.trim() && Number.isFinite(Number(newLux))) metrics.measuredLux = Number(newLux);
    if (newDistance.trim() && Number.isFinite(Number(newDistance))) metrics.distanceMeters = Number(newDistance);

    onSaveExperiment({
      deviceModel: selectedDevice.name,
      module: newModule,
      title: newTitle.trim(),
      dataSource: 'Physical Device Entry',
      summary: `Manually recorded measurement from physical ${selectedDevice.name}.`,
      parameters: { distanceMeters: Number(newDistance) || 0 },
      metrics,
      physicalConstraintNote: 'Empirical measurement recorded by researcher on physical handset.',
      conclusion: newConclusion.trim(),
    });
    setNewTitle('');
    setNewLux('');
    setNewConclusion('');
    setShowAddForm(false);
  };

  return (
    <div className="space-y-8">
      <div className="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-4 border-b border-[#232336] pb-5">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-[#f1f5f9]">Experiment History</h1>
          <p className="mt-1 text-sm text-[#94a3b8]">
            Local persistence mirroring the Android Room schema. Compare up to 3 runs or export reports.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() => setShowAddForm((prev) => !prev)}
            className="inline-flex items-center gap-2 rounded-md bg-[#9333ea] px-3.5 py-2 text-xs font-medium text-white hover:bg-[#a855f7] whitespace-nowrap"
          >
            <Plus className="h-3.5 w-3.5" />
            Log Physical Reading
          </button>
          <button
            type="button"
            onClick={() => downloadFile(serializeExperimentsToCsv(filtered), 'projector-lab-history.csv', 'text/csv')}
            className="inline-flex items-center gap-1.5 rounded-md border border-[#32324c] bg-[#0e0e16] px-3 py-2 text-xs font-medium text-[#e2e8f0] hover:border-[#a855f7]/60 whitespace-nowrap"
          >
            <Download className="h-3.5 w-3.5" />
            CSV
          </button>
          <button
            type="button"
            onClick={() => downloadFile(serializeExperimentsToMarkdown(filtered), 'projector-lab-report.md', 'text/markdown')}
            className="inline-flex items-center gap-1.5 rounded-md border border-[#32324c] bg-[#0e0e16] px-3 py-2 text-xs font-medium text-[#e2e8f0] hover:border-[#a855f7]/60 whitespace-nowrap"
          >
            <Download className="h-3.5 w-3.5" />
            Markdown
          </button>
        </div>
      </div>

      {showAddForm && (
        <form onSubmit={handleSubmitPhysicalEntry} className="rounded-lg border border-[#a855f7]/35 bg-[#0e0e16] p-6 space-y-4">
          <h2 className="text-base font-semibold text-[#f1f5f9]">Add physical measurement ({selectedDevice.name})</h2>
          {formError && <p className="text-xs text-red-300">{formError}</p>}
          <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
            <div className="md:col-span-2">
              <label htmlFor="exp-title" className="block text-xs text-[#94a3b8] mb-1">Experiment Title</label>
              <input
                id="exp-title"
                type="text"
                value={newTitle}
                onChange={(e) => setNewTitle(e.target.value)}
                placeholder="e.g. Dark-room peak white lux test"
                className="w-full rounded-md border border-[#2a2a40] bg-[#09090f] px-3 py-2 text-sm text-[#f1f5f9] focus:border-[#a855f7] focus:outline-none"
              />
            </div>
            <div>
              <label htmlFor="exp-module" className="block text-xs text-[#94a3b8] mb-1">Module</label>
              <select
                id="exp-module"
                value={newModule}
                onChange={(e) => setNewModule(e.target.value as ExperimentRecord['module'])}
                className="w-full rounded-md border border-[#2a2a40] bg-[#09090f] px-3 py-2 text-sm text-[#f1f5f9] focus:border-[#a855f7] focus:outline-none"
              >
                {modules.filter((m) => m !== 'All').map((m) => (
                  <option key={m} value={m}>{m}</option>
                ))}
              </select>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label htmlFor="exp-lux" className="block text-xs text-[#94a3b8] mb-1">Lux</label>
                <input
                  id="exp-lux"
                  type="number"
                  step="0.1"
                  value={newLux}
                  onChange={(e) => setNewLux(e.target.value)}
                  placeholder="4.2"
                  className="w-full rounded-md border border-[#2a2a40] bg-[#09090f] px-3 py-2 text-sm font-mono text-[#f1f5f9] focus:border-[#a855f7] focus:outline-none"
                />
              </div>
              <div>
                <label htmlFor="exp-dist" className="block text-xs text-[#94a3b8] mb-1">Dist (m)</label>
                <input
                  id="exp-dist"
                  type="number"
                  step="0.1"
                  value={newDistance}
                  onChange={(e) => setNewDistance(e.target.value)}
                  className="w-full rounded-md border border-[#2a2a40] bg-[#09090f] px-3 py-2 text-sm font-mono text-[#f1f5f9] focus:border-[#a855f7] focus:outline-none"
                />
              </div>
            </div>
          </div>
          <div>
            <label htmlFor="exp-conclusion" className="block text-xs text-[#94a3b8] mb-1">Observed Conclusion</label>
            <input
              id="exp-conclusion"
              type="text"
              value={newConclusion}
              onChange={(e) => setNewConclusion(e.target.value)}
              placeholder="Describe what was actually measured on the wall or screen."
              className="w-full rounded-md border border-[#2a2a40] bg-[#09090f] px-3 py-2 text-sm text-[#f1f5f9] focus:border-[#a855f7] focus:outline-none"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setShowAddForm(false)}
              className="rounded-md border border-[#32324c] px-4 py-1.5 text-xs text-[#cbd5e1]"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="rounded-md bg-[#9333ea] px-4 py-1.5 text-xs font-medium text-white hover:bg-[#a855f7]"
            >
              Save Measurement
            </button>
          </div>
        </form>
      )}

      {/* Filter Bar */}
      <div className="flex flex-wrap gap-2">
        {modules.map((mod) => (
          <button
            key={mod}
            type="button"
            onClick={() => setFilterModule(mod)}
            className={`rounded-md px-3 py-1.5 text-xs font-medium border transition-colors whitespace-nowrap ${
              filterModule === mod
                ? 'border-[#a855f7] bg-[#9333ea]/20 text-[#e9d5ff]'
                : 'border-[#232336] bg-[#0e0e16] text-[#94a3b8] hover:text-white'
            }`}
          >
            {mod}
          </button>
        ))}
      </div>

      {/* Side-by-Side Comparison */}
      {comparedRecords.length >= 2 && (
        <section className="rounded-lg border border-[#a855f7]/40 bg-[#0e0e16] p-5 space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold text-[#e9d5ff]">Side-by-side comparison ({comparedRecords.length})</h2>
            <button type="button" onClick={() => setCompareIds([])} className="text-xs text-[#94a3b8] hover:text-white">
              Clear
            </button>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4 text-xs">
            {comparedRecords.map((rec) => (
              <div key={rec.id} className="rounded-md border border-[#232336] bg-[#09090f] p-4 space-y-2">
                <div className="font-semibold text-[#f1f5f9]">{rec.title}</div>
                <div className="text-[#c084fc]">{rec.module} · {rec.dataSource}</div>
                <div className="font-mono text-[#cbd5e1] space-y-0.5">
                  {Object.entries(rec.metrics).map(([k, v]) => (
                    <div key={k}>{k}: {v}</div>
                  ))}
                </div>
                <p className="text-[#94a3b8]">{rec.conclusion}</p>
              </div>
            ))}
          </div>
        </section>
      )}

      {/* Records List */}
      <section className="rounded-lg border border-[#232336] bg-[#0e0e16] divide-y divide-[#1d1d2d]">
        {filtered.length === 0 ? (
          <div className="p-8 text-center text-sm text-[#64748b]">
            No experiments recorded for this filter.
          </div>
        ) : (
          filtered.map((rec) => {
            const isCompared = compareIds.includes(rec.id);
            return (
              <div key={rec.id} className="p-5 flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                <div className="space-y-1.5 max-w-3xl">
                  <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
                    <h3 className="text-sm font-semibold text-[#f1f5f9]">{rec.title}</h3>
                    <span className="text-xs text-[#64748b]">·</span>
                    <span className="text-xs text-[#c084fc]">{rec.module}</span>
                    <span className="text-xs text-[#64748b]">·</span>
                    <span className="text-xs text-[#94a3b8]">{rec.dataSource}</span>
                  </div>
                  <p className="text-xs text-[#94a3b8] leading-relaxed">{rec.conclusion}</p>
                  <div className="flex flex-wrap gap-x-4 gap-y-1 text-xs font-mono tabular-nums text-[#cbd5e1]">
                    {Object.entries(rec.metrics).map(([k, v]) => (
                      <span key={k}>{k}: {v}</span>
                    ))}
                  </div>
                  <div className="text-[11px] text-[#64748b]">
                    {rec.deviceModel} · {new Date(rec.timestamp).toLocaleString()}
                  </div>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                  <button
                    type="button"
                    onClick={() => toggleCompare(rec.id)}
                    className={`rounded-md border px-2.5 py-1 text-xs font-medium transition-colors whitespace-nowrap ${
                      isCompared
                        ? 'border-[#a855f7] bg-[#9333ea]/20 text-[#e9d5ff]'
                        : 'border-[#32324c] text-[#94a3b8] hover:text-white'
                    }`}
                  >
                    {isCompared ? 'Comparing' : 'Compare'}
                  </button>
                  <button
                    type="button"
                    onClick={() => onDeleteExperiment(rec.id)}
                    aria-label={`Delete ${rec.title}`}
                    className="rounded-md p-1.5 text-[#64748b] hover:text-red-400 hover:bg-red-500/10"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>
              </div>
            );
          })
        )}
      </section>
    </div>
  );
}
