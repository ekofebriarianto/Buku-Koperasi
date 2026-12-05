package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KreditEmerald
import com.example.ui.theme.KreditEmeraldDark
import com.example.util.formatPassbookDate
import com.example.util.formatRupiah

private data class ChartPoint(val label: String, val value: Long)

@Composable
fun BalanceMovementChart(
    transactions: List<SavingsTransaction>,
    title: String = "Grafik Pertumbuhan Tabungan",
    hideAmounts: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val points = remember(transactions) {
        if (transactions.isEmpty()) return@remember emptyList()
        val sorted = transactions.sortedBy { it.transactionDateEpochMs }
        var running = 0L
        sorted.map { tx ->
            running = if (tx.directionEnum == TransactionDirection.KREDIT) {
                running + tx.amount
            } else {
                (running - tx.amount).coerceAtLeast(0L)
            }
            ChartPoint(label = formatPassbookDate(tx.transactionDateEpochMs), value = running)
        }.takeLast(12)
    }

    val lineColor = if (isDark) KreditEmeraldDark else KreditEmerald
    val secondaryGlow = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
                        contentDescription = null,
                        tint = lineColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (points.isNotEmpty()) {
                    Text(
                        text = if (hideAmounts) "Rp ••••••" else formatRupiah(points.last().value),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = lineColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (points.size < 2) {
                Text(
                    text = "Catat minimal 2 transaksi untuk melihat grafik tren tabungan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 22.dp)
                )
            } else {
                val minVal = (points.minOf { it.value } * 0.9).toLong().coerceAtLeast(0L)
                val maxVal = points.maxOf { it.value }.coerceAtLeast(minVal + 1L)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(124.dp)
                ) {
                    val padH = 10.dp.toPx()
                    val padV = 12.dp.toPx()
                    val usableW = (size.width - padH * 2).coerceAtLeast(1f)
                    val usableH = (size.height - padV * 2).coerceAtLeast(1f)

                    // Subtle horizontal grid lines
                    for (i in 0..2) {
                        val y = padV + usableH * (i / 2f)
                        drawLine(
                            color = gridColor.copy(alpha = 0.6f),
                            start = Offset(padH, y),
                            end = Offset(size.width - padH, y),
                            strokeWidth = 1.dp.toPx()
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

                    // Smooth cubic curve path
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
                                lineColor.copy(alpha = if (isDark) 0.34f else 0.24f),
                                secondaryGlow.copy(alpha = 0.05f),
                                Color.Transparent
                            ),
                            startY = padV,
                            endY = size.height - padV
                        )
                    )

                    // Subtle outer glow stroke in dark mode
                    if (isDark) {
                        drawPath(
                            path = linePath,
                            color = lineColor.copy(alpha = 0.25f),
                            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    drawPath(
                        path = linePath,
                        brush = Brush.horizontalGradient(listOf(secondaryGlow, lineColor)),
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Terminal glowing dot & small node indicators
                    coords.forEachIndexed { idx, pt ->
                        if (idx == coords.lastIndex) {
                            drawCircle(color = lineColor.copy(alpha = 0.28f), radius = 8.dp.toPx(), center = pt)
                            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = pt)
                        } else {
                            drawCircle(color = lineColor.copy(alpha = 0.75f), radius = 2.2.dp.toPx(), center = pt)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = points.first().label,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${points.size} transaksi terakhir",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = points.last().label,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
