package dev.thehenrylabs.museglimmer.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BenchmarkSummary(
    @SerialName("schema_version") val schemaVersion: String = "1.0",
    @SerialName("generated_at") val generatedAt: String? = null,
    @SerialName("data_status") val dataStatus: String = "pending",
    @SerialName("live_tunnel_url") val liveTunnelUrl: String? = null,
    val model: ModelInfo = ModelInfo(),
    val hardware: HardwareInfo = HardwareInfo(),
    val peaks: PeakMetrics = PeakMetrics(),
    val runs: List<BenchmarkRun> = emptyList(),
    @SerialName("deepseek_harness") val deepseekHarness: DeepSeekHarnessSummary = DeepSeekHarnessSummary(),
) {
    val isPending: Boolean
        get() = dataStatus.equals("pending", ignoreCase = true) || runs.isEmpty()
}

@Serializable
data class ModelInfo(
    val id: String = "meta-models/Muse-Glimmer-1.5-30B",
    @SerialName("display_name") val displayName: String = "Muse Glimmer 1.5 30B",
    val params: String = "29.6B dense + 1.8B ViT-G/14",
    @SerialName("context_length") val contextLength: Long = 1_048_576L,
    val layers: String = "52 (39 SWA-2048 + 13 global)",
    val license: String = "Apache 2.0",
)

@Serializable
data class HardwareInfo(
    @SerialName("gpu_name") val gpuName: String = "Pending Colab G4",
    @SerialName("vram_mb") val vramMb: Int? = 98304,
    @SerialName("cuda_version") val cudaVersion: String? = null,
    @SerialName("driver_version") val driverVersion: String? = null,
    @SerialName("llama_cpp_commit") val llamaCppCommit: String? = null,
)

@Serializable
data class PeakMetrics(
    @SerialName("peak_aggregate_tps") val peakAggregateTps: Double? = null,
    @SerialName("peak_aggregate_label") val peakAggregateLabel: String? = null,
    @SerialName("peak_single_stream_tps") val peakSingleStreamTps: Double? = null,
    @SerialName("peak_single_stream_label") val peakSingleStreamLabel: String? = null,
    @SerialName("lowest_ttft_ms") val lowestTtftMs: Double? = null,
    @SerialName("lowest_ttft_label") val lowestTtftLabel: String? = null,
    @SerialName("dsh_pass_rate") val dshPassRate: Double? = null,
)

@Serializable
data class BenchmarkRun(
    val engine: String = "",
    val quant: String = "",
    val color: String? = null,
    val label: String? = null,
    val matrix: List<MatrixPoint> = emptyList(),
    @SerialName("reasoning_sweep") val reasoningSweep: List<ReasoningSweepPoint> = emptyList(),
) {
    val displayLabel: String
        get() = label?.takeIf { it.isNotBlank() } ?: "$quant ($engine)".trim()

    val shortLabel: String
        get() = when {
            label?.isNotBlank() == true -> label
            engine.contains("vllm", ignoreCase = true) -> "vLLM $quant"
            else -> quant.ifBlank { engine }
        }
}

@Serializable
data class MatrixPoint(
    @SerialName("prompt_tokens_target") val promptTokensTarget: Int = 512,
    @SerialName("batch_size") val batchSize: Int = 1,
    val status: String? = "ok",
    @SerialName("ttft_p50_ms") val ttftP50Ms: Double? = null,
    @SerialName("ttft_p95_ms") val ttftP95Ms: Double? = null,
    @SerialName("per_user_decode_tps_avg") val perUserDecodeTpsAvg: Double? = null,
    @SerialName("aggregate_system_tps") val aggregateSystemTps: Double? = null,
    @SerialName("peak_vram_mb") val peakVramMb: Int? = null,
)

@Serializable
data class ReasoningSweepPoint(
    val effort: String = "medium",
    @SerialName("ttft_ms") val ttftMs: Double? = null,
    @SerialName("decode_tps") val decodeTps: Double? = null,
    @SerialName("completion_tokens") val completionTokens: Int? = null,
    @SerialName("reasoning_chars") val reasoningChars: Int? = null,
)

