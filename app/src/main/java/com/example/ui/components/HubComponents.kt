package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "Pending sync"
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(date)
}

fun formatEpoch(ms: Long): String {
    if (ms <= 0L) return "Unknown"
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))
}

@Composable
fun HubCard(
    modifier: Modifier = Modifier,
    containerColor: Color = HubCard,
    borderColor: Color = HubBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
fun MetricTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    accent: Color = HubPrimary
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = HubCard,
        border = BorderStroke(1.dp, HubBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.08f), Color.Transparent)
                    )
                )
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = HubTextSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineLarge,
                    color = HubTextWhite,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = HubTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = HubPrimary
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = HubTextWhite
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = HubTextSlate
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun HubEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    HubCard(containerColor = HubSidebar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(HubPrimary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = HubPrimaryLight, modifier = Modifier.size(26.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = HubTextWhite)
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = HubTextSlate,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun ComplianceCallout(
    title: String,
    message: String,
    accent: Color = HubWarning
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.padding(top = 2.dp).size(18.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
                Text(message, style = MaterialTheme.typography.bodySmall, color = HubTextSlate)
            }
        }
    }
}

data class ChartBarData(val label: String, val value: Int, val color: Color = HubPrimary)

@Composable
fun SimpleBarChart(
    bars: List<ChartBarData>,
    modifier: Modifier = Modifier
) {
    val maxValue = remember(bars) { (bars.maxOfOrNull { it.value } ?: 1).coerceAtLeast(1) }
    var triggered by remember { mutableStateOf(false) }
    LaunchedEffect(bars) { triggered = true }
    val progress by animateFloatAsState(
        targetValue = if (triggered) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "barProgress"
    )

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            if (bars.isEmpty()) return@Canvas
            val barCount = bars.size
            val gap = 16.dp.toPx()
            val totalGap = gap * (barCount + 1)
            val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(8f)

            // Subtle baseline grid lines
            for (step in 1..3) {
                val y = size.height * (step / 4f)
                drawLine(
                    color = HubBorder.copy(alpha = 0.55f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
            }

            bars.forEachIndexed { index, bar ->
                val ratio = (bar.value.toFloat() / maxValue.toFloat()) * progress
                val barHeight = (ratio * (size.height - 10.dp.toPx())).coerceAtLeast(
                    if (bar.value > 0) 6.dp.toPx() else 2.dp.toPx()
                )
                val x = gap + index * (barWidth + gap)
                val y = size.height - barHeight
                drawRoundRect(
                    color = bar.color,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            bars.forEach { bar ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                    Text(
                        text = bar.value.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = HubTextWhite
                    )
                    Text(
                        text = bar.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = HubTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Deterministic scannable-style matrix visual encoding a pairing code string.
 * (Clearly labeled as a pairing code graphic; actual authorization verifies the 6-char code via Firestore.)
 */
@Composable
fun PairingCodeMatrix(
    code: String,
    modifier: Modifier = Modifier
) {
    val gridSize = 11
    Surface(
        modifier = modifier.size(120.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.White
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val cell = size.width / gridSize
            val hashBytes = code.toByteArray()
            for (r in 0 until gridSize) {
                for (c in 0 until gridSize) {
                    val isFinder = (r < 3 && c < 3) || (r < 3 && c >= gridSize - 3) || (r >= gridSize - 3 && c < 3)
                    val bit = if (isFinder) {
                        true
                    } else {
                        val idx = (r * gridSize + c) % hashBytes.size.coerceAtLeast(1)
                        val seed = hashBytes.getOrElse(idx) { 42 }.toInt() + r * 31 + c * 17
                        (seed and 1) == 0
                    }
                    if (bit) {
                        drawRect(
                            color = HubBackground,
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell * 0.92f, cell * 0.92f)
                        )
                    }
                }
            }
        }
    }
}

fun statusColor(status: String): Color = when (status.lowercase()) {
    "active", "approved", "connected", "synced", "delivered", "sent", "super_admin" -> HubSuccess
    "pending", "queued", "draft", "warning", "admin", "share_sheet" -> HubWarning
    "suspended", "revoked", "rejected", "error", "failed", "bounced", "disconnected", "critical" -> HubDanger
    else -> HubPrimaryLight
}
