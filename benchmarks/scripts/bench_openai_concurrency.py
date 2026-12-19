#!/usr/bin/env python3
"""Async OpenAI-compatible SSE concurrency sweep for Muse Glimmer 1.5 30B.

Measures TTFT (p50/p95/p99), per-user decode TPS, aggregate system TPS,
total completion tokens, reasoning token count, and error rate across a grid
of prompt lengths, batch sizes (concurrency), and optional reasoning efforts.
"""

from __future__ import annotations

import argparse
import asyncio
import json
import math
import statistics
import time
from dataclasses import asdict, dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

import aiohttp

PROMPT_FILLER = (
    "In a distributed GPU inference engine, sliding window attention bounds "
    "KV-cache growth while periodic global attention layers preserve long-range "
    "recall across multi-turn agentic coding sessions and tool executions. "
)

REASONING_PROMPTS = [
    (
        "Design a minimal retry-backoff state machine in TypeScript for flaky "
        "HTTP tool calls with jitter, max attempts, and AbortSignal cancellation. "
        "Show the exact state transitions and edge cases."
    ),
    (
        "A cache uses 39 sliding-window attention layers (window=2048, GQA 32/2, "
        "head_dim=128) and 13 global attention layers in BF16. Derive the KV-cache "
        "bytes per token for global vs SWA layers and compute total KV footprint "
        "at 32,768 context tokens."
    ),
]


@dataclass
class RequestResult:
    ok: bool
    ttft_ms: float | None
    latency_ms: float
    output_tokens: int
    reasoning_tokens: int
    decode_tps: float
    prompt_tokens_est: int
    error: str | None = None


def percentile(values: list[float], p: float) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    k = (len(ordered) - 1) * (p / 100.0)
    f = math.floor(k)
    c = math.ceil(k)
    if f == c:
        return float(ordered[int(k)])
    return float(ordered[f] * (c - k) + ordered[c] * (k - f))


