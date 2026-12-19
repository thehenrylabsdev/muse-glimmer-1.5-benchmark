# Muse Glimmer 1.5 30B — Colab G4 (96GB Blackwell) Benchmark & Showcase

Comprehensive TTFT / TPS concurrency benchmarks, **DeepSeek Harness (`dsh`)** end-to-end tool-calling evaluation, interactive **Web Telemetry Playground**, and **Kotlin + Jetpack Compose Android app** for [`meta-models/Muse-Glimmer-1.5-30B`](https://huggingface.co/meta-models/Muse-Glimmer-1.5-30B).

- **Live Web Showcase & Playground:** https://thehenrylabsdev.github.io/muse-glimmer-1.5-benchmark/
- **Colab G4 Notebook:** [benchmarks/colab/muse_glimmer_1_5_g4_benchmark.ipynb](benchmarks/colab/muse_glimmer_1_5_g4_benchmark.ipynb)
- **Canonical Summary JSON:** [benchmarks/results/benchmark_summary.json](benchmarks/results/benchmark_summary.json)
- **DeepSeek Harness Config:** [benchmarks/dsh/cordis.patch.yml](benchmarks/dsh/cordis.patch.yml)

---

## Hardware Environment (Google Colab G4)

| Component | Measured Value |
| :--- | :--- |
| **GPU** | `NVIDIA RTX PRO 6000 Blackwell Server Edition` |
| **VRAM** | `97,887 MB` (~96 GB) |
| **Compute Capability** | `12.0` (Blackwell) |
| **CUDA / Driver** | CUDA `13.0` · Driver `580.82.07` |
| **CPU / RAM** | `48` vCPUs · `176.9 GB` RAM |
| **`llama.cpp` Commit** | `76559a2` (CUDA + `f16;bf16;q4_0;q8_0;q4_1` FA quants) |
| **vLLM Version** | `0.35.0` (`--attention-backend FLASHINFER --mm-encoder-attn-backend TORCH_SDPA`) |

---

## Headline Peak Metrics

| Metric | Value | Engine / Config | Workload Point |
| :--- | :---: | :--- | :--- |
| **Peak Aggregate Throughput** | **`726.14 tok/s`** | `llama.cpp INT4-Q4_K` | `512` tok prompt, batch `32` (`21.9 GB` VRAM) |
| **Peak Single-Stream Decode** | **`171.86 tok/s`** | `llama.cpp Q4_K + DFlash-2` | `512` tok prompt, batch `1` (`207.39 tok/s` on 1024-tok coding sweep) |
| **Lowest TTFT p50** | **`103.31 ms`** | `vLLM BF16` | `512` tok prompt, batch `1` (`46.2 ms` on cached coding prompt) |
| **Peak 32K Context Throughput** | **`36.66 tok/s`** | `vLLM BF16` | `32,768` tok prompt, batch `4` (`86.1 GB` VRAM) |
| **DeepSeek Harness Pass Rate** | **`13/15 (86.7%)`** | `llama.cpp INT4-Q4_K` + Cloudflare Tunnel | 5 agentic/vision tasks × `low`/`medium`/`high` |

---

## Batch Scaling Results (TTFT p50 & TPS)

### `prompt_len = 512` (max_tokens = 192, `reasoning_effort = low`)

| Batch | `llama.cpp Q4_K` Agg / User / TTFT | `llama.cpp Q4_K + DFlash-2` Agg / User / TTFT | `llama.cpp Q8_0` Agg / User / TTFT | `vLLM BF16` Agg / User / TTFT |
| :---: | :---: | :---: | :---: | :---: |
| **1** | 75.43 / 80.88 tok/s · 183.6 ms | **149.83 / 171.86 tok/s** · 169.8 ms | 46.46 / 48.78 tok/s · 217.0 ms | 24.97 / 25.18 tok/s · **103.3 ms** |
| **2** | 140.63 / 76.57 tok/s · 228.4 ms | **203.73 / 119.42 tok/s** · 231.6 ms | 85.10 / 46.33 tok/s · 357.3 ms | 49.96 / 25.34 tok/s · **126.9 ms** |
| **4** | 247.33 / 71.37 tok/s · 414.0 ms | **256.97 / 85.34 tok/s** · 446.5 ms | 162.11 / 44.93 tok/s · 463.2 ms | 99.07 / 25.24 tok/s · **213.2 ms** |
| **8** | **419.39 / 65.85 tok/s** · 735.4 ms | — | 289.79 / 42.50 tok/s · 781.2 ms | 193.88 / 25.16 tok/s · **361.5 ms** |
| **16** | **610.21 / 53.33 tok/s** · 1388.5 ms | — | 456.92 / 37.56 tok/s · 1538.1 ms | 372.98 / 25.15 tok/s · **674.1 ms** |
| **32** | **726.14 / 35.54 tok/s** · 2921.7 ms | — | 624.75 / 27.03 tok/s · 2584.2 ms | 666.96 / 22.64 tok/s · **188.4 ms** |

### `prompt_len = 2048` & `8192` Highlights

| Engine / Quant | `2048` B1 TTFT / User | `2048` B32 Agg TPS | `8192` B1 TTFT / User | `8192` B32 Agg TPS | `32K` B1 / B2 / B4 Agg TPS |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **`llama.cpp INT4-Q4_K`** | 743.0 ms / 80.1 tok/s | 402.47 tok/s | 1948.9 ms / 89.6 tok/s | 26.64 tok/s | *(exceeded `-np 32` 9216 slot ctx)* |
| **`llama.cpp Q4_K + DFlash-2`** | 582.2 ms / **139.7 tok/s** | — *(max B4: 188.4)* | 1627.3 ms / **141.9 tok/s** | — *(max B4: 118.1)* | 17.15 / **31.30** / — tok/s |
| **`llama.cpp Q8_0`** | 774.6 ms / 48.2 tok/s | 375.06 tok/s | 1917.3 ms / 54.0 tok/s | 26.97 tok/s | *(exceeded `-np 32` 9216 slot ctx)* |
| **`vLLM BF16`** | **260.9 ms** / 25.2 tok/s | **495.63 tok/s** | **1028.5 ms** / 25.1 tok/s | **243.91 tok/s** | 13.50 / 26.92 / **36.66 tok/s** |

### Reasoning Effort Sweep (`batch = 1`, `max_tokens = 1024`, TypeScript LRU Cache Prompt)

| Engine / Quant | `low` TPS / TTFT / Total | `medium` TPS / TTFT / Total | `high` TPS / TTFT / Total | `xhigh` TPS / TTFT / Total |
| :--- | :---: | :---: | :---: | :---: |
| **`llama.cpp INT4-Q4_K`** | 80.9 tok/s · 941 ms · 13.6 s | 80.9 tok/s · 938 ms · 13.6 s | 80.9 tok/s · 937 ms · 13.6 s | 81.0 tok/s · 940 ms · 13.6 s |
| **`llama.cpp Q4_K + DFlash-2`** | **207.4 tok/s** · 239 ms · **5.2 s** | 136.3 tok/s · 122 ms · 7.6 s | 154.7 tok/s · 122 ms · 6.7 s | 132.8 tok/s · 117 ms · 7.8 s |
| **`llama.cpp Q8_0`** | 48.2 tok/s · 1009 ms · 22.2 s | 48.2 tok/s · 991 ms · 22.2 s | 48.2 tok/s · 988 ms · 22.2 s | 48.2 tok/s · 988 ms · 22.2 s |
| **`vLLM BF16`** | 25.2 tok/s · **46 ms** · 40.7 s | 25.2 tok/s · **57 ms** · 40.7 s | 25.2 tok/s · **57 ms** · 40.7 s | 25.2 tok/s · **57 ms** · 40.7 s |

### Blackwell (CC 12.0) Engine Findings & Diagnostic Logs

- **`vLLM 0.35.0 NVFP4`**: Failed EngineCore init on `meta-models/Muse-Glimmer-1.5-30B-NVFP4` with `RuntimeError: The size of tensor a (6656) must match the size of tensor b (3328) at non-singleton dimension 1` inside `copy_weight_` (see [benchmarks/results/vllm_nvfp4_error.log](benchmarks/results/vllm_nvfp4_error.log)).
- **`vLLM 0.35.0 BF16` default FlashAttention 2**: Failed with `cudaErrorUnsupportedPtxVersion` on driver `580.82.07` (see [benchmarks/results/vllm_bf16_error.log](benchmarks/results/vllm_bf16_error.log)). Switching to `--attention-backend FLASHINFER --mm-encoder-attn-backend TORCH_SDPA` resolved it cleanly and delivered `666.96 tok/s` aggregate and `243.91 tok/s` at 8K batch 32.
- **Colab Port Collision**: Colab's internal `node` daemon holds port `8080`, so `llama-server` binds port `18080`.

---

## DeepSeek Harness (`@deepseek-ai/dsh`) Evaluation over Cloudflare Tunnel

Evaluated locally on macOS against the Colab G4 `llama-server` (`INT4-Q4_K` + `mmproj`) exposed via an ephemeral Cloudflare Quick Tunnel (`trycloudflare.com`):

| Metric | Value |
| :--- | :---: |
| **`/v1/models` RTT (p50, 5/5 probes)** | `187.56 ms` |
| **Tunnel TTFT vs Colab Localhost** | `317.43 ms` vs `183.58 ms` (**`+133.85 ms` overhead**) |
| **Tunnel Decode TPS vs Localhost** | `81.45 tok/s` vs `80.88 tok/s` (**`+0.57 tok/s`, zero throughput loss**) |
| **5-Task Agentic Suite (`low`/`medium`/`high`)** | **`13/15` passed (`86.7%`)** |
| — `file_inspection` (`read_file`) | **3/3 PASS** |
| — `json_schema_tool` (`record_benchmark`) | **3/3 PASS** |
| — `error_recovery_retry` | **3/3 PASS** |
| — `multimodal_vision` (base64 PNG chart extraction) | **3/3 PASS** (`NVFP4=495`, `Q8_0=240`) |
| — `ts_bugfix_verify` (`apply_patch` + `run_tests`) | 1/3 PASS (`low` called both; `medium`/`high` stopped after `apply_patch`) |
| **Live `dsh --profile headless` Smoke Check** | **PASS** — streamed reasoning trace and returned `DSH_LIVE_OK` in `3.7s` |

### Run DeepSeek Harness Locally

```bash
export MUSE_API_KEY="local-llama-cpp"
# Edit baseURL in benchmarks/dsh/cordis.patch.yml to your active trycloudflare.com URL + /v1
pnpm --allow-build=@deepseek-ai/dsh-subprocess-local --allow-build=koffi \
  --allow-build=node-pty --allow-build=protobufjs \
  dlx @deepseek-ai/dsh --profile web --patch benchmarks/dsh/cordis.patch.yml
```

---

## Repository Structure

```text
├── docs/deploy-pages.yml.example        # Optional GitHub Actions Pages workflow (live site served from `gh-pages` branch)
├── benchmarks/
│   ├── colab/muse_glimmer_1_5_g4_benchmark.ipynb
│   ├── dsh/cordis.patch.yml
│   ├── results/                         # Raw Colab G4 JSONs, vLLM logs, dsh_eval.json
│   └── scripts/                         # uv-managed Python benchmark & merge scripts
├── web/                                 # React 19 + Vite + Tailwind v4 + Recharts
└── android/                             # Kotlin + Jetpack Compose + Material 3 Dark
```

## Quick Start

### Web Dashboard (`pnpm` workspace)

```bash
pnpm install
pnpm dev:web      # local dev server
pnpm build:web    # production build -> web/dist
```

### Android Companion App (Kotlin + Jetpack Compose)

Verified live on physical Android 11 device (`R58M88ZPBRX`, zero crashes, live `HTTP 200` probe against the Cloudflare Quick Tunnel):

```bash
cd android
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Re-merge Benchmark Data

```bash
uv run --project benchmarks python benchmarks/scripts/merge_results.py \
  --tunnel-url "https://<your-tunnel>.trycloudflare.com" \
  --copy-web web/src/data/benchmark_summary.json \
  --copy-android android/app/src/main/assets/benchmark_summary.json
```

> **Note:** Cloudflare Quick Tunnel URLs (`*.trycloudflare.com`) are ephemeral and expire when the Colab runtime restarts. Both the Web Playground and the Android app let you paste a fresh tunnel URL at runtime (persisted locally).
