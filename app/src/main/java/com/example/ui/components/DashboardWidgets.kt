package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CooperativeAccount
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import com.example.data.TransactionSource
import com.example.ui.theme.AccentCyanGlow
import com.example.ui.theme.AccentEmeraldGlow
import com.example.ui.theme.AccentGoldGlow
import com.example.ui.theme.AccentGoldStart
import com.example.ui.theme.DebetTerracotta
import com.example.ui.theme.DebetTerracottaDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KreditEmerald
import com.example.ui.theme.KreditEmeraldDark
import com.example.ui.theme.VaultMidnightEnd
import com.example.ui.theme.VaultMidnightMid
import com.example.ui.theme.VaultMidnightStart
import com.example.util.formatPassbookDate
import com.example.util.formatRupiah
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
private fun Modifier.scaleOnPress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Signature Living Vault Card featuring gently drifting aurora glow,
 * passbook-inspired guilloché wave lines, monthly net delta pill,
 * and an animated Nabung vs Tarik ratio pulse bar.
 */
@Composable
fun LiquidVaultHeroCard(
    totalBalance: Long,
    totalKredit: Long,
    totalDebet: Long,
    monthlyNetDelta: Long,
    accountCount: Int,
    hideBalances: Boolean,
    onToggleHideBalances: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "vault_aurora")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_drift"
    )

    val totalVolume = (totalKredit + totalDebet).coerceAtLeast(1L)
    val rawKreditRatio = if (totalKredit == 0L && totalDebet == 0L) {
        0.5f
    } else {
        (totalKredit.toFloat() / totalVolume.toFloat()).coerceIn(0.08f, 0.92f)
    }
    val animatedKreditRatio by animateFloatAsState(
        targetValue = rawKreditRatio,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "kredit_ratio"
    )

    Surface(
        shape = RoundedCornerShape(26.dp),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    AccentEmeraldGlow.copy(alpha = 0.55f),
                    AccentCyanGlow.copy(alpha = 0.25f),
                    Color.White.copy(alpha = 0.14f)
                )
            )
        ),
        shadowElevation = 10.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(VaultMidnightStart, VaultMidnightMid, VaultMidnightEnd)
                    )
                )
        ) {
            // Drifting ambient aurora & traditional passbook guilloché waves
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val orb1 = Offset(
                    x = w * (0.82f + 0.08f * cos(drift)),
                    y = h * (0.18f + 0.10f * sin(drift))
                )
                val orb2 = Offset(
                    x = w * (0.14f + 0.07f * sin(drift * 0.8f)),
                    y = h * (0.86f + 0.08f * cos(drift * 0.8f))
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AccentEmeraldGlow.copy(alpha = 0.28f), Color.Transparent),
                        center = orb1,
                        radius = w * 0.56f
                    ),
                    radius = w * 0.56f,
                    center = orb1
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AccentCyanGlow.copy(alpha = 0.20f), Color.Transparent),
                        center = orb2,
                        radius = w * 0.46f
                    ),
                    radius = w * 0.46f,
                    center = orb2
                )

                // Organic guilloché security waves (passbook signature)
                for (waveIdx in 0..2) {
                    val path = Path()
                    val baseY = h * (0.62f + waveIdx * 0.11f)
                    val amp = (6 + waveIdx * 2.5f).dp.toPx()
                    val phase = drift + waveIdx * 0.85f
                    val steps = 28
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val x = w * t
                        val y = baseY + sin(t * 2.4f * PI.toFloat() + phase) * amp
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = Color.White.copy(alpha = 0.055f - waveIdx * 0.012f),
                        style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Subtle asymmetric watermark ring
                drawCircle(
                    color = AccentEmeraldGlow.copy(alpha = 0.09f),
                    radius = w * 0.28f,
                    center = Offset(w * 0.96f, h * 0.08f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top row: Eyebrow + Account count + Eye Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(AccentEmeraldGlow)
                        )
                        Text(
                            text = "TOTAL KEKAYAAN TABUNGAN",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.9.sp
                            ),
                            color = Color.White.copy(alpha = 0.74f),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.11f),
                            border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.2f))
                        ) {
                            Text(
                                text = "$accountCount rek",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = AccentEmeraldGlow,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = onToggleHideBalances,
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("toggle_hide_balance_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (hideBalances) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (hideBalances) "Tampilkan saldo" else "Sembunyikan saldo",
                                tint = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                // Balance display + monthly net delta pill
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (hideBalances) "Rp ••••••••" else formatRupiah(totalBalance),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 29.sp,
                            lineHeight = 34.sp,
                            letterSpacing = (-0.8).sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("hero_total_balance_text")
                    )

                    if (monthlyNetDelta != 0L) {
                        val isPositive = monthlyNetDelta > 0L
                        val deltaColor = if (isPositive) AccentEmeraldGlow else DebetTerracottaDark
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = deltaColor.copy(alpha = 0.16f),
                            border = BorderStroke(0.6.dp, deltaColor.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPositive) {
                                        Icons.AutoMirrored.Filled.TrendingUp
                                    } else {
                                        Icons.AutoMirrored.Filled.TrendingDown
                                    },
                                    contentDescription = null,
                                    tint = deltaColor,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (hideBalances) {
                                        "Bulan ini ••••"
                                    } else {
                                        val sign = if (isPositive) "+" else "-"
                                        "$sign${formatRupiah(abs(monthlyNetDelta))} bulan ini"
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.5.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    color = deltaColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Dual-tone animated cashflow ratio bar + labels
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(AccentEmeraldGlow)
                            )
                            Text(
                                text = "Masuk ",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = Color.White.copy(alpha = 0.65f)
                            )
                            Text(
                                text = if (hideBalances) "••••" else formatCompactRupiah(totalKredit),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = AccentEmeraldGlow,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "Keluar ",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = Color.White.copy(alpha = 0.65f)
                            )
                            Text(
                                text = if (hideBalances) "••••" else formatCompactRupiah(totalDebet),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = DebetTerracottaDark,
                                maxLines = 1,
                                softWrap = false
                            )
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(DebetTerracottaDark)
                            )
                        }
                    }

                    // Liquid ratio capsule bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(animatedKreditRatio)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(listOf(AccentCyanGlow, AccentEmeraldGlow))
                                )
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f - animatedKreditRatio)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(DebetTerracottaDark.copy(alpha = 0.85f))
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact sticky balance strip that smoothly appears when scrolling down
 * so the user always retains balance awareness without consuming half the screen.
 */
