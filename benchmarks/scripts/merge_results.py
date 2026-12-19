#!/usr/bin/env python3
"""Merge individual Colab G4 benchmark JSON artifacts inside benchmarks/results/
into canonical summary JSON files for:
  1. Web dashboard (`benchmarks/results/benchmark_summary.json` & `web/src/data/benchmark_summary.json`)
  2. Android Compose app (`android/app/src/main/assets/benchmark_summary.json`)
"""

from __future__ import annotations

import argparse
import json
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

RUN_ORDER = [
    ("llamacpp_q4k", "llama.cpp INT4-Q4_K", "llama.cpp", "INT4-Q4_K", "#06B6D4"),
    ("llamacpp_q4k_dflash", "llama.cpp Q4_K + DFlash-2", "llama.cpp", "INT4-Q4_K+DFlash2", "#10B981"),
    ("llamacpp_q8_0", "llama.cpp Q8_0", "llama.cpp", "Q8_0", "#F59E0B"),
    ("vllm_nvfp4", "vLLM NVFP4", "vllm", "NVFP4", "#8B5CF6"),
    ("vllm_bf16", "vLLM BF16", "vllm", "BF16", "#F43F5E"),
]

MODEL_METADATA: dict[str, Any] = {
    "name": "Muse Glimmer 1.5 30B",
    "hf_repo": "meta-models/Muse-Glimmer-1.5-30B",
    "gguf_repo": "meta-models/Muse-Glimmer-1.5-30B-GGUF",
    "license": "Apache 2.0",
    "total_params": "31.4B (29.6B dense LLM + 1.8B ViT-G/14)",
    "llm_params_b": 29.6,
    "vision_params_b": 1.8,
    "layers": 52,
    "attention_layout": "39 SWA-2048 + 13 Global",
    "gqa": "16:1 (32 Q / 2 KV heads)",
    "context_length": "1M+ tokens",
    "reasoning_efforts": ["low", "medium", "high", "xhigh"],
    "default_sampling": {"temperature": 1.0, "top_p": 0.95, "top_k": 64},
    "reference_evals": [
        {
            "benchmark": "DeepSWE v1.1",
            "score": 74.1,
            "unit": "%",
            "effort": "xhigh",
            "comparison": "Glimmer 1.0: 4.4 · Qwen4-35B-A3B: 63.0",
            "source": "Meta Model Card (reference)",
        },
        {
            "benchmark": "Terminal-Bench 4.1-AA",
            "score": 34.9,
            "unit": "%",
            "effort": "xhigh",
            "comparison": "Glimmer 1.0: 0.5 · Qwen4-35B-A3B: 21.2",
            "source": "Meta Model Card (reference)",
        },
        {
            "benchmark": "FrontierCode-AA 2.0",
            "score": 26.2,
            "unit": "%",
            "effort": "xhigh",
            "comparison": "Glimmer 1.0: 1.3 · Qwen4-35B-A3B: 16.1",
            "source": "Meta Model Card (reference)",
        },
    ],
}

ENGINE_NOTES: dict[str, str] = {
    "llamacpp_q4k": "Official Meta INT4-Q4_K GGUF (-ngl 999 -fa on -np 32 -c 294912; 32K exceeded 9216 tok/slot at -np 32).",
    "llamacpp_q4k_dflash": "Official Meta INT4-Q4_K + DFlash-2 drafter (--spec-type draft-dflash --spec-draft-n-max 15 -np 4 -c 147456).",
    "llamacpp_q8_0": "Unsloth Q8_0 GGUF (-ngl 999 -fa on -np 32 -c 294912; 32K exceeded 9216 tok/slot at -np 32).",
    "vllm_bf16": "vLLM 0.35.0 BF16 with --attention-backend FLASHINFER --mm-encoder-attn-backend TORCH_SDPA (default FA2 hit cudaErrorUnsupportedPtxVersion on Blackwell CC 12.0).",
    "vllm_nvfp4": "vLLM 0.35.0 NVFP4 failed EngineCore init: RuntimeError copy_weight_ tensor shape mismatch (6656 vs 3328).",
}


def read_json(path: Path) -> Any | None:
    if not path.exists():
        return None
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, OSError):
        return None


