import { useMemo, useState } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import {
  ArrowUpDown,
  ChevronDown,
  ChevronUp,
  Database,
  Download,
  ExternalLink,
  Info,
} from 'lucide-react';
import type { BenchmarkSummary, EngineRun } from '../types/benchmark';

interface BenchmarkChartsProps {
  data: BenchmarkSummary;
}

const PROMPT_LENGTHS = [512, 2048, 8192, 32768];

const ENGINE_PALETTE: { id: string; label: string; color: string }[] = [
  { id: 'llamacpp_q4k', label: 'llama.cpp Q4_K', color: '#06B6D4' },
  { id: 'llamacpp_q4k_dflash', label: 'Q4_K + DFlash-2', color: '#10B981' },
  { id: 'llamacpp_q8_0', label: 'llama.cpp Q8_0', color: '#F59E0B' },
  { id: 'vllm_nvfp4', label: 'vLLM NVFP4', color: '#8B5CF6' },
  { id: 'vllm_bf16', label: 'vLLM BF16', color: '#F43F5E' },
];

type SortKey =
  | 'label'
  | 'prompt_len'
  | 'batch_size'
  | 'aggregate_tps'
  | 'per_user_tps'
  | 'ttft_p50_ms'
  | 'ttft_p95_ms';

interface FlatRow {
  run_id: string;
  label: string;
  color: string;
  prompt_len: number;
  batch_size: number;
  aggregate_tps: number;
  per_user_tps: number;
  ttft_p50_ms: number;
  ttft_p95_ms: number;
  error_rate: number;
}

