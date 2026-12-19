import { Activity, Github, Menu, X } from 'lucide-react';
import { useState } from 'react';

interface NavbarProps {
  dataStatus: 'pending' | 'live';
  hasTunnel: boolean;
}

const NAV_LINKS = [
  { href: '#overview', label: 'Overview' },
  { href: '#benchmarks', label: 'Benchmarks' },
  { href: '#dsh', label: 'DeepSeek Harness' },
  { href: '#playground', label: 'Live Playground' },
  { href: '#android', label: 'Android App' },
];

export function Navbar({ dataStatus, hasTunnel }: NavbarProps) {
  const [open, setOpen] = useState(false);

  return (
    <header className="sticky top-0 z-50 border-b border-[#1E293B]/90 bg-[#07090F]/80 backdrop-blur-xl">
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
        <a href="#overview" className="flex items-center gap-2.5 group">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg border border-cyan-500/40 bg-cyan-500/10 text-cyan-400 shadow-[0_0_20px_rgba(6,182,212,0.18)]">
            <Activity className="h-4 w-4" />
          </div>
          <div className="flex flex-col leading-none">
            <span className="font-semibold tracking-tight text-slate-100 text-sm">
              Muse Glimmer 1.5
            </span>
            <span className="font-mono text-[10px] uppercase tracking-wider text-slate-400">
              G4 · 96GB Telemetry
            </span>
          </div>
        </a>

        <nav className="hidden items-center gap-1 md:flex">
          {NAV_LINKS.map((link) => (
            <a
              key={link.href}
              href={link.href}
              className="rounded-md px-3 py-1.5 text-sm font-medium text-slate-300 transition hover:bg-slate-800/70 hover:text-white"
            >
              {link.label}
            </a>
          ))}
        </nav>

        <div className="hidden items-center gap-3 md:flex">
          {dataStatus === 'live' ? (
            <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-500/30 bg-emerald-500/10 px-2.5 py-1 font-mono text-[11px] font-medium text-emerald-300">
              <span className="h-1.5 w-1.5 rounded-full bg-emerald-400 animate-pulse" />
              {hasTunnel ? 'LIVE TELEMETRY' : 'SYNCED DATA'}
            </span>
          ) : (
            <span className="inline-flex items-center gap-1.5 rounded-full border border-amber-500/30 bg-amber-500/10 px-2.5 py-1 font-mono text-[11px] font-medium text-amber-300">
              <span className="h-1.5 w-1.5 rounded-full bg-amber-400" />
              AWAITING SYNC
            </span>
          )}

          <a
            href="https://github.com/thehenrylabsdev/muse-glimmer-1.5-benchmark"
            target="_blank"
            rel="noreferrer"
            className="inline-flex items-center gap-1.5 rounded-lg border border-[#1E293B] bg-[#0E131F] px-3 py-1.5 text-xs font-medium text-slate-200 transition hover:border-slate-600 hover:text-white"
          >
            <Github className="h-3.5 w-3.5" />
            GitHub
          </a>
        </div>

        <button
          type="button"
          onClick={() => setOpen((v) => !v)}
          className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-[#1E293B] bg-[#0E131F] text-slate-300 md:hidden"
          aria-label="Toggle navigation menu"
        >
          {open ? <X className="h-4 w-4" /> : <Menu className="h-4 w-4" />}
        </button>
      </div>

      {open && (
        <div className="border-t border-[#1E293B] bg-[#07090F]/95 px-4 pb-4 pt-2 md:hidden">
          <div className="flex flex-col gap-1">
            {NAV_LINKS.map((link) => (
              <a
                key={link.href}
                href={link.href}
                onClick={() => setOpen(false)}
                className="rounded-md px-3 py-2 text-sm font-medium text-slate-200 hover:bg-slate-800/70"
              >
                {link.label}
              </a>
            ))}
            <a
              href="https://github.com/thehenrylabsdev/muse-glimmer-1.5-benchmark"
              target="_blank"
              rel="noreferrer"
              className="mt-2 inline-flex items-center justify-center gap-2 rounded-lg border border-[#1E293B] bg-[#0E131F] px-3 py-2 text-sm font-medium text-slate-200"
            >
              <Github className="h-4 w-4" />
              GitHub Repository
            </a>
          </div>
        </div>
      )}
    </header>
  );
}
