package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SavingsTransaction
import com.example.data.computeChronologicalPassbook
import com.example.ui.theme.DebetTerracotta
import com.example.ui.theme.DebetTerracottaDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KreditEmerald
import com.example.ui.theme.KreditEmeraldDark
import com.example.util.formatPassbookDate
import com.example.util.formatRupiah
import java.util.Locale
import kotlin.math.abs

private data class ChartPoint(val label: String, val value: Long)

/**
 * Collapsible balance trend chart card.
 *
 * When expanded, displays a headline balance metric, period delta badge, peak value,
 * and a glowing cubic Bezier area curve with dashed guide lines.
 * When hidden/collapsed, smoothly morphs into a sleek single-row strip with a live
 * inline mini sparkline preview and rotating chevron so it can be restored in one tap.
 */
@Composable
fun BalanceMovementChart(
    transactions: List<SavingsTransaction>,
    title: String = "Grafik Pertumbuhan Tabungan",
    hideAmounts: Boolean = false,
    isExpanded: Boolean = true,
    onToggleExpanded: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val haptic = LocalHapticFeedback.current
    val collapsible = onToggleExpanded != null
    val effectiveExpanded = if (collapsible) isExpanded else true

    val points = remember(transactions) {
        if (transactions.isEmpty()) return@remember emptyList()
        computeChronologicalPassbook(transactions)
            .map { row ->
                ChartPoint(
                    label = formatPassbookDate(row.transaction.transactionDateEpochMs),
                    value = row.computedRunningBalance
                )
            }
            .takeLast(12)
    }

    val firstVal = points.firstOrNull()?.value ?: 0L
    val lastVal = points.lastOrNull()?.value ?: 0L
    val peakVal = remember(points) { points.maxOfOrNull { it.value } ?: 0L }
    val deltaVal = lastVal - firstVal
    val isDownward = points.size >= 2 && deltaVal < 0L

    val positiveColor = if (isDark) KreditEmeraldDark else KreditEmerald
    val negativeColor = if (isDark) DebetTerracottaDark else DebetTerracotta
    val trendColor = if (isDownward) negativeColor else positiveColor
    val secondaryGlow = if (isDownward) negativeColor.copy(alpha = 0.72f) else MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    val deltaPercentText = remember(points, deltaVal, firstVal) {
        if (points.size < 2 || deltaVal == 0L) {
            "Stabil"
        } else if (firstVal > 0L) {
            val pct = (abs(deltaVal).toDouble() / firstVal.toDouble()) * 100.0
            val sign = if (deltaVal > 0L) "+" else "-"
            val formatted = if (pct >= 100.0) {
                String.format(Locale.US, "%.0f", pct)
            } else {
                String.format(Locale.US, "%.1f", pct).replace('.', ',')
            }
            "$sign$formatted%"
        } else {
            val sign = if (deltaVal > 0L) "+" else "-"
            "$sign${formatCompactChartRupiah(abs(deltaVal))}"
        }
    }

    val cornerRadius by animateDpAsState(
        targetValue = if (effectiveExpanded) 22.dp else 16.dp,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "chart_corner_radius"
    )
    val borderColor by animateColorAsState(
        targetValue = if (effectiveExpanded) {
            trendColor.copy(alpha = if (isDark) 0.30f else 0.24f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f)
        },
        animationSpec = tween(durationMillis = 260),
        label = "chart_border_color"
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (effectiveExpanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "chart_chevron_rotation"
    )

    val triggerToggle = {
        if (onToggleExpanded != null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onToggleExpanded(!isExpanded)
        }
    }

    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = if (effectiveExpanded) 1.dp else 0.5.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Interactive Header Strip (always >= 52dp tall for effortless tapping)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .then(
                        if (collapsible) {
                            Modifier
                                .semantics {
                                    stateDescription = if (effectiveExpanded) "Ditampilkan" else "Disembunyikan"
                                }
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = if (effectiveExpanded) "Sembunyikan grafik" else "Tampilkan grafik",
                                    onClick = triggerToggle
                                )
                        } else {
                            Modifier
                        }
                    )
                    .padding(
                        horizontal = 14.dp,
                        vertical = if (effectiveExpanded) 12.dp else 9.dp
                    )
                    .testTag("balance_chart_header_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Soft tinted icon badge
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(trendColor.copy(alpha = if (isDark) 0.16f else 0.12f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
                        contentDescription = null,
                        tint = trendColor,
                        modifier = Modifier.size(17.dp)
                    )
                }

                // Title + crossfading micro-subtitle
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (points.size >= 2) {
                        AnimatedContent(
                            targetState = effectiveExpanded,
                            transitionSpec = {
                                fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                            },
                            label = "chart_subtitle_transition"
                        ) { expanded ->
                            if (expanded) {
                                Text(
                                    text = "${points.first().label} – ${points.last().label} • ${points.size} mutasi",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = if (hideAmounts) "•••" else deltaPercentText,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = if (deltaVal == 0L) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            trendColor
                                        },
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "• Ketuk untuk buka",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline live mini sparkline when collapsed
                AnimatedVisibility(
                    visible = !effectiveExpanded && points.size >= 2,
                    enter = fadeIn(tween(220, delayMillis = 60)) + scaleIn(initialScale = 0.85f),
                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.85f)
                ) {
                    CollapsedMiniSparkline(
                        points = points,
                        lineColor = trendColor,
                        secondaryColor = secondaryGlow,
                        modifier = Modifier
                            .width(46.dp)
                            .height(20.dp)
                    )
                }

                // Rotating chevron pill toggle
                if (collapsible) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (effectiveExpanded) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                        } else {
                            trendColor.copy(alpha = if (isDark) 0.16f else 0.11f)
                        },
                        modifier = Modifier.testTag("balance_chart_close_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                start = 8.dp,
                                end = 5.dp,
                                top = 4.dp,
                                bottom = 4.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (effectiveExpanded) "Tutup" else "Lihat",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = if (effectiveExpanded) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    trendColor
                                },
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Filled.ExpandMore,
                                contentDescription = if (effectiveExpanded) {
                                    "Sembunyikan grafik saldo"
                                } else {
                                    "Tampilkan grafik saldo"
                                },
                                tint = if (effectiveExpanded) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    trendColor
                                },
                                modifier = Modifier
                                    .size(16.dp)
                                    .graphicsLayer { rotationZ = chevronRotation }
                            )
                        }
                    }
                } else if (points.isNotEmpty()) {
                    Text(
                        text = if (hideAmounts) "Rp ••••••" else formatRupiah(lastVal),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = trendColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Smoothly Collapsible Chart Body
            AnimatedVisibility(
                visible = effectiveExpanded,
                enter = expandVertically(
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    expandFrom = Alignment.Top
                ) + fadeIn(animationSpec = tween(durationMillis = 240, delayMillis = 60)),
                exit = shrinkVertically(
                    animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                    shrinkTowards = Alignment.Top
                ) + fadeOut(animationSpec = tween(durationMillis = 140))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        thickness = 0.7.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)
                    ) {
                        if (points.size < 2) {
                            Text(
                                text = "Catat minimal 2 transaksi untuk melihat grafik tren tabungan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 18.dp)
                            )
                        } else {
                            // Summary Headline Row (Latest Balance + Delta Badge | Peak Balance)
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
                                    Text(
                                        text = if (hideAmounts) "Rp ••••••••" else formatRupiah(lastVal),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 16.5.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (deltaVal != 0L) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = trendColor.copy(alpha = if (isDark) 0.18f else 0.13f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isDownward) {
                                                        Icons.AutoMirrored.Filled.TrendingDown
                                                    } else {
                                                        Icons.AutoMirrored.Filled.TrendingUp
                                                    },
                                                    contentDescription = null,
                                                    tint = trendColor,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Text(
                                                    text = if (hideAmounts) "••%" else deltaPercentText,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 9.5.sp,
                                                        fontFeatureSettings = "tnum"
                                                    ),
                                                    fontWeight = FontWeight.Bold,
                                                    color = trendColor,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "Tertinggi",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            lineHeight = 10.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (hideAmounts) "Rp ••••" else formatCompactChartRupiah(peakVal),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.5.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            val rawMin = points.minOf { it.value }
                            val rawMax = points.maxOf { it.value }
                            val minVal = if (rawMin == rawMax) {
                                (rawMin * 0.85).toLong().coerceAtLeast(0L)
                            } else {
                                (rawMin - ((rawMax - rawMin) * 0.14).toLong()).coerceAtLeast(0L)
                            }
                            val maxVal = rawMax.coerceAtLeast(minVal + 1L)

                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(118.dp)
                            ) {
                                val padH = 8.dp.toPx()
                                val padV = 11.dp.toPx()
                                val usableW = (size.width - padH * 2).coerceAtLeast(1f)
                                val usableH = (size.height - padV * 2).coerceAtLeast(1f)
                                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                                // Subtle dashed horizontal gridlines
                                for (i in 0..2) {
                                    val y = padV + usableH * (i / 2f)
                                    drawLine(
                                        color = gridColor.copy(alpha = if (i == 2) 0.65f else 0.42f),
                                        start = Offset(padH, y),
                                        end = Offset(size.width - padH, y),
                                        strokeWidth = 0.9.dp.toPx(),
                                        pathEffect = if (i == 2) null else dashEffect
                                    )
                                }

                                val stepX = usableW / (points.size - 1).coerceAtLeast(1)
                                val coords = points.mapIndexed { idx, pt ->
                                    val ratio = ((pt.value - minVal).toFloat() / (maxVal - minVal).toFloat())
                                        .coerceIn(0f, 1f)
                                    Offset(
                                        x = padH + idx * stepX,
                                        y = padV + usableH * (1f - ratio)
                                    )
                                }

                                // Smooth cubic Bezier curve
                                val linePath = Path().apply {
                                    moveTo(coords.first().x, coords.first().y)
                                    for (i in 0 until coords.lastIndex) {
                                        val curr = coords[i]
                                        val next = coords[i + 1]
                                        val midX = (curr.x + next.x) / 2f
                                        cubicTo(midX, curr.y, midX, next.y, next.x, next.y)
                                    }
                                }

                                val fillPath = Path().apply {
                                    addPath(linePath)
                                    lineTo(coords.last().x, size.height - padV)
                                    lineTo(coords.first().x, size.height - padV)
                                    close()
                                }

                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            trendColor.copy(alpha = if (isDark) 0.30f else 0.22f),
                                            secondaryGlow.copy(alpha = 0.05f),
                                            Color.Transparent
                                        ),
                                        startY = padV,
                                        endY = size.height - padV
                                    )
                                )

                                // Vertical guide drop-line on latest point
                                val lastCoord = coords.last()
                                drawLine(
                                    color = trendColor.copy(alpha = 0.35f),
                                    start = Offset(lastCoord.x, lastCoord.y),
                                    end = Offset(lastCoord.x, size.height - padV),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = dashEffect
                                )

                                // Soft outer glow stroke in dark mode
                                if (isDark) {
                                    drawPath(
                                        path = linePath,
                                        color = trendColor.copy(alpha = 0.22f),
                                        style = Stroke(
                                            width = 6.5.dp.toPx(),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }

                                drawPath(
                                    path = linePath,
                                    brush = Brush.horizontalGradient(listOf(secondaryGlow, trendColor)),
                                    style = Stroke(
                                        width = 2.5.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )

                                // Node indicators & glowing terminal dot
                                coords.forEachIndexed { idx, pt ->
                                    if (idx == coords.lastIndex) {
                                        drawCircle(
                                            color = trendColor.copy(alpha = 0.26f),
                                            radius = 7.5.dp.toPx(),
                                            center = pt
                                        )
                                        drawCircle(
                                            color = trendColor,
                                            radius = 3.8.dp.toPx(),
                                            center = pt
                                        )
                                    } else {
                                        drawCircle(
                                            color = trendColor.copy(alpha = 0.72f),
                                            radius = 2.dp.toPx(),
                                            center = pt
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(5.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = points.first().label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (hideAmounts || deltaVal == 0L) {
                                        "${points.size} mutasi terakhir"
                                    } else {
                                        val sign = if (deltaVal > 0L) "+" else "-"
                                        "$sign${formatCompactChartRupiah(abs(deltaVal))} (${points.size} mutasi)"
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = points.last().label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsedMiniSparkline(
    points: List<ChartPoint>,
    lineColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minV = points.minOf { it.value }
        val maxV = points.maxOf { it.value }
        val range = (maxV - minV).coerceAtLeast(1L).toFloat()
        val pad = 2.5.dp.toPx()
        val usableW = (size.width - pad * 2).coerceAtLeast(1f)
        val usableH = (size.height - pad * 2).coerceAtLeast(1f)
        val stepX = usableW / (points.size - 1)

        val coords = points.mapIndexed { idx, pt ->
            val ratio = if (maxV == minV) 0.5f else (pt.value - minV).toFloat() / range
            Offset(x = pad + idx * stepX, y = pad + usableH * (1f - ratio))
        }
        val path = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 0 until coords.lastIndex) {
                val c = coords[i]
                val n = coords[i + 1]
                val midX = (c.x + n.x) / 2f
                cubicTo(midX, c.y, midX, n.y, n.x, n.y)
            }
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(listOf(secondaryColor, lineColor)),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            color = lineColor.copy(alpha = 0.3f),
            radius = 3.8.dp.toPx(),
            center = coords.last()
        )
        drawCircle(
            color = lineColor,
            radius = 2.1.dp.toPx(),
            center = coords.last()
        )
    }
}

private fun formatCompactChartRupiah(amount: Long): String {
    val absVal = abs(amount)
    return when {
        absVal >= 1_000_000_000L -> String.format(Locale.US, "Rp %.2fM", amount / 1_000_000_000.0).replace('.', ',')
        absVal >= 10_000_000L -> String.format(Locale.US, "Rp %.1fjt", amount / 1_000_000.0).replace('.', ',')
        else -> formatRupiah(amount)
    }
}
