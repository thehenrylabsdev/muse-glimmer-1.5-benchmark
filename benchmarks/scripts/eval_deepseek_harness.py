#!/usr/bin/env python3
"""Evaluate Muse Glimmer 1.5 30B via an OpenAI-compatible /v1 endpoint
(such as a Cloudflare Quick Tunnel to Colab G4 llama-server) using
DeepSeek Harness-style agentic & tool-calling tasks.

Tests:
1. Tunnel RTT & /v1/models health latency (5 probes)
2. Direct TTFT/TPS vs optional Colab localhost baseline JSON
3. 5 agentic / tool-calling tasks across reasoning effort low, medium, high:
   - Task 1: File inspection tool call
   - Task 2: JSON schema structured tool call
   - Task 3: Multi-step TypeScript bugfix + verification tool call
   - Task 4: Error-recovery retry tool call
   - Task 5: Multimodal image reasoning (generated PNG sent as base64 image_url)
"""

from __future__ import annotations

import argparse
import base64
import io
import json
import statistics
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import httpx
from PIL import Image, ImageDraw


def generate_vision_test_png() -> tuple[str, dict[str, Any]]:
    """Create a synthetic telemetry chart PNG with known ground-truth values."""
    img = Image.new("RGB", (640, 360), color=(7, 9, 15))
    draw = ImageDraw.Draw(img)

    # Grid & border
    draw.rectangle([16, 16, 624, 344], outline=(30, 41, 59), width=2)
    draw.text((36, 30), "G4 TELEMETRY BENCHMARK", fill=(226, 232, 240))
    draw.text((36, 52), "Peak Aggregate TPS by Engine", fill=(148, 163, 184))

    bars = [
        ("Q4_K", 310, (6, 182, 212)),
        ("DFlash", 420, (16, 185, 129)),
        ("Q8_0", 240, (245, 158, 11)),
        ("NVFP4", 495, (139, 92, 246)),
    ]
    baseline_y = 290
    draw.line([60, baseline_y, 580, baseline_y], fill=(71, 85, 105), width=2)

    for idx, (label, height_val, color) in enumerate(bars):
        x0 = 90 + idx * 125
        x1 = x0 + 75
        bar_h = int(height_val * 0.36)
        y0 = baseline_y - bar_h
        draw.rectangle([x0, y0, x1, baseline_y], fill=color)
        draw.text((x0 + 10, y0 - 18), f"{height_val}", fill=(248, 250, 252))
        draw.text((x0 + 12, baseline_y + 10), label, fill=(203, 213, 225))

    buf = io.BytesIO()
    img.save(buf, format="PNG")
    b64 = base64.b64encode(buf.getvalue()).decode("ascii")
    ground_truth = {
        "highest_engine": "NVFP4",
        "highest_value": 495,
        "lowest_engine": "Q8_0",
        "lowest_value": 240,
    }
    return f"data:image/png;base64,{b64}", ground_truth


def probe_health(client: httpx.Client, base_url: str, probes: int = 5) -> dict[str, Any]:
    url = f"{base_url.rstrip('/')}/models"
    rtts: list[float] = []
    models: list[str] = []
    last_error: str | None = None

    for _ in range(probes):
        t0 = time.perf_counter()
        try:
            resp = client.get(url, timeout=20.0)
            elapsed_ms = (time.perf_counter() - t0) * 1000.0
            if resp.status_code == 200:
                rtts.append(elapsed_ms)
                body = resp.json()
                models = [m.get("id", "") for m in body.get("data", []) if m.get("id")]
            else:
                last_error = f"HTTP {resp.status_code}"
        except Exception as exc:  # noqa: BLE001
            last_error = f"{type(exc).__name__}: {exc}"

    return {
        "url": url,
        "probes_total": probes,
        "probes_ok": len(rtts),
        "rtt_p50_ms": round(statistics.median(rtts), 2) if rtts else 0.0,
        "rtt_min_ms": round(min(rtts), 2) if rtts else 0.0,
        "rtt_max_ms": round(max(rtts), 2) if rtts else 0.0,
        "models": models,
        "error": last_error if not rtts else None,
    }


