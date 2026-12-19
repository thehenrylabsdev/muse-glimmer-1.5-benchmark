package dev.thehenrylabs.museglimmer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.thehenrylabs.museglimmer.data.BenchmarkMetric
import dev.thehenrylabs.museglimmer.data.BenchmarkRun
import dev.thehenrylabs.museglimmer.data.MatrixPoint
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryColors
import dev.thehenrylabs.museglimmer.ui.theme.TelemetryMonoStyle
import java.util.Locale
import kotlin.math.ceil

private val DefaultSeriesPalette = listOf(
    TelemetryColors.Cyan,
    TelemetryColors.Violet,
    TelemetryColors.Emerald,
    TelemetryColors.Amber,
    TelemetryColors.Rose,
)

private val BatchAxisTicks = listOf(1, 2, 4, 8, 16, 32)

data class ChartSeries(
    val label: String,
    val color: Color,
    val points: List<Pair<Int, Double>>, // batchSize -> metric value
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiSeriesBatchChart(
    runs: List<BenchmarkRun>,
    promptTokensTarget: Int,
    metric: BenchmarkMetric,
    modifier: Modifier = Modifier,
) {
    val seriesList = remember(runs, promptTokensTarget, metric) {
        runs.mapIndexedNotNull { idx, run ->
            val filtered = run.matrix
                .filter { it.promptTokensTarget == promptTokensTarget && isPointValid(it) }
                .sortedBy { it.batchSize }
                .mapNotNull { pt ->
                    val v = extractMetricValue(pt, metric) ?: return@mapNotNull null
                    pt.batchSize to v
                }
            if (filtered.isEmpty()) {
                null
            } else {
                ChartSeries(
                    label = run.shortLabel,
                    color = parseHexColor(run.color, DefaultSeriesPalette[idx % DefaultSeriesPalette.size]),
                    points = filtered,
                )
            }
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val axisLabelStyle = remember {
        TelemetryMonoStyle.copy(
            fontSize = 9.5.sp,
            color = TelemetryColors.TextMuted,
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (seriesList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(TelemetryColors.Background)
                    .border(1.dp, TelemetryColors.OutlineSubtle, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No ${promptTokensTarget}-token data points recorded yet",
                    style = TelemetryMonoStyle.copy(fontSize = 11.5.sp, color = TelemetryColors.TextMuted),
                )
            }
            return@Column
        }

        val maxValRaw = seriesList.flatMap { it.points }.maxOfOrNull { it.second } ?: 1.0
        val yMax = computeNiceCeiling(maxValRaw)
        val batchLabels = remember(seriesList) {
            val discovered = seriesList.flatMap { it.points }.map { it.first }.distinct().sorted()
            if (discovered.all { it in BatchAxisTicks }) BatchAxisTicks else discovered
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(TelemetryColors.Background)
                .padding(start = 4.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
        ) {
            val leftPad = 48.dp.toPx()
            val rightPad = 14.dp.toPx()
            val topPad = 10.dp.toPx()
            val bottomPad = 28.dp.toPx()

            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            val ySteps = 4
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            for (i in 0..ySteps) {
                val frac = i.toFloat() / ySteps.toFloat()
                val y = topPad + plotH * (1f - frac)
                drawLine(
                    color = if (i == 0) TelemetryColors.Outline else TelemetryColors.OutlineSubtle,
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + plotW, y),
                    strokeWidth = if (i == 0) 1.5f else 1f,
                    pathEffect = if (i == 0) null else dash,
                )

                val tickVal = yMax * frac
                val labelText = formatAxisTick(tickVal)
                val measured = textMeasurer.measure(labelText, axisLabelStyle)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (leftPad - measured.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                        y = y - measured.size.height / 2f,
                    ),
                )
            }

            fun xForBatch(batch: Int): Float {
                val idx = batchLabels.indexOf(batch)
                return if (batchLabels.size <= 1) {
                    leftPad + plotW / 2f
                } else if (idx >= 0) {
                    leftPad + (idx.toFloat() / (batchLabels.size - 1).toFloat()) * plotW
                } else {
                    val minB = batchLabels.first().toFloat()
                    val maxB = batchLabels.last().toFloat()
                    leftPad + ((batch - minB) / (maxB - minB).coerceAtLeast(1f)) * plotW
                }
            }

            fun yForValue(v: Double): Float {
                val frac = (v / yMax).coerceIn(0.0, 1.0).toFloat()
                return topPad + plotH * (1f - frac)
            }

            // X-axis batch ticks
            for (batch in batchLabels) {
                val x = xForBatch(batch)
                drawLine(
                    color = TelemetryColors.OutlineSubtle,
                    start = Offset(x, topPad + plotH),
                    end = Offset(x, topPad + plotH + 4.dp.toPx()),
                    strokeWidth = 1f,
                )
                val lbl = "B$batch"
                val measured = textMeasurer.measure(lbl, axisLabelStyle)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = x - measured.size.width / 2f,
                        y = topPad + plotH + 7.dp.toPx(),
                    ),
                )
            }

            // Series lines and points
            for (series in seriesList) {
                val coords = series.points.map { (b, v) -> Offset(xForBatch(b), yForValue(v)) }
                if (coords.size >= 2) {
                    val path = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) {
                            lineTo(coords[i].x, coords[i].y)
                        }
                    }
                    drawPath(
                        path = path,
                        color = series.color,
                        style = Stroke(
                            width = 2.6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
                for (pt in coords) {
                    drawCircle(
                        color = TelemetryColors.Background,
                        radius = 5.dp.toPx(),
                        center = pt,
                    )
                    drawCircle(
                        color = series.color,
                        radius = 3.6.dp.toPx(),
                        center = pt,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Legend
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (series in seriesList) {
                val lastVal = series.points.lastOrNull()?.second
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(series.color),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (lastVal != null) {
                            "${series.label} (${formatAxisTick(lastVal)})"
                        } else {
                            series.label
                        },
                        style = TelemetryMonoStyle.copy(
                            fontSize = 10.5.sp,
                            color = TelemetryColors.TextSecondary,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
fun ReasoningComparisonBarRow(
    label: String,
    valueText: String,
    fraction: Float,
    color: Color,
    subtitle: String? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = TelemetryMonoStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TelemetryColors.TextPrimary,
                ),
            )
            Text(
                text = valueText,
                style = TelemetryMonoStyle.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = color,
                ),
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(TelemetryColors.Background),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(color),
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = TelemetryMonoStyle.copy(
                    fontSize = 9.5.sp,
                    color = TelemetryColors.TextMuted,
                ),
            )
        }
    }
}

private fun isPointValid(point: MatrixPoint): Boolean {
    val st = point.status?.lowercase()
    return st == null || st == "ok" || st == "success" || st == "completed"
}

private fun extractMetricValue(point: MatrixPoint, metric: BenchmarkMetric): Double? {
    return when (metric) {
        BenchmarkMetric.AGG_TPS -> point.aggregateSystemTps?.takeIf { it > 0.0 }
        BenchmarkMetric.USER_TPS -> point.perUserDecodeTpsAvg?.takeIf { it > 0.0 }
        BenchmarkMetric.TTFT_MS -> point.ttftP50Ms?.takeIf { it > 0.0 }
    }
}

private fun computeNiceCeiling(value: Double): Double {
    if (value <= 0.0) return 100.0
    val padded = value * 1.12
    val magnitude = when {
        padded < 10 -> 1.0
        padded < 50 -> 10.0
        padded < 200 -> 25.0
        padded < 1000 -> 100.0
        padded < 5000 -> 500.0
        else -> 1000.0
    }
    return ceil(padded / magnitude) * magnitude
}

private fun formatAxisTick(value: Double): String {
    return when {
        value >= 1000.0 -> String.format(Locale.US, "%.1fk", value / 1000.0)
        value >= 100.0 -> String.format(Locale.US, "%.0f", value)
        value >= 10.0 -> String.format(Locale.US, "%.0f", value)
        else -> String.format(Locale.US, "%.1f", value)
    }
}