def build_prompt(target_tokens: int, seed_idx: int) -> str:
    # Approximate ~4 chars per token for synthetic prefill load.
    target_chars = max(64, target_tokens * 4)
    header = (
        f"[Benchmark case #{seed_idx} | target_prompt_tokens={target_tokens}]\n"
        "Analyze the following systems context and produce a concise, structured "
        "engineering summary covering bottlenecks, memory math, and mitigations.\n\n"
    )
    repeats = max(1, (target_chars - len(header)) // len(PROMPT_FILLER) + 1)
    body = (PROMPT_FILLER * repeats)[: max(0, target_chars - len(header))]
    footer = "\n\nProvide 5 numbered technical bullet points with exact formulas."
    return header + body + footer


async def run_single_request(
    session: aiohttp.ClientSession,
    base_url: str,
    api_key: str,
    model: str,
    prompt: str,
    max_tokens: int,
    temperature: float,
    top_p: float,
    top_k: int,
    reasoning_effort: str | None,
    prompt_tokens_est: int,
    timeout_s: float,
) -> RequestResult:
    url = f"{base_url.rstrip('/')}/chat/completions"
    headers = {"Content-Type": "application/json"}
    if api_key:
        headers["Authorization"] = f"Bearer {api_key}"

    payload: dict[str, Any] = {
        "model": model,
        "messages": [{"role": "user", "content": prompt}],
        "max_tokens": max_tokens,
        "temperature": temperature,
        "top_p": top_p,
        "stream": True,
        "stream_options": {"include_usage": True},
    }
    if top_k > 0:
        payload["top_k"] = top_k
    if reasoning_effort:
        payload["reasoning_effort"] = reasoning_effort

    t0 = time.perf_counter()
    first_token_t: float | None = None
    content_chars = 0
    reasoning_chars = 0
    usage_completion_tokens: int | None = None
    usage_reasoning_tokens: int | None = None

    req_timeout = aiohttp.ClientTimeout(total=timeout_s)
    try:
        async with session.post(url, json=payload, headers=headers, timeout=req_timeout) as resp:
            if resp.status != 200:
                err_body = (await resp.text())[:240]
                return RequestResult(
                    ok=False,
                    ttft_ms=None,
                    latency_ms=(time.perf_counter() - t0) * 1000.0,
                    output_tokens=0,
                    reasoning_tokens=0,
                    decode_tps=0.0,
                    prompt_tokens_est=prompt_tokens_est,
                    error=f"HTTP {resp.status}: {err_body}",
                )

            async for raw_line in resp.content:
                line = raw_line.decode("utf-8", errors="ignore").strip()
                if not line or not line.startswith("data:"):
                    continue
                data_str = line[5:].strip()
                if data_str == "[DONE]":
                    break
                try:
                    event = json.loads(data_str)
                except json.JSONDecodeError:
                    continue

                usage = event.get("usage")
                if isinstance(usage, dict):
                    if isinstance(usage.get("completion_tokens"), int):
                        usage_completion_tokens = usage["completion_tokens"]
                    details = usage.get("completion_tokens_details") or {}
                    if isinstance(details, dict) and isinstance(details.get("reasoning_tokens"), int):
                        usage_reasoning_tokens = details["reasoning_tokens"]

                choices = event.get("choices") or []
                if not choices:
                    continue
                delta = choices[0].get("delta") or {}
                c_chunk = delta.get("content") or ""
                r_chunk = delta.get("reasoning_content") or delta.get("reasoning") or ""
                if (c_chunk or r_chunk) and first_token_t is None:
                    first_token_t = time.perf_counter()
                content_chars += len(c_chunk)
                reasoning_chars += len(r_chunk)

        t_end = time.perf_counter()
        latency_ms = (t_end - t0) * 1000.0
        ttft_ms = ((first_token_t - t0) * 1000.0) if first_token_t is not None else latency_ms

        est_reasoning_tokens = usage_reasoning_tokens if usage_reasoning_tokens is not None else reasoning_chars // 4
        est_content_tokens = content_chars // 4
        out_tokens = (
            usage_completion_tokens
            if usage_completion_tokens is not None
            else max(0, est_content_tokens + est_reasoning_tokens)
        )

        decode_s = max(1e-3, (t_end - (first_token_t or t0)))
        decode_tps = max(0, out_tokens - 1) / decode_s if out_tokens > 1 else out_tokens / max(1e-3, latency_ms / 1000.0)

        return RequestResult(
            ok=True,
            ttft_ms=ttft_ms,
            latency_ms=latency_ms,
            output_tokens=out_tokens,
            reasoning_tokens=est_reasoning_tokens,
            decode_tps=decode_tps,
            prompt_tokens_est=prompt_tokens_est,
        )
    except Exception as exc:  # noqa: BLE001
        return RequestResult(
            ok=False,
            ttft_ms=None,
            latency_ms=(time.perf_counter() - t0) * 1000.0,
            output_tokens=0,
            reasoning_tokens=0,
            decode_tps=0.0,
            prompt_tokens_est=prompt_tokens_est,
            error=f"{type(exc).__name__}: {exc}",
        )


async def run_cell(
    session: aiohttp.ClientSession,
    base_url: str,
    api_key: str,
    model: str,
    prompt_len: int,
    batch_size: int,
    max_tokens: int,
    temperature: float,
    top_p: float,
    top_k: int,
    reasoning_effort: str | None,
    timeout_s: float,
    custom_prompts: list[str] | None = None,
) -> dict[str, Any]:
    tasks = []
    t_start = time.perf_counter()
    for i in range(batch_size):
        if custom_prompts:
            prompt = custom_prompts[i % len(custom_prompts)]
            p_est = len(prompt) // 4
        else:
            prompt = build_prompt(prompt_len, i)
            p_est = prompt_len
        tasks.append(
            run_single_request(
                session=session,
                base_url=base_url,
                api_key=api_key,
                model=model,
                prompt=prompt,
                max_tokens=max_tokens,
                temperature=temperature,
                top_p=top_p,
                top_k=top_k,
                reasoning_effort=reasoning_effort,
                prompt_tokens_est=p_est,
                timeout_s=timeout_s,
            )
        )

    results: list[RequestResult] = await asyncio.gather(*tasks)
    wall_s = max(1e-3, time.perf_counter() - t_start)

    ok_results = [r for r in results if r.ok]
    errors = [r.error for r in results if not r.ok and r.error]
    ttfts = [r.ttft_ms for r in ok_results if r.ttft_ms is not None]
    latencies = [r.latency_ms for r in ok_results]
    decode_rates = [r.decode_tps for r in ok_results]
    total_out = sum(r.output_tokens for r in ok_results)
    total_reasoning = sum(r.reasoning_tokens for r in ok_results)

    row: dict[str, Any] = {
        "prompt_len": prompt_len,
        "batch_size": batch_size,
        "max_tokens": max_tokens,
        "requests_total": len(results),
        "requests_ok": len(ok_results),
        "error_rate": round(1.0 - (len(ok_results) / max(1, len(results))), 4),
        "wall_time_s": round(wall_s, 3),
        "total_output_tokens": total_out,
        "total_reasoning_tokens": total_reasoning,
        "aggregate_tps": round(total_out / wall_s, 2),
        "per_user_tps": round(statistics.mean(decode_rates), 2) if decode_rates else 0.0,
        "ttft_p50_ms": round(percentile(ttfts, 50), 2),
        "ttft_p95_ms": round(percentile(ttfts, 95), 2),
        "ttft_p99_ms": round(percentile(ttfts, 99), 2),
        "latency_p50_ms": round(percentile(latencies, 50), 2),
        "latency_p95_ms": round(percentile(latencies, 95), 2),
        "avg_output_tokens": round(total_out / len(ok_results), 1) if ok_results else 0.0,
        "avg_reasoning_tokens": round(total_reasoning / len(ok_results), 1) if ok_results else 0.0,
    }
    if reasoning_effort:
        row["reasoning_effort"] = reasoning_effort
    if errors:
        row["sample_error"] = errors[0]
    return row


async def async_main(args: argparse.Namespace) -> int:
    prompt_lens = [int(x.strip()) for x in args.prompt_lens.split(",") if x.strip()]
    batches = [int(x.strip()) for x in args.batches.split(",") if x.strip()]
    efforts = [x.strip() for x in args.reasoning_efforts.split(",") if x.strip()] if args.reasoning_efforts else []

    connector = aiohttp.TCPConnector(limit=max(batches + [16]))
    async with aiohttp.ClientSession(connector=connector) as session:
        model_id = args.model
        if not model_id:
            try:
                async with session.get(f"{args.base_url.rstrip('/')}/models", timeout=aiohttp.ClientTimeout(total=15)) as resp:
                    data = await resp.json()
                    if data.get("data"):
                        model_id = data["data"][0]["id"]
            except Exception:  # noqa: BLE001
                model_id = "muse-glimmer-1.5-30b"

        if args.warmup:
            print(f"[warmup] model={model_id} base_url={args.base_url}")
            await run_single_request(
                session,
                args.base_url,
                args.api_key,
                model_id,
                "Reply with the single word READY.",
                16,
                args.temperature,
                args.top_p,
                args.top_k,
                None,
                8,
                args.timeout,
            )

        matrix: list[dict[str, Any]] = []
        for p_len in prompt_lens:
            for bs in batches:
                print(f"[matrix] prompt_len={p_len} batch_size={bs} max_tokens={args.max_tokens} ...", flush=True)
                row = await run_cell(
                    session=session,
                    base_url=args.base_url,
                    api_key=args.api_key,
                    model=model_id,
                    prompt_len=p_len,
                    batch_size=bs,
                    max_tokens=args.max_tokens,
                    temperature=args.temperature,
                    top_p=args.top_p,
                    top_k=args.top_k,
                    reasoning_effort=args.default_reasoning_effort,
                    timeout_s=args.timeout,
                )
                matrix.append(row)
                print(
                    f"  -> agg={row['aggregate_tps']} tok/s | user={row['per_user_tps']} tok/s | "
                    f"ttft_p50={row['ttft_p50_ms']} ms | ok={row['requests_ok']}/{row['requests_total']}",
                    flush=True,
                )

        reasoning_sweep: list[dict[str, Any]] = []
        for eff in efforts:
            print(f"[reasoning] effort={eff} max_tokens={args.reasoning_max_tokens} ...", flush=True)
            row = await run_cell(
                session=session,
                base_url=args.base_url,
                api_key=args.api_key,
                model=model_id,
                prompt_len=256,
                batch_size=args.reasoning_batch_size,
                max_tokens=args.reasoning_max_tokens,
                temperature=args.temperature,
                top_p=args.top_p,
                top_k=args.top_k,
                reasoning_effort=eff,
                timeout_s=args.timeout,
                custom_prompts=REASONING_PROMPTS,
            )
            row["reasoning_effort"] = eff
            reasoning_sweep.append(row)
            print(
                f"  -> eff={eff} | avg_out={row['avg_output_tokens']} tok | avg_reason={row['avg_reasoning_tokens']} tok | "
                f"lat_p50={row['latency_p50_ms']} ms | user={row['per_user_tps']} tok/s",
                flush=True,
            )

    payload = {
        "id": args.run_id,
        "label": args.label,
        "engine": args.engine,
        "quant": args.quant,
        "model": model_id,
        "speculative": args.speculative,
        "base_url": args.base_url,
        "created_at": datetime.now(timezone.utc).isoformat(),
        "sampling": {
            "temperature": args.temperature,
            "top_p": args.top_p,
            "top_k": args.top_k,
            "max_tokens": args.max_tokens,
        },
        "notes": args.notes,
        "matrix": matrix,
        "reasoning_sweep": reasoning_sweep,
    }

    out_path = Path(args.out)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
    print(f"[saved] {out_path} ({len(matrix)} matrix rows, {len(reasoning_sweep)} reasoning rows)")
    return 0


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="OpenAI-compatible SSE concurrency benchmark")
    parser.add_argument("--base-url", default="http://127.0.0.1:8000/v1", help="OpenAI-compatible /v1 endpoint")
    parser.add_argument("--api-key", default="", help="Optional bearer API key")
    parser.add_argument("--model", default="", help="Model ID (auto-detected from /v1/models if omitted)")
    parser.add_argument("--run-id", default="llamacpp_q4k", help="Canonical run ID")
    parser.add_argument("--label", default="llama.cpp Q4_K_M", help="Human-readable label")
    parser.add_argument("--engine", default="llama.cpp", help="Engine name (llama.cpp | vllm)")
    parser.add_argument("--quant", default="Q4_K_M", help="Quantization label")
    parser.add_argument("--speculative", default=None, help="Optional speculative decoding method (e.g. DFlash-2)")
    parser.add_argument("--notes", default="", help="Optional run metadata/flags")
    parser.add_argument("--prompt-lens", default="512,2048,8192,32768", help="Comma-separated prompt token targets")
    parser.add_argument("--batches", default="1,2,4,8,16,32", help="Comma-separated concurrency batch sizes")
    parser.add_argument("--max-tokens", type=int, default=256, help="Max output tokens per matrix request")
    parser.add_argument("--reasoning-efforts", default="low,medium,high,xhigh", help="Comma-separated efforts (empty to skip)")
    parser.add_argument("--default-reasoning-effort", default=None, help="Optional effort sent on matrix requests")
    parser.add_argument("--reasoning-batch-size", type=int, default=2, help="Concurrency for reasoning sweep")
    parser.add_argument("--reasoning-max-tokens", type=int, default=1024, help="Max output tokens for reasoning sweep")
    parser.add_argument("--temperature", type=float, default=1.0)
    parser.add_argument("--top-p", type=float, default=0.95)
    parser.add_argument("--top-k", type=int, default=64)
    parser.add_argument("--timeout", type=float, default=240.0)
    parser.add_argument("--no-warmup", action="store_false", dest="warmup")
    parser.add_argument("--out", default="benchmarks/results/llamacpp_q4k.json", help="Output JSON path")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    return asyncio.run(async_main(args))


if __name__ == "__main__":
    raise SystemExit(main())
