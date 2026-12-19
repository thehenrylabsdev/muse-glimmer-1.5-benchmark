export type ReasoningEffort = 'low' | 'medium' | 'high' | 'xhigh';

export interface ReferenceEval {
  benchmark: string;
  score: number;
  unit: string;
  effort: string;
  comparison: string;
  source: string;
}

export interface ModelMetadata {
  name: string;
  hf_repo: string;
  gguf_repo: string;
  license: string;
  total_params: string;
  llm_params_b: number;
  vision_params_b: number;
  layers: number;
  attention_layout: string;
  gqa: string;
  context_length: string;
  reasoning_efforts: ReasoningEffort[];
  default_sampling: {
    temperature: number;
    top_p: number;
    top_k: number;
  };
  reference_evals: ReferenceEval[];
}

export interface HardwareSpec {
  gpu: string;
  vram_gb: number;
  cuda_version: string | null;
  driver_version: string | null;
  cpu: string | null;
  ram_gb: number | null;
  verified: boolean;
}

export interface MatrixRow {
  prompt_len: number;
  batch_size: number;
  max_tokens: number;
  aggregate_tps: number;
  per_user_tps: number;
  ttft_p50_ms: number;
  ttft_p95_ms: number;
  ttft_p99_ms: number;
  latency_p50_ms: number;
  latency_p95_ms: number;
  avg_output_tokens: number;
  avg_reasoning_tokens: number;
  error_rate: number;
}

export interface ReasoningSweepRow {
  reasoning_effort: ReasoningEffort | string;
  per_user_tps: number;
  aggregate_tps: number;
  ttft_p50_ms: number;
  latency_p50_ms: number;
  avg_output_tokens: number;
  avg_reasoning_tokens: number;
}

export interface EngineRun {
  id: string;
  label: string;
  engine: 'llama.cpp' | 'vllm' | string;
  quant: string;
  color: string;
  speculative?: string | null;
  notes?: string;
  created_at?: string | null;
  matrix: MatrixRow[];
  reasoning_sweep: ReasoningSweepRow[];
}

export interface PeakStat {
  value: number;
  run_id: string;
  label: string;
  prompt_len?: number;
  batch_size?: number;
  effort?: string;
  avg_output_tokens?: number;
}

export interface BenchmarkPeaks {
  peak_aggregate_tps: PeakStat | null;
  peak_single_stream_tps: PeakStat | null;
  lowest_ttft_p50_ms: PeakStat | null;
  peak_32k_tps: PeakStat | null;
  best_reasoning_efficiency: PeakStat | null;
}

export interface LlamaBenchSuite {
  suite: string;
  file: string;
  rows: Record<string, unknown>[];
}

export interface DshToolCall {
  id: string;
  type: string;
  function: {
    name: string;
    arguments: string;
  };
}

export interface DshTaskResult {
  task_id: string;
  title: string;
  category: string;
  description: string;
  reasoning_effort: string;
  passed: boolean;
  score_note: string;
  ttft_ms: number;
  latency_ms: number;
  output_tokens: number;
  reasoning_tokens: number;
  decode_tps: number;
  tool_calls: DshToolCall[];
  content_preview: string;
  reasoning_preview: string;
  error: string | null;
}

export interface DeepSeekHarnessReport {
  schema_version: string;
  generated_at: string;
  endpoint_url: string;
  model: string;
  efforts: string[];
  health: {
    url: string;
    probes_total: number;
    probes_ok: number;
    rtt_p50_ms: number;
    rtt_min_ms: number;
    rtt_max_ms: number;
    models: string[];
    error: string | null;
  };
  overhead: {
    tunnel_rtt_p50_ms: number;
    tunnel_ttft_ms: number;
    tunnel_decode_tps: number;
    baseline_localhost: {
      source_file: string;
      label: string;
      prompt_len: number;
      ttft_p50_ms: number;
      per_user_tps: number;
    } | null;
    ttft_delta_ms: number | null;
    tps_delta: number | null;
  };
  summary: {
    tasks_passed: number;
    tasks_total: number;
    pass_rate: number;
    avg_ttft_ms: number;
    avg_decode_tps: number;
    avg_reasoning_tokens: number;
  };
  tasks: DshTaskResult[];
}

export interface BenchmarkSummary {
  schema_version: string;
  generated_at: string;
  data_status: 'pending' | 'live';
  live_tunnel_url: string | null;
  model: ModelMetadata;
  hardware: HardwareSpec;
  peaks: BenchmarkPeaks;
  runs: EngineRun[];
  llama_bench: LlamaBenchSuite[];
  deepseek_harness: DeepSeekHarnessReport | null;
}
