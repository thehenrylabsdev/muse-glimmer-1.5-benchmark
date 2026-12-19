package dev.thehenrylabs.museglimmer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.thehenrylabs.museglimmer.data.BenchmarkMetric
import dev.thehenrylabs.museglimmer.data.BenchmarkSummary
import dev.thehenrylabs.museglimmer.ui.components.MultiSeriesBatchChart
import dev.thehenrylabs.museglimmer.ui.components.ReasoningComparisonBarRow
import dev.thehenrylabs.museglimmer.ui.components.TelemetryCard
import dev.thehenrylabs.museglimmer.ui.components.parseHexColor
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryColors
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryMonoStyle
import java.util.Locale

private val PromptLengths = listOf(512, 2048, 8192, 32768)

@Composable
fun BenchmarksScreen(summary: BenchmarkSummary) {
    var selectedPromptLen by rememberSaveable { mutableIntStateOf(512) }
    var selectedMetric by rememberSaveable { mutableStateOf(BenchmarkMetric.AGG_TPS) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(TelemetryColors.Background),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header & Hardware Banner
        item {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Benchmarks",
                        style = MaterialTheme.typography.headlineMedium.copy(color = TelemetryColors.TextPrimary),
                    )
                    StatusBadge(isPending = summary.isPending, dataStatus = summary.dataStatus)
                }
                Spacer(Modifier.height(10.dp))
                HardwareBanner(summary = summary)
            }
        }

        // 2x2 Peak KPI Grid
        item {
            val p = summary.peaks
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PeakKpiCard(
                        title = "PEAK AGGREGATE",
                        value = p.peakAggregateTps?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                        unit = "tok/s",
                        subtitle = p.peakAggregateLabel?.ifBlank { null } ?: "Multi-stream throughput",
                        accent = TelemetryColors.Cyan,
                        modifier = Modifier.weight(1f),
                    )
                    PeakKpiCard(
                        title = "SINGLE STREAM",
                        value = p.peakSingleStreamTps?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                        unit = "tok/s",
                        subtitle = p.peakSingleStreamLabel?.ifBlank { null } ?: "Batch 1 decode speed",
                        accent = TelemetryColors.Violet,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PeakKpiCard(
                        title = "LOWEST TTFT P50",
                        value = p.lowestTtftMs?.let { String.format(Locale.US, "%.0f", it) } ?: "—",
                        unit = "ms",
                        subtitle = p.lowestTtftLabel?.ifBlank { null } ?: "Median prefill latency",
                        accent = TelemetryColors.Emerald,
                        modifier = Modifier.weight(1f),
                    )
                    PeakKpiCard(
                        title = "DSH PASS RATE",
                        value = p.dshPassRate?.let {
                            val pct = if (it <= 1.0) it * 100.0 else it
                            String.format(Locale.US, "%.0f", pct)
                        } ?: "—",
                        unit = "%",
                        subtitle = if (summary.deepseekHarness.tasks.isNotEmpty()) {
                            "${summary.deepseekHarness.tasks.count { it.isPassed }}/${summary.deepseekHarness.tasks.size} tasks passed"
                        } else {
                            "DeepSeek Harness suite"
                        },
                        accent = TelemetryColors.Amber,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Pending notice card when data hasn't arrived yet
        if (summary.isPending) {
            item {
                TelemetryCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = TelemetryColors.Cyan.copy(alpha = 0.4f),
                    backgroundColor = TelemetryColors.Cyan.copy(alpha = 0.06f),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HourglassTop,
                            contentDescription = null,
                            tint = TelemetryColors.Cyan,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Awaiting live Colab data",
                                style = MaterialTheme.typography.titleSmall.copy(color = TelemetryColors.TextPrimary),
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Charts, matrix curves, and DeepSeek Harness results will populate once benchmark_summary.json is updated with Colab G4 runs.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TelemetryColors.TextSecondary),
                            )
                        }
                    }
                }
            }
        }

        // Batch Scaling Chart Card
        item {
            TelemetryCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Batch Scaling Matrix",
                            style = MaterialTheme.typography.titleMedium.copy(color = TelemetryColors.TextPrimary),
                        )
                        Text(
                            text = selectedMetric.unit,
                            style = TelemetryMonoStyle.copy(fontSize = 10.sp, color = TelemetryColors.Cyan),
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    // Prompt-length selector chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(PromptLengths) { len ->
                            val selected = selectedPromptLen == len
                            val label = if (len >= 1024) "${len / 1024}K" else "$len"
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) TelemetryColors.Cyan.copy(alpha = 0.18f) else TelemetryColors.SurfaceVariant)
                                    .border(
                                        1.dp,
                                        if (selected) TelemetryColors.Cyan else TelemetryColors.Outline,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .clickable { selectedPromptLen = len }
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    text = "$label tok",
                                    style = TelemetryMonoStyle.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) TelemetryColors.CyanBright else TelemetryColors.TextSecondary,
                                    ),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Metric toggle row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(TelemetryColors.Background)
                            .border(1.dp, TelemetryColors.OutlineSubtle, RoundedCornerShape(9.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (metric in BenchmarkMetric.entries) {
                            val selected = selectedMetric == metric
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selected) TelemetryColors.SurfaceElevated else Color.Transparent)
                                    .clickable { selectedMetric = metric }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = metric.label,
                                    style = TelemetryMonoStyle.copy(
                                        fontSize = 10.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) TelemetryColors.TextPrimary else TelemetryColors.TextMuted,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    MultiSeriesBatchChart(
                        runs = summary.runs,
                        promptTokensTarget = selectedPromptLen,
                        metric = selectedMetric,
                    )
                }
            }
        }

        // Reasoning Effort Comparison Bars
        item {
            val reasoningEntries = remember(summary.runs) {
                summary.runs.flatMapIndexed { idx, run ->
                    val fallback = listOf(
                        TelemetryColors.Cyan,
                        TelemetryColors.Violet,
                        TelemetryColors.Emerald,
                        TelemetryColors.Amber,
                    )[idx % 4]
                    val color = parseHexColor(run.color, fallback)
                    run.reasoningSweep.map { sweep ->
                        Triple(run.shortLabel, sweep, color)
                    }
                }
            }

            TelemetryCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Reasoning Effort Sweep",
                        style = MaterialTheme.typography.titleMedium.copy(color = TelemetryColors.TextPrimary),
                    )
                    if (reasoningEntries.isEmpty()) {
                        Text(
                            text = "Awaiting live Colab data for low / medium / high / xhigh reasoning sweeps.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TelemetryColors.TextMuted),
                        )
                    } else {
                        val maxTokens = reasoningEntries.maxOfOrNull { it.second.completionTokens ?: 0 }
                            ?.coerceAtLeast(1) ?: 1
                        for ((runLabel, sweep, color) in reasoningEntries) {
                            val tokens = sweep.completionTokens ?: 0
                            val fraction = tokens.toFloat() / maxTokens.toFloat()
                            val subtitle = buildList {
                                sweep.decodeTps?.let { add(String.format(Locale.US, "%.1f tok/s", it)) }
                                sweep.ttftMs?.let { add(String.format(Locale.US, "TTFT %.0f ms", it)) }
                                sweep.reasoningChars?.let { if (it > 0) add("$it think ch") }
                            }.joinToString(" • ")

                            ReasoningComparisonBarRow(
                                label = "$runLabel • ${sweep.effort.uppercase()}",
                                valueText = "$tokens tok",
                                fraction = fraction,
                                color = color,
                                subtitle = subtitle.ifBlank { null },
                            )
                        }
                    }
                }
            }
        }

        // DeepSeek Harness Summary
        item {
            val dsh = summary.deepseekHarness
            TelemetryCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "DeepSeek Harness Eval",
                            style = MaterialTheme.typography.titleMedium.copy(color = TelemetryColors.TextPrimary),
                        )
                        Text(
                            text = dsh.status.uppercase(),
                            style = TelemetryMonoStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (dsh.status.equals("pending", ignoreCase = true)) {
                                    TelemetryColors.Amber
                                } else {
                                    TelemetryColors.Emerald
                                },
                            ),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniStatChip(
                            label = "TUNNEL RTT",
                            value = dsh.tunnelRttMs?.let { String.format(Locale.US, "%.0f ms", it) } ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                        MiniStatChip(
                            label = "OVERHEAD",
                            value = dsh.overheadMs?.let { String.format(Locale.US, "%.0f ms", it) } ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (dsh.tasks.isEmpty()) {
                        Text(
                            text = "Awaiting live Colab data for agentic harness task evaluations.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TelemetryColors.TextMuted),
                        )
                    } else {
                        for (task in dsh.tasks) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TelemetryColors.Background)
                                    .border(1.dp, TelemetryColors.OutlineSubtle, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (task.isPassed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (task.isPassed) TelemetryColors.Emerald else TelemetryColors.Rose,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.name ?: task.id ?: "Task",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = TelemetryColors.TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = buildList {
                                        task.category?.let { add(it) }
                                        task.turns?.let { add("$it turns") }
                                        task.latencyMs?.let { add(String.format(Locale.US, "%.0fms", it)) }
                                    }.joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = TelemetryMonoStyle.copy(
                                                fontSize = 9.5.sp,
                                                color = TelemetryColors.TextMuted,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HardwareBanner(summary: BenchmarkSummary) {
    val hw = summary.hardware
    val vramGb = hw.vramMb?.let { String.format(Locale.US, "%.0f GB", it / 1024.0) } ?: "—"
    TelemetryCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = TelemetryColors.Outline,
        backgroundColor = TelemetryColors.Surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TelemetryColors.Violet.copy(alpha = 0.14f))
                    .border(1.dp, TelemetryColors.Violet.copy(alpha = 0.38f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Memory,
                    contentDescription = null,
                    tint = TelemetryColors.Violet,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = hw.gpuName.ifBlank { "Pending Colab G4" },
                    style = MaterialTheme.typography.titleSmall.copy(color = TelemetryColors.TextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                val details = buildList {
                    add("$vramGb VRAM")
                    hw.cudaVersion?.takeIf { it.isNotBlank() }?.let { add("CUDA $it") }
                    hw.llamaCppCommit?.takeIf { it.isNotBlank() }?.let { add("llama.cpp ${it.take(7)}") }
                }.joinToString(" • ")
                Text(
                    text = details,
                    style = TelemetryMonoStyle.copy(fontSize = 10.sp, color = TelemetryColors.TextSecondary),
                )
            }
        }
    }
}

@Composable
private fun PeakKpiCard(
    title: String,
    value: String,
    unit: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    TelemetryCard(
        modifier = modifier,
        borderColor = accent.copy(alpha = 0.32f),
        backgroundColor = TelemetryColors.Surface,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(color = TelemetryColors.TextMuted),
                maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    style = TelemetryMonoStyle.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    ),
                    maxLines = 1,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = unit,
                    style = TelemetryMonoStyle.copy(fontSize = 10.5.sp, color = TelemetryColors.TextSecondary),
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    color = TelemetryColors.TextMuted,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MiniStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(TelemetryColors.Background)
            .border(1.dp, TelemetryColors.OutlineSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = TelemetryMonoStyle.copy(fontSize = 9.sp, color = TelemetryColors.TextMuted),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = TelemetryMonoStyle.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = TelemetryColors.TextPrimary,
            ),
        )
    }
}

@Composable
private fun StatusBadge(isPending: Boolean, dataStatus: String) {
    val color = if (isPending) TelemetryColors.Amber else TelemetryColors.Emerald
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isPending) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color),
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Verified,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(12.dp),
            )
        }
        Spacer(Modifier.width(5.dp))
        Text(
            text = dataStatus.uppercase(),
            style = TelemetryMonoStyle.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = color,
            ),
        )
    }
}
