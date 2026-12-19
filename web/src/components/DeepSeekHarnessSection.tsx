import { useState } from 'react';
import {
  ArrowRight,
  Check,
  CheckCircle2,
  Copy,
  Globe,
  Server,
  Terminal,
  XCircle,
} from 'lucide-react';
import type { DeepSeekHarnessReport } from '../types/benchmark';

interface DeepSeekHarnessSectionProps {
  report: DeepSeekHarnessReport | null;
  liveTunnelUrl: string | null;
}

const TASK_BLUEPRINTS = [
  {
    id: 'file_inspection',
    title: 'File Inspection Tool Call',
    category: 'tool-calling',
    description: 'Invoke read_file with exact target path and line range before answering.',
  },
  {
    id: 'json_schema_tool',
    title: 'Structured JSON Schema Tool Call',
    category: 'structured-output',
    description: 'Emit record_benchmark matching strict numeric and enum schema rules.',
  },
  {
    id: 'ts_bugfix_verify',
    title: 'Multi-step TypeScript Bugfix + Verification',
    category: 'agentic-coding',
    description: 'Call apply_patch to fix an off-by-one TTFT bug and run_tests with pnpm test.',
  },
  {
    id: 'error_recovery_retry',
    title: 'Error-Recovery Retry Tool Call',
    category: 'recovery',
    description: 'Handle HTTP 503 KV-cache pressure and retry run_probe at batch_size <= 16.',
  },
  {
    id: 'multimodal_vision',
    title: 'Multimodal Chart Reasoning (ViT-G/14)',
    category: 'vision',
    description: 'Inspect a generated PNG bar chart (base64 image_url) for exact values.',
  },
];

