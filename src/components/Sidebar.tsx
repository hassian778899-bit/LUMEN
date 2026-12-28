import {
  Activity,
  Camera,
  Cast,
  Code2,
  Cpu,
  FlaskConical,
  History,
  LayoutDashboard,
  Monitor,
  Zap,
  X,
} from 'lucide-react';
import type { LabModuleId } from '../types/lab';

interface NavItem {
  id: LabModuleId;
  label: string;
  section: string;
  icon: typeof LayoutDashboard;
}

export const NAV_ITEMS: NavItem[] = [
  { id: 'dashboard', label: 'Dashboard', section: 'Laboratory', icon: LayoutDashboard },
  { id: 'diagnostics', label: 'Hardware Diagnostics', section: 'Laboratory', icon: Cpu },
  { id: 'flashlight', label: 'Flashlight Lab', section: 'Instruments', icon: Zap },
  { id: 'camera', label: 'Camera Lab', section: 'Instruments', icon: Camera },
  { id: 'display', label: 'Display Lab', section: 'Instruments', icon: Monitor },
  { id: 'connectivity', label: 'Laptop Connection', section: 'Systems', icon: Cast },
  { id: 'research-ai', label: 'AI Research Lab', section: 'Analysis', icon: FlaskConical },
  { id: 'history', label: 'Experiment History', section: 'Analysis', icon: History },
  { id: 'android-code', label: 'Android Project', section: 'Native App', icon: Code2 },
];

interface SidebarProps {
  activeModule: LabModuleId;
  onSelect: (module: LabModuleId) => void;
  selectedDeviceName: string;
  experimentCount: number;
  mobileOpen: boolean;
  onCloseMobile: () => void;
}

export function Sidebar({
  activeModule,
  onSelect,
  selectedDeviceName,
  experimentCount,
  mobileOpen,
  onCloseMobile,
}: SidebarProps) {
  const sections = ['Laboratory', 'Instruments', 'Systems', 'Analysis', 'Native App'];

  const content = (
    <div className="flex h-full flex-col bg-[#0b0b12] border-r border-[#232336]">
      <div className="flex h-16 items-center justify-between px-5 border-b border-[#232336]">
        <div className="flex items-center gap-2.5 min-w-0">
          <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-md bg-[#9333ea]/20 border border-[#a855f7]/40 text-[#c084fc]">
            <Activity className="h-4 w-4" aria-hidden="true" />
          </div>
          <span className="text-base font-semibold tracking-tight text-[#f1f5f9] whitespace-nowrap truncate">
            Projector Lab
          </span>
        </div>
        <button
          type="button"
          onClick={onCloseMobile}
          aria-label="Close navigation menu"
          className="lg:hidden rounded-md p-1.5 text-[#94a3b8] hover:text-white hover:bg-[#1a1a28]"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      <nav className="flex-1 overflow-y-auto px-3 py-4 space-y-5" aria-label="Laboratory modules">
        {sections.map((section) => {
          const items = NAV_ITEMS.filter((item) => item.section === section);
          return (
            <div key={section}>
              <div className="px-2.5 mb-1.5 text-[11px] font-medium tracking-wide text-[#64748b]">
                {section}
              </div>
              <ul className="space-y-0.5">
                {items.map((item) => {
                  const Icon = item.icon;
                  const active = activeModule === item.id;
                  return (
                    <li key={item.id}>
                      <button
                        type="button"
                        onClick={() => {
                          onSelect(item.id);
                          onCloseMobile();
                        }}
                        aria-current={active ? 'page' : undefined}
                        className={`flex w-full items-center justify-between gap-2 rounded-md px-2.5 py-2 text-sm font-medium transition-colors whitespace-nowrap ${
                          active
                            ? 'bg-[#9333ea]/18 text-[#e9d5ff] border border-[#a855f7]/35'
                            : 'text-[#94a3b8] hover:text-[#f1f5f9] hover:bg-[#141420] border border-transparent'
                        }`}
                      >
                        <span className="flex items-center gap-2.5 min-w-0">
                          <Icon
                            className={`h-4 w-4 shrink-0 ${active ? 'text-[#c084fc]' : 'text-[#64748b]'}`}
                            aria-hidden="true"
                          />
                          <span className="truncate">{item.label}</span>
                        </span>
                        {item.id === 'history' && (
                          <span className="font-mono text-xs tabular-nums text-[#64748b]">
                            {experimentCount}
                          </span>
                        )}
                      </button>
                    </li>
                  );
                })}
              </ul>
            </div>
          );
        })}
      </nav>

      <div className="border-t border-[#232336] px-4 py-3.5 text-xs">
        <div className="text-[#64748b]">Active target</div>
        <div className="mt-0.5 font-medium text-[#e2e8f0] truncate">{selectedDeviceName}</div>
        <div className="mt-1 text-[11px] text-[#64748b]">Zero-hardware research mode</div>
      </div>
    </div>
  );

  return (
    <>
      <aside className="hidden lg:block lg:w-64 lg:shrink-0 lg:sticky lg:top-0 lg:h-screen">
        {content}
      </aside>
      {mobileOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <button
            type="button"
            aria-label="Dismiss navigation overlay"
            className="fixed inset-0 bg-black/75"
            onClick={onCloseMobile}
          />
          <div className="relative z-10 w-64 max-w-[82vw] h-full">{content}</div>
        </div>
      )}
    </>
  );
}
