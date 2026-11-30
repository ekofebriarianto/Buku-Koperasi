package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CooperativeAccount
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import com.example.ui.components.TransactionDetailDialog
import com.example.ui.components.cooperativeAccentColor
import com.example.ui.theme.DebetTerracotta
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KreditEmerald
import com.example.util.formatRupiah
import com.example.util.printPassbookPdf
import java.util.Calendar

enum class PassbookPeriodFilter(val label: String) {
    ALL("Semua"),
    THIS_MONTH("Bulan Ini"),
    THREE_MONTHS("3 Bulan"),
    THIS_YEAR("Tahun Ini")
}

@Composable
fun PassbookScreen(
    cooperatives: List<CooperativeAccount>,
    allTransactions: List<SavingsTransaction>,
    selectedCoopId: String?,
    onSelectCoop: (String) -> Unit,
    onBack: (() -> Unit)?,
    onToggleVerified: (SavingsTransaction) -> Unit,
    onDeleteTransaction: (CooperativeAccount, SavingsTransaction) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeCoop = remember(cooperatives, selectedCoopId) {
        cooperatives.firstOrNull { it.id == selectedCoopId } ?: cooperatives.firstOrNull()
    }

    var searchQuery by remember { mutableStateOf("") }
    var periodFilter by remember { mutableStateOf(PassbookPeriodFilter.ALL) }
    var directionFilter by remember { mutableStateOf<TransactionDirection?>(null) }
    var inspectedTx by remember { mutableStateOf<SavingsTransaction?>(null) }

    val coopTransactions = remember(allTransactions, activeCoop?.id) {
        if (activeCoop == null) emptyList()
        else allTransactions
            .filter { it.cooperativeId == activeCoop.id }
            .sortedBy { it.transactionDateEpochMs }
    }

    val filteredTransactions = remember(coopTransactions, searchQuery, periodFilter, directionFilter) {
        val now = Calendar.getInstance()
        val cutoffMs = when (periodFilter) {
            PassbookPeriodFilter.ALL -> 0L
            PassbookPeriodFilter.THIS_MONTH -> (now.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
            }.timeInMillis
            PassbookPeriodFilter.THREE_MONTHS -> (now.clone() as Calendar).apply {
                add(Calendar.MONTH, -3)
            }.timeInMillis
            PassbookPeriodFilter.THIS_YEAR -> (now.clone() as Calendar).apply {
                set(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
            }.timeInMillis
        }

        coopTransactions.filter { tx ->
            val matchesTime = tx.transactionDateEpochMs >= cutoffMs
            val matchesDir = directionFilter == null || tx.directionEnum == directionFilter
            val q = searchQuery.trim()
            val matchesSearch = q.isEmpty() ||
                tx.description.contains(q, ignoreCase = true) ||
                tx.sandiCode.contains(q, ignoreCase = true) ||
                tx.dateLabel.contains(q, ignoreCase = true)
            matchesTime && matchesDir && matchesSearch
        }
    }

    val horizontalTableScroll = rememberScrollState()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (activeCoop == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Belum ada koperasi untuk ditampilkan.",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Tambahkan koperasi terlebih dahulu di halaman Beranda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val accent = cooperativeAccentColor(activeCoop.themeColor)

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 880.dp)
                    .fillMaxSize()
            ) {
                // Cooperative switcher & back button
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onBack != null) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Kembali"
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            cooperatives.forEach { coop ->
                                FilterChip(
                                    selected = coop.id == activeCoop.id,
                                    onClick = { onSelectCoop(coop.id) },
                                    label = { Text(coop.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                }

                // Official Passbook Header Card (Buku Tabungan Real)
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.5f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("passbook_header_card")
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.logo_koperasi_tingwe),
                                        contentDescription = "Cap Koperasi",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                    )
                                    Column {
                                        Text(
                                            text = "BUKU TABUNGAN ANGGOTA",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent
                                        )
                                        Text(
                                            text = activeCoop.name,
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = activeCoop.branchOrLocation.ifBlank { "Unit Koperasi" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 12.dp),
                                color = accent.copy(alpha = 0.25f)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Nama Anggota",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = activeCoop.memberName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "No. Rekening / Anggota",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = activeCoop.memberNumber,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = accent
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Surface(
                                color = accent.copy(alpha = 0.09f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "SALDO TERCETAK",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = accent
                                        )
                                        Text(
                                            text = formatRupiah(activeCoop.totalBalance),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = accent
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Pokok ${formatRupiah(activeCoop.simpananPokok)} • Wajib ${formatRupiah(activeCoop.simpananWajib)} • Sukarela ${formatRupiah(activeCoop.tabunganSukarela)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Search, Filter & Print Toolbar
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Cari catatan / sandi...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("passbook_search_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    printPassbookPdf(context, activeCoop, filteredTransactions)
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .height(54.dp)
                                    .testTag("print_passbook_button")
                            ) {
                                Icon(Icons.Filled.Print, contentDescription = "Cetak PDF Buku Tabungan", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cetak")
                            }
                            OutlinedButton(
                                onClick = {
                                    val summary = buildShareSummary(activeCoop, filteredTransactions)
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Mutasi ${activeCoop.name}")
                                        putExtra(Intent.EXTRA_TEXT, summary)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Bagikan Mutasi Buku Tabungan"))
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier.height(54.dp)
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Bagikan ringkasan", modifier = Modifier.size(18.dp))
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PassbookPeriodFilter.entries.forEach { pf ->
                                FilterChip(
                                    selected = periodFilter == pf,
                                    onClick = { periodFilter = pf },
                                    label = { Text(pf.label) }
                                )
                            }
                            FilterChip(
                                selected = directionFilter == TransactionDirection.KREDIT,
                                onClick = {
                                    directionFilter = if (directionFilter == TransactionDirection.KREDIT) null else TransactionDirection.KREDIT
                                },
                                label = { Text("Kredit (Setor)") }
                            )
                            FilterChip(
                                selected = directionFilter == TransactionDirection.DEBET,
                                onClick = {
                                    directionFilter = if (directionFilter == TransactionDirection.DEBET) null else TransactionDirection.DEBET
                                },
                                label = { Text("Debet (Tarik)") }
                            )
                        }
                    }
                }

                // Passbook Ruled Ledger Table Header
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(horizontalTableScroll)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LedgerHeaderCell("TGL", 76.dp)
                            LedgerHeaderCell("SANDI & KETERANGAN", 200.dp)
                            LedgerHeaderCell("DEBET", 104.dp, TextAlign.End)
                            LedgerHeaderCell("KREDIT", 104.dp, TextAlign.End)
                            LedgerHeaderCell("SALDO", 118.dp, TextAlign.End)
                            LedgerHeaderCell("PARAF", 64.dp, TextAlign.Center)
                        }
                    }
                }

                // Ledger Rows
                if (filteredTransactions.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Tidak ada mutasi pada periode/filter ini.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }
                } else {
                    itemsIndexed(filteredTransactions, key = { _, tx -> tx.id }) { index, tx ->
                        val rowBg = if (index % 2 == 0) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        }
                        val isKredit = tx.directionEnum == TransactionDirection.KREDIT

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(rowBg)
                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                .clickable { inspectedTx = tx }
                                .testTag("passbook_row_${tx.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(horizontalTableScroll)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tx.dateLabel,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(76.dp)
                                )

                                Row(
                                    modifier = Modifier.width(200.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = (if (isKredit) KreditEmerald else DebetTerracotta).copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = tx.sandiCode.take(4),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isKredit) KreditEmerald else DebetTerracotta,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = tx.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!tx.receiptImageLocalUri.isNullOrBlank()) {
                                        Icon(
                                            imageVector = Icons.Filled.AttachFile,
                                            contentDescription = "Ada lampiran struk",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = if (!isKredit) formatRupiah(tx.amount, false) else "-",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (!isKredit) FontWeight.SemiBold else FontWeight.Normal,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (!isKredit) DebetTerracotta else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(104.dp)
                                )

                                Text(
                                    text = if (isKredit) formatRupiah(tx.amount, false) else "-",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (isKredit) FontWeight.SemiBold else FontWeight.Normal,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isKredit) KreditEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(104.dp)
                                )

                                Text(
                                    text = formatRupiah(tx.runningBalance, false),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(118.dp)
                                )

                                Box(
                                    modifier = Modifier.width(64.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    IconButton(
                                        onClick = { onToggleVerified(tx) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (tx.verified) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                            contentDescription = if (tx.verified) "Sudah diparaf" else "Paraf mutasi",
                                            tint = if (tx.verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Tip: Ketuk baris mutasi untuk melihat detail lengkap atau foto bukti struk. Geser tabel ke samping jika layar sempit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
                    )
                }
            }
        }
    }

    val activeTx = inspectedTx
    if (activeTx != null && activeCoop != null) {
        TransactionDetailDialog(
            transaction = activeTx,
            cooperative = activeCoop,
            onDismiss = { inspectedTx = null },
            onToggleVerified = { tx ->
                onToggleVerified(tx)
                inspectedTx = tx.copy(verified = !tx.verified)
            },
            onOpenPassbook = { inspectedTx = null },
            onDelete = { coop, tx ->
                inspectedTx = null
                onDeleteTransaction(coop, tx)
            }
        )
    }
}

@Composable
private fun LedgerHeaderCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    align: TextAlign = TextAlign.Start
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        textAlign = align,
        modifier = Modifier.width(width)
    )
}

private fun buildShareSummary(
    coop: CooperativeAccount,
    transactions: List<SavingsTransaction>
): String {
    val sb = StringBuilder()
    sb.appendLine("BUKU TABUNGAN ANGGOTA")
    sb.appendLine("${coop.name} (${coop.memberNumber})")
    sb.appendLine("Anggota: ${coop.memberName}")
    sb.appendLine("Total Saldo: ${formatRupiah(coop.totalBalance)}")
    sb.appendLine("Rincian: Pokok ${formatRupiah(coop.simpananPokok)} | Wajib ${formatRupiah(coop.simpananWajib)} | Sukarela ${formatRupiah(coop.tabunganSukarela)}")
    sb.appendLine("--------------------------------")
    transactions.takeLast(15).forEach { tx ->
        val sign = if (tx.directionEnum == TransactionDirection.KREDIT) "+" else "-"
        sb.appendLine("${tx.dateLabel} [${tx.sandiCode}] $sign${formatRupiah(tx.amount)} | ${tx.description} (Saldo: ${formatRupiah(tx.runningBalance)})")
    }
    return sb.toString()
}
