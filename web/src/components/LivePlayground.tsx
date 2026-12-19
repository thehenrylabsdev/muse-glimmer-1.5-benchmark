import { useEffect, useRef, useState } from 'react';
import {
  Activity,
  AlertCircle,
  Brain,
  ChevronDown,
  ChevronRight,
  ImagePlus,
  Loader2,
  Send,
  Sliders,
  Square,
  Trash2,
  Wifi,
  X,
} from 'lucide-react';
import type { ReasoningEffort } from '../types/benchmark';

interface LivePlaygroundProps {
  defaultTunnelUrl: string | null;
}

interface ChatMessage {
  id: string;
  role: 'user' | 'assistant';
  content: string;
  reasoning?: string;
  imageUrl?: string;
  telemetry?: {
    ttftMs: number | null;
    decodeTps: number | null;
    outputTokens: number;
    elapsedSec: number;
  };
}

interface HealthState {
  status: 'idle' | 'checking' | 'online' | 'offline';
  rttMs?: number;
  models?: string[];
  error?: string;
}

const STORAGE_KEY = 'muse_glimmer_tunnel_url';

function normalizeBaseUrl(raw: string): string {
  return raw.trim().replace(/\/+$/, '').replace(/\/v1$/i, '');
}

function splitInlineThink(text: string): { content: string; think: string } {
  const openIdx = text.indexOf('<think>');
  if (openIdx === -1) return { content: text, think: '' };
  const closeIdx = text.indexOf('</think>', openIdx);
  if (closeIdx === -1) {
    return {
      content: text.slice(0, openIdx).trim(),
      think: text.slice(openIdx + 7),
    };
  }
  return {
    content: (text.slice(0, openIdx) + text.slice(closeIdx + 8)).trim(),
    think: text.slice(openIdx + 7, closeIdx),
  };
}