def normalize_matrix_row_web(row: dict[str, Any]) -> dict[str, Any]:
    prompt_len = int(row.get("prompt_tokens_target") or row.get("prompt_len") or 0)
    batch_size = int(row.get("batch_size") or 1)
    status = str(row.get("status") or "ok")
    failed = int(row.get("failed") or 0)
    succeeded = int(row.get("succeeded") or (batch_size - failed if status == "ok" else 0))
    total_reqs = max(1, succeeded + failed)
    err_rate = float(row.get("error_rate", failed / total_reqs if status != "ok" else 0.0))

    agg_tps = float(row.get("aggregate_system_tps") or row.get("aggregate_tps") or 0.0)
    user_tps = float(row.get("per_user_decode_tps_avg") or row.get("per_user_tps") or 0.0)
    ttft_p50 = float(row.get("ttft_p50_ms") or 0.0)
    ttft_p95 = float(row.get("ttft_p95_ms") or ttft_p50)
    ttft_p99 = float(row.get("ttft_max_ms") or row.get("ttft_p99_ms") or ttft_p95)
    wall_ms = float(row.get("wall_time_s") or 0.0) * 1000.0
    lat_p50 = float(row.get("latency_p50_ms") or wall_ms)
    lat_p95 = float(row.get("latency_p95_ms") or lat_p50)
    total_out = float(row.get("total_output_tokens") or 0.0)
    avg_out = float(row.get("avg_output_tokens") or (total_out / succeeded if succeeded > 0 else 0.0))

    return {
        "prompt_len": prompt_len,
        "batch_size": batch_size,
        "max_tokens": int(row.get("max_tokens") or 0),
        "aggregate_tps": round(agg_tps, 2),
        "per_user_tps": round(user_tps, 2),
        "ttft_p50_ms": round(ttft_p50, 2),
        "ttft_p95_ms": round(ttft_p95, 2),
        "ttft_p99_ms": round(ttft_p99, 2),
        "latency_p50_ms": round(lat_p50, 2),
        "latency_p95_ms": round(lat_p95, 2),
        "avg_output_tokens": round(avg_out, 1),
        "avg_reasoning_tokens": round(float(row.get("avg_reasoning_tokens") or 0.0), 1),
        "error_rate": round(err_rate, 4),
    }


def normalize_matrix_row_android(row: dict[str, Any]) -> dict[str, Any]:
    return {
        "prompt_tokens_target": int(row.get("prompt_tokens_target") or row.get("prompt_len") or 0),
        "batch_size": int(row.get("batch_size") or 1),
        "status": str(row.get("status") or "ok"),
        "ttft_p50_ms": round(float(row.get("ttft_p50_ms") or 0.0), 2) if row.get("ttft_p50_ms") is not None else None,
        "ttft_p95_ms": round(float(row.get("ttft_p95_ms") or 0.0), 2) if row.get("ttft_p95_ms") is not None else None,
        "per_user_decode_tps_avg": round(float(row.get("per_user_decode_tps_avg") or row.get("per_user_tps") or 0.0), 2) if (row.get("per_user_decode_tps_avg") or row.get("per_user_tps")) is not None else None,
        "aggregate_system_tps": round(float(row.get("aggregate_system_tps") or row.get("aggregate_tps") or 0.0), 2) if (row.get("aggregate_system_tps") or row.get("aggregate_tps")) is not None else None,
        "peak_vram_mb": int(row["peak_vram_mb"]) if row.get("peak_vram_mb") is not None else None,
    }


def normalize_reasoning_row_web(row: dict[str, Any]) -> dict[str, Any]:
    decode_tps = float(row.get("decode_tps") or row.get("per_user_tps") or 0.0)
    ttft_ms = float(row.get("ttft_ms") or row.get("ttft_p50_ms") or 0.0)
    lat_ms = float(row.get("total_s") or 0.0) * 1000.0 if row.get("total_s") is not None else float(row.get("latency_p50_ms") or 0.0)
    out_toks = float(row.get("completion_tokens") or row.get("avg_output_tokens") or 0.0)
    think_chars = float(row.get("reasoning_chars") or 0.0)
    think_toks = float(row.get("avg_reasoning_tokens") or (think_chars / 4.0))

    return {
        "reasoning_effort": str(row.get("effort") or row.get("reasoning_effort") or "medium"),
        "per_user_tps": round(decode_tps, 2),
        "aggregate_tps": round(float(row.get("aggregate_tps") or decode_tps), 2),
        "ttft_p50_ms": round(ttft_ms, 2),
        "latency_p50_ms": round(lat_ms, 2),
        "avg_output_tokens": round(out_toks, 1),
        "avg_reasoning_tokens": round(think_toks, 1),
    }


