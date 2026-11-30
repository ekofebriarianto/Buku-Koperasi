package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.formatPassbookDate
import com.example.util.formatRupiah

data class BalancePoint(
    val dateLabel: String,
    val cumulativeBalance: Long,
    val deltaAmount: Long,
    val direction: TransactionDirection
)

@Composable
fun BalanceMovementChart(
    transactions: List<SavingsTransaction>,
    modifier: Modifier = Modifier
) {
    val points = remember(transactions) {
        val chronological = transactions.sortedBy { it.transactionDateEpochMs }
        var running = 0L
        chronological.map { tx ->
            running = if (tx.directionEnum == TransactionDirection.KREDIT) {
                running + tx.amount
            } else {
                (running - tx.amount).coerceAtLeast(0L)
            }
            BalancePoint(
                dateLabel = tx.dateLabel.ifBlank { formatPassbookDate(tx.transactionDateEpochMs) },
                cumulativeBalance = running,
                deltaAmount = tx.amount,
                direction = tx.directionEnum
            )
        }.takeLast(12)
    }

    var selectedIndex by remember(points.size) {
        mutableIntStateOf((points.size - 1).coerceAtLeast(0))
    }

    val lineColor = MaterialTheme.colorScheme.primary
    val secondaryAccent = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val pointFill = MaterialTheme.colorScheme.surface

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Pergerakan Saldo Tabungan",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Ketuk titik grafik untuk melihat rincian mutasi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (points.isNotEmpty()) {
                    val active = points[selectedIndex.coerceIn(0, points.lastIndex)]
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = active.dateLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = formatRupiah(active.cumulativeBalance),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (points.size < 2) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (points.isEmpty()) "Belum ada data transaksi untuk grafik." else "Minimal 2 transaksi untuk menampilkan tren kurva.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                val padX = 24f
                                val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                                val stepX = usableW / (points.size - 1).coerceAtLeast(1)
                                val idx = ((offset.x - padX) / stepX + 0.5f).toInt()
                                    .coerceIn(0, points.lastIndex)
                                selectedIndex = idx
                            }
                        }
                ) {
                    val padX = 24f
                    val padTop = 18f
                    val padBottom = 18f
                    val chartW = (size.width - padX * 2).coerceAtLeast(1f)
                    val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)

                    val maxVal = points.maxOf { it.cumulativeBalance }.coerceAtLeast(1L)
                    val minVal = points.minOf { it.cumulativeBalance }
                    val range = (maxVal - minVal).coerceAtLeast(1L)

                    // Horizontal subtle grid lines
                    for (i in 0..3) {
                        val y = padTop + chartH * (i / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(padX, y),
                            end = Offset(size.width - padX, y),
                            strokeWidth = 1.5f
                        )
                    }

                    val coords = points.mapIndexed { idx, pt ->
                        val x = padX + chartW * (idx.toFloat() / (points.size - 1).toFloat())
                        val normalizedY = (pt.cumulativeBalance - minVal).toFloat() / range.toFloat()
                        val y = padTop + chartH * (1f - normalizedY * 0.85f - 0.08f)
                        Offset(x, y)
                    }

                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) {
                            val prev = coords[i - 1]
                            val curr = coords[i]
                            val midX = (prev.x + curr.x) / 2f
                            cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(coords.last().x, size.height - padBottom)
                        lineTo(coords.first().x, size.height - padBottom)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = 0.28f),
                                lineColor.copy(alpha = 0.02f)
                            )
                        )
                    )

                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    val clampedSelected = selectedIndex.coerceIn(0, coords.lastIndex)
                    val selOffset = coords[clampedSelected]
                    drawLine(
                        color = secondaryAccent.copy(alpha = 0.5f),
                        start = Offset(selOffset.x, padTop),
                        end = Offset(selOffset.x, size.height - padBottom),
                        strokeWidth = 2.5f
                    )

                    coords.forEachIndexed { idx, pt ->
                        val isSelected = idx == clampedSelected
                        drawCircle(
                            color = if (isSelected) secondaryAccent else lineColor,
                            radius = if (isSelected) 11f else 6.5f,
                            center = pt
                        )
                        drawCircle(
                            color = pointFill,
                            radius = if (isSelected) 5.5f else 3f,
                            center = pt
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = points.first().dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val active = points[selectedIndex.coerceIn(0, points.lastIndex)]
                    val sign = if (active.direction == TransactionDirection.KREDIT) "+" else "-"
                    Text(
                        text = "Mutasi: $sign${formatRupiah(active.deltaAmount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = points.last().dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