@Composable
fun StickyMiniBalanceBar(
    totalBalance: Long,
    accountCount: Int,
    hideBalances: Boolean,
    onToggleHideBalances: () -> Unit,
    onQuickScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = VaultMidnightMid,
        border = BorderStroke(0.9.dp, AccentEmeraldGlow.copy(alpha = 0.4f)),
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(AccentEmeraldGlow)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total • $accountCount Rekening",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.sp),
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1
                    )
                    Text(
                        text = if (hideBalances) "Rp ••••••••" else formatRupiah(totalBalance),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onToggleHideBalances,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (hideBalances) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (hideBalances) "Tampilkan saldo" else "Sembunyikan saldo",
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(17.dp)
                    )
                }
                Surface(
                    onClick = onQuickScan,
                    shape = RoundedCornerShape(999.dp),
                    color = AccentEmeraldGlow
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DocumentScanner,
                            contentDescription = "Scan struk cepat",
                            tint = VaultMidnightStart,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Scan",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = VaultMidnightStart
                        )
                    }
                }
            }
        }
    }
}

/**
 * Fluid horizontal quick action pill rail (organic, unboxed feel).
 */
@Composable
fun QuickActionPillRow(
    onScanClick: () -> Unit,
    onManualClick: () -> Unit,
    onAddAccountClick: () -> Unit,
    onBackupClick: () -> Unit,
    hasPendingCloudWrites: Boolean,
    isGuestMode: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        QuickActionPill(
            icon = Icons.Filled.DocumentScanner,
            label = "Scan Struk",
            highlighted = true,
            onClick = onScanClick,
            testTag = "hero_scan_button"
        )
        QuickActionPill(
            icon = Icons.Filled.EditNote,
            label = "Catat Manual",
            highlighted = false,
            onClick = onManualClick,
            testTag = "hero_manual_button"
        )
        QuickActionPill(
            icon = Icons.Filled.Add,
            label = "Rekening",
            highlighted = false,
            onClick = onAddAccountClick,
            testTag = "hero_add_account_button"
        )
        QuickActionPill(
            icon = Icons.Filled.Backup,
            label = if (isGuestMode) "Backup HP" else "Sinkron",
            highlighted = false,
            showBadgeDot = !isGuestMode && hasPendingCloudWrites,
            onClick = onBackupClick,
            testTag = "hero_backup_pill_button"
        )
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    showBadgeDot: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val container = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surface
    }
    val content = if (highlighted) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(999.dp),
        color = container,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = if (highlighted) 0.dp else 1.dp,
        shadowElevation = if (highlighted) 3.dp else 0.dp,
        modifier = Modifier
            .height(42.dp)
            .scaleOnPress(interactionSource, 0.95f)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (highlighted) content else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp)
                )
                if (showBadgeDot) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiary)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
                color = content,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Tactile horizontal-swipe passbook card with custom guilloché art,
 * portfolio share pill, live mini Canvas sparkline, and overflow menu.
 */
