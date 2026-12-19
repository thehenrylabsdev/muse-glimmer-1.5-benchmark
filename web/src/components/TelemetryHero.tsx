import {
  Cpu,
  Gauge,
  Layers,
  ShieldCheck,
  Sparkles,
  Timer,
  Wrench,
  Zap,
} from 'lucide-react';
import type { BenchmarkSummary } from '../types/benchmark';

interface TelemetryHeroProps {
  data: BenchmarkSummary;
}

export function TelemetryHero({ data }: TelemetryHeroProps) {
  const { model, hardware, peaks, deepseek_harness, data_status } = data;

  const archSpecs = [
    { label: 'Parameters', value: '29.6B dense + 1.8B ViT-G/14' },
    { label: 'Context Window', value: model.context_length },
    { label: 'Attention Layout', value: model.attention_layout },
    { label: 'GQA Ratio', value: 'GQA 32/2 (16:1)' },
    { label: 'Reasoning Modes', value: model.reasoning_efforts.join(' / ') },
    { label: 'License', value: model.license },
  ];

  const kpis = [
    {
      label: 'Peak Aggregate TPS',
      icon: Zap,
      accent: 'text-cyan-400',
      border: 'hover:border-cyan-500/40',
      value: peaks.peak_aggregate_tps
        ? `${peaks.peak_aggregate_tps.value.toFixed(1)}`
        : '—',
      unit: peaks.peak_aggregate_tps ? 'tok/s' : 'pending',
      sub: peaks.peak_aggregate_tps
        ? `${peaks.peak_aggregate_tps.label} · B=${peaks.peak_aggregate_tps.batch_size ?? '?'} · ${peaks.peak_aggregate_tps.prompt_len ?? '?'} ctx`
        : 'Awaiting Colab G4 sweep sync',
    },
    {
      label: 'Peak Single-Stream TPS',
      icon: Gauge,
      accent: 'text-emerald-400',
      border: 'hover:border-emerald-500/40',
      value: peaks.peak_single_stream_tps
        ? `${peaks.peak_single_stream_tps.value.toFixed(1)}`
        : '—',
      unit: peaks.peak_single_stream_tps ? 'tok/s' : 'pending',
      sub: peaks.peak_single_stream_tps
        ? `${peaks.peak_single_stream_tps.label} · B=1 · ${peaks.peak_single_stream_tps.prompt_len ?? '?'} ctx`
        : 'Awaiting B=1 decode run',
    },
    {
      label: 'Lowest TTFT p50',
      icon: Timer,
      accent: 'text-amber-400',
      border: 'hover:border-amber-500/40',
      value: peaks.lowest_ttft_p50_ms
        ? `${peaks.lowest_ttft_p50_ms.value.toFixed(0)}`
        : '—',
      unit: peaks.lowest_ttft_p50_ms ? 'ms' : 'pending',
      sub: peaks.lowest_ttft_p50_ms
        ? `${peaks.lowest_ttft_p50_ms.label} · B=${peaks.lowest_ttft_p50_ms.batch_size ?? '?'}`
        : 'Awaiting prefill latency probe',
    },
    {
      label: 'DSH Tool-Call Pass Rate',
      icon: Wrench,
      accent: 'text-violet-400',
      border: 'hover:border-violet-500/40',
      value: deepseek_harness
        ? `${(deepseek_harness.summary.pass_rate * 100).toFixed(0)}%`
        : '—',
      unit: deepseek_harness
        ? `${deepseek_harness.summary.tasks_passed}/${deepseek_harness.summary.tasks_total}`
        : 'pending',
      sub: deepseek_harness
        ? `Tunnel RTT p50: ${deepseek_harness.health.rtt_p50_ms.toFixed(0)} ms`
        : 'Awaiting DeepSeek Harness eval',
    },
  ];

  return (
    <section id="overview" className="relative overflow-hidden border-b border-[#1E293B]">
      <div className="grid-bg pointer-events-none absolute inset-0 opacity-45" />
      <div className="relative mx-auto max-w-7xl px-4 pb-16 pt-12 sm:px-6 sm:pt-16 lg:px-8">
        <div className="flex flex-wrap items-center gap-2.5">
          <span className="inline-flex items-center gap-1.5 rounded-full border border-cyan-500/30 bg-cyan-500/10 px-3 py-1 font-mono text-xs text-cyan-300">
            <Cpu className="h-3.5 w-3.5" />
            {hardware.gpu} · {hardware.vram_gb}GB VRAM
          </span>

          {data_status === 'pending' ? (
            <span className="inline-flex items-center gap-1.5 rounded-full border border-amber-500/30 bg-amber-500/10 px-3 py-1 font-mono text-xs text-amber-300">
              <Sparkles className="h-3.5 w-3.5" />
              Awaiting Colab G4 Benchmark Sync — Zero Fabricated Numbers
            </span>
          ) : (
            <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-500/30 bg-emerald-500/10 px-3 py-1 font-mono text-xs text-emerald-300">
              <ShieldCheck className="h-3.5 w-3.5" />
              Live Verified Telemetry ({data.runs.length} suites)
            </span>
          )}
        </div>

        <div className="mt-6 max-w-4xl">
          <h1 className="text-3xl font-bold tracking-tight text-white sm:text-5xl lg:text-[54px] lg:leading-[1.08]">
            Muse Glimmer 1.5{' '}
            <span className="bg-gradient-to-r from-cyan-400 via-emerald-400 to-violet-400 bg-clip-text text-transparent">
              30B
            </span>
          </h1>
          <p className="mt-4 max-w-2xl text-base leading-relaxed text-slate-300 sm:text-lg">
            High-contrast inference telemetry comparing{' '}
            <span className="font-mono text-cyan-300">llama.cpp</span> (Q4_K_M, DFlash-2, Q8_0)
            and <span className="font-mono text-violet-300">vLLM</span> (NVFP4, BF16) on a
            single 96GB Colab G4, paired with DeepSeek Harness tool-calling evals and a live
            multimodal SSE playground.
          </p>
        </div>

        <div className="mt-8 flex flex-wrap gap-3">
          <a
            href="#playground"
            className="inline-flex items-center gap-2 rounded-lg bg-cyan-500 px-4 py-2.5 text-sm font-semibold text-slate-950 transition hover:bg-cyan-400"
          >
            <Zap className="h-4 w-4" />
            Open Live Playground
          </a>
          <a
            href="#benchmarks"
            className="inline-flex items-center gap-2 rounded-lg border border-[#1E293B] bg-[#0E131F] px-4 py-2.5 text-sm font-medium text-slate-200 transition hover:border-slate-600 hover:text-white"
          >
            <Layers className="h-4 w-4" />
            Explore Telemetry Matrix
          </a>
        </div>

        {/* 4 Headline KPI Cards */}
        <div className="mt-10 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {kpis.map((kpi) => {
            const Icon = kpi.icon;
            return (
              <div
                key={kpi.label}
                className={`glass-card rounded-xl p-5 transition ${kpi.border}`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-medium uppercase tracking-wider text-slate-400">
                    {kpi.label}
                  </span>
                  <Icon className={`h-4 w-4 ${kpi.accent}`} />
                </div>
                <div className="mt-3 flex items-baseline gap-2">
                  <span className="tabular font-mono text-3xl font-semibold tracking-tight text-white">
                    {kpi.value}
                  </span>
                  <span className="font-mono text-xs text-slate-400">{kpi.unit}</span>
                </div>
                <p className="mt-2 truncate font-mono text-[11px] text-slate-400">
                  {kpi.sub}
                </p>
              </div>
            );
          })}
        </div>

        {/* Architecture Spec Grid */}
        <div className="glass-card mt-6 rounded-xl p-4 sm:p-5">
          <div className="mb-3 flex items-center justify-between">
            <span className="font-mono text-[11px] uppercase tracking-wider text-slate-400">
              Architecture Spec Matrix · {model.layers} Layers
            </span>
            <span className="font-mono text-[11px] text-slate-500">
              {model.hf_repo}
            </span>
          </div>
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
            {archSpecs.map((spec) => (
              <div
                key={spec.label}
                className="rounded-lg border border-[#1E293B]/80 bg-[#07090F]/70 p-3"
              >
                <div className="text-[11px] text-slate-400">{spec.label}</div>
                <div className="mt-1 font-mono text-xs font-medium text-slate-100">
                  {spec.value}
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}
