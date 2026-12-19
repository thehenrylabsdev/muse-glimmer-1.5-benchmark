package dev.thehenrylabs.museglimmer.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.thehenrylabs.museglimmer.data.AppSettings
import dev.thehenrylabs.museglimmer.data.AttachedImage
import dev.thehenrylabs.museglimmer.data.BenchmarkRepository
import dev.thehenrylabs.museglimmer.data.BenchmarkSummary
import dev.thehenrylabs.museglimmer.data.ChatMessage
import dev.thehenrylabs.museglimmer.data.ChatRole
import dev.thehenrylabs.museglimmer.data.EndpointTestState
import dev.thehenrylabs.museglimmer.data.OpenAiSseClient
import dev.thehenrylabs.museglimmer.data.ReasoningEffort
import dev.thehenrylabs.museglimmer.data.SamplingConfig
import dev.thehenrylabs.museglimmer.data.SettingsStore
import dev.thehenrylabs.museglimmer.data.StreamEvent
import dev.thehenrylabs.museglimmer.data.StreamPhase
import dev.thehenrylabs.museglimmer.data.TelemetrySnapshot
import dev.thehenrylabs.museglimmer.util.ImageUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class MuseGlimmerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BenchmarkRepository(application)
    private val settingsStore = SettingsStore(application)
    private val sseClient = OpenAiSseClient()

    private val _summary = MutableStateFlow(repository.loadSummary())
    val summary: StateFlow<BenchmarkSummary> = _summary.asStateFlow()

    private val _settings = MutableStateFlow(
        settingsStore.load(_summary.value.liveTunnelUrl.orEmpty())
    )
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _telemetry = MutableStateFlow(TelemetrySnapshot())
    val telemetry: StateFlow<TelemetrySnapshot> = _telemetry.asStateFlow()

    private val _attachedImage = MutableStateFlow<AttachedImage?>(null)
    val attachedImage: StateFlow<AttachedImage?> = _attachedImage.asStateFlow()

    private val _isEncodingImage = MutableStateFlow(false)
    val isEncodingImage: StateFlow<Boolean> = _isEncodingImage.asStateFlow()

    private val _endpointTestState = MutableStateFlow<EndpointTestState>(EndpointTestState.Idle)
    val endpointTestState: StateFlow<EndpointTestState> = _endpointTestState.asStateFlow()

    private val _isStreaming = MutableStateFlow(false)
    val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

    private var streamJob: Job? = null

    fun setReasoningEffort(effort: ReasoningEffort) {
        settingsStore.saveReasoningEffort(effort)
        _settings.update { it.copy(sampling = it.sampling.copy(reasoningEffort = effort)) }
    }

    fun updateSampling(config: SamplingConfig) {
        settingsStore.saveSampling(config)
        _settings.update { it.copy(sampling = config) }
    }

    fun saveTunnelUrl(url: String) {
        val clean = SettingsStore.normalizeBaseUrl(url)
        settingsStore.saveTunnelUrl(clean)
        _settings.update { it.copy(tunnelUrl = clean) }
        _endpointTestState.value = EndpointTestState.Idle
    }

    fun resetTunnelUrl() {
        val seed = settingsStore.resetTunnelUrl(_summary.value.liveTunnelUrl.orEmpty())
        _settings.update { it.copy(tunnelUrl = seed, seededTunnelUrl = seed) }
        _endpointTestState.value = EndpointTestState.Idle
    }

    fun testEndpoint(overrideUrl: String? = null) {
        val url = overrideUrl ?: _settings.value.tunnelUrl
        viewModelScope.launch {
            _endpointTestState.value = EndpointTestState.Testing
            _endpointTestState.value = sseClient.testEndpoint(url)
        }
    }

    fun attachImage(uri: Uri) {
        viewModelScope.launch {
            _isEncodingImage.value = true
            val encoded = ImageUtils.encodeUriToBase64Image(getApplication(), uri)
            if (encoded != null) {
                _attachedImage.value = encoded
            }
            _isEncodingImage.value = false
        }
    }

    fun clearAttachedImage() {
        _attachedImage.value = null
    }

    fun clearConversation() {
        stopStreaming()
        _messages.value = emptyList()
        _telemetry.value = TelemetrySnapshot()
    }

    fun sendMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        val image = _attachedImage.value
        if (prompt.isEmpty() && image == null) return
        if (_isStreaming.value) return

        val currentSettings = _settings.value
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = ChatRole.USER,
            content = prompt.ifBlank { "Describe this image." },
            attachedImageDataUrl = image?.dataUrl,
        )
        val assistantId = UUID.randomUUID().toString()
        val assistantPlaceholder = ChatMessage(
            id = assistantId,
            role = ChatRole.ASSISTANT,
            content = "",
            thinking = "",
            reasoningEffort = currentSettings.sampling.reasoningEffort,
            isStreaming = true,
        )

        val requestHistory = _messages.value + userMsg
        _messages.value = requestHistory + assistantPlaceholder
        _attachedImage.value = null
        _isStreaming.value = true
        _telemetry.value = TelemetrySnapshot(phase = StreamPhase.CONNECTING)

        streamJob = viewModelScope.launch {
            sseClient.streamChat(
                rawBaseUrl = currentSettings.tunnelUrl,
                history = requestHistory,
                sampling = currentSettings.sampling,
            ).collect { event ->
                when (event) {
                    is StreamEvent.Connected -> {
                        _telemetry.update { it.copy(phase = StreamPhase.CONNECTING) }
                    }
                    is StreamEvent.Delta -> {
                        _telemetry.value = event.telemetry
                        _messages.update { list ->
                            list.map { msg ->
                                if (msg.id == assistantId) {
                                    msg.copy(
                                        content = msg.content + event.contentDelta,
                                        thinking = msg.thinking + event.thinkingDelta,
                                        ttftMs = event.telemetry.ttftMs,
                                        decodeTps = event.telemetry.decodeTps,
                                        tokens = event.telemetry.tokens,
                                        isStreaming = true,
                                    )
                                } else msg
                            }
                        }
                    }
                    is StreamEvent.Completed -> {
                        _telemetry.value = event.telemetry
                        _messages.update { list ->
                            list.map { msg ->
                                if (msg.id == assistantId) {
                                    msg.copy(
                                        ttftMs = event.telemetry.ttftMs,
                                        decodeTps = event.telemetry.decodeTps,
                                        tokens = event.telemetry.tokens,
                                        isStreaming = false,
                                    )
                                } else msg
                            }
                        }
                        _isStreaming.value = false
                    }
                    is StreamEvent.Cancelled -> {
                        _telemetry.value = event.telemetry
                        _messages.update { list ->
                            list.map { msg ->
                                if (msg.id == assistantId) {
                                    msg.copy(
                                        ttftMs = event.telemetry.ttftMs,
                                        decodeTps = event.telemetry.decodeTps,
                                        tokens = event.telemetry.tokens,
                                        isStreaming = false,
                                        errorText = if (msg.content.isBlank() && msg.thinking.isBlank()) "Generation stopped." else null,
                                    )
                                } else msg
                            }
                        }
                        _isStreaming.value = false
                    }
                    is StreamEvent.Error -> {
                        _telemetry.value = event.telemetry
                        _messages.update { list ->
                            list.map { msg ->
                                if (msg.id == assistantId) {
                                    msg.copy(
                                        ttftMs = event.telemetry.ttftMs,
                                        decodeTps = event.telemetry.decodeTps,
                                        tokens = event.telemetry.tokens,
                                        isStreaming = false,
                                        errorText = event.message,
                                    )
                                } else msg
                            }
                        }
                        _isStreaming.value = false
                    }
                }
            }
            _isStreaming.value = false
        }
    }

    fun stopStreaming() {
        sseClient.cancelActiveStream()
        streamJob?.cancel()
        streamJob = null
        _isStreaming.value = false
    }

    override fun onCleared() {
        super.onCleared()
        sseClient.cancelActiveStream()
    }
}
