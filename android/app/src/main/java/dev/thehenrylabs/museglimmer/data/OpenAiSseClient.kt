package dev.thehenrylabs.museglimmer.data

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.ceil

class OpenAiSseClient {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val testClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val streamClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val activeCall = AtomicReference<Call?>(null)

    fun cancelActiveStream() {
        activeCall.getAndSet(null)?.cancel()
    }

    suspend fun testEndpoint(rawBaseUrl: String): EndpointTestState = withContext(Dispatchers.IO) {
        val baseUrl = SettingsStore.normalizeBaseUrl(rawBaseUrl)
        if (baseUrl.isBlank()) {
            return@withContext EndpointTestState.Failure(
                message = "Enter a tunnel base URL first (e.g. https://xxxx.trycloudflare.com).",
                testedUrl = rawBaseUrl,
            )
        }
        val endpoint = "$baseUrl/v1/models"
        val request = try {
            Request.Builder()
                .url(endpoint)
                .get()
                .header("Accept", "application/json")
                .build()
        } catch (e: IllegalArgumentException) {
            return@withContext EndpointTestState.Failure(
                message = "Invalid URL format: ${e.message}",
                testedUrl = baseUrl,
            )
        }

        val startMs = SystemClock.elapsedRealtime()
        try {
            testClient.newCall(request).execute().use { response ->
                val rtt = SystemClock.elapsedRealtime() - startMs
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext EndpointTestState.Failure(
                        message = "HTTP ${response.code}: ${body.take(180).ifBlank { response.message }}",
                        httpStatus = response.code,
                        rttMs = rtt,
                        testedUrl = baseUrl,
                    )
                }
                val modelIds = parseModelIds(body)
                EndpointTestState.Success(
                    httpStatus = response.code,
                    rttMs = rtt,
                    modelIds = modelIds,
                    testedUrl = baseUrl,
                )
            }
        } catch (e: Exception) {
            val rtt = SystemClock.elapsedRealtime() - startMs
            EndpointTestState.Failure(
                message = e.message ?: "Connection failed",
                rttMs = rtt,
                testedUrl = baseUrl,
            )
        }
    }

    private fun parseModelIds(body: String): List<String> {
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            val data = root["data"]?.jsonArray ?: return emptyList()
            data.mapNotNull { entry ->
                entry.jsonObject["id"]?.jsonPrimitive?.contentOrNull
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun streamChat(
        rawBaseUrl: String,
        history: List<ChatMessage>,
        sampling: SamplingConfig,
    ): Flow<StreamEvent> = flow {
        val baseUrl = SettingsStore.normalizeBaseUrl(rawBaseUrl)
        if (baseUrl.isBlank()) {
            emit(
                StreamEvent.Error(
                    message = "No endpoint URL configured. Open Harness tab to set your Cloudflare tunnel URL.",
                    telemetry = TelemetrySnapshot(phase = StreamPhase.ERROR),
                )
            )
            return@flow
        }

        val endpoint = "$baseUrl/v1/chat/completions"
        val payload = buildRequestBody(history, sampling).toString()
        val request = try {
            Request.Builder()
                .url(endpoint)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .header("Accept", "text/event-stream")
                .header("Cache-Control", "no-cache")
                .build()
        } catch (e: IllegalArgumentException) {
            emit(
                StreamEvent.Error(
                    message = "Invalid endpoint URL: ${e.message}",
                    telemetry = TelemetrySnapshot(phase = StreamPhase.ERROR),
                )
            )
            return@flow
        }

        cancelActiveStream()
        val call = streamClient.newCall(request)
        activeCall.set(call)

        val requestStartNs = SystemClock.elapsedRealtimeNanos()
        var firstTokenNs: Long? = null
        var totalChars = 0
        var chunkCount = 0
        var exactCompletionTokens: Int? = null
        val thinkSplitter = ThinkTagSplitter()

        fun buildTelemetry(phase: StreamPhase): TelemetrySnapshot {
            val nowNs = SystemClock.elapsedRealtimeNanos()
            val elapsedMs = ((nowNs - requestStartNs) / 1_000_000L).coerceAtLeast(0L)
            val ttftMs = firstTokenNs?.let { ((it - requestStartNs) / 1_000_000.0).coerceAtLeast(0.1) }
            val estimatedTokens = if (totalChars == 0) 0 else maxOf(chunkCount, ceil(totalChars / 4.0).toInt())
            val tokens = exactCompletionTokens ?: estimatedTokens
            val decodeTps = firstTokenNs?.let { startDecodeNs ->
                val decodeSec = (nowNs - startDecodeNs) / 1_000_000_000.0
                if (decodeSec > 0.05 && tokens > 1) {
                    (tokens - 1) / decodeSec
                } else {
                    null
                }
            }
            return TelemetrySnapshot(
                phase = phase,
                ttftMs = ttftMs,
                decodeTps = decodeTps,
                tokens = tokens,
                elapsedMs = elapsedMs,
                isExactUsage = exactCompletionTokens != null,
            )
        }

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    emit(
                        StreamEvent.Error(
                            message = "HTTP ${response.code}: ${errBody.take(240).ifBlank { response.message }}",
                            telemetry = buildTelemetry(StreamPhase.ERROR),
                        )
                    )
                    return@flow
                }

                emit(StreamEvent.Connected)
                val source = response.body?.source() ?: run {
                    emit(
                        StreamEvent.Error(
                            message = "Empty response body from server.",
                            telemetry = buildTelemetry(StreamPhase.ERROR),
                        )
                    )
                    return@flow
                }

                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (line.isBlank() || line.startsWith(":")) continue
                    if (!line.startsWith("data:")) continue

                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break

                    val parsed = parseSseChunk(data) ?: continue
                    if (parsed.completionTokens != null) {
                        exactCompletionTokens = parsed.completionTokens
                    }

                    val split = if (parsed.contentDelta.isNotEmpty()) {
                        thinkSplitter.feed(parsed.contentDelta)
                    } else {
                        ThinkSplit("", "")
                    }

                    val thinkingDelta = parsed.reasoningDelta + split.thinking
                    val contentDelta = split.content

                    if (thinkingDelta.isNotEmpty() || contentDelta.isNotEmpty()) {
                        if (firstTokenNs == null) {
                            firstTokenNs = SystemClock.elapsedRealtimeNanos()
                        }
                        chunkCount += 1
                        totalChars += thinkingDelta.length + contentDelta.length
                        val phase = if (contentDelta.isNotEmpty() || !thinkSplitter.inThinkBlock) {
                            StreamPhase.STREAMING
                        } else {
                            StreamPhase.THINKING
                        }
                        emit(
                            StreamEvent.Delta(
                                contentDelta = contentDelta,
                                thinkingDelta = thinkingDelta,
                                telemetry = buildTelemetry(phase),
                            )
                        )
                    }
                }

                val tail = thinkSplitter.flush()
                if (tail.thinking.isNotEmpty() || tail.content.isNotEmpty()) {
                    totalChars += tail.thinking.length + tail.content.length
                    emit(
                        StreamEvent.Delta(
                            contentDelta = tail.content,
                            thinkingDelta = tail.thinking,
                            telemetry = buildTelemetry(StreamPhase.STREAMING),
                        )
                    )
                }

                emit(StreamEvent.Completed(buildTelemetry(StreamPhase.DONE)))
            }
        } catch (e: IOException) {
            if (call.isCanceled()) {
                emit(StreamEvent.Cancelled(buildTelemetry(StreamPhase.CANCELLED)))
            } else {
                emit(
                    StreamEvent.Error(
                        message = e.message ?: "Network stream interrupted.",
                        telemetry = buildTelemetry(StreamPhase.ERROR),
                    )
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            call.cancel()
            emit(StreamEvent.Cancelled(buildTelemetry(StreamPhase.CANCELLED)))
            throw e
        } catch (e: Exception) {
            emit(
                StreamEvent.Error(
                    message = e.message ?: "Unexpected streaming error.",
                    telemetry = buildTelemetry(StreamPhase.ERROR),
                )
            )
        } finally {
            activeCall.compareAndSet(call, null)
        }
    }.flowOn(Dispatchers.IO)

    private fun buildRequestBody(
        history: List<ChatMessage>,
        sampling: SamplingConfig,
    ): JsonObject {
        val messages = buildJsonArray {
            for (msg in history) {
                if (msg.role == ChatRole.ASSISTANT && msg.content.isBlank() && msg.errorText != null) {
                    continue
                }
                add(
                    buildJsonObject {
                        put("role", if (msg.role == ChatRole.USER) "user" else "assistant")
                        if (msg.role == ChatRole.USER && !msg.attachedImageDataUrl.isNullOrBlank()) {
                            put(
                                "content",
                                buildJsonArray {
                                    add(
                                        buildJsonObject {
                                            put("type", "text")
                                            put("text", msg.content.ifBlank { "Describe this image." })
                                        }
                                    )
                                    add(
                                        buildJsonObject {
                                            put("type", "image_url")
                                            put(
                                                "image_url",
                                                buildJsonObject {
                                                    put("url", msg.attachedImageDataUrl)
                                                }
                                            )
                                        }
                                    )
                                }
                            )
                        } else {
                            put("content", msg.content)
                        }
                    }
                )
            }
        }

        return buildJsonObject {
            put("model", sampling.modelAlias.trim().ifBlank { SettingsStore.DEFAULT_MODEL_ALIAS })
            put("stream", true)
            put("messages", messages)
            put("temperature", sampling.temperature.toDouble())
            put("top_p", sampling.topP.toDouble())
            put("top_k", sampling.topK)
            put("max_tokens", sampling.maxTokens)
            put(
                "chat_template_kwargs",
                buildJsonObject {
                    put("reasoning_effort", sampling.reasoningEffort.wireValue)
                }
            )
        }
    }

    private fun parseSseChunk(rawJson: String): ParsedSseChunk? {
        return try {
            val root = json.parseToJsonElement(rawJson).jsonObject
            val completionTokens = root["usage"]
                ?.let { it as? JsonObject }
                ?.get("completion_tokens")
                ?.let { it as? JsonPrimitive }
                ?.intOrNull

            val choices = root["choices"] as? JsonArray
            val delta = choices
                ?.firstOrNull()
                ?.let { it as? JsonObject }
                ?.get("delta")
                ?.let { it as? JsonObject }

            val reasoning = (delta?.get("reasoning_content") ?: delta?.get("reasoning"))
                ?.let { it as? JsonPrimitive }
                ?.contentOrNull
                .orEmpty()

            val content = delta?.get("content")
                ?.let { it as? JsonPrimitive }
                ?.contentOrNull
                .orEmpty()

            ParsedSseChunk(
                reasoningDelta = reasoning,
                contentDelta = content,
                completionTokens = completionTokens,
            )
        } catch (_: Exception) {
            null
        }
    }

    private data class ParsedSseChunk(
        val reasoningDelta: String,
        val contentDelta: String,
        val completionTokens: Int?,
    )

    private data class ThinkSplit(
        val thinking: String,
        val content: String,
    )

    private class ThinkTagSplitter {
        private val openTag = "<think>"
        private val closeTag = "</think>"
        private var buffer = StringBuilder()
        var inThinkBlock: Boolean = false
            private set

        fun feed(input: String): ThinkSplit {
            buffer.append(input)
            val thinkingOut = StringBuilder()
            val contentOut = StringBuilder()

            while (buffer.isNotEmpty()) {
                val target = if (inThinkBlock) closeTag else openTag
                val idx = buffer.indexOf(target)
                if (idx >= 0) {
                    if (idx > 0) {
                        val segment = buffer.substring(0, idx)
                        if (inThinkBlock) thinkingOut.append(segment) else contentOut.append(segment)
                    }
                    buffer.delete(0, idx + target.length)
                    inThinkBlock = !inThinkBlock
                } else {
                    val holdLen = partialTagSuffixLength(buffer.toString(), target)
                    val safeLen = buffer.length - holdLen
                    if (safeLen > 0) {
                        val safe = buffer.substring(0, safeLen)
                        if (inThinkBlock) thinkingOut.append(safe) else contentOut.append(safe)
                        buffer.delete(0, safeLen)
                    }
                    break
                }
            }
            return ThinkSplit(thinkingOut.toString(), contentOut.toString())
        }

        fun flush(): ThinkSplit {
            if (buffer.isEmpty()) return ThinkSplit("", "")
            val leftover = buffer.toString()
            buffer.setLength(0)
            return if (inThinkBlock) ThinkSplit(leftover, "") else ThinkSplit("", leftover)
        }

        private fun partialTagSuffixLength(text: String, tag: String): Int {
            val maxCheck = minOf(text.length, tag.length - 1)
            for (len in maxCheck downTo 1) {
                if (text.endsWith(tag.substring(0, len))) return len
            }
            return 0
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