@Serializable
data class DeepSeekHarnessSummary(
    val status: String = "pending",
    @SerialName("tunnel_rtt_ms") val tunnelRttMs: Double? = null,
    @SerialName("overhead_ms") val overheadMs: Double? = null,
    val tasks: List<DshTaskResult> = emptyList(),
)

@Serializable
data class DshTaskResult(
    val id: String? = null,
    val name: String? = null,
    val category: String? = null,
    val status: String? = null,
    val passed: Boolean? = null,
    @SerialName("latency_ms") val latencyMs: Double? = null,
    @SerialName("turns") val turns: Int? = null,
    @SerialName("summary") val summary: String? = null,
    @SerialName("error") val error: String? = null,
) {
    val isPassed: Boolean
        get() = passed == true || status.equals("pass", ignoreCase = true) || status.equals("passed", ignoreCase = true) || status.equals("ok", ignoreCase = true)
}

enum class ReasoningEffort(val wireValue: String, val label: String) {
    LOW("low", "Low"),
    MEDIUM("medium", "Medium"),
    HIGH("high", "High"),
    XHIGH("xhigh", "XHigh");

    companion object {
        fun fromWire(value: String?): ReasoningEffort =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: MEDIUM
    }
}

enum class BenchmarkMetric(val label: String, val unit: String) {
    AGG_TPS("Agg TPS", "tok/s"),
    USER_TPS("User TPS", "tok/s"),
    TTFT_MS("TTFT ms", "ms"),
}

data class SamplingConfig(
    val modelAlias: String = "muse-glimmer-1.5-30b",
    val temperature: Float = 1.0f,
    val topP: Float = 0.95f,
    val topK: Int = 64,
    val maxTokens: Int = 1024,
    val reasoningEffort: ReasoningEffort = ReasoningEffort.MEDIUM,
)

data class AppSettings(
    val tunnelUrl: String = "",
    val seededTunnelUrl: String = "",
    val sampling: SamplingConfig = SamplingConfig(),
)

data class AttachedImage(
    val dataUrl: String,
    val fileName: String,
    val sizeKb: Int,
    val width: Int,
    val height: Int,
)

enum class StreamPhase {
    IDLE,
    CONNECTING,
    THINKING,
    STREAMING,
    DONE,
    ERROR,
    CANCELLED,
}

data class TelemetrySnapshot(
    val phase: StreamPhase = StreamPhase.IDLE,
    val ttftMs: Double? = null,
    val decodeTps: Double? = null,
    val tokens: Int = 0,
    val elapsedMs: Long = 0L,
    val isExactUsage: Boolean = false,
)

data class ChatMessage(
    val id: String,
    val role: ChatRole,
    val content: String,
    val thinking: String = "",
    val attachedImageDataUrl: String? = null,
    val reasoningEffort: ReasoningEffort? = null,
    val ttftMs: Double? = null,
    val decodeTps: Double? = null,
    val tokens: Int = 0,
    val isStreaming: Boolean = false,
    val errorText: String? = null,
)

enum class ChatRole {
    USER,
    ASSISTANT,
}

sealed class EndpointTestState {
    data object Idle : EndpointTestState()
    data object Testing : EndpointTestState()
    data class Success(
        val httpStatus: Int,
        val rttMs: Long,
        val modelIds: List<String>,
        val testedUrl: String,
    ) : EndpointTestState()
    data class Failure(
        val message: String,
        val httpStatus: Int? = null,
        val rttMs: Long? = null,
        val testedUrl: String,
    ) : EndpointTestState()
}

sealed class StreamEvent {
    data object Connected : StreamEvent()
    data class Delta(
        val contentDelta: String = "",
        val thinkingDelta: String = "",
        val telemetry: TelemetrySnapshot,
    ) : StreamEvent()
    data class Completed(val telemetry: TelemetrySnapshot) : StreamEvent()
    data class Cancelled(val telemetry: TelemetrySnapshot) : StreamEvent()
    data class Error(val message: String, val telemetry: TelemetrySnapshot) : StreamEvent()
}