@Composable
fun PassbookDeckCard(
    account: CooperativeAccount,
    transactions: List<SavingsTransaction>,
    sharePercent: Int,
    hideBalances: Boolean,
    onClick: () -> Unit,
    onCopyNumber: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glow = cooperativeAccentColor(account.themeColor, dark = true)
    var menuOpen by remember { mutableStateOf(false) }
    val lastTxMs = remember(transactions) {
        transactions.maxOfOrNull { it.transactionDateEpochMs }
    }
    val sparkPoints = remember(transactions) { computeSparklineValues(transactions) }

    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, glow.copy(alpha = 0.45f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .height(174.dp)
            .scaleOnPress(interactionSource, 0.98f)
            .testTag("account_card_${account.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(cooperativeCardGradient(account.themeColor))
        ) {
            // Subtle passbook card texture & asymmetric geometric sheen
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glow.copy(alpha = 0.30f), Color.Transparent),
                        center = Offset(size.width * 0.92f, size.height * 0.14f),
                        radius = size.width * 0.55f
                    ),
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.92f, size.height * 0.14f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.width * 0.36f,
                    center = Offset(size.width * 1.02f, size.height * 0.95f),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.05f),
                    radius = size.width * 0.52f,
                    center = Offset(size.width * 1.02f, size.height * 0.95f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Row: Badge + Title + Menu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.16f),
                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.25f)),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalance,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = account.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (account.isSampleAccount) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.White.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = "Contoh",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onCopyNumber)
                                    .padding(vertical = 1.dp)
                            ) {
                                Text(
                                    text = account.memberNumber,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = Color.White.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Salin nomor rekening",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier
                                .size(30.dp)
                                .testTag("account_menu_${account.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreHoriz,
                                contentDescription = "Opsi rekening",
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }
                        ) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                text = { Text("Salin No. Rekening") },
                                onClick = {
                                    menuOpen = false
                                    onCopyNumber()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                text = { Text("Edit Rekening") },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                },
                                modifier = Modifier.testTag("edit_account_${account.id}")
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                text = { Text("Hapus Rekening", color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuOpen = false
                                    onDelete()
                                },
                                modifier = Modifier.testTag("delete_account_${account.id}")
                            )
                        }
                    }
                }

                // Middle Row: Balance + Live Mini Sparkline
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saldo Aktif",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color.White.copy(alpha = 0.7f)
                        )
                        Text(
                            text = if (hideBalances) "Rp ••••••" else formatRupiah(account.totalBalance),
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 20.sp,
                                lineHeight = 24.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (sparkPoints.size >= 2) {
                        MiniSparkline(
                            values = sparkPoints,
                            lineColor = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier
                                .width(66.dp)
                                .height(28.dp)
                        )
                    }
                }

                // Bottom Row: Share badge + Mutation count & last date
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.24f),
                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = "$sharePercent% porsi",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${transactions.size} mutasi" + (lastTxMs?.let { " • ${formatPassbookDate(it)}" } ?: ""),
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact flexible list card (for users who switch from Carousel Deck to List view or on tablets).
 */
