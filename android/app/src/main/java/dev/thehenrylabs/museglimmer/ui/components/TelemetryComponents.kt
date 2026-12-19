package dev.thehenrylabs.museglimmer.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.thehenrylabs.museglimmer.data.StreamPhase
import dev.thehenrylabs.museglimmer.data.TelemetrySnapshot
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryColors
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryMonoStyle
import java.net.URI
import java.util.Locale

@Composable
fun LiveTelemetryHud(
    telemetry: TelemetrySnapshot,
    endpointUrl: String,
    modifier: Modifier = Modifier,
) {
    val host = extractHost(endpointUrl)
    val (dotColor, statusText, pulsing) = when (telemetry.phase) {
        StreamPhase.IDLE -> Triple(
            if (host != "UNCONFIGURED") TelemetryColors.Emerald else TelemetryColors.Amber,
            if (host != "UNCONFIGURED") "READY" else "NO URL",
            false,
        )
        StreamPhase.CONNECTING -> Triple(TelemetryColors.Amber, "PREFILL", true)
        StreamPhase.THINKING -> Triple(TelemetryColors.Violet, "THINK", true)
        StreamPhase.STREAMING -> Triple(TelemetryColors.Cyan, "LIVE", true)
        StreamPhase.DONE -> Triple(TelemetryColors.Emerald, "DONE", false)
        StreamPhase.CANCELLED -> Triple(TelemetryColors.Amber, "STOPPED", false)
        StreamPhase.ERROR -> Triple(TelemetryColors.Rose, "ERROR", false)
    }

    val pulseAlpha = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "hud_pulse")
        val anim by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(650, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "hud_pulse_alpha",
        )
        anim
    } else {
        1f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TelemetryColors.Surface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = statusText,
                    style = TelemetryMonoStyle.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = dotColor,
                        letterSpacing = 0.8.sp,
                    ),
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(TelemetryColors.SurfaceVariant)
                    .border(1.dp, TelemetryColors.Outline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = host,
                    style = TelemetryMonoStyle.copy(
                        fontSize = 10.sp,
                        color = TelemetryColors.TextSecondary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HudMetricPill(
                label = "TTFT",
                value = telemetry.ttftMs?.let { String.format(Locale.US, "%.0f", it) } ?: "—",
                unit = "ms",
                accent = TelemetryColors.Cyan,
                modifier = Modifier.weight(1f),
            )
            HudMetricPill(
                label = "DECODE",
                value = telemetry.decodeTps?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                unit = "tok/s",
                accent = TelemetryColors.Violet,
                modifier = Modifier.weight(1f),
            )
            HudMetricPill(
                label = if (telemetry.isExactUsage) "TOKENS" else "EST TOK",
                value = if (telemetry.tokens > 0) telemetry.tokens.toString() else "—",
                unit = "tok",
                accent = TelemetryColors.Emerald,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HudMetricPill(
    label: String,
    value: String,
    unit: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(TelemetryColors.SurfaceVariant)
            .border(1.dp, TelemetryColors.OutlineSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = TelemetryColors.TextMuted,
                fontSize = 9.sp,
            ),
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = TelemetryMonoStyle.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = unit,
                style = TelemetryMonoStyle.copy(
                    fontSize = 9.5.sp,
                    color = TelemetryColors.TextMuted,
                ),
                modifier = Modifier.padding(bottom = 1.dp),
                maxLines = 1,
            )
        }
    }
}

@Composable
fun TelemetryCard(
    modifier: Modifier = Modifier,
    borderColor: Color = TelemetryColors.Outline,
    backgroundColor: Color = TelemetryColors.Surface,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(backgroundColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp)),
    ) {
        content()
    }
}

fun extractHost(url: String): String {
    val trimmed = url.trim()
    if (trimmed.isBlank()) return "UNCONFIGURED"
    return try {
        val uri = URI(trimmed)
        val host = uri.host ?: return trimmed.take(26)
        if (uri.port > 0) "$host:${uri.port}" else host
    } catch (_: Exception) {
        trimmed.removePrefix("https://").removePrefix("http://").substringBefore("/").take(26)
    }
}

fun parseHexColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}