export function LivePlayground({ defaultTunnelUrl }: LivePlaygroundProps) {
  const [tunnelUrl, setTunnelUrl] = useState<string>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY);
      if (saved) return saved;
    } catch {
      // ignore storage errors
    }
    return defaultTunnelUrl ?? '';
  });

  const [health, setHealth] = useState<HealthState>({ status: 'idle' });
  const [modelId, setModelId] = useState<string>('muse-glimmer-1.5-30b');
  const [effort, setEffort] = useState<ReasoningEffort>('medium');
  const [temperature, setTemperature] = useState<number>(1.0);
  const [topP, setTopP] = useState<number>(0.95);
  const [topK, setTopK] = useState<number>(64);
  const [maxTokens, setMaxTokens] = useState<number>(1024);

  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState('');
  const [attachedImage, setAttachedImage] = useState<string | null>(null);
  const [streaming, setStreaming] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [expandedThink, setExpandedThink] = useState<Record<string, boolean>>({});

  const [liveTelemetry, setLiveTelemetry] = useState({
    ttftMs: null as number | null,
    decodeTps: null as number | null,
    outputTokens: 0,
    elapsedSec: 0,
  });

  const abortRef = useRef<AbortController | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const chatEndRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    try {
      if (tunnelUrl.trim()) {
        localStorage.setItem(STORAGE_KEY, tunnelUrl.trim());
      }
    } catch {
      // ignore
    }
  }, [tunnelUrl]);

  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' });
  }, [messages, streaming]);

  const pingHealth = async () => {
    const base = normalizeBaseUrl(tunnelUrl);
    if (!base) {
      setHealth({ status: 'offline', error: 'Enter a tunnel base URL first.' });
      return;
    }
    setHealth({ status: 'checking' });
    setErrorMsg(null);
    const t0 = performance.now();
    try {
      const resp = await fetch(`${base}/v1/models`, { method: 'GET' });
      const rtt = Math.round(performance.now() - t0);
      if (!resp.ok) {
        setHealth({ status: 'offline', rttMs: rtt, error: `HTTP ${resp.status}` });
        return;
      }
      const data = await resp.json();
      const ids: string[] = Array.isArray(data?.data)
        ? data.data.map((m: { id?: string }) => m.id).filter(Boolean)
        : [];
      if (ids.length > 0) setModelId(ids[0]);
      setHealth({ status: 'online', rttMs: rtt, models: ids });
    } catch (err) {
      setHealth({
        status: 'offline',
        error: err instanceof Error ? err.message : 'Network/CORS error',
      });
    }
  };

  const handleImageSelect = (file: File | undefined) => {
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result === 'string') {
        setAttachedImage(reader.result);
      }
    };
    reader.readAsDataURL(file);
  };

  const stopStream = () => {
    abortRef.current?.abort();
    abortRef.current = null;
    setStreaming(false);
  };

  const sendMessage = async () => {
    const prompt = input.trim();
    const base = normalizeBaseUrl(tunnelUrl);
    if (!prompt && !attachedImage) return;
    if (!base) {
      setErrorMsg('Please enter an active Cloudflare Quick Tunnel URL first.');
      return;
    }

    setErrorMsg(null);
    const userMsg: ChatMessage = {
      id: `u-${Date.now()}`,
      role: 'user',
      content: prompt || 'Analyze this attached image.',
      imageUrl: attachedImage ?? undefined,
    };
    const asstId = `a-${Date.now() + 1}`;
    const asstMsg: ChatMessage = {
      id: asstId,
      role: 'assistant',
      content: '',
      reasoning: '',
    };

    const nextHistory = [...messages, userMsg];
    setMessages([...nextHistory, asstMsg]);
    setInput('');
    const currentImage = attachedImage;
    setAttachedImage(null);
    setStreaming(true);

    const apiMessages = nextHistory.map((m) => {
      if (m.role === 'user' && m.imageUrl) {
        return {
          role: 'user',
          content: [
            { type: 'text', text: m.content },
            { type: 'image_url', image_url: { url: m.imageUrl } },
          ],
        };
      }
      return { role: m.role, content: m.content };
    });

    const controller = new AbortController();
    abortRef.current = controller;

    const t0 = performance.now();
    let firstTokenT: number | null = null;
    let rawContent = '';
    let rawReasoning = '';
    let usageTokens = 0;

    setLiveTelemetry({ ttftMs: null, decodeTps: null, outputTokens: 0, elapsedSec: 0 });

    try {
      const resp = await fetch(`${base}/v1/chat/completions`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        signal: controller.signal,
        body: JSON.stringify({
          model: modelId,
          messages: apiMessages,
          stream: true,
          stream_options: { include_usage: true },
          temperature,
          top_p: topP,
          top_k: topK,
          max_tokens: maxTokens,
          reasoning_effort: effort,
        }),
      });

      if (!resp.ok || !resp.body) {
        const text = await resp.text().catch(() => '');
        throw new Error(`HTTP ${resp.status}: ${text.slice(0, 200) || resp.statusText}`);
      }

      const reader = resp.body.getReader();
      const decoder = new TextDecoder();
      let buffer = '';

      while (true) {
        const { value, done } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true });

        const lines = buffer.split('\n');
        buffer = lines.pop() ?? '';

        for (const rawLine of lines) {
          const line = rawLine.trim();
          if (!line.startsWith('data:')) continue;
          const payload = line.slice(5).trim();
          if (payload === '[DONE]') continue;

          try {
            const event = JSON.parse(payload);
            const cTokens = event?.usage?.completion_tokens;
            if (typeof cTokens === 'number' && cTokens > 0) {
              usageTokens = cTokens;
            }

            const delta = event?.choices?.[0]?.delta;
            if (!delta) continue;
            const cChunk: string = delta.content ?? '';
            const rChunk: string = delta.reasoning_content ?? delta.reasoning ?? '';

            if ((cChunk || rChunk) && firstTokenT === null) {
              firstTokenT = performance.now();
            }

            rawContent += cChunk;
            rawReasoning += rChunk;

            const split = splitInlineThink(rawContent);
            const displayReasoning = rawReasoning || split.think;
            const displayContent = rawReasoning ? rawContent : split.content;

            const now = performance.now();
            const elapsedSec = (now - t0) / 1000;
            const estTokens =
              usageTokens || Math.max(1, Math.floor((rawContent.length + rawReasoning.length) / 4));
            const ttftMs = firstTokenT !== null ? firstTokenT - t0 : null;
            const decodeSec = firstTokenT !== null ? Math.max(0.05, (now - firstTokenT) / 1000) : 0.05;
            const decodeTps = estTokens > 1 ? (estTokens - 1) / decodeSec : estTokens / decodeSec;

            setLiveTelemetry({
              ttftMs,
              decodeTps,
              outputTokens: estTokens,
              elapsedSec,
            });

            setMessages((prev) =>
              prev.map((m) =>
                m.id === asstId
                  ? {
                      ...m,
                      content: displayContent,
                      reasoning: displayReasoning,
                      telemetry: {
                        ttftMs,
                        decodeTps,
                        outputTokens: estTokens,
                        elapsedSec,
                      },
                    }
                  : m,
              ),
            );
          } catch {
            // skip malformed SSE line
          }
        }
      }

      if (currentImage) {
        setHealth((h) => (h.status === 'idle' ? { ...h, status: 'online' } : h));
      }
    } catch (err) {
      if ((err as Error).name !== 'AbortError') {
        const msg = err instanceof Error ? err.message : 'Streaming failed';
        setErrorMsg(msg);
        setMessages((prev) =>
          prev.map((m) =>
            m.id === asstId && !m.content
              ? { ...m, content: `Error: ${msg}` }
              : m,
          ),
        );
      }
    } finally {
      abortRef.current = null;
      setStreaming(false);
    }
  };

  return (
    <section id="playground" className="border-b border-[#1E293B] py-16">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div>
            <span className="font-mono text-xs uppercase tracking-wider text-violet-400">
              Direct Browser SSE Streaming
            </span>
            <h2 className="mt-1 text-2xl font-bold tracking-tight text-white sm:text-3xl">
              Live Multimodal Playground
            </h2>
            <p className="mt-2 max-w-2xl text-sm text-slate-400">
              Connect directly to a running Colab G4 <code className="font-mono text-slate-200">llama-server</code>{' '}
              via Cloudflare Quick Tunnel with reasoning trace inspection and vision input.
            </p>
          </div>
          {messages.length > 0 && (
            <button
              type="button"
              onClick={() => setMessages([])}
              className="inline-flex items-center gap-1.5 rounded-lg border border-[#1E293B] bg-[#0E131F] px-3 py-1.5 font-mono text-xs text-slate-300 hover:border-slate-600 hover:text-white"
            >
              <Trash2 className="h-3.5 w-3.5" />
              Clear Chat
            </button>
          )}
        </div>

        {/* Tunnel Connection Bar */}
        <div className="glass-card mt-6 rounded-xl p-4">
          <div className="flex flex-col gap-3 md:flex-row md:items-center">
            <div className="relative flex-1">
              <input
                type="url"
                value={tunnelUrl}
                onChange={(e) => setTunnelUrl(e.target.value)}
                placeholder="https://xxxx-xxxx.trycloudflare.com"
                className="w-full rounded-lg border border-[#1E293B] bg-[#07090F] px-3.5 py-2.5 font-mono text-xs text-slate-100 placeholder-slate-500 focus:border-cyan-500/70 focus:outline-none"
              />
            </div>
            <button
              type="button"
              onClick={pingHealth}
              disabled={health.status === 'checking'}
              className="inline-flex items-center justify-center gap-2 rounded-lg border border-cyan-500/40 bg-cyan-500/15 px-4 py-2.5 font-mono text-xs font-medium text-cyan-200 transition hover:bg-cyan-500/25 disabled:opacity-60"
            >
              {health.status === 'checking' ? (
                <Loader2 className="h-3.5 w-3.5 animate-spin" />
              ) : (
                <Wifi className="h-3.5 w-3.5" />
              )}
              Ping /v1/models
            </button>
          </div>

          <div className="mt-3 flex flex-wrap items-center justify-between gap-2 text-xs">
            <div className="flex flex-wrap items-center gap-2 font-mono">
              {health.status === 'online' && (
                <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-500/40 bg-emerald-500/10 px-2.5 py-0.5 text-[11px] text-emerald-300">
                  <span className="h-1.5 w-1.5 rounded-full bg-emerald-400" />
                  ONLINE · {health.rttMs} ms
                </span>
              )}
              {health.status === 'offline' && (
                <span className="inline-flex items-center gap-1.5 rounded-full border border-rose-500/40 bg-rose-500/10 px-2.5 py-0.5 text-[11px] text-rose-300">
                  <span className="h-1.5 w-1.5 rounded-full bg-rose-400" />
                  OFFLINE {health.error ? `· ${health.error}` : ''}
                </span>
              )}
              {health.models && health.models.length > 0 && (
                <span className="text-[11px] text-slate-400">
                  Model: <code className="text-slate-200">{health.models[0]}</code>
                </span>
              )}
            </div>
            <p className="text-[11px] text-slate-400">
              Colab Quick Tunnels are ephemeral — restart cell 6 in the notebook and paste the new{' '}
              <code className="font-mono text-slate-300">*.trycloudflare.com</code> URL to reconnect.
            </p>
          </div>
        </div>

        <div className="mt-6 grid grid-cols-1 gap-6 lg:grid-cols-[1fr_290px]">
          {/* Chat Panel */}
          <div className="glass-card flex h-[540px] flex-col overflow-hidden rounded-xl">
            {/* Live Telemetry HUD */}
            <div className="flex flex-wrap items-center gap-x-6 gap-y-2 border-b border-[#1E293B] bg-[#07090F]/80 px-4 py-2.5 font-mono text-[11px]">
              <span className="inline-flex items-center gap-1.5 text-slate-400">
                <Activity className="h-3.5 w-3.5 text-cyan-400" />
                LIVE HUD
              </span>
              <span className="tabular text-slate-300">
                TTFT:{' '}
                <strong className="text-amber-300">
                  {liveTelemetry.ttftMs !== null ? `${liveTelemetry.ttftMs.toFixed(0)} ms` : '—'}
                </strong>
              </span>
              <span className="tabular text-slate-300">
                Decode:{' '}
                <strong className="text-emerald-300">
                  {liveTelemetry.decodeTps !== null ? `${liveTelemetry.decodeTps.toFixed(1)} tok/s` : '—'}
                </strong>
              </span>
              <span className="tabular text-slate-300">
                Tokens:{' '}
                <strong className="text-cyan-300">{liveTelemetry.outputTokens}</strong>
              </span>
              <span className="tabular text-slate-300">
                Elapsed:{' '}
                <strong className="text-slate-100">{liveTelemetry.elapsedSec.toFixed(1)}s</strong>
              </span>
            </div>

            {/* Message Feed */}
            <div className="flex-1 space-y-4 overflow-y-auto p-4">
              {messages.length === 0 ? (
                <div className="flex h-full flex-col items-center justify-center text-center">
                  <Brain className="h-8 w-8 text-slate-600" />
                  <p className="mt-3 text-sm font-medium text-slate-300">
                    Ready to stream from Muse Glimmer 1.5 30B
                  </p>
                  <p className="mt-1 max-w-sm text-xs text-slate-500">
                    Paste your live Cloudflare Quick Tunnel URL above, ping{' '}
                    <code className="font-mono">/v1/models</code>, and send a prompt or image.
                  </p>
                </div>
              ) : (
                messages.map((m) => {
                  const hasThink = Boolean(m.reasoning && m.reasoning.trim().length > 0);
                  const isOpen = expandedThink[m.id] ?? false;
                  return (
                    <div
                      key={m.id}
                      className={`flex flex-col ${m.role === 'user' ? 'items-end' : 'items-start'}`}
                    >
                      <div
                        className={`max-w-[88%] rounded-xl px-4 py-3 text-sm leading-relaxed ${
                          m.role === 'user'
                            ? 'border border-cyan-500/30 bg-cyan-500/15 text-slate-100'
                            : 'border border-[#1E293B] bg-[#07090F]/90 text-slate-200'
                        }`}
                      >
                        {m.imageUrl && (
                          <img
                            src={m.imageUrl}
                            alt="Uploaded prompt visual"
                            className="mb-2.5 max-h-48 rounded-lg border border-[#1E293B] object-contain"
                          />
                        )}

                        {hasThink && (
                          <div className="mb-2.5 overflow-hidden rounded-lg border border-violet-500/25 bg-violet-500/5">
                            <button
                              type="button"
                              onClick={() =>
                                setExpandedThink((prev) => ({
                                  ...prev,
                                  [m.id]: !isOpen,
                                }))
                              }
                              className="flex w-full items-center gap-2 px-3 py-1.5 font-mono text-[11px] text-violet-300 hover:bg-violet-500/10"
                            >
                              {isOpen ? (
                                <ChevronDown className="h-3.5 w-3.5" />
                              ) : (
                                <ChevronRight className="h-3.5 w-3.5" />
                              )}
                              <Brain className="h-3 w-3" />
                              Reasoning Trace ({m.reasoning?.length ?? 0} chars)
                            </button>
                            {isOpen && (
                              <div className="whitespace-pre-wrap border-t border-violet-500/20 px-3 py-2 font-mono text-[11px] text-slate-300">
                                {m.reasoning}
                              </div>
                            )}
                          </div>
                        )}

                        <div className="whitespace-pre-wrap">
                          {m.content || (streaming ? 'Generating…' : '')}
                        </div>

                        {m.telemetry && (
                          <div className="tabular mt-2 flex flex-wrap gap-3 border-t border-[#1E293B]/70 pt-2 font-mono text-[10px] text-slate-400">
                            <span>
                              TTFT{' '}
                              {m.telemetry.ttftMs !== null
                                ? `${m.telemetry.ttftMs.toFixed(0)}ms`
                                : '—'}
                            </span>
                            <span>
                              {m.telemetry.decodeTps !== null
                                ? `${m.telemetry.decodeTps.toFixed(1)} tok/s`
                                : '—'}
                            </span>
                            <span>{m.telemetry.outputTokens} tok</span>
                            <span>{m.telemetry.elapsedSec.toFixed(1)}s</span>
                          </div>
                        )}
                      </div>
                    </div>
                  );
                })
              )}
              <div ref={chatEndRef} />
            </div>

            {errorMsg && (
              <div className="flex items-center gap-2 border-t border-rose-500/30 bg-rose-500/10 px-4 py-2 font-mono text-xs text-rose-300">
                <AlertCircle className="h-3.5 w-3.5 shrink-0" />
                <span className="truncate">{errorMsg}</span>
              </div>
            )}

            {/* Composer */}
            <div className="border-t border-[#1E293B] bg-[#07090F]/90 p-3">
              {attachedImage && (
                <div className="mb-2 flex items-center gap-2">
                  <div className="relative inline-block">
                    <img
                      src={attachedImage}
                      alt="Attachment preview"
                      className="h-14 w-14 rounded-md border border-[#1E293B] object-cover"
                    />
                    <button
                      type="button"
                      onClick={() => setAttachedImage(null)}
                      className="absolute -right-1.5 -top-1.5 rounded-full bg-slate-900 p-0.5 text-slate-300 ring-1 ring-[#1E293B] hover:text-white"
                    >
                      <X className="h-3 w-3" />
                    </button>
                  </div>
                  <span className="font-mono text-[11px] text-slate-400">
                    Image ready (sent as base64 image_url)
                  </span>
                </div>
              )}

              <div className="flex items-end gap-2">
                <input
                  ref={fileInputRef}
                  type="file"
                  accept="image/*"
                  className="hidden"
                  onChange={(e) => handleImageSelect(e.target.files?.[0])}
                />
                <button
                  type="button"
                  onClick={() => fileInputRef.current?.click()}
                  title="Attach image for multimodal vision testing"
                  className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-[#1E293B] bg-[#0E131F] text-slate-300 transition hover:border-slate-600 hover:text-white"
                >
                  <ImagePlus className="h-4 w-4" />
                </button>
                <textarea
                  rows={1}
                  value={input}
                  onChange={(e) => setInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && !e.shiftKey) {
                      e.preventDefault();
                      void sendMessage();
                    }
                  }}
                  placeholder="Ask Muse Glimmer 1.5 (Enter to send, Shift+Enter newline)…"
                  className="max-h-28 flex-1 resize-none rounded-lg border border-[#1E293B] bg-[#0E131F] px-3.5 py-2.5 text-sm text-slate-100 placeholder-slate-500 focus:border-cyan-500/70 focus:outline-none"
                />
                {streaming ? (
                  <button
                    type="button"
                    onClick={stopStream}
                    className="inline-flex h-10 shrink-0 items-center gap-1.5 rounded-lg bg-rose-500 px-3.5 text-xs font-semibold text-white transition hover:bg-rose-400"
                  >
                    <Square className="h-3.5 w-3.5 fill-current" />
                    Stop
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={() => void sendMessage()}
                    className="inline-flex h-10 shrink-0 items-center gap-1.5 rounded-lg bg-cyan-500 px-3.5 text-xs font-semibold text-slate-950 transition hover:bg-cyan-400"
                  >
                    <Send className="h-3.5 w-3.5" />
                    Send
                  </button>
                )}
              </div>
            </div>
          </div>

          {/* Sampling Controls Sidebar */}
          <div className="glass-card flex flex-col gap-5 rounded-xl p-5">
            <div className="flex items-center gap-2 border-b border-[#1E293B] pb-3">
              <Sliders className="h-4 w-4 text-cyan-400" />
              <h3 className="text-sm font-semibold text-white">Inference Controls</h3>
            </div>

            <div>
              <label className="font-mono text-[11px] uppercase tracking-wider text-slate-400">
                reasoning_effort
              </label>
              <div className="mt-2 grid grid-cols-2 gap-1.5">
                {(['low', 'medium', 'high', 'xhigh'] as ReasoningEffort[]).map((eff) => (
                  <button
                    key={eff}
                    type="button"
                    onClick={() => setEffort(eff)}
                    className={`rounded-md border px-2 py-1.5 font-mono text-xs transition ${
                      effort === eff
                        ? 'border-violet-500/60 bg-violet-500/20 text-violet-200'
                        : 'border-[#1E293B] bg-[#07090F] text-slate-400 hover:text-slate-200'
                    }`}
                  >
                    {eff}
                  </button>
                ))}
              </div>
            </div>

            <div>
              <div className="flex justify-between font-mono text-[11px]">
                <span className="text-slate-400">temperature</span>
                <span className="tabular text-cyan-300">{temperature.toFixed(2)}</span>
              </div>
              <input
                type="range"
                min={0}
                max={2}
                step={0.05}
                value={temperature}
                onChange={(e) => setTemperature(parseFloat(e.target.value))}
                className="mt-2 w-full accent-cyan-400"
              />
            </div>

            <div>
              <div className="flex justify-between font-mono text-[11px]">
                <span className="text-slate-400">top_p</span>
                <span className="tabular text-emerald-300">{topP.toFixed(2)}</span>
              </div>
              <input
                type="range"
                min={0.1}
                max={1}
                step={0.01}
                value={topP}
                onChange={(e) => setTopP(parseFloat(e.target.value))}
                className="mt-2 w-full accent-emerald-400"
              />
            </div>

            <div>
              <div className="flex justify-between font-mono text-[11px]">
                <span className="text-slate-400">top_k</span>
                <span className="tabular text-amber-300">{topK}</span>
              </div>
              <input
                type="range"
                min={1}
                max={128}
                step={1}
                value={topK}
                onChange={(e) => setTopK(parseInt(e.target.value, 10))}
                className="mt-2 w-full accent-amber-400"
              />
            </div>

            <div>
              <div className="flex justify-between font-mono text-[11px]">
                <span className="text-slate-400">max_tokens</span>
                <span className="tabular text-violet-300">{maxTokens}</span>
              </div>
              <input
                type="range"
                min={128}
                max={4096}
                step={128}
                value={maxTokens}
                onChange={(e) => setMaxTokens(parseInt(e.target.value, 10))}
                className="mt-2 w-full accent-violet-400"
              />
            </div>

            <div className="mt-auto rounded-lg border border-[#1E293B] bg-[#07090F]/80 p-3 font-mono text-[11px] text-slate-400">
              Defaults follow the Muse Glimmer 1.5 card:
              <div className="mt-1 text-slate-200">temp=1.0 · top_p=0.95 · top_k=64</div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