@Composable
fun CompactAccountRowCard(
    account: CooperativeAccount,
    transactions: List<SavingsTransaction>,
    sharePercent: Int,
    hideBalances: Boolean,
    onClick: () -> Unit,
    onCopyNumber: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val accent = cooperativeAccentColor(account.themeColor, dark = isDark)
    val sparkPoints = remember(transactions) { computeSparklineValues(transactions) }
    var menuOpen by remember { mutableStateOf(false) }

    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = if (isDark) 0.34f else 0.24f)),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .scaleOnPress(interactionSource, 0.985f)
            .testTag("account_card_${account.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // Color pill indicator & icon
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(cooperativeCardGradient(account.themeColor))
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountBalance,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (account.isSampleAccount) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Contoh",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = accent,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = account.memberNumber,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable(onClick = onCopyNumber)
                    )
                    Text(
                        text = "• $sharePercent%",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (hideBalances) "Rp ••••••" else formatRupiah(account.totalBalance),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    softWrap = false
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (sparkPoints.size >= 2) {
                        MiniSparkline(
                            values = sparkPoints,
                            lineColor = accent.copy(alpha = 0.85f),
                            modifier = Modifier
                                .width(34.dp)
                                .height(13.dp)
                        )
                    }
                    Text(
                        text = "${transactions.size} mutasi",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreHoriz,
                        contentDescription = "Opsi rekening",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                        text = { Text("Salin No. Rekening") },
                        onClick = {
                            menuOpen = false
                            onCopyNumber()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        text = { Text("Edit Rekening") },
                        onClick = {
                            menuOpen = false
                            onEdit()
                        },
                        modifier = Modifier.testTag("edit_account_${account.id}")
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        text = { Text("Hapus Rekening", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                        modifier = Modifier.testTag("delete_account_${account.id}")
                    )
                }
            }
        }
    }
}

/**
 * Asymmetric Bento Insight row:
 * - Left: Interactive animated Portfolio Donut Ring (tap an account pill to highlight or open)
 * - Right: Savings Rhythm Pulse card (retention ratio + monthly deposit count + chart reopen toggle)
 */
