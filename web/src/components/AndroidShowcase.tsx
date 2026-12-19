import { useState } from 'react';
import {
  BarChart3,
  Check,
  Copy,
  Image as ImageIcon,
  Radio,
  Smartphone,
  WifiOff,
} from 'lucide-react';

const FEATURES = [
  {
    icon: Radio,
    title: 'Live SSE Telemetry HUD',
    desc: 'Real-time TTFT, decode tok/s, token counter, and collapsible reasoning trace per turn.',
    accent: 'text-cyan-400',
  },
  {
    icon: BarChart3,
    title: 'Native Canvas Charts',
    desc: 'Interactive Jetpack Compose Canvas plots comparing Q4_K, DFlash-2, Q8_0, NVFP4, and BF16.',
    accent: 'text-emerald-400',
  },
  {
    icon: ImageIcon,
    title: 'Vision Image Picker',
    desc: 'Attach gallery photos or camera frames encoded as base64 image_url for ViT-G/14 testing.',
    accent: 'text-violet-400',
  },
  {
    icon: WifiOff,
    title: 'Offline Benchmark Bundle',
    desc: 'Ships canonical benchmark_summary.json inside assets for instant offline telemetry browsing.',
    accent: 'text-amber-400',
  },
];

const SCREENSHOT_SLOTS = [
  {
    label: 'Benchmarks & Canvas Charts',
    hint: '726.1 tok/s Peak · B1–B32 Scaling',
    src: `${import.meta.env.BASE_URL}screenshots/benchmarks.png`,
  },
  {
    label: 'Live SSE Playground',
    hint: 'Streaming HUD · Vision · Effort Toggle',
    src: `${import.meta.env.BASE_URL}screenshots/playground.png`,
  },
  {
    label: 'Harness & Tunnel Probe',
    hint: 'Live HTTP 200 over trycloudflare.com',
    src: `${import.meta.env.BASE_URL}screenshots/harness.png`,
  },
];

const ADB_SNIPPET = `cd android
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk`;

export function AndroidShowcase() {
  const [copied, setCopied] = useState(false);

  const copyAdb = async () => {
    await navigator.clipboard.writeText(ADB_SNIPPET);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  return (
    <section id="android" className="py-16">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <div className="flex flex-col gap-3 md:flex-row md:items-end md:justify-between">
          <div>
            <span className="font-mono text-xs uppercase tracking-wider text-amber-400">
              Native Mobile Companion
            </span>
            <h2 className="mt-1 text-2xl font-bold tracking-tight text-white sm:text-3xl">
              Android App — Kotlin &amp; Jetpack Compose
            </h2>
            <p className="mt-2 max-w-2xl text-sm text-slate-400">
              Material 3 Dark companion client sharing the exact obsidian palette and canonical{' '}
              <code className="font-mono text-slate-200">benchmark_summary.json</code> schema.
            </p>
          </div>
          <span className="inline-flex w-fit items-center gap-1.5 rounded-full border border-[#1E293B] bg-[#0E131F] px-3 py-1 font-mono text-xs text-slate-300">
            <Smartphone className="h-3.5 w-3.5 text-amber-400" />
            Kotlin · Compose · Material 3 Dark
          </span>
        </div>

        <div className="mt-8 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {FEATURES.map((feat) => {
            const Icon = feat.icon;
            return (
              <div key={feat.title} className="glass-card rounded-xl p-5">
                <Icon className={`h-5 w-5 ${feat.accent}`} />
                <h3 className="mt-3 text-sm font-semibold text-white">{feat.title}</h3>
                <p className="mt-1.5 text-xs leading-relaxed text-slate-400">{feat.desc}</p>
              </div>
            );
          })}
        </div>

        {/* Live Android Device Screenshots */}
        <div className="mt-8 grid grid-cols-1 gap-6 md:grid-cols-3">
          {SCREENSHOT_SLOTS.map((slot) => (
            <figure
              key={slot.label}
              className="glass-card flex flex-col overflow-hidden rounded-2xl p-3"
            >
              <div className="overflow-hidden rounded-xl border border-[#1E293B] bg-[#07090F]">
                <img
                  src={slot.src}
                  alt={`${slot.label} — verified on Android 11 device`}
                  className="mx-auto block w-full max-w-[300px] object-cover"
                  loading="lazy"
                />
              </div>
              <figcaption className="mt-3 px-1 text-center">
                <div className="text-sm font-semibold text-slate-100">{slot.label}</div>
                <div className="mt-0.5 font-mono text-[11px] text-slate-400">{slot.hint}</div>
              </figcaption>
            </figure>
          ))}
        </div>

        {/* ADB Install Snippet */}
        <div className="glass-card mt-8 overflow-hidden rounded-xl">
          <div className="flex items-center justify-between border-b border-[#1E293B] px-4 py-3">
            <span className="font-mono text-xs text-slate-300">Build &amp; Install via ADB</span>
            <button
              type="button"
              onClick={copyAdb}
              className="inline-flex items-center gap-1.5 rounded-md border border-[#1E293B] bg-[#07090F] px-2.5 py-1 font-mono text-[11px] text-slate-300 transition hover:border-slate-600 hover:text-white"
            >
              {copied ? (
                <>
                  <Check className="h-3 w-3 text-emerald-400" />
                  Copied
                </>
              ) : (
                <>
                  <Copy className="h-3 w-3" />
                  Copy
                </>
              )}
            </button>
          </div>
          <pre className="overflow-x-auto bg-[#07090F]/90 p-4 font-mono text-xs leading-relaxed text-emerald-200">
            <code>{ADB_SNIPPET}</code>
          </pre>
        </div>
      </div>
    </section>
  );
}