export function DeepSeekHarnessSection({
  report,
  liveTunnelUrl,
}: DeepSeekHarnessSectionProps) {
  const [copied, setCopied] = useState(false);
  const [selectedTaskId, setSelectedTaskId] = useState<string>('file_inspection');
  const [selectedEffort, setSelectedEffort] = useState<string>(
    report?.efforts[0] ?? 'medium',
  );

  const sampleUrl = (liveTunnelUrl ?? 'https://your-colab-tunnel.trycloudflare.com').replace(
    /\/$/,
    '',
  );

  const cordisYaml = `# cordis.patch.yml — DeepSeek Harness remote G4 endpoint
provider:
  name: muse-glimmer-g4
  kind: openai-compatible
  base_url: "${sampleUrl}/v1"
  model: "${report?.model ?? 'muse-glimmer-1.5-30b'}"
  streaming: true
  supports_vision: true
  supports_tools: true
  default_params:
    temperature: 1.0
    top_p: 0.95
    top_k: 64
    reasoning_effort: "medium"`;

  const copyConfig = async () => {
    await navigator.clipboard.writeText(cordisYaml);
    setCopied(true);
    setTimeout(() => setCopied(false), 1800);
  };

  const activeResult = report?.tasks.find(
    (t) => t.task_id === selectedTaskId && t.reasoning_effort === selectedEffort,
  );

  return (
    <section id="dsh" className="border-b border-[#1E293B] py-16">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <div>
          <span className="font-mono text-xs uppercase tracking-wider text-emerald-400">
            Agentic &amp; Tool-Calling Pipeline
          </span>
          <h2 className="mt-1 text-2xl font-bold tracking-tight text-white sm:text-3xl">
            DeepSeek Harness Evaluation &amp; Tunnel Bridge
          </h2>
          <p className="mt-2 max-w-2xl text-sm text-slate-400">
            Remote OpenAI-compatible evaluation routing live browser, Android, and{' '}
            <code className="font-mono text-slate-200">dsh</code> CLI agent sessions through
            Cloudflare Quick Tunnel into the Colab G4{' '}
            <code className="font-mono text-slate-200">llama-server</code>.
          </p>
        </div>

        {/* Architecture Pipeline */}
        <div className="mt-8 grid grid-cols-1 items-center gap-4 md:grid-cols-[1fr_auto_1fr_auto_1fr]">
          <div className="glass-card rounded-xl p-5">
            <div className="flex items-center gap-2 text-cyan-400">
              <Terminal className="h-4 w-4" />
              <span className="font-mono text-xs uppercase tracking-wider">Clients</span>
            </div>
            <h3 className="mt-2 text-sm font-semibold text-white">
              Web / Android / dsh CLI
            </h3>
            <p className="mt-1 text-xs text-slate-400">
              SSE streaming chat, tool calls, reasoning traces, and base64 image uploads.
            </p>
          </div>

          <ArrowRight className="mx-auto hidden h-5 w-5 text-slate-500 md:block" />

          <div className="glass-card rounded-xl border-emerald-500/30 p-5">
            <div className="flex items-center gap-2 text-emerald-400">
              <Globe className="h-4 w-4" />
              <span className="font-mono text-xs uppercase tracking-wider">Edge Tunnel</span>
            </div>
            <h3 className="mt-2 text-sm font-semibold text-white">
              Cloudflare Quick Tunnel (HTTPS)
            </h3>
            <p className="mt-1 text-xs text-slate-400">
              Ephemeral <code className="font-mono text-slate-300">*.trycloudflare.com</code>{' '}
              TLS bridge with zero inbound port forwarding.
            </p>
          </div>

          <ArrowRight className="mx-auto hidden h-5 w-5 text-slate-500 md:block" />

          <div className="glass-card rounded-xl border-violet-500/30 p-5">
            <div className="flex items-center gap-2 text-violet-400">
              <Server className="h-4 w-4" />
              <span className="font-mono text-xs uppercase tracking-wider">Inference Host</span>
            </div>
            <h3 className="mt-2 text-sm font-semibold text-white">
              Colab G4 · llama-server
            </h3>
            <p className="mt-1 text-xs text-slate-400">
              96GB VRAM serving Muse Glimmer 1.5 30B + ViT-G/14 mmproj over{' '}
              <code className="font-mono text-slate-300">/v1</code>.
            </p>
          </div>
        </div>

        {/* Config + Tunnel Overhead */}
        <div className="mt-6 grid grid-cols-1 gap-6 lg:grid-cols-2">
          <div className="glass-card overflow-hidden rounded-xl">
            <div className="flex items-center justify-between border-b border-[#1E293B] px-4 py-3">
              <span className="font-mono text-xs text-slate-300">cordis.patch.yml</span>
              <button
                type="button"
                onClick={copyConfig}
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
            <pre className="overflow-x-auto bg-[#07090F]/90 p-4 font-mono text-xs leading-relaxed text-slate-200">
              <code>{cordisYaml}</code>
            </pre>
          </div>

          <div className="glass-card flex flex-col justify-between rounded-xl p-5">
            <div>
              <h3 className="text-sm font-semibold text-white">
                Tunnel Overhead Breakdown
              </h3>
              <p className="mt-1 text-xs text-slate-400">
                Measured latency delta comparing HTTPS Quick Tunnel against direct Colab
                localhost baseline.
              </p>
            </div>

            <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-4">
              {[
                {
                  label: 'RTT p50',
                  value: report ? `${report.health.rtt_p50_ms.toFixed(0)} ms` : '—',
                  color: 'text-cyan-300',
                },
                {
                  label: 'Tunnel TTFT',
                  value: report ? `${report.overhead.tunnel_ttft_ms.toFixed(0)} ms` : '—',
                  color: 'text-emerald-300',
                },
                {
                  label: 'Decode TPS',
                  value: report ? `${report.overhead.tunnel_decode_tps.toFixed(1)}` : '—',
                  color: 'text-amber-300',
                },
                {
                  label: 'TTFT Delta',
                  value:
                    report && report.overhead.ttft_delta_ms !== null
                      ? `${report.overhead.ttft_delta_ms > 0 ? '+' : ''}${report.overhead.ttft_delta_ms.toFixed(0)} ms`
                      : '—',
                  color: 'text-violet-300',
                },
              ].map((stat) => (
                <div
                  key={stat.label}
                  className="rounded-lg border border-[#1E293B] bg-[#07090F]/80 p-3"
                >
                  <div className="font-mono text-[10px] uppercase text-slate-400">
                    {stat.label}
                  </div>
                  <div className={`tabular mt-1 font-mono text-base font-semibold ${stat.color}`}>
                    {stat.value}
                  </div>
                </div>
              ))}
            </div>

            {!report && (
              <p className="mt-4 rounded-lg border border-dashed border-amber-500/30 bg-amber-500/5 px-3 py-2 font-mono text-[11px] text-amber-300/90">
                Run{' '}
                <code>
                  uv run --project benchmarks python benchmarks/scripts/eval_deepseek_harness.py
                  --base-url &lt;tunnel&gt;/v1
                </code>{' '}
                to populate live tunnel metrics and tool-call trajectories.
              </p>
            )}
          </div>
        </div>

        {/* Interactive 5-Task Trajectory Viewer */}
        <div className="glass-card mt-6 overflow-hidden rounded-xl">
          <div className="flex flex-col gap-3 border-b border-[#1E293B] px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h3 className="text-sm font-semibold text-white">
                Agentic Tool-Call Trajectory Viewer (5 Tasks)
              </h3>
              <p className="text-xs text-slate-400">
                Inspect task assertions, tool payloads, reasoning tokens, and pass/fail status.
              </p>
            </div>
            <div className="flex items-center gap-1.5">
              {(report?.efforts ?? ['low', 'medium', 'high']).map((eff) => (
                <button
                  key={eff}
                  type="button"
                  onClick={() => setSelectedEffort(eff)}
                  className={`rounded-md border px-2.5 py-1 font-mono text-xs transition ${
                    selectedEffort === eff
                      ? 'border-emerald-500/60 bg-emerald-500/15 text-emerald-300'
                      : 'border-[#1E293B] bg-[#07090F] text-slate-400 hover:text-slate-200'
                  }`}
                >
                  {eff}
                </button>
              ))}
            </div>
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-[320px_1fr]">
            <div className="divide-y divide-[#1E293B] border-b border-[#1E293B] lg:border-b-0 lg:border-r">
              {TASK_BLUEPRINTS.map((task) => {
                const res = report?.tasks.find(
                  (t) => t.task_id === task.id && t.reasoning_effort === selectedEffort,
                );
                const selected = selectedTaskId === task.id;
                return (
                  <button
                    key={task.id}
                    type="button"
                    onClick={() => setSelectedTaskId(task.id)}
                    className={`flex w-full items-start justify-between gap-3 px-4 py-3.5 text-left transition ${
                      selected ? 'bg-slate-800/60' : 'hover:bg-slate-800/25'
                    }`}
                  >
                    <div>
                      <div className="text-xs font-semibold text-slate-100">{task.title}</div>
                      <div className="mt-1 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                        {task.category}
                      </div>
                    </div>
                    {res ? (
                      res.passed ? (
                        <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-400" />
                      ) : (
                        <XCircle className="h-4 w-4 shrink-0 text-rose-400" />
                      )
                    ) : (
                      <span className="shrink-0 rounded bg-slate-800 px-1.5 py-0.5 font-mono text-[10px] text-slate-400">
                        pending
                      </span>
                    )}
                  </button>
                );
              })}
            </div>

            <div className="p-5">
              {activeResult ? (
                <div className="space-y-4">
                  <div className="flex flex-wrap items-center gap-3">
                    <span
                      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 font-mono text-xs ${
                        activeResult.passed
                          ? 'border-emerald-500/40 bg-emerald-500/10 text-emerald-300'
                          : 'border-rose-500/40 bg-rose-500/10 text-rose-300'
                      }`}
                    >
                      {activeResult.passed ? 'PASS' : 'FAIL'}
                    </span>
                    <span className="tabular font-mono text-xs text-slate-300">
                      TTFT {activeResult.ttft_ms.toFixed(0)} ms
                    </span>
                    <span className="tabular font-mono text-xs text-slate-300">
                      {activeResult.decode_tps.toFixed(1)} tok/s
                    </span>
                    <span className="tabular font-mono text-xs text-slate-400">
                      {activeResult.reasoning_tokens} reasoning / {activeResult.output_tokens}{' '}
                      out tok
                    </span>
                  </div>
                  <p className="text-xs text-slate-300">{activeResult.score_note}</p>
                  {activeResult.tool_calls.length > 0 && (
                    <div>
                      <div className="mb-1.5 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                        Emitted Tool Calls
                      </div>
                      <pre className="overflow-x-auto rounded-lg border border-[#1E293B] bg-[#07090F] p-3 font-mono text-xs text-cyan-200">
                        {JSON.stringify(activeResult.tool_calls, null, 2)}
                      </pre>
                    </div>
                  )}
                  {activeResult.content_preview && (
                    <div>
                      <div className="mb-1.5 font-mono text-[10px] uppercase tracking-wider text-slate-400">
                        Assistant Output Preview
                      </div>
                      <div className="rounded-lg border border-[#1E293B] bg-[#07090F] p-3 font-mono text-xs text-slate-200">
                        {activeResult.content_preview}
                      </div>
                    </div>
                  )}
                </div>
              ) : (
                <div className="flex h-full min-h-[180px] flex-col items-center justify-center rounded-lg border border-dashed border-[#1E293B] bg-[#07090F]/50 p-6 text-center">
                  <div className="font-mono text-xs text-slate-300">
                    {TASK_BLUEPRINTS.find((t) => t.id === selectedTaskId)?.title}
                  </div>
                  <p className="mt-2 max-w-md text-xs text-slate-400">
                    {TASK_BLUEPRINTS.find((t) => t.id === selectedTaskId)?.description}
                  </p>
                  <span className="mt-3 rounded-full border border-slate-700 px-2.5 py-0.5 font-mono text-[10px] text-slate-400">
                    Effort: {selectedEffort} · Awaiting dsh_eval.json
                  </span>
                </div>
              )}
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