def normalize_reasoning_row_android(row: dict[str, Any]) -> dict[str, Any]:
    return {
        "effort": str(row.get("effort") or row.get("reasoning_effort") or "medium"),
        "ttft_ms": round(float(row.get("ttft_ms") or row.get("ttft_p50_ms") or 0.0), 2),
        "decode_tps": round(float(row.get("decode_tps") or row.get("per_user_tps") or 0.0), 2),
        "completion_tokens": int(row.get("completion_tokens") or row.get("avg_output_tokens") or 0),
        "reasoning_chars": int(row.get("reasoning_chars") or 0),
    }


def compute_peaks(runs: list[dict[str, Any]]) -> dict[str, Any]:
    peak_agg = None
    peak_single = None
    lowest_ttft = None
    peak_32k = None
    best_eff = None

    for run in runs:
        for row in run.get("matrix", []):
            if row["error_rate"] >= 1.0:
                continue
            if row["aggregate_tps"] > 0 and (peak_agg is None or row["aggregate_tps"] > peak_agg["value"]):
                peak_agg = {
                    "value": row["aggregate_tps"],
                    "run_id": run["id"],
                    "label": run["label"],
                    "prompt_len": row["prompt_len"],
                    "batch_size": row["batch_size"],
                }
            if row["batch_size"] == 1 and row["per_user_tps"] > 0:
                if peak_single is None or row["per_user_tps"] > peak_single["value"]:
                    peak_single = {
                        "value": row["per_user_tps"],
                        "run_id": run["id"],
                        "label": run["label"],
                        "prompt_len": row["prompt_len"],
                        "batch_size": row["batch_size"],
                    }
            if row["ttft_p50_ms"] > 0 and (lowest_ttft is None or row["ttft_p50_ms"] < lowest_ttft["value"]):
                lowest_ttft = {
                    "value": row["ttft_p50_ms"],
                    "run_id": run["id"],
                    "label": run["label"],
                    "prompt_len": row["prompt_len"],
                    "batch_size": row["batch_size"],
                }
            if row["prompt_len"] >= 32768 and row["aggregate_tps"] > 0:
                if peak_32k is None or row["aggregate_tps"] > peak_32k["value"]:
                    peak_32k = {
                        "value": row["aggregate_tps"],
                        "run_id": run["id"],
                        "label": run["label"],
                        "prompt_len": row["prompt_len"],
                        "batch_size": row["batch_size"],
                    }

        for rrow in run.get("reasoning_sweep", []):
            out_tok = rrow["avg_output_tokens"]
            if out_tok <= 0 or rrow["latency_p50_ms"] <= 0:
                continue
            ratio = round(out_tok / (rrow["latency_p50_ms"] / 1000.0), 2)
            if best_eff is None or ratio > best_eff["value"]:
                best_eff = {
                    "value": ratio,
                    "run_id": run["id"],
                    "label": run["label"],
                    "effort": rrow["reasoning_effort"],
                    "avg_output_tokens": out_tok,
                }

    return {
        "peak_aggregate_tps": peak_agg,
        "peak_single_stream_tps": peak_single,
        "lowest_ttft_p50_ms": lowest_ttft,
        "peak_32k_tps": peak_32k,
        "best_reasoning_efficiency": best_eff,
    }