function downloadFile(filename: string, content: string, mime: string) {
  const blob = new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

const tooltipStyle = {
  backgroundColor: '#0E131F',
  border: '1px solid #1E293B',
  borderRadius: '8px',
  fontSize: '12px',
  fontFamily: '"JetBrains Mono", monospace',
  color: '#F1F5F9',
};

export function BenchmarkCharts({ data }: BenchmarkChartsProps) {
  const hasRuns = data.runs.length > 0;
  const [selectedPromptLen, setSelectedPromptLen] = useState<number>(2048);
  const [activeRunIds, setActiveRunIds] = useState<string[]>(() =>
    data.runs.length > 0 ? data.runs.map((r) => r.id) : ENGINE_PALETTE.map((e) => e.id),
  );
  const [sortKey, setSortKey] = useState<SortKey>('aggregate_tps');
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('desc');
  const [showRefPanel, setShowRefPanel] = useState(true);

  const visibleRuns: EngineRun[] = useMemo(
    () => data.runs.filter((r) => activeRunIds.includes(r.id)),
    [data.runs, activeRunIds],
  );

  const toggleRun = (id: string) => {
    setActiveRunIds((prev) =>
      prev.includes(id)
        ? prev.length > 1
          ? prev.filter((x) => x !== id)
          : prev
        : [...prev, id],
    );
  };

  const batchChartData = useMemo(() => {
    const batchSet = new Set<number>();
    visibleRuns.forEach((run) => {
      run.matrix
        .filter((r) => r.prompt_len === selectedPromptLen)
        .forEach((r) => batchSet.add(r.batch_size));
    });
    const batches = Array.from(batchSet).sort((a, b) => a - b);
    return batches.map((bs) => {
      const point: Record<string, number | string> = { batch_size: bs, label: `B=${bs}` };
      visibleRuns.forEach((run) => {
        const match = run.matrix.find(
          (r) => r.prompt_len === selectedPromptLen && r.batch_size === bs,
        );
        if (match) {
          point[`${run.id}_agg`] = match.aggregate_tps;
          point[`${run.id}_user`] = match.per_user_tps;
          point[`${run.id}_p50`] = match.ttft_p50_ms;
          point[`${run.id}_p95`] = match.ttft_p95_ms;
        }
      });
      return point;
    });
  }, [visibleRuns, selectedPromptLen]);

  const reasoningChartData = useMemo(() => {
    const efforts = ['low', 'medium', 'high', 'xhigh'];
    return efforts.map((eff) => {
      const row: Record<string, number | string> = { effort: eff };
      visibleRuns.forEach((run) => {
        const match = run.reasoning_sweep.find((r) => r.reasoning_effort === eff);
        if (match) {
          row[`${run.id}_tokens`] = match.avg_output_tokens;
          row[`${run.id}_lat`] = match.latency_p50_ms;
        }
      });
      return row;
    });
  }, [visibleRuns]);

  const flatRows: FlatRow[] = useMemo(() => {
    const rows: FlatRow[] = [];
    visibleRuns.forEach((run) => {
      run.matrix.forEach((m) => {
        rows.push({
          run_id: run.id,
          label: run.label,
          color: run.color,
          prompt_len: m.prompt_len,
          batch_size: m.batch_size,
          aggregate_tps: m.aggregate_tps,
          per_user_tps: m.per_user_tps,
          ttft_p50_ms: m.ttft_p50_ms,
          ttft_p95_ms: m.ttft_p95_ms,
          error_rate: m.error_rate,
        });
      });
    });
    rows.sort((a, b) => {
      const av = a[sortKey];
      const bv = b[sortKey];
      if (typeof av === 'string' && typeof bv === 'string') {
        return sortDir === 'asc' ? av.localeCompare(bv) : bv.localeCompare(av);
      }
      return sortDir === 'asc' ? Number(av) - Number(bv) : Number(bv) - Number(av);
    });
    return rows;
  }, [visibleRuns, sortKey, sortDir]);

  const handleSort = (key: SortKey) => {
    if (sortKey === key) {
      setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
    } else {
      setSortKey(key);
      setSortDir('desc');
    }
  };

  const exportCsv = () => {
    const header = [
      'engine_label',
      'prompt_len',
      'batch_size',
      'aggregate_tps',
      'per_user_tps',
      'ttft_p50_ms',
      'ttft_p95_ms',
      'error_rate',
    ].join(',');
    const lines = flatRows.map((r) =>
      [
        `"${r.label}"`,
        r.prompt_len,
        r.batch_size,
        r.aggregate_tps,
        r.per_user_tps,
        r.ttft_p50_ms,
        r.ttft_p95_ms,
        r.error_rate,
      ].join(','),
    );
    downloadFile('muse-glimmer-1.5-g4-benchmarks.csv', [header, ...lines].join('\n'), 'text/csv');
  };

  const exportJson = () => {
    downloadFile(
      'benchmark_summary.json',
      JSON.stringify(data, null, 2),
      'application/json',
    );
  };

  const legendItems = hasRuns
    ? data.runs.map((r) => ({ id: r.id, label: r.label, color: r.color }))
    : ENGINE_PALETTE;

  return (
    <section id="benchmarks" className="border-b border-[#1E293B] py-16">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <div className="flex flex-col gap-4 md:flex-row md:items-end md:justify-between">
          <div>
            <span className="font-mono text-xs uppercase tracking-wider text-cyan-400">
              Throughput &amp; Latency Telemetry
            </span>
            <h2 className="mt-1 text-2xl font-bold tracking-tight text-white sm:text-3xl">
              Colab G4 Concurrency Matrix (B=1 to 32)
            </h2>
            <p className="mt-2 max-w-2xl text-sm text-slate-400">
              Filter by engine/quantization suite and target prompt length across 512, 2K, 8K,
              and 32K context buckets.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={exportCsv}
              disabled={!hasRuns}
              className="inline-flex items-center gap-1.5 rounded-lg border border-[#1E293B] bg-[#0E131F] px-3 py-1.5 font-mono text-xs text-slate-200 transition hover:border-slate-600 disabled:cursor-not-allowed disabled:opacity-40"
            >
              <Download className="h-3.5 w-3.5" />
              CSV
            </button>
            <button
              type="button"
              onClick={exportJson}
              className="inline-flex items-center gap-1.5 rounded-lg border border-[#1E293B] bg-[#0E131F] px-3 py-1.5 font-mono text-xs text-slate-200 transition hover:border-slate-600"
            >
              <Download className="h-3.5 w-3.5" />
              JSON
            </button>
          </div>
        </div>

        {/* Filter Controls */}
        <div className="glass-card mt-6 flex flex-col gap-4 rounded-xl p-4 lg:flex-row lg:items-center lg:justify-between">
          <div className="flex flex-wrap items-center gap-2">
            <span className="mr-1 font-mono text-[11px] uppercase tracking-wider text-slate-400">
              Engines
            </span>
            {legendItems.map((item) => {
              const active = activeRunIds.includes(item.id);
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => toggleRun(item.id)}
                  className={`inline-flex items-center gap-2 rounded-full border px-3 py-1 font-mono text-xs transition ${
                    active
                      ? 'border-slate-600 bg-slate-800/80 text-white'
                      : 'border-[#1E293B] bg-transparent text-slate-500 hover:text-slate-300'
                  }`}
                >
                  <span
                    className="h-2 w-2 rounded-full"
                    style={{ backgroundColor: item.color, opacity: active ? 1 : 0.35 }}
                  />
                  {item.label}
                </button>
              );
            })}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <span className="mr-1 font-mono text-[11px] uppercase tracking-wider text-slate-400">
              Prompt Len
            </span>
            {PROMPT_LENGTHS.map((len) => (
              <button
                key={len}
                type="button"
                onClick={() => setSelectedPromptLen(len)}
                className={`tabular rounded-md border px-2.5 py-1 font-mono text-xs transition ${
                  selectedPromptLen === len
                    ? 'border-cyan-500/60 bg-cyan-500/15 text-cyan-300'
                    : 'border-[#1E293B] bg-[#07090F] text-slate-400 hover:text-slate-200'
                }`}
              >
                {len.toLocaleString()}
              </button>
            ))}
          </div>
        </div>

        {/* Pending Empty State OR 4 Live Recharts Panels */}
        {!hasRuns ? (
          <div className="glass-card mt-6 flex flex-col items-center justify-center rounded-xl border-dashed border-amber-500/30 px-6 py-16 text-center">
            <div className="flex h-12 w-12 items-center justify-center rounded-xl border border-amber-500/30 bg-amber-500/10 text-amber-400">
              <Database className="h-6 w-6" />
            </div>
            <h3 className="mt-4 text-lg font-semibold text-white">
              Awaiting Colab G4 Benchmark Sync
            </h3>
            <p className="mt-2 max-w-xl text-sm text-slate-400">
              No synthetic or fabricated telemetry numbers are displayed here. Run the sweeps in{' '}
              <code className="rounded bg-slate-800 px-1.5 py-0.5 font-mono text-xs text-cyan-300">
                benchmarks/scripts/bench_openai_concurrency.py
              </code>{' '}
              and sync with{' '}
              <code className="rounded bg-slate-800 px-1.5 py-0.5 font-mono text-xs text-emerald-300">
                merge_results.py --copy-web web/src/data/benchmark_summary.json
              </code>
              .
            </p>
            <div className="mt-6 grid w-full max-w-3xl grid-cols-2 gap-3 sm:grid-cols-4">
              {[
                '1. Aggregate System TPS',
                '2. Per-User Decode TPS',
                '3. TTFT p50 / p95 (ms)',
                '4. Reasoning Efficiency',
              ].map((title) => (
                <div
                  key={title}
                  className="rounded-lg border border-[#1E293B] bg-[#07090F]/70 p-3 font-mono text-[11px] text-slate-400"
                >
                  {title}
                </div>
              ))}
            </div>
          </div>
        ) : (
          <>
            <div className="mt-6 grid grid-cols-1 gap-6 lg:grid-cols-2">
              {/* Chart 1: Aggregate TPS */}
              <div className="glass-card rounded-xl p-5">
                <div className="mb-4 flex items-center justify-between">
                  <h3 className="text-sm font-semibold text-white">
                    Aggregate System TPS vs Batch Size
                  </h3>
                  <span className="tabular font-mono text-[11px] text-slate-400">
                    ctx={selectedPromptLen} · tok/s
                  </span>
                </div>
                <div className="h-64 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <LineChart data={batchChartData}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#1E293B" />
                      <XAxis dataKey="label" stroke="#64748B" fontSize={11} />
                      <YAxis stroke="#64748B" fontSize={11} />
                      <Tooltip contentStyle={tooltipStyle} />
                      <Legend wrapperStyle={{ fontSize: 11 }} />
                      {visibleRuns.map((run) => (
                        <Line
                          key={run.id}
                          type="monotone"
                          dataKey={`${run.id}_agg`}
                          name={run.label}
                          stroke={run.color}
                          strokeWidth={2.5}
                          dot={{ r: 3.5 }}
                          activeDot={{ r: 5 }}
                        />
                      ))}
                    </LineChart>
                  </ResponsiveContainer>
                </div>
              </div>

              {/* Chart 2: Per-User Decode TPS */}
              <div className="glass-card rounded-xl p-5">
                <div className="mb-4 flex items-center justify-between">
                  <h3 className="text-sm font-semibold text-white">
                    Per-User Decode TPS vs Batch Size
                  </h3>
                  <span className="tabular font-mono text-[11px] text-slate-400">
                    ctx={selectedPromptLen} · tok/s/user
                  </span>
                </div>
                <div className="h-64 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <LineChart data={batchChartData}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#1E293B" />
                      <XAxis dataKey="label" stroke="#64748B" fontSize={11} />
                      <YAxis stroke="#64748B" fontSize={11} />
                      <Tooltip contentStyle={tooltipStyle} />
                      <Legend wrapperStyle={{ fontSize: 11 }} />
                      {visibleRuns.map((run) => (
                        <Line
                          key={run.id}
                          type="monotone"
                          dataKey={`${run.id}_user`}
                          name={run.label}
                          stroke={run.color}
                          strokeWidth={2.5}
                          dot={{ r: 3.5 }}
                        />
                      ))}
                    </LineChart>
                  </ResponsiveContainer>
                </div>
              </div>

              {/* Chart 3: TTFT p50 / p95 */}
              <div className="glass-card rounded-xl p-5">
                <div className="mb-4 flex items-center justify-between">
                  <h3 className="text-sm font-semibold text-white">
                    TTFT p50 / p95 Latency vs Batch Size
                  </h3>
                  <span className="tabular font-mono text-[11px] text-slate-400">
                    ctx={selectedPromptLen} · ms (solid p50, dashed p95)
                  </span>
                </div>
                <div className="h-64 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <LineChart data={batchChartData}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#1E293B" />
                      <XAxis dataKey="label" stroke="#64748B" fontSize={11} />
                      <YAxis stroke="#64748B" fontSize={11} />
                      <Tooltip contentStyle={tooltipStyle} />
                      <Legend wrapperStyle={{ fontSize: 11 }} />
                      {visibleRuns.map((run) => (
                        <Line
                          key={`${run.id}_p50`}
                          type="monotone"
                          dataKey={`${run.id}_p50`}
                          name={`${run.label} p50`}
                          stroke={run.color}
                          strokeWidth={2.2}
                          dot={{ r: 3 }}
                        />
                      ))}
                      {visibleRuns.map((run) => (
                        <Line
                          key={`${run.id}_p95`}
                          type="monotone"
                          dataKey={`${run.id}_p95`}
                          name={`${run.label} p95`}
                          stroke={run.color}
                          strokeWidth={1.5}
                          strokeDasharray="4 4"
                          dot={false}
                        />
                      ))}
                    </LineChart>
                  </ResponsiveContainer>
                </div>
              </div>

              {/* Chart 4: Reasoning Effort Sweep */}
              <div className="glass-card rounded-xl p-5">
                <div className="mb-4 flex items-center justify-between">
                  <h3 className="text-sm font-semibold text-white">
                    Reasoning Effort Token Output &amp; Efficiency
                  </h3>
                  <span className="font-mono text-[11px] text-slate-400">
                    low / medium / high / xhigh
                  </span>
                </div>
                <div className="h-64 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <BarChart data={reasoningChartData}>
                      <CartesianGrid strokeDasharray="3 3" stroke="#1E293B" />
                      <XAxis dataKey="effort" stroke="#64748B" fontSize={11} />
                      <YAxis stroke="#64748B" fontSize={11} />
                      <Tooltip contentStyle={tooltipStyle} />
                      <Legend wrapperStyle={{ fontSize: 11 }} />
                      {visibleRuns.map((run) => (
                        <Bar
                          key={run.id}
                          dataKey={`${run.id}_tokens`}
                          name={`${run.label} avg tokens`}
                          fill={run.color}
                          radius={[4, 4, 0, 0]}
                        />
                      ))}
                    </BarChart>
                  </ResponsiveContainer>
                </div>
              </div>
            </div>

            {/* Sortable Raw Telemetry Table */}
            <div className="glass-card mt-6 overflow-hidden rounded-xl">
              <div className="flex items-center justify-between border-b border-[#1E293B] px-5 py-3.5">
                <h3 className="text-sm font-semibold text-white">Raw Telemetry Matrix</h3>
                <span className="tabular font-mono text-[11px] text-slate-400">
                  {flatRows.length} rows
                </span>
              </div>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-[#1E293B] bg-[#07090F]/80 font-mono text-[11px] uppercase tracking-wider text-slate-400">
                    <tr>
                      {(
                        [
                          ['label', 'Engine / Quant'],
                          ['prompt_len', 'Prompt'],
                          ['batch_size', 'Batch'],
                          ['aggregate_tps', 'Agg TPS'],
                          ['per_user_tps', 'User TPS'],
                          ['ttft_p50_ms', 'TTFT p50'],
                          ['ttft_p95_ms', 'TTFT p95'],
                        ] as [SortKey, string][]
                      ).map(([key, label]) => (
                        <th key={key} className="px-4 py-3">
                          <button
                            type="button"
                            onClick={() => handleSort(key)}
                            className="inline-flex items-center gap-1 hover:text-white"
                          >
                            {label}
                            <ArrowUpDown className="h-3 w-3 opacity-60" />
                          </button>
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[#1E293B]/70 font-mono">
                    {flatRows.map((row, idx) => (
                      <tr
                        key={`${row.run_id}-${row.prompt_len}-${row.batch_size}-${idx}`}
                        className="hover:bg-slate-800/30"
                      >
                        <td className="px-4 py-2.5 text-slate-100">
                          <span className="inline-flex items-center gap-2">
                            <span
                              className="h-2 w-2 rounded-full"
                              style={{ backgroundColor: row.color }}
                            />
                            {row.label}
                          </span>
                        </td>
                        <td className="tabular px-4 py-2.5 text-slate-300">
                          {row.prompt_len.toLocaleString()}
                        </td>
                        <td className="tabular px-4 py-2.5 text-slate-300">
                          {row.batch_size}
                        </td>
                        <td className="tabular px-4 py-2.5 font-medium text-cyan-300">
                          {row.aggregate_tps.toFixed(1)}
                        </td>
                        <td className="tabular px-4 py-2.5 text-emerald-300">
                          {row.per_user_tps.toFixed(1)}
                        </td>
                        <td className="tabular px-4 py-2.5 text-amber-300">
                          {row.ttft_p50_ms.toFixed(1)} ms
                        </td>
                        <td className="tabular px-4 py-2.5 text-slate-300">
                          {row.ttft_p95_ms.toFixed(1)} ms
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          </>
        )}

        {/* Collapsible Meta Model Card Reference Panel */}
        <div className="glass-card mt-6 overflow-hidden rounded-xl border-slate-700/60">
          <button
            type="button"
            onClick={() => setShowRefPanel((v) => !v)}
            className="flex w-full items-center justify-between px-5 py-3.5 text-left transition hover:bg-slate-800/30"
          >
            <div className="flex items-center gap-2.5">
              <Info className="h-4 w-4 text-violet-400" />
              <span className="text-sm font-semibold text-white">
                Meta Model Card Reference Evaluations
              </span>
              <span className="rounded-full border border-violet-500/30 bg-violet-500/10 px-2 py-0.5 font-mono text-[10px] text-violet-300">
                OFFICIAL REFERENCE · NOT OUR G4 RUN
              </span>
            </div>
            {showRefPanel ? (
              <ChevronUp className="h-4 w-4 text-slate-400" />
            ) : (
              <ChevronDown className="h-4 w-4 text-slate-400" />
            )}
          </button>

          {showRefPanel && (
            <div className="border-t border-[#1E293B] p-5">
              <p className="mb-4 text-xs text-slate-400">
                Official published scores from Meta&apos;s{' '}
                <a
                  href={`https://huggingface.co/${data.model.hf_repo}`}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center gap-1 text-violet-300 hover:underline"
                >
                  {data.model.hf_repo}
                  <ExternalLink className="h-3 w-3" />
                </a>{' '}
                model card at <code className="font-mono text-slate-200">xhigh</code> reasoning
                effort, shown strictly as context separate from our Colab G4 throughput runs.
              </p>
              <div className="grid grid-cols-1 gap-4 md:grid-cols-3">
                {data.model.reference_evals.map((ev) => (
                  <div
                    key={ev.benchmark}
                    className="rounded-lg border border-[#1E293B] bg-[#07090F]/80 p-4"
                  >
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-medium text-slate-300">{ev.benchmark}</span>
                      <span className="rounded bg-slate-800 px-1.5 py-0.5 font-mono text-[10px] text-slate-400">
                        {ev.effort}
                      </span>
                    </div>
                    <div className="tabular mt-2 font-mono text-2xl font-semibold text-white">
                      {ev.score}
                      <span className="ml-0.5 text-sm text-slate-400">{ev.unit}</span>
                    </div>
                    <div className="mt-1.5 font-mono text-[11px] text-slate-400">
                      {ev.comparison}
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      </div>
    </section>
  );
}