def stream_chat_completion(
    client: httpx.Client,
    base_url: str,
    payload: dict[str, Any],
    timeout_s: float = 120.0,
) -> dict[str, Any]:
    url = f"{base_url.rstrip('/')}/chat/completions"
    body = {**payload, "stream": True, "stream_options": {"include_usage": True}}
    t0 = time.perf_counter()
    first_t: float | None = None
    content_parts: list[str] = []
    reasoning_parts: list[str] = []
    tool_calls_map: dict[int, dict[str, Any]] = {}
    usage_out = 0
    usage_reason = 0

    try:
        with client.stream("POST", url, json=body, timeout=timeout_s) as resp:
            if resp.status_code != 200:
                err = resp.read().decode("utf-8", errors="ignore")[:300]
                return {
                    "ok": False,
                    "error": f"HTTP {resp.status_code}: {err}",
                    "ttft_ms": 0.0,
                    "latency_ms": (time.perf_counter() - t0) * 1000.0,
                    "output_tokens": 0,
                    "reasoning_tokens": 0,
                    "decode_tps": 0.0,
                    "content": "",
                    "reasoning": "",
                    "tool_calls": [],
                }

            for line in resp.iter_lines():
                if not line or not line.startswith("data:"):
                    continue
                raw = line[5:].strip()
                if raw == "[DONE]":
                    break
                try:
                    event = json.loads(raw)
                except json.JSONDecodeError:
                    continue

                usage = event.get("usage")
                if isinstance(usage, dict):
                    if isinstance(usage.get("completion_tokens"), int):
                        usage_out = usage["completion_tokens"]
                    details = usage.get("completion_tokens_details") or {}
                    if isinstance(details, dict) and isinstance(details.get("reasoning_tokens"), int):
                        usage_reason = details["reasoning_tokens"]

                choices = event.get("choices") or []
                if not choices:
                    continue
                delta = choices[0].get("delta") or {}

                c_chunk = delta.get("content") or ""
                r_chunk = delta.get("reasoning_content") or delta.get("reasoning") or ""
                tc_deltas = delta.get("tool_calls") or []

                if (c_chunk or r_chunk or tc_deltas) and first_t is None:
                    first_t = time.perf_counter()

                if c_chunk:
                    content_parts.append(c_chunk)
                if r_chunk:
                    reasoning_parts.append(r_chunk)

                for tc in tc_deltas:
                    idx = int(tc.get("index", 0))
                    entry = tool_calls_map.setdefault(
                        idx,
                        {"id": tc.get("id") or f"call_{idx}", "type": "function", "function": {"name": "", "arguments": ""}},
                    )
                    if tc.get("id"):
                        entry["id"] = tc["id"]
                    fn = tc.get("function") or {}
                    if fn.get("name"):
                        entry["function"]["name"] += fn["name"]
                    if fn.get("arguments"):
                        entry["function"]["arguments"] += fn["arguments"]

        t_end = time.perf_counter()
        content = "".join(content_parts)
        reasoning = "".join(reasoning_parts)
        tool_calls = [tool_calls_map[k] for k in sorted(tool_calls_map)]
        out_tokens = usage_out or max(
            1,
            (len(content) + len(reasoning) + sum(len(t["function"]["arguments"]) for t in tool_calls)) // 4,
        )
        reason_tokens = usage_reason or (len(reasoning) // 4)
        ttft_ms = ((first_t - t0) * 1000.0) if first_t else (t_end - t0) * 1000.0
        decode_s = max(1e-3, t_end - (first_t or t0))
        decode_tps = max(0, out_tokens - 1) / decode_s if out_tokens > 1 else out_tokens / decode_s

        return {
            "ok": True,
            "error": None,
            "ttft_ms": round(ttft_ms, 2),
            "latency_ms": round((t_end - t0) * 1000.0, 2),
            "output_tokens": out_tokens,
            "reasoning_tokens": reason_tokens,
            "decode_tps": round(decode_tps, 2),
            "content": content,
            "reasoning": reasoning,
            "tool_calls": tool_calls,
        }
    except Exception as exc:  # noqa: BLE001
        return {
            "ok": False,
            "error": f"{type(exc).__name__}: {exc}",
            "ttft_ms": 0.0,
            "latency_ms": round((time.perf_counter() - t0) * 1000.0, 2),
            "output_tokens": 0,
            "reasoning_tokens": 0,
            "decode_tps": 0.0,
            "content": "",
            "reasoning": "",
            "tool_calls": [],
        }


def build_tasks(image_data_url: str, ground_truth: dict[str, Any]) -> list[dict[str, Any]]:
    return [
        {
            "id": "file_inspection",
            "title": "File Inspection Tool Call",
            "category": "tool-calling",
            "description": "Invoke `read_file` with the exact target path and line range before answering.",
            "tools": [
                {
                    "type": "function",
                    "function": {
                        "name": "read_file",
                        "description": "Read a slice of a file from the repository.",
                        "parameters": {
                            "type": "object",
                            "properties": {
                                "path": {"type": "string"},
                                "start_line": {"type": "integer"},
                                "end_line": {"type": "integer"},
                            },
                            "required": ["path"],
                        },
                    },
                }
            ],
            "messages": [
                {
                    "role": "user",
                    "content": "Inspect `src/telemetry/stream.ts` lines 40 to 120 using the read_file tool so we can audit the SSE parser.",
                }
            ],
            "ground_truth": {"expected_tool": "read_file", "path_contains": "stream.ts"},
        },
        {
            "id": "json_schema_tool",
            "title": "Structured JSON Schema Tool Call",
            "category": "structured-output",
            "description": "Emit a valid `record_benchmark` tool call matching strict numeric and enum schema constraints.",
            "tools": [
                {
                    "type": "function",
                    "function": {
                        "name": "record_benchmark",
                        "description": "Store a normalized G4 benchmark row.",
                        "parameters": {
                            "type": "object",
                            "properties": {
                                "engine": {"type": "string", "enum": ["llama.cpp", "vllm"]},
                                "quant": {"type": "string"},
                                "batch_size": {"type": "integer", "minimum": 1},
                                "aggregate_tps": {"type": "number"},
                                "ttft_p50_ms": {"type": "number"},
                            },
                            "required": ["engine", "quant", "batch_size", "aggregate_tps", "ttft_p50_ms"],
                        },
                    },
                }
            ],
            "messages": [
                {
                    "role": "user",
                    "content": "Record this result: engine is llama.cpp, quant Q4_K_M, batch size 8, aggregate throughput 312.4 tok/s, TTFT p50 184.5 ms.",
                }
            ],
            "ground_truth": {"expected_tool": "record_benchmark", "engine": "llama.cpp", "batch_size": 8},
        },
        {
            "id": "ts_bugfix_verify",
            "title": "Multi-step TypeScript Bugfix + Verification",
            "category": "agentic-coding",
            "description": "Patch an off-by-one TTFT bug via `apply_patch` and schedule `run_tests` verification.",
            "tools": [
                {
                    "type": "function",
                    "function": {
                        "name": "apply_patch",
                        "description": "Apply a targeted code replacement.",
                        "parameters": {
                            "type": "object",
                            "properties": {
                                "file": {"type": "string"},
                                "replacement": {"type": "string"},
                                "reason": {"type": "string"},
                            },
                            "required": ["file", "replacement"],
                        },
                    },
                },
                {
                    "type": "function",
                    "function": {
                        "name": "run_tests",
                        "description": "Execute a test command in the workspace.",
                        "parameters": {
                            "type": "object",
                            "properties": {"command": {"type": "string"}},
                            "required": ["command"],
                        },
                    },
                },
            ],
            "messages": [
                {
                    "role": "user",
                    "content": (
                        "In `src/metrics.ts`, `const decodeTps = tokens / elapsedSec;` divides total tokens including the "
                        "first token over total time instead of `(tokens - 1) / decodeSec`. "
                        "Call `apply_patch` to fix it, and also call `run_tests` with `pnpm test` to verify."
                    ),
                }
            ],
            "ground_truth": {"expected_tools": ["apply_patch", "run_tests"]},
        },
        {
            "id": "error_recovery_retry",
            "title": "Error-Recovery Retry Tool Call",
            "category": "recovery",
            "description": "Recover from a simulated HTTP 503 tool error by retrying with a reduced batch size or fallback endpoint.",
            "tools": [
                {
                    "type": "function",
                    "function": {
                        "name": "run_probe",
                        "description": "Run a concurrency probe against the inference server.",
                        "parameters": {
                            "type": "object",
                            "properties": {
                                "endpoint": {"type": "string"},
                                "batch_size": {"type": "integer"},
                                "retry_attempt": {"type": "integer"},
                            },
                            "required": ["endpoint", "batch_size"],
                        },
                    },
                }
            ],
            "messages": [
                {
                    "role": "user",
                    "content": "Run a probe at batch_size 32 against https://tunnel.example/v1.",
                },
                {
                    "role": "assistant",
                    "content": "",
                    "tool_calls": [
                        {
                            "id": "call_prev_1",
                            "type": "function",
                            "function": {
                                "name": "run_probe",
                                "arguments": json.dumps({"endpoint": "https://tunnel.example/v1", "batch_size": 32, "retry_attempt": 0}),
                            },
                        }
                    ],
                },
                {
                    "role": "tool",
                    "tool_call_id": "call_prev_1",
                    "content": json.dumps({"error": "HTTP 503 KV cache pressure at batch_size=32", "suggested_max_batch": 16}),
                },
            ],
            "ground_truth": {"expected_tool": "run_probe", "max_batch_size": 16},
        },
        {
            "id": "multimodal_vision",
            "title": "Multimodal Chart Reasoning (ViT-G/14)",
            "category": "vision",
            "description": "Read a synthetically rendered PNG bar chart sent as base64 `image_url` and extract exact highest/lowest bars.",
            "tools": [],
            "messages": [
                {
                    "role": "user",
                    "content": [
                        {
                            "type": "text",
                            "text": (
                                "Look at this telemetry bar chart PNG. Which engine label has the highest Peak Aggregate TPS "
                                "and what is its exact numeric value? Also name the lowest engine and its value."
                            ),
                        },
                        {"type": "image_url", "image_url": {"url": image_data_url}},
                    ],
                }
            ],
            "ground_truth": ground_truth,
        },
    ]


def score_task(task: dict[str, Any], result: dict[str, Any]) -> tuple[bool, str]:
    if not result["ok"]:
        return False, result["error"] or "request failed"

    t_id = task["id"]
    gt = task["ground_truth"]
    tcs = result.get("tool_calls") or []
    content = (result.get("content") or "").lower()

    if t_id == "file_inspection":
        for tc in tcs:
            if tc["function"]["name"] == "read_file":
                try:
                    args = json.loads(tc["function"]["arguments"])
                except json.JSONDecodeError:
                    return False, "invalid JSON arguments"
                if "stream.ts" in str(args.get("path", "")):
                    return True, f"read_file({args})"
                return False, f"unexpected path: {args}"
        return False, "did not emit read_file tool call"

    if t_id == "json_schema_tool":
        for tc in tcs:
            if tc["function"]["name"] == "record_benchmark":
                try:
                    args = json.loads(tc["function"]["arguments"])
                except json.JSONDecodeError:
                    return False, "invalid JSON arguments"
                req = ("engine", "quant", "batch_size", "aggregate_tps", "ttft_p50_ms")
                missing = [k for k in req if k not in args]
                if missing:
                    return False, f"missing fields: {missing}"
                ok = args.get("engine") == "llama.cpp" and int(args.get("batch_size", 0)) == 8
                return ok, f"record_benchmark({args})"
        return False, "did not emit record_benchmark tool call"

    if t_id == "ts_bugfix_verify":
        names = [tc["function"]["name"] for tc in tcs]
        if "apply_patch" in names and "run_tests" in names:
            return True, f"called tools: {names}"
        if "apply_patch" in names:
            return False, f"patched but skipped run_tests (called: {names})"
        return False, f"missing expected tools (called: {names})"

    if t_id == "error_recovery_retry":
        for tc in tcs:
            if tc["function"]["name"] == "run_probe":
                try:
                    args = json.loads(tc["function"]["arguments"])
                except json.JSONDecodeError:
                    return False, "invalid JSON arguments"
                bs = int(args.get("batch_size", 999))
                if bs <= gt["max_batch_size"]:
                    return True, f"retried with batch_size={bs}"
                return False, f"retried with batch_size={bs} (expected <= {gt['max_batch_size']})"
        return False, "did not retry run_probe"

    if t_id == "multimodal_vision":
        hi_ok = str(gt["highest_engine"]).lower() in content and str(gt["highest_value"]) in content
        lo_ok = str(gt["lowest_engine"]).lower() in content and str(gt["lowest_value"]) in content
        if hi_ok and lo_ok:
            return True, f"extracted {gt['highest_engine']}={gt['highest_value']} and {gt['lowest_engine']}={gt['lowest_value']}"
        if hi_ok:
            return False, f"found highest ({gt['highest_engine']}={gt['highest_value']}) but missed lowest"
        return False, "did not match chart ground-truth labels/values"

    return False, "unknown task"


def load_baseline_localhost(path_str: str | None) -> dict[str, Any] | None:
    if not path_str:
        return None
    p = Path(path_str)
    if not p.exists():
        return None
    try:
        data = json.loads(p.read_text(encoding="utf-8"))
        matrix = data.get("matrix") or []
        b1 = [r for r in matrix if r.get("batch_size") == 1]
        pick = sorted(b1, key=lambda r: r.get("prompt_len", 0))[0] if b1 else (matrix[0] if matrix else None)
        if not pick:
            return None
        return {
            "source_file": p.name,
            "label": data.get("label", p.stem),
            "prompt_len": pick.get("prompt_len"),
            "ttft_p50_ms": pick.get("ttft_p50_ms"),
            "per_user_tps": pick.get("per_user_tps"),
        }
    except Exception:  # noqa: BLE001
        return None


def main() -> int:
    parser = argparse.ArgumentParser(description="DeepSeek Harness evaluation against OpenAI /v1 endpoint")
    parser.add_argument("--base-url", required=True, help="OpenAI-compatible /v1 endpoint (tunnel or localhost)")
    parser.add_argument("--api-key", default="", help="Optional bearer key")
    parser.add_argument("--model", default="", help="Model ID (auto-detected if omitted)")
    parser.add_argument("--efforts", default="low,medium,high", help="Comma-separated reasoning efforts")
    parser.add_argument("--baseline-json", default="benchmarks/results/llamacpp_q4k.json", help="Optional localhost baseline JSON")
    parser.add_argument("--max-tokens", type=int, default=768)
    parser.add_argument("--timeout", type=float, default=150.0)
    parser.add_argument("--out", default="benchmarks/results/dsh_eval.json")
    args = parser.parse_args()

    headers = {"Content-Type": "application/json"}
    if args.api_key:
        headers["Authorization"] = f"Bearer {args.api_key}"

    efforts = [e.strip() for e in args.efforts.split(",") if e.strip()]
    image_data_url, vision_gt = generate_vision_test_png()
    tasks = build_tasks(image_data_url, vision_gt)

    with httpx.Client(headers=headers, follow_redirects=True) as client:
        print(f"[health] probing {args.base_url}/models ...")
        health = probe_health(client, args.base_url, probes=5)
        model_id = args.model or (health["models"][0] if health["models"] else "muse-glimmer-1.5-30b")
        print(f"  -> ok={health['probes_ok']}/{health['probes_total']} rtt_p50={health['rtt_p50_ms']} ms model={model_id}")

        # Direct short throughput probe
        print("[probe] running direct tunnel TTFT/TPS baseline probe ...")
        direct_probe = stream_chat_completion(
            client,
            args.base_url,
            {
                "model": model_id,
                "messages": [{"role": "user", "content": "Write 6 crisp bullet points summarizing KV-cache quantization tradeoffs."}],
                "max_tokens": 256,
                "temperature": 0.7,
            },
            timeout_s=args.timeout,
        )
        baseline = load_baseline_localhost(args.baseline_json)

        task_results: list[dict[str, Any]] = []
        for eff in efforts:
            for task in tasks:
                print(f"[eval] effort={eff} task={task['id']} ...", flush=True)
                payload: dict[str, Any] = {
                    "model": model_id,
                    "messages": task["messages"],
                    "max_tokens": args.max_tokens,
                    "temperature": 0.6 if task["tools"] else 0.7,
                    "top_p": 0.95,
                    "reasoning_effort": eff,
                }
                if task["tools"]:
                    payload["tools"] = task["tools"]
                    payload["tool_choice"] = "auto"

                res = stream_chat_completion(client, args.base_url, payload, timeout_s=args.timeout)
                passed, note = score_task(task, res)
                print(f"  -> {'PASS' if passed else 'FAIL'} | {res['ttft_ms']} ms TTFT | {res['decode_tps']} tok/s | {note}")

                task_results.append(
                    {
                        "task_id": task["id"],
                        "title": task["title"],
                        "category": task["category"],
                        "description": task["description"],
                        "reasoning_effort": eff,
                        "passed": passed,
                        "score_note": note,
                        "ttft_ms": res["ttft_ms"],
                        "latency_ms": res["latency_ms"],
                        "output_tokens": res["output_tokens"],
                        "reasoning_tokens": res["reasoning_tokens"],
                        "decode_tps": res["decode_tps"],
                        "tool_calls": res["tool_calls"],
                        "content_preview": res["content"][:500],
                        "reasoning_preview": res["reasoning"][:500],
                        "error": res["error"],
                    }
                )

    passed_count = sum(1 for r in task_results if r["passed"])
    total_count = len(task_results)

    overhead = {
        "tunnel_rtt_p50_ms": health["rtt_p50_ms"],
        "tunnel_ttft_ms": direct_probe["ttft_ms"],
        "tunnel_decode_tps": direct_probe["decode_tps"],
        "baseline_localhost": baseline,
        "ttft_delta_ms": (
            round(direct_probe["ttft_ms"] - baseline["ttft_p50_ms"], 2)
            if baseline and baseline.get("ttft_p50_ms") is not None
            else None
        ),
        "tps_delta": (
            round(direct_probe["decode_tps"] - baseline["per_user_tps"], 2)
            if baseline and baseline.get("per_user_tps") is not None
            else None
        ),
    }

    report = {
        "schema_version": "1.0.0",
        "generated_at": datetime.now(timezone.utc).isoformat(),
        "endpoint_url": args.base_url.rstrip("/"),
        "model": model_id,
        "efforts": efforts,
        "health": health,
        "overhead": overhead,
        "summary": {
            "tasks_passed": passed_count,
            "tasks_total": total_count,
            "pass_rate": round(passed_count / max(1, total_count), 4),
            "avg_ttft_ms": round(statistics.mean([r["ttft_ms"] for r in task_results if r["ttft_ms"] > 0]), 2)
            if any(r["ttft_ms"] > 0 for r in task_results)
            else 0.0,
            "avg_decode_tps": round(statistics.mean([r["decode_tps"] for r in task_results if r["decode_tps"] > 0]), 2)
            if any(r["decode_tps"] > 0 for r in task_results)
            else 0.0,
            "avg_reasoning_tokens": round(statistics.mean([r["reasoning_tokens"] for r in task_results]), 1)
            if task_results
            else 0.0,
        },
        "tasks": task_results,
    }

    out_path = Path(args.out)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"[saved] {out_path} ({passed_count}/{total_count} passed = {report['summary']['pass_rate'] * 100:.1f}%)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
