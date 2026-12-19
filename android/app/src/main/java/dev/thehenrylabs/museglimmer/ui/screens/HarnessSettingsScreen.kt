package dev.thehenrylabs.museglimmer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.thehenrylabs.museglimmer.data.AppSettings
import dev.thehenrylabs.museglimmer.data.EndpointTestState
import dev.thehenrylabs.museglimmer.data.SamplingConfig
import dev.thehenrylabs.museglimmer.data.SettingsStore
import dev.thehenrylabs.museglimmer.ui.components.TelemetryCard
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryColors
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryMonoStyle
import java.util.Locale
import kotlin.math.roundToInt

private const val CLOUDFLARED_RECONNECT_CMD =
    "cloudflared tunnel --url http://127.0.0.1:8080 --no-autoupdate"

@Composable
fun HarnessSettingsScreen(
    settings: AppSettings,
    endpointTestState: EndpointTestState,
    onSaveTunnelUrl: (String) -> Unit,
    onResetTunnelUrl: () -> Unit,
    onUpdateSampling: (SamplingConfig) -> Unit,
    onTestEndpoint: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current

    var urlInput by rememberSaveable { mutableStateOf(settings.tunnelUrl) }
    var modelAlias by rememberSaveable { mutableStateOf(settings.sampling.modelAlias) }
    var temperature by rememberSaveable { mutableFloatStateOf(settings.sampling.temperature) }
    var topP by rememberSaveable { mutableFloatStateOf(settings.sampling.topP) }
    var topK by rememberSaveable { mutableIntStateOf(settings.sampling.topK) }
    var maxTokens by rememberSaveable { mutableIntStateOf(settings.sampling.maxTokens) }
    var copiedHint by remember { mutableStateOf(false) }
    var savedBanner by remember { mutableStateOf(false) }

    LaunchedEffect(settings.tunnelUrl) {
        urlInput = settings.tunnelUrl
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TelemetryColors.Background),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Harness & Endpoint",
                    style = MaterialTheme.typography.headlineMedium.copy(color = TelemetryColors.TextPrimary),
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Cloudflare tunnel routing, sampling parameters, and diagnostics.",
                    style = MaterialTheme.typography.bodySmall.copy(color = TelemetryColors.TextSecondary),
                )
            }
        }

        // Cloudflare Tunnel Base URL card
        item {
            TelemetryCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.CloudSync,
                            contentDescription = null,
                            tint = TelemetryColors.Cyan,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Tunnel Base URL",
                            style = MaterialTheme.typography.titleMedium.copy(color = TelemetryColors.TextPrimary),
                        )
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = {
                            urlInput = it
                            savedBanner = false
                        },
                        label = {
                            Text(
                                text = "https://xxxx.trycloudflare.com",
                                style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = TelemetryMonoStyle.copy(fontSize = 12.5.sp, color = TelemetryColors.TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TelemetryColors.Cyan,
                            unfocusedBorderColor = TelemetryColors.Outline,
                            focusedContainerColor = TelemetryColors.Background,
                            unfocusedContainerColor = TelemetryColors.Background,
                            cursorColor = TelemetryColors.Cyan,
                            focusedLabelColor = TelemetryColors.Cyan,
                            unfocusedLabelColor = TelemetryColors.TextMuted,
                        ),
                    )

                    Text(
                        text = "Tip: Ephemeral trycloudflare.com URLs rotate whenever a Colab runtime restarts. Paste the fresh URL here without trailing /v1.",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = TelemetryColors.TextMuted,
                            lineHeight = 16.sp,
                        ),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                onSaveTunnelUrl(urlInput)
                                savedBanner = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TelemetryColors.Cyan,
                                contentColor = Color(0xFF001F26),
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save URL")
                        }
                        OutlinedButton(
                            onClick = {
                                onResetTunnelUrl()
                                savedBanner = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = TelemetryColors.TextSecondary,
                            ),
                        ) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Reset")
                        }
                    }

                    if (savedBanner) {
                        Text(
                            text = "Endpoint saved to device preferences.",
                            style = TelemetryMonoStyle.copy(fontSize = 10.5.sp, color = TelemetryColors.Emerald),
                        )
                    }

                    if (settings.seededTunnelUrl.isNotBlank()) {
                        Text(
                            text = "Bundled default: ${settings.seededTunnelUrl}",
                            style = TelemetryMonoStyle.copy(fontSize = 10.sp, color = TelemetryColors.TextMuted),
                        )
                    }
                }
            }
        }

        // Test Endpoint (/v1/models)
        item {
            TelemetryCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onTestEndpoint(urlInput) },
                        enabled = endpointTestState !is EndpointTestState.Testing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TelemetryColors.Violet,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (endpointTestState is EndpointTestState.Testing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Probing /v1/models...")
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Test Endpoint (/v1/models)")
                        }
                    }

                    when (endpointTestState) {
                        is EndpointTestState.Idle -> {
                            Text(
                                text = "Runs a live HTTP GET /v1/models probe and measures round-trip latency.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TelemetryColors.TextMuted),
                            )
                        }
                        is EndpointTestState.Testing -> Unit
                        is EndpointTestState.Success -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TelemetryColors.Emerald.copy(alpha = 0.09f))
                                    .border(1.dp, TelemetryColors.Emerald.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = TelemetryColors.Emerald,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "HTTP ${endpointTestState.httpStatus} • RTT ${endpointTestState.rttMs} ms",
                                        style = TelemetryMonoStyle.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TelemetryColors.Emerald,
                                        ),
                                    )
                                }
                                Text(
                                    text = if (endpointTestState.modelIds.isEmpty()) {
                                        "Connected (no model IDs listed in response)."
                                    } else {
                                        "Models: ${endpointTestState.modelIds.joinToString(", ")}"
                                    },
                                    style = TelemetryMonoStyle.copy(
                                        fontSize = 10.5.sp,
                                        color = TelemetryColors.TextPrimary,
                                    ),
                                )
                            }
                        }
                        is EndpointTestState.Failure -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TelemetryColors.Rose.copy(alpha = 0.09f))
                                    .border(1.dp, TelemetryColors.Rose.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = TelemetryColors.Rose,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    val rttText = endpointTestState.rttMs?.let { " • ${it} ms" }.orEmpty()
                                    val codeText = endpointTestState.httpStatus?.let { "HTTP $it" } ?: "UNREACHABLE"
                                    Text(
                                        text = "$codeText$rttText",
                                        style = TelemetryMonoStyle.copy(
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TelemetryColors.Rose,
                                        ),
                                    )
                                }
                                Text(
                                    text = endpointTestState.message,
                                    style = TelemetryMonoStyle.copy(
                                        fontSize = 10.5.sp,
                                        color = Color(0xFFFDA4AF),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Model alias & Sampling sliders
        item {
            TelemetryCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Sampling Parameters",
                        style = MaterialTheme.typography.titleMedium.copy(color = TelemetryColors.TextPrimary),
                    )

                    OutlinedTextField(
                        value = modelAlias,
                        onValueChange = {
                            modelAlias = it
                            onUpdateSampling(
                                SamplingConfig(
                                    modelAlias = it,
                                    temperature = temperature,
                                    topP = topP,
                                    topK = topK,
                                    maxTokens = maxTokens,
                                    reasoningEffort = settings.sampling.reasoningEffort,
                                )
                            )
                        },
                        label = { Text("Model Alias") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        textStyle = TelemetryMonoStyle.copy(fontSize = 12.5.sp, color = TelemetryColors.TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TelemetryColors.Cyan,
                            unfocusedBorderColor = TelemetryColors.Outline,
                            focusedContainerColor = TelemetryColors.Background,
                            unfocusedContainerColor = TelemetryColors.Background,
                            focusedLabelColor = TelemetryColors.Cyan,
                            unfocusedLabelColor = TelemetryColors.TextMuted,
                        ),
                    )

                    SamplingSliderRow(
                        label = "temperature",
                        valueLabel = String.format(Locale.US, "%.2f", temperature),
                        value = temperature,
                        range = 0f..2f,
                        accent = TelemetryColors.Cyan,
                        onValueChange = { temperature = (it * 20f).roundToInt() / 20f },
                        onValueChangeFinished = {
                            onUpdateSampling(
                                settings.sampling.copy(
                                    modelAlias = modelAlias,
                                    temperature = temperature,
                                    topP = topP,
                                    topK = topK,
                                    maxTokens = maxTokens,
                                )
                            )
                        },
                    )

                    SamplingSliderRow(
                        label = "top_p",
                        valueLabel = String.format(Locale.US, "%.2f", topP),
                        value = topP,
                        range = 0.05f..1f,
                        accent = TelemetryColors.Violet,
                        onValueChange = { topP = (it * 20f).roundToInt() / 20f },
                        onValueChangeFinished = {
                            onUpdateSampling(
                                settings.sampling.copy(
                                    modelAlias = modelAlias,
                                    temperature = temperature,
                                    topP = topP,
                                    topK = topK,
                                    maxTokens = maxTokens,
                                )
                            )
                        },
                    )

                    SamplingSliderRow(
                        label = "top_k",
                        valueLabel = topK.toString(),
                        value = topK.toFloat(),
                        range = 1f..128f,
                        accent = TelemetryColors.Emerald,
                        onValueChange = { topK = it.roundToInt().coerceIn(1, 128) },
                        onValueChangeFinished = {
                            onUpdateSampling(
                                settings.sampling.copy(
                                    modelAlias = modelAlias,
                                    temperature = temperature,
                                    topP = topP,
                                    topK = topK,
                                    maxTokens = maxTokens,
                                )
                            )
                        },
                    )

                    SamplingSliderRow(
                        label = "max_tokens",
                        valueLabel = maxTokens.toString(),
                        value = maxTokens.toFloat(),
                        range = 128f..4096f,
                        accent = TelemetryColors.Amber,
                        onValueChange = { maxTokens = (it / 64f).roundToInt().coerceIn(2, 64) * 64 },
                        onValueChangeFinished = {
                            onUpdateSampling(
                                settings.sampling.copy(
                                    modelAlias = modelAlias,
                                    temperature = temperature,
                                    topP = topP,
                                    topK = topK,
                                    maxTokens = maxTokens,
                                )
                            )
                        },
                    )

                    OutlinedButton(
                        onClick = {
                            modelAlias = SettingsStore.DEFAULT_MODEL_ALIAS
                            temperature = SettingsStore.DEFAULT_TEMPERATURE
                            topP = SettingsStore.DEFAULT_TOP_P
                            topK = SettingsStore.DEFAULT_TOP_K
                            maxTokens = SettingsStore.DEFAULT_MAX_TOKENS
                            onUpdateSampling(
                                SamplingConfig(
                                    modelAlias = modelAlias,
                                    temperature = temperature,
                                    topP = topP,
                                    topK = topK,
                                    maxTokens = maxTokens,
                                    reasoningEffort = settings.sampling.reasoningEffort,
                                )
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TelemetryColors.TextSecondary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Restore Recommended Defaults (1.0 / 0.95 / 64 / 1024)")
                    }
                }
            }
        }

        // Quick Reconnect card
        item {
            TelemetryCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = TelemetryColors.Outline,
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Terminal,
                                contentDescription = null,
                                tint = TelemetryColors.Emerald,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Quick Reconnect (Colab)",
                                style = MaterialTheme.typography.titleSmall.copy(color = TelemetryColors.TextPrimary),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(TelemetryColors.SurfaceVariant)
                                .clickable {
                                    clipboard.setText(AnnotatedString(CLOUDFLARED_RECONNECT_CMD))
                                    copiedHint = true
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy command",
                                tint = TelemetryColors.Cyan,
                                modifier = Modifier.size(13.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (copiedHint) "COPIED" else "COPY",
                                style = TelemetryMonoStyle.copy(fontSize = 10.sp, color = TelemetryColors.Cyan),
                            )
                        }
                    }

                    Text(
                        text = "Run inside your Colab GPU runtime to expose the local llama-server / vLLM endpoint over HTTPS:",
                        style = MaterialTheme.typography.bodySmall.copy(color = TelemetryColors.TextMuted),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(TelemetryColors.Background)
                            .border(1.dp, TelemetryColors.OutlineSubtle, RoundedCornerShape(8.dp))
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = CLOUDFLARED_RECONNECT_CMD,
                            style = TelemetryMonoStyle.copy(
                                fontSize = 11.5.sp,
                                color = Color(0xFFA7F3D0),
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SamplingSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = TelemetryMonoStyle.copy(fontSize = 11.5.sp, color = TelemetryColors.TextSecondary),
            )
            Text(
                text = valueLabel,
                style = TelemetryMonoStyle.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                ),
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = TelemetryColors.Background,
            ),
        )
    }
}