@Composable
fun DashboardBentoInsights(
    accounts: List<CooperativeAccount>,
    transactions: List<SavingsTransaction>,
    totalBalance: Long,
    totalKredit: Long,
    hideBalances: Boolean,
    showTrendChart: Boolean,
    onToggleTrendChart: () -> Unit,
    onOpenPassbook: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val topAccounts = remember(accounts) {
        accounts.sortedByDescending { it.totalBalance }.take(4)
    }
    var focusedAccountId by remember(accounts) { mutableStateOf<String?>(null) }
    val focusedAccount = topAccounts.firstOrNull { it.id == focusedAccountId }

    val startOfMonthMs = remember {
        Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val depositsThisMonth = remember(transactions, startOfMonthMs) {
        transactions.count {
            it.directionEnum == TransactionDirection.KREDIT && it.transactionDateEpochMs >= startOfMonthMs
        }
    }
    val retentionPercent = remember(totalBalance, totalKredit) {
        if (totalKredit <= 0L) 100 else ((totalBalance.toFloat() / totalKredit.toFloat()) * 100f)
            .roundToInt()
            .coerceIn(0, 100)
    }
    val animatedRetention by animateFloatAsState(
        targetValue = retentionPercent / 100f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "retention_progress"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Left Bento: Portfolio Allocation Donut
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 1.dp,
            modifier = Modifier
                .weight(1.18f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Porsi Saldo",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (focusedAccount != null) "Ketuk lagi →" else "Interaktif",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Donut Canvas
                    val safeTotal = totalBalance.coerceAtLeast(1L)
                    val sliceColors = topAccounts.map {
                        cooperativeAccentColor(it.themeColor, dark = isDark)
                    }
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(78.dp)
                            .clip(CircleShape)
                            .clickable(enabled = focusedAccount != null) {
                                focusedAccount?.let { onOpenPassbook(it.id) }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                            val strokeW = 10.dp.toPx()
                            val arcSize = Size(size.width - strokeW, size.height - strokeW)
                            val topLeft = Offset(strokeW / 2f, strokeW / 2f)
                            if (totalBalance <= 0L || topAccounts.isEmpty()) {
                                drawArc(
                                    color = trackColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                )
                            } else {
                                val gap = if (topAccounts.size > 1) 6f else 0f
                                var start = -90f
                                topAccounts.forEachIndexed { idx, acc ->
                                    val fraction = acc.totalBalance.toFloat() / safeTotal.toFloat()
                                    val sweep = (fraction * 360f - gap).coerceAtLeast(4f)
                                    val isDimmed = focusedAccountId != null && focusedAccountId != acc.id
                                    val baseStroke = if (focusedAccountId == acc.id) strokeW + 2.5.dp.toPx() else strokeW
                                    drawArc(
                                        color = sliceColors[idx].copy(alpha = if (isDimmed) 0.28f else 1f),
                                        startAngle = start,
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = baseStroke, cap = StrokeCap.Round)
                                    )
                                    start += fraction * 360f
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val pct = if (focusedAccount != null && totalBalance > 0L) {
                                ((focusedAccount.totalBalance.toFloat() / totalBalance.toFloat()) * 100f).roundToInt()
                            } else {
                                100
                            }
                            Text(
                                text = if (totalBalance <= 0L) "0%" else "$pct%",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (focusedAccount != null) "porsi" else "${accounts.size} rek",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Legend pills
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        topAccounts.forEach { acc ->
                            val color = cooperativeAccentColor(acc.themeColor, dark = isDark)
                            val isSelected = focusedAccountId == acc.id
                            val share = if (totalBalance > 0L) {
                                ((acc.totalBalance.toFloat() / totalBalance.toFloat()) * 100f).roundToInt()
                            } else 0
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) color.copy(alpha = 0.14f) else Color.Transparent
                                    )
                                    .clickable {
                                        if (isSelected) {
                                            onOpenPassbook(acc.id)
                                        } else {
                                            focusedAccountId = acc.id
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Text(
                                    text = acc.name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$share%",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.5.sp,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = color,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (focusedAccount != null) {
                    Text(
                        text = if (hideBalances) {
                            "${focusedAccount.name}: Rp ••••••"
                        } else {
                            "${focusedAccount.name}: ${formatRupiah(focusedAccount.totalBalance)}"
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
                }
            }
        }

        // Right Bento: Savings Rhythm / Retention Pulse
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.42f else 0.58f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier
                .weight(0.82f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalFireDepartment,
                        contentDescription = null,
                        tint = if (isDark) AccentGoldGlow else MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    if (transactions.size >= 2) {
                        Surface(
                            onClick = onToggleTrendChart,
                            shape = RoundedCornerShape(999.dp),
                            color = if (showTrendChart) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            } else {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                            },
                            modifier = Modifier.testTag("dashboard_toggle_chart_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ShowChart,
                                contentDescription = if (showTrendChart) "Sembunyikan grafik tren" else "Tampilkan grafik tren",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                                    .size(14.dp)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "$retentionPercent%",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 24.sp,
                            lineHeight = 28.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Saldo terjaga",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedRetention.coerceAtLeast(0.06f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Text(
                        text = if (depositsThisMonth > 0) {
                            "$depositsThisMonth× setor bln ini"
                        } else {
                            "Belum setor bln ini"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

enum class ActivityFilter(val label: String) {
    ALL("Semua"),
    IN("Masuk"),
    OUT("Keluar")
}

/**
 * Connected timeline feed card with quick filter chips (`Semua` / `Masuk` / `Keluar`),
 * relative Indonesian date labels, subtle OCR badges, and crisp tabular numbers.
 */
@Composable
fun GroupedActivityTimeline(
    transactions: List<SavingsTransaction>,
    filter: ActivityFilter,
    onSelectFilter: (ActivityFilter) -> Unit,
    hideBalances: Boolean,
    onInspectTransaction: (SavingsTransaction) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val filtered = remember(transactions, filter) {
        when (filter) {
            ActivityFilter.ALL -> transactions
            ActivityFilter.IN -> transactions.filter { it.directionEnum == TransactionDirection.KREDIT }
            ActivityFilter.OUT -> transactions.filter { it.directionEnum == TransactionDirection.DEBET }
        }.take(6)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Aktivitas Terbaru",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActivityFilter.entries.forEach { item ->
                    val selected = item == filter
                    val bg by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        },
                        label = "activity_filter_bg"
                    )
                    Surface(
                        onClick = { onSelectFilter(item) },
                        shape = RoundedCornerShape(999.dp),
                        color = bg,
                        border = if (selected) {
                            BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        } else null
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (filtered.isEmpty()) {
                Text(
                    text = "Belum ada aktivitas untuk filter \"${filter.label}\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp)
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    filtered.forEachIndexed { idx, tx ->
                        val isKredit = tx.directionEnum == TransactionDirection.KREDIT
                        val isBunga = tx.isInterestTransaction
                        val amtColor = when {
                            isBunga -> if (isDark) AccentGoldGlow else AccentGoldStart
                            isKredit -> if (isDark) KreditEmeraldDark else KreditEmerald
                            else -> if (isDark) DebetTerracottaDark else DebetTerracotta
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onInspectTransaction(tx) }
                                .padding(horizontal = 14.dp, vertical = 11.dp)
                                .testTag("recent_tx_${tx.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Timeline node dot with soft halo
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(amtColor.copy(alpha = 0.13f))
                            ) {
                                Icon(
                                    imageVector = if (isKredit) {
                                        Icons.AutoMirrored.Filled.TrendingUp
                                    } else {
                                        Icons.AutoMirrored.Filled.TrendingDown
                                    },
                                    contentDescription = tx.directionEnum.shortLabel,
                                    tint = amtColor,
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = tx.description.ifBlank { tx.directionEnum.displayName },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isBunga) {
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = amtColor.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                text = "Bunga",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = amtColor,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    if (tx.sourceEnum == TransactionSource.SCAN_STRUK) {
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = "OCR",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${tx.cooperativeName} • ${formatSmartRelativeDate(tx.transactionDateEpochMs)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Text(
                                text = if (hideBalances) {
                                    "Rp ••••"
                                } else {
                                    (if (isKredit) "+" else "-") + formatRupiah(tx.amount)
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 12.5.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                fontWeight = FontWeight.Bold,
                                color = amtColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (idx < filtered.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 60.dp, end = 14.dp),
                                thickness = 0.7.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniSparkline(
    values: List<Long>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val minV = values.min()
        val maxV = values.max()
        val range = (maxV - minV).coerceAtLeast(1L).toFloat()
        val pad = 2.dp.toPx()
        val usableW = (size.width - pad * 2).coerceAtLeast(1f)
        val usableH = (size.height - pad * 2).coerceAtLeast(1f)
        val stepX = usableW / (values.size - 1)

        val coords = values.mapIndexed { idx, v ->
            val ratio = if (maxV == minV) 0.5f else (v - minV).toFloat() / range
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
            color = lineColor,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawCircle(
            color = lineColor,
            radius = 2.4.dp.toPx(),
            center = coords.last()
        )
    }
}

private fun computeSparklineValues(transactions: List<SavingsTransaction>): List<Long> {
    if (transactions.size < 2) return emptyList()
    val sorted = transactions.sortedBy { it.transactionDateEpochMs }
    var running = 0L
    return sorted.map { tx ->
        running = if (tx.directionEnum == TransactionDirection.KREDIT) {
            running + tx.amount
        } else {
            (running - tx.amount).coerceAtLeast(0L)
        }
        running
    }.takeLast(8)
}

fun timeOfDayGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 4..10 -> "Selamat pagi"
        in 11..14 -> "Selamat siang"
        in 15..17 -> "Selamat sore"
        else -> "Selamat malam"
    }
}

private fun formatCompactRupiah(amount: Long): String {
    val absVal = abs(amount)
    return when {
        absVal >= 1_000_000_000L -> String.format(Locale.US, "Rp %.2fM", amount / 1_000_000_000.0).replace('.', ',')
        absVal >= 10_000_000L -> String.format(Locale.US, "Rp %.1fjt", amount / 1_000_000.0).replace('.', ',')
        else -> formatRupiah(amount)
    }
}

private fun formatSmartRelativeDate(epochMs: Long): String {
    val calNow = Calendar.getInstance()
    val calTx = Calendar.getInstance().apply { timeInMillis = epochMs }
    val sameYear = calNow.get(Calendar.YEAR) == calTx.get(Calendar.YEAR)
    val dayDiff = calNow.get(Calendar.DAY_OF_YEAR) - calTx.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Hari ini"
        sameYear && dayDiff == 1 -> "Kemarin"
        else -> {
            val locale = Locale.Builder().setLanguage("id").setRegion("ID").build()
            SimpleDateFormat("dd MMM yy", locale).format(Date(epochMs))
        }
    }
}
