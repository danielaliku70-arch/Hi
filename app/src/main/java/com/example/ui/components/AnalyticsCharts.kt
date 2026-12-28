package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BreakdownItem
import com.example.data.TrendPoint
import com.example.data.UiState
import com.example.ui.theme.*

data class ChartSlice(
    val label: String,
    val count: Int,
    val percent: Int,
    val color: Color
)

@Composable
fun DonutChartCard(
    title: String,
    centerValue: String,
    centerLabel: String,
    slices: List<ChartSlice>,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    emptyMessage: String = "No data recorded in this window."
) {
    val total = remember(slices) { slices.sumOf { it.count } }
    var animateIn by remember { mutableStateOf(false) }
    LaunchedEffect(slices) { animateIn = true }
    val sweepScale by animateFloatAsState(
        targetValue = if (animateIn) 1f else 0f,
        animationSpec = tween(durationMillis = 550),
        label = "donutSweep"
    )

    HubCard(modifier = modifier) {
        SectionHeader(title = title, subtitle = subtitle)
        if (total <= 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(emptyMessage, style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier.size(124.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                        val strokePx = 15.dp.toPx()
                        val diameter = size.minDimension - strokePx
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                        val arcSize = Size(diameter, diameter)

                        drawArc(
                            color = HubBorder.copy(alpha = 0.55f),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                        )

                        var startAngle = -90f
                        slices.filter { it.count > 0 }.forEach { slice ->
                            val rawSweep = (slice.count.toFloat() / total.toFloat()) * 360f * sweepScale
                            val drawSweep = (rawSweep - 3f).coerceAtLeast(1.5f)
                            drawArc(
                                color = slice.color,
                                startAngle = startAngle,
                                sweepAngle = drawSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                            startAngle += rawSweep
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = centerValue,
                            style = MaterialTheme.typography.titleLarge,
                            color = HubTextWhite,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = centerLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = HubTextMuted
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    slices.forEach { slice ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(slice.color)
                                )
                                Text(
                                    text = slice.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HubTextSlate,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${slice.count} (${slice.percent}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = HubTextWhite,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrendLineChart(
    points: List<TrendPoint>,
    modifier: Modifier = Modifier,
    lineColor: Color = HubPrimary,
    emptyMessage: String = "No events in this time window."
) {
    val maxCount = remember(points) { (points.maxOfOrNull { it.count } ?: 0) }
    var animateIn by remember { mutableStateOf(false) }
    LaunchedEffect(points) { animateIn = true }
    val progress by animateFloatAsState(
        targetValue = if (animateIn) 1f else 0f,
        animationSpec = tween(durationMillis = 550),
        label = "trendProgress"
    )

    if (points.isEmpty() || maxCount <= 0) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(120.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(emptyMessage, style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
        }
        return
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val hPadding = 12.dp.toPx()
            val vPadding = 14.dp.toPx()
            val usableW = (size.width - hPadding * 2).coerceAtLeast(1f)
            val usableH = (size.height - vPadding * 2).coerceAtLeast(1f)
            val stepX = if (points.size > 1) usableW / (points.size - 1) else 0f
            val denom = maxCount.coerceAtLeast(1).toFloat()

            for (i in 0..2) {
                val y = vPadding + usableH * (i / 2f)
                drawLine(
                    color = HubBorder.copy(alpha = 0.5f),
                    start = Offset(hPadding, y),
                    end = Offset(size.width - hPadding, y),
                    strokeWidth = 1f
                )
            }

            val coords = points.mapIndexed { idx, pt ->
                val x = hPadding + idx * stepX
                val normalized = (pt.count.toFloat() / denom) * progress
                val y = vPadding + usableH * (1f - normalized)
                Offset(x, y)
            }

            val linePath = Path().apply {
                coords.forEachIndexed { idx, pt ->
                    if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, vPadding + usableH)
                lineTo(coords.first().x, vPadding + usableH)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.32f), Color.Transparent),
                    startY = vPadding,
                    endY = vPadding + usableH
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            coords.forEach { pt ->
                drawCircle(color = HubCard, radius = 5.dp.toPx(), center = pt)
                drawCircle(color = lineColor, radius = 3.dp.toPx(), center = pt)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            points.forEach { pt ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text(
                        text = pt.count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = HubTextWhite,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = HubTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun HorizontalDistributionList(
    items: List<BreakdownItem>,
    modifier: Modifier = Modifier,
    barColor: Color = HubCyan,
    emptyMessage: String = "No breakdown data yet."
) {
    if (items.isEmpty() || items.all { it.count == 0 }) {
        Text(
            text = emptyMessage,
            style = MaterialTheme.typography.bodySmall,
            color = HubTextMuted,
            modifier = modifier.padding(vertical = 6.dp)
        )
        return
    }
    var animateIn by remember { mutableStateOf(false) }
    LaunchedEffect(items) { animateIn = true }
    val scale by animateFloatAsState(
        targetValue = if (animateIn) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "distProgress"
    )
    val maxCount = (items.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { item ->
            val targetRatio = (item.count.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f) * scale
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = HubTextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${item.count} · ${item.percent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = HubTextSlate,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(HubSidebar)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(targetRatio.coerceAtLeast(if (item.count > 0) 0.04f else 0f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor)
                    )
                }
            }
        }
    }
}

@Composable
fun StreamStatusNotice(
    states: List<Pair<String, UiState<*>>>,
    modifier: Modifier = Modifier
) {
    val firstError = states.firstNotNullOfOrNull { (label, st) ->
        (st as? UiState.Error)?.let { label to it.message }
    }
    val anyLoading = states.any { it.second is UiState.Loading }

    if (firstError != null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = HubDangerContainer,
            border = androidx.compose.foundation.BorderStroke(1.dp, HubDanger.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = HubDanger, modifier = Modifier.size(18.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Unable to sync ${firstError.first}", style = MaterialTheme.typography.labelLarge, color = HubDanger)
                    Text(firstError.second, style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
                }
            }
        }
    } else if (anyLoading) {
        Row(
            modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = HubPrimaryLight)
            Text("Syncing live Firestore telemetry...", style = MaterialTheme.typography.bodySmall, color = HubTextMuted)
        }
    }
}