def normalize_hardware_web(hw: dict[str, Any] | None) -> dict[str, Any]:
    if not hw:
        return {
            "gpu": "NVIDIA RTX PRO 6000 Blackwell Server Edition (Colab G4)",
            "vram_gb": 96,
            "cuda_version": None,
            "driver_version": None,
            "cpu": None,
            "ram_gb": None,
            "verified": False,
        }
    vram_mb = hw.get("vram_mb")
    vram_gb = hw.get("vram_gb") if hw.get("vram_gb") is not None else (round(float(vram_mb) / 1024.0, 1) if vram_mb else 96)
    cpu_val = hw.get("cpu") or (f"{hw['cpu_count']} vCPUs" if hw.get("cpu_count") else None)
    return {
        "gpu": hw.get("gpu") or hw.get("gpu_name") or "NVIDIA RTX PRO 6000 Blackwell Server Edition",
        "vram_gb": vram_gb,
        "cuda_version": hw.get("cuda_version"),
        "driver_version": hw.get("driver_version"),
        "cpu": cpu_val,
        "ram_gb": hw.get("ram_gb"),
        "verified": True,
        "compute_cap": hw.get("compute_cap"),
        "llama_cpp_commit": hw.get("llama_cpp_commit"),
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Merge Colab G4 benchmark JSON files into benchmark_summary.json")
    parser.add_argument("--results-dir", default="benchmarks/results")
    parser.add_argument("--out", default="benchmarks/results/benchmark_summary.json")
    parser.add_argument("--tunnel-url", default="")
    parser.add_argument("--copy-web", default="")
    parser.add_argument("--copy-android", default="")
    args = parser.parse_args()

    results_dir = Path(args.results_dir)
    hardware_raw = read_json(results_dir / "hardware.json")

    runs_web: list[dict[str, Any]] = []
    runs_android: list[dict[str, Any]] = []
    for run_id, default_label, default_engine, default_quant, color in RUN_ORDER:
        raw = read_json(results_dir / f"{run_id}.json")
        if not isinstance(raw, dict):
            continue
        raw_matrix = [r for r in (raw.get("matrix") or []) if isinstance(r, dict)]
        raw_rs = [r for r in (raw.get("reasoning_sweep") or []) if isinstance(r, dict)]
        matrix_web = [normalize_matrix_row_web(r) for r in raw_matrix if r.get("status", "ok") == "ok" or r.get("aggregate_system_tps") or r.get("aggregate_tps")]
        rs_web = [normalize_reasoning_row_web(r) for r in raw_rs]
        runs_web.append(
            {
                "id": run_id,
                "label": raw.get("label") or default_label,
                "engine": raw.get("engine") or default_engine,
                "quant": raw.get("quant") or default_quant,
                "color": color,
                "speculative": "DFlash-2" if "dflash" in run_id else raw.get("speculative"),
                "notes": raw.get("notes") or ENGINE_NOTES.get(run_id, ""),
                "created_at": raw.get("created_at") or (hardware_raw.get("timestamp_utc") if isinstance(hardware_raw, dict) else None),
                "matrix": matrix_web,
                "reasoning_sweep": rs_web,
            }
        )
        runs_android.append(
            {
                "engine": raw.get("engine") or default_engine,
                "quant": raw.get("quant") or default_quant,
                "color": color,
                "label": raw.get("label") or default_label,
                "matrix": [normalize_matrix_row_android(r) for r in raw_matrix],
                "reasoning_sweep": [normalize_reasoning_row_android(r) for r in raw_rs],
            }
        )

    llama_bench: list[dict[str, Any]] = []
    for path in sorted(results_dir.glob("llama_bench_*.json")):
        raw = read_json(path)
        if not raw:
            continue
        rows = raw if isinstance(raw, list) else raw.get("rows") or [raw]
        llama_bench.append({"suite": path.stem.removeprefix("llama_bench_"), "file": path.name, "rows": rows})

    dsh_eval = read_json(results_dir / "dsh_eval.json")
    if isinstance(dsh_eval, dict):
        q4k_raw = read_json(results_dir / "llamacpp_q4k.json")
        overhead = dsh_eval.get("overhead")
        if isinstance(overhead, dict) and isinstance(q4k_raw, dict):
            base_row = next(
                (r for r in (q4k_raw.get("matrix") or []) if r.get("prompt_tokens_target") == 512 and r.get("batch_size") == 1 and r.get("status") == "ok"),
                None,
            )
            if base_row:
                base_tps = float(base_row.get("per_user_decode_tps_avg") or 0.0)
                base_ttft = float(base_row.get("ttft_p50_ms") or 0.0)
                tunnel_tps = float(overhead.get("tunnel_decode_tps") or 0.0)
                tunnel_ttft = float(overhead.get("tunnel_ttft_ms") or 0.0)
                overhead["baseline_localhost"] = {
                    "source_file": "llamacpp_q4k.json",
                    "label": "llama.cpp INT4-Q4_K (Colab localhost)",
                    "prompt_len": 512,
                    "ttft_p50_ms": round(base_ttft, 2),
                    "per_user_tps": round(base_tps, 2),
                }
                overhead["ttft_delta_ms"] = round(tunnel_ttft - base_ttft, 2)
                overhead["tps_delta"] = round(tunnel_tps - base_tps, 2)
    has_live_data = bool(runs_web or llama_bench or dsh_eval)

    live_tunnel_url = args.tunnel_url or (dsh_eval.get("endpoint_url", "") if isinstance(dsh_eval, dict) else "")
    if live_tunnel_url and live_tunnel_url.endswith("/v1"):
        live_tunnel_url = live_tunnel_url[:-3]

    now_iso = datetime.now(timezone.utc).isoformat()
    peaks_web = compute_peaks(runs_web)

    summary_web = {
        "schema_version": "1.0.0",
        "generated_at": now_iso,
        "data_status": "live" if has_live_data else "pending",
        "live_tunnel_url": live_tunnel_url or None,
        "model": MODEL_METADATA,
        "hardware": normalize_hardware_web(hardware_raw),
        "peaks": peaks_web,
        "runs": runs_web,
        "llama_bench": llama_bench,
        "deepseek_harness": dsh_eval,
    }

    out_path = Path(args.out)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    web_text = json.dumps(summary_web, indent=2) + "\n"
    out_path.write_text(web_text, encoding="utf-8")
    print(f"[merged] {out_path} | status={summary_web['data_status']} | runs={len(runs_web)} | llama_bench={len(llama_bench)} | dsh={'yes' if dsh_eval else 'no'}")

    if args.copy_web:
        web_path = Path(args.copy_web)
        web_path.parent.mkdir(parents=True, exist_ok=True)
        web_path.write_text(web_text, encoding="utf-8")
        print(f"[synced web] {web_path}")

    if args.copy_android:
        dsh_android = {
            "status": "live" if isinstance(dsh_eval, dict) else "pending",
            "tunnel_rtt_ms": dsh_eval.get("health", {}).get("rtt_p50_ms") if isinstance(dsh_eval, dict) else None,
            "overhead_ms": dsh_eval.get("overhead", {}).get("ttft_delta_ms") if isinstance(dsh_eval, dict) else None,
            "tasks": [
                {
                    "id": t.get("task_id"),
                    "name": f"{t.get('title')} ({t.get('reasoning_effort')})",
                    "category": t.get("category"),
                    "status": "passed" if t.get("passed") else "failed",
                    "passed": bool(t.get("passed")),
                    "latency_ms": t.get("latency_ms"),
                    "turns": 1,
                    "summary": t.get("score_note"),
                    "error": t.get("error"),
                }
                for t in (dsh_eval.get("tasks", []) if isinstance(dsh_eval, dict) else [])
            ],
        }
        p_agg = peaks_web.get("peak_aggregate_tps")
        p_single = peaks_web.get("peak_single_stream_tps")
        l_ttft = peaks_web.get("lowest_ttft_p50_ms")
        summary_android = {
            "schema_version": "1.0",
            "generated_at": now_iso,
            "data_status": "live" if has_live_data else "pending",
            "live_tunnel_url": live_tunnel_url or "",
            "model": {
                "id": "meta-models/Muse-Glimmer-1.5-30B",
                "display_name": "Muse Glimmer 1.5 30B",
                "params": "29.6B dense + 1.8B ViT-G/14",
                "context_length": 1048576,
                "layers": "52 (39 SWA-2048 + 13 global)",
                "license": "Apache 2.0",
            },
            "hardware": {
                "gpu_name": (hardware_raw or {}).get("gpu_name", "NVIDIA RTX PRO 6000 Blackwell Server Edition"),
                "vram_mb": (hardware_raw or {}).get("vram_mb", 97887),
                "cuda_version": (hardware_raw or {}).get("cuda_version", "13.0"),
                "driver_version": (hardware_raw or {}).get("driver_version", ""),
                "llama_cpp_commit": (hardware_raw or {}).get("llama_cpp_commit", ""),
            },
            "peaks": {
                "peak_aggregate_tps": p_agg["value"] if p_agg else None,
                "peak_aggregate_label": f"{p_agg['label']} · {p_agg['prompt_len']} tok · B{p_agg['batch_size']}" if p_agg else None,
                "peak_single_stream_tps": p_single["value"] if p_single else None,
                "peak_single_stream_label": f"{p_single['label']} · {p_single['prompt_len']} tok · B1" if p_single else None,
                "lowest_ttft_ms": l_ttft["value"] if l_ttft else None,
                "lowest_ttft_label": f"{l_ttft['label']} · {l_ttft['prompt_len']} tok · B{l_ttft['batch_size']}" if l_ttft else None,
                "dsh_pass_rate": round(float(dsh_eval["summary"]["pass_rate"]) * 100.0, 1) if isinstance(dsh_eval, dict) and "summary" in dsh_eval else None,
            },
            "runs": runs_android,
            "deepseek_harness": dsh_android,
        }
        android_path = Path(args.copy_android)
        android_path.parent.mkdir(parents=True, exist_ok=True)
        android_path.write_text(json.dumps(summary_android, indent=2) + "\n", encoding="utf-8")
        print(f"[synced android] {android_path}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
