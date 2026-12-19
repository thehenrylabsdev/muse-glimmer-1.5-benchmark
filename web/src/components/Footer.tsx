import { Activity, Github } from 'lucide-react';

interface FooterProps {
  generatedAt: string;
  schemaVersion: string;
}

export function Footer({ generatedAt, schemaVersion }: FooterProps) {
  return (
    <footer className="border-t border-[#1E293B] bg-[#07090F]/95 py-10">
      <div className="mx-auto flex max-w-7xl flex-col items-start justify-between gap-4 px-4 sm:flex-row sm:items-center sm:px-6 lg:px-8">
        <div className="flex items-center gap-2.5">
          <Activity className="h-4 w-4 text-cyan-400" />
          <span className="font-mono text-xs text-slate-400">
            Muse Glimmer 1.5 30B · Schema v{schemaVersion} · Updated {generatedAt}
          </span>
        </div>
        <a
          href="https://github.com/thehenrylabsdev/muse-glimmer-1.5-benchmark"
          target="_blank"
          rel="noreferrer"
          className="inline-flex items-center gap-1.5 font-mono text-xs text-slate-400 transition hover:text-white"
        >
          <Github className="h-3.5 w-3.5" />
          thehenrylabsdev/muse-glimmer-1.5-benchmark
        </a>
      </div>
    </footer>
  );
}
