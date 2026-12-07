package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ComputedPassbookRow
import com.example.data.CooperativeAccount
import com.example.data.CooperativeThemeColor
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import com.example.data.TransactionSource
import com.example.data.computeChronologicalPassbook
import com.example.ui.components.AccountFormDialog
import com.example.ui.components.BalanceMovementChart
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.TransactionDetailDialog
import com.example.ui.components.TransactionFormDialog
import com.example.ui.components.cooperativeAccentColor
import com.example.ui.components.cooperativeCardGradient
import com.example.ui.theme.AccentEmeraldGlow
import com.example.ui.theme.AccentGoldGlow
import com.example.ui.theme.AccentGoldStart
import com.example.ui.theme.DebetTerracotta
import com.example.ui.theme.DebetTerracottaDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KreditEmerald
import com.example.ui.theme.KreditEmeraldDark
import com.example.util.formatPassbookDate
import com.example.util.formatRupiah
import com.example.util.printPassbookPdf
import java.util.Calendar

private const val PASSBOOK_PREFS_NAME = "buku_koperasi_user_prefs"
private const val KEY_SHOW_PASSBOOK_CHART = "show_passbook_chart"

private enum class PassbookFilter(val label: String) {
    ALL("Semua"),
    KREDIT("Nabung / Kredit"),
    BUNGA("Bunga"),
    DEBET("Tarik / Debet"),
    THIS_MONTH("Bulan Ini"),
    THREE_MONTHS("3 Bulan"),
    THIS_YEAR("Tahun Ini")
}

@Composable
fun PassbookScreen(
    cooperatives: List<CooperativeAccount>,
    allTransactions: List<SavingsTransaction>,
    selectedCoopId: String?,
    hideBalances: Boolean,
    isSaving: Boolean,
    onToggleHideBalances: () -> Unit,
    onSelectCoop: (String) -> Unit,
    onBack: () -> Unit,
    onUpdateTransaction: (
        account: CooperativeAccount,
        original: SavingsTransaction,
        dateEpochMs: Long,
        direction: TransactionDirection,
        amount: Long,
        description: String,
        sandiCode: String
    ) -> Unit,
    onToggleVerified: (SavingsTransaction) -> Unit,
    onDeleteTransaction: (CooperativeAccount, SavingsTransaction) -> Unit,
    onUpdateAccount: (
        accountId: String,
        name: String,
        accountNumber: String,
        ownerName: String,
        address: String,
        themeColor: CooperativeThemeColor
    ) -> Unit,
    onDeleteAccount: (CooperativeAccount) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val kreditColor = if (isDark) KreditEmeraldDark else KreditEmerald
    val bungaColor = if (isDark) AccentGoldGlow else AccentGoldStart
    val debetColor = if (isDark) DebetTerracottaDark else DebetTerracotta

    val activeAccount = cooperatives.firstOrNull { it.id == selectedCoopId } ?: cooperatives.firstOrNull()

    val chartPrefs = remember(context) {
        context.applicationContext.getSharedPreferences(PASSBOOK_PREFS_NAME, Context.MODE_PRIVATE)
    }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(PassbookFilter.ALL) }
    var newestFirst by remember { mutableStateOf(true) } // Default: tanggal terbaru di atas
    var showAccountChart by remember {
        mutableStateOf(chartPrefs.getBoolean(KEY_SHOW_PASSBOOK_CHART, true))
    }
    var editingTx by remember { mutableStateOf<SavingsTransaction?>(null) }
    var inspectingRow by remember { mutableStateOf<ComputedPassbookRow?>(null) }
    var showEditAccountDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    val setChartVisible: (Boolean) -> Unit = { visible ->
        showAccountChart = visible
        chartPrefs.edit().putBoolean(KEY_SHOW_PASSBOOK_CHART, visible).apply()
    }

    if (activeAccount == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalance,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "Belum Ada Rekening",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tambahkan rekening koperasi atau bank terlebih dahulu di halaman Rekening.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(onClick = onBack, modifier = Modifier.height(48.dp)) {
                        Text("Kembali ke Rekening")
                    }
                }
            }
        }
        return
    }

    val accountTransactions = remember(allTransactions, activeAccount.id) {
        allTransactions.filter { it.cooperativeId == activeAccount.id }
    }
    val computedRows = remember(accountTransactions) {
        computeChronologicalPassbook(accountTransactions)
    }

    val totalKredit = remember(accountTransactions) {
        accountTransactions.filter { it.directionEnum == TransactionDirection.KREDIT }.sumOf { it.amount }
    }
    val totalDebet = remember(accountTransactions) {
        accountTransactions.filter { it.directionEnum == TransactionDirection.DEBET }.sumOf { it.amount }
    }
    val liveBalance = computedRows.lastOrNull()?.computedRunningBalance ?: activeAccount.totalBalance

    val visibleRows = remember(computedRows, searchQuery, activeFilter, newestFirst) {
        val nowCal = Calendar.getInstance()
        val nowMs = nowCal.timeInMillis
        val startOfMonth = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val threeMonthsAgo = nowMs - (90L * 24L * 60L * 60L * 1000L)
        val startOfYear = Calendar.getInstance().apply {
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val q = searchQuery.trim()
        val filtered = computedRows.filter { row ->
            val tx = row.transaction
            val matchesFilter = when (activeFilter) {
                PassbookFilter.ALL -> true
                PassbookFilter.KREDIT -> tx.directionEnum == TransactionDirection.KREDIT
                PassbookFilter.BUNGA -> tx.isInterestTransaction
                PassbookFilter.DEBET -> tx.directionEnum == TransactionDirection.DEBET
                PassbookFilter.THIS_MONTH -> tx.transactionDateEpochMs >= startOfMonth
                PassbookFilter.THREE_MONTHS -> tx.transactionDateEpochMs >= threeMonthsAgo
                PassbookFilter.THIS_YEAR -> tx.transactionDateEpochMs >= startOfYear
            }
            val matchesSearch = q.isBlank() ||
                tx.description.contains(q, ignoreCase = true) ||
                formatPassbookDate(tx.transactionDateEpochMs).contains(q, ignoreCase = true) ||
                tx.amount.toString().contains(q)
            matchesFilter && matchesSearch
        }
        if (newestFirst) filtered.reversed() else filtered
    }

    val filteredDebet = remember(visibleRows) {
        visibleRows.filter { it.transaction.directionEnum == TransactionDirection.DEBET }
            .sumOf { it.transaction.amount }
    }
    val filteredKredit = remember(visibleRows) {
        visibleRows.filter { it.transaction.directionEnum == TransactionDirection.KREDIT }
            .sumOf { it.transaction.amount }
    }

    val copyNumber = {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Nomor Rekening", activeAccount.memberNumber))
        Toast.makeText(context, "Nomor rekening disalin", Toast.LENGTH_SHORT).show()
    }

    val shareSummary = {
        val summary = buildString {
            appendLine("BUKU TABUNGAN PRIBADI")
            appendLine("${activeAccount.name}")
            appendLine("No. Rekening: ${activeAccount.memberNumber}")
            if (activeAccount.branchOrLocation.isNotBlank()) {
                appendLine("Alamat: ${activeAccount.branchOrLocation}")
            }
            appendLine("Saldo Saat Ini: ${formatRupiah(liveBalance)}")
            appendLine("Total Nabung: ${formatRupiah(totalKredit)} | Total Tarik: ${formatRupiah(totalDebet)}")
            appendLine("Jumlah Mutasi: ${computedRows.size}")
            if (computedRows.isNotEmpty()) {
                appendLine()
                appendLine("5 Mutasi Terakhir:")
                computedRows.takeLast(5).forEach { row ->
                    val tx = row.transaction
                    val sign = if (tx.directionEnum == TransactionDirection.KREDIT) "+" else "-"
                    appendLine(
                        "• ${formatPassbookDate(tx.transactionDateEpochMs)} | $sign${formatRupiah(tx.amount)} | ${tx.description} (Saldo ${formatRupiah(row.computedRunningBalance)})"
                    )
                }
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Rekap Tabungan ${activeAccount.name}")
            putExtra(Intent.EXTRA_TEXT, summary)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan Rekap Tabungan"))
    }

    // Dialogs

    editingTx?.let { tx ->
        TransactionFormDialog(
            account = activeAccount,
            initial = tx,
            isSaving = isSaving,
            onDismiss = { editingTx = null },
            onConfirm = { dateMs, dir, amount, desc, sandi ->
                onUpdateTransaction(activeAccount, tx, dateMs, dir, amount, desc, sandi)
                editingTx = null
            }
        )
    }

    inspectingRow?.let { row ->
        TransactionDetailDialog(
            transaction = row.transaction,
            computedRunningBalance = row.computedRunningBalance,
            onDismiss = { inspectingRow = null },
            onEdit = {
                editingTx = row.transaction
                inspectingRow = null
            },
            onToggleVerified = {
                onToggleVerified(row.transaction)
                inspectingRow = null
            },
            onDelete = {
                onDeleteTransaction(activeAccount, row.transaction)
                inspectingRow = null
            }
        )
    }

    if (showEditAccountDialog) {
        AccountFormDialog(
            initial = activeAccount,
            defaultOwnerName = activeAccount.memberName,
            isSaving = isSaving,
            onDismiss = { showEditAccountDialog = false },
            onDeleteRequest = {
                showEditAccountDialog = false
                showDeleteAccountDialog = true
            },
            onConfirm = { name, number, owner, address, color, _ ->
                onUpdateAccount(activeAccount.id, name, number, owner, address, color)
                showEditAccountDialog = false
            }
        )
    }

    if (showDeleteAccountDialog) {
        ConfirmDeleteDialog(
            title = "Hapus Rekening?",
            message = "Rekening \"${activeAccount.name}\" (${activeAccount.memberNumber}) dan semua ${computedRows.size} mutasinya akan dihapus permanen.",
            confirmLabel = "Hapus Rekening",
            onDismiss = { showDeleteAccountDialog = false },
            onConfirm = {
                onDeleteAccount(activeAccount)
                showDeleteAccountDialog = false
                onBack()
            }
        )
    }

    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.canScrollBackward }
    }
    val pinnedElevation by animateDpAsState(
        targetValue = if (isScrolled) 4.dp else 0.dp,
        label = "passbook_pinned_elevation"
    )

    val pinnedHeaderContent: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Compact Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("passbook_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali ke daftar rekening",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = "Buku Tabungan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showEditAccountDialog = true },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("passbook_edit_account_button")
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "Edit rekening",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = { printPassbookPdf(context, activeAccount, accountTransactions) },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("passbook_print_button")
                    ) {
                        Icon(
                            Icons.Filled.Print,
                            contentDescription = "Cetak PDF",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = shareSummary,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("passbook_share_button")
                    ) {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = "Bagikan rekap",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = { showDeleteAccountDialog = true },
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("passbook_delete_account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus rekening",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Compact Account Switcher Pills
            if (cooperatives.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cooperatives.forEach { acc ->
                        val selected = acc.id == activeAccount.id
                        Surface(
                            onClick = { onSelectCoop(acc.id) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            border = BorderStroke(
                                width = if (selected) 1.dp else 0.7.dp,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            )
                        ) {
                            Text(
                                text = acc.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Compact Account Cover Card
            AccountCoverCard(
                account = activeAccount,
                balance = liveBalance,
                totalKredit = totalKredit,
                totalDebet = totalDebet,
                txCount = computedRows.size,
                hideBalances = hideBalances,
                onToggleHideBalances = onToggleHideBalances,
                onCopyNumber = copyNumber
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val pinCoverCard = maxHeight >= 500.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (pinCoverCard) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shadowElevation = pinnedElevation,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 960.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            pinnedHeaderContent()
                        }
                        if (isScrolled) {
                            HorizontalDivider(
                                thickness = 0.8.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (pinCoverCard) 8.dp else 10.dp,
                    bottom = 14.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!pinCoverCard) {
                    item(key = "pinned_header_scrollable") {
                        pinnedHeaderContent()
                    }
                }

            // Collapsible Balance Chart for this Account (smoothly folds into compact sparkline bar)
            if (accountTransactions.size >= 2) {
                item(key = "account_chart") {
                    BalanceMovementChart(
                        transactions = accountTransactions,
                        title = "Grafik Saldo Rekening",
                        hideAmounts = hideBalances,
                        isExpanded = showAccountChart,
                        onToggleExpanded = { setChartVisible(it) }
                    )
                }
            }

            // Search + Filter + Sort
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Cari tanggal, catatan, nominal...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("passbook_search_input")
                        )
                        OutlinedButton(
                            onClick = { newestFirst = !newestFirst },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("passbook_sort_toggle")
                        ) {
                            Icon(Icons.Filled.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (newestFirst) "Terbaru" else "Terlama",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PassbookFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                label = { Text(filter.label) }
                            )
                        }
                    }
                }
            }

            // Passbook Table Header + Rows + Footer (tanpa scroll kanan-kiri)
            item(key = "passbook_table") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val isWideTable = maxWidth >= 560.dp

                        Column(modifier = Modifier.fillMaxWidth()) {
                            val tablePadH = if (isWideTable) 14.dp else 12.dp
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = tablePadH, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Mutasi Buku Tabungan",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Ketuk baris untuk edit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            if (visibleRows.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (computedRows.isEmpty()) {
                                            "Belum ada catatan tabungan"
                                        } else {
                                            "Tidak ada mutasi yang cocok dengan filter"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (computedRows.isEmpty()) {
                                            "Buka tab Scan Struk di bawah untuk scan nota atau catat manual."
                                        } else {
                                            "Coba ubah kata kunci pencarian atau filter di atas."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else if (isWideTable) {
                                // Wide screen (tablet/foldable): 5 full weight columns, zero horizontal scroll
                                val wideMonoStyle = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.sp,
                                    fontFeatureSettings = "tnum"
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TableHeaderCell("TGL", TextAlign.Start, Modifier.weight(0.75f).padding(end = 6.dp))
                                    TableHeaderCell("KETERANGAN", TextAlign.Start, Modifier.weight(1.85f).padding(end = 8.dp))
                                    TableHeaderCell("DEBET", TextAlign.End, Modifier.weight(0.95f).padding(end = 10.dp))
                                    TableHeaderCell("KREDIT", TextAlign.End, Modifier.weight(0.95f).padding(end = 10.dp))
                                    TableHeaderCell("SALDO", TextAlign.End, Modifier.weight(1.05f))
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                                visibleRows.forEachIndexed { index, row ->
                                    val tx = row.transaction
                                    val isKredit = tx.directionEnum == TransactionDirection.KREDIT
                                    val isBunga = tx.isInterestTransaction
                                    val stripeBg = if (index % 2 == 1) {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    } else {
                                        Color.Transparent
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(stripeBg)
                                            .clickable { inspectingRow = row }
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                            .testTag("passbook_row_${tx.id}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = formatPassbookDate(tx.transactionDateEpochMs),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = wideMonoStyle,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.weight(0.75f).padding(end = 6.dp)
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1.85f)
                                                .padding(end = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = tx.description.ifBlank { tx.directionEnum.displayName },
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            PassbookRowBadges(
                                                tx = tx,
                                                kreditColor = kreditColor,
                                                bungaColor = bungaColor,
                                                showInterestBadge = true
                                            )
                                        }
                                        Text(
                                            text = when {
                                                isKredit -> "-"
                                                hideBalances -> "••••"
                                                else -> formatRupiah(tx.amount, includePrefix = false)
                                            },
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = wideMonoStyle,
                                            fontWeight = if (!isKredit) FontWeight.Bold else FontWeight.Normal,
                                            color = if (!isKredit) debetColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(0.95f).padding(end = 10.dp)
                                        )
                                        Text(
                                            text = when {
                                                !isKredit -> "-"
                                                hideBalances -> "••••"
                                                else -> formatRupiah(tx.amount, includePrefix = false)
                                            },
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = wideMonoStyle,
                                            fontWeight = if (isKredit) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                isBunga -> bungaColor
                                                isKredit -> kreditColor
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            },
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(0.95f).padding(end = 10.dp)
                                        )
                                        Text(
                                            text = if (hideBalances) "••••••" else formatRupiah(row.computedRunningBalance, includePrefix = false),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            style = wideMonoStyle,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1.05f)
                                        )
                                    }

                                    if (index < visibleRows.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.4f else 0.55f))
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "TOTAL (${visibleRows.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(2.6f).padding(end = 8.dp)
                                    )
                                    Text(
                                        text = if (hideBalances) "••••" else formatRupiah(filteredDebet, includePrefix = false),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = wideMonoStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = debetColor,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.weight(0.95f).padding(end = 10.dp)
                                    )
                                    Text(
                                        text = if (hideBalances) "••••" else formatRupiah(filteredKredit, includePrefix = false),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = wideMonoStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = kreditColor,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.weight(0.95f).padding(end = 10.dp)
                                    )
                                    Text(
                                        text = if (hideBalances) "••••••" else formatRupiah(liveBalance, includePrefix = false),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = wideMonoStyle,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.weight(1.05f)
                                    )
                                }
                            } else {
                                // Phone portrait: strictly aligned 3-column ledger grid (ZERO horizontal scroll)
                                val colDateWeight = 0.86f
                                val colAmountWeight = 1.10f
                                val colBalanceWeight = 1.04f
                                val ledgerNumberStyle = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.sp,
                                    fontFeatureSettings = "tnum"
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TableHeaderCell(
                                        text = "TGL",
                                        align = TextAlign.Start,
                                        modifier = Modifier.weight(colDateWeight).padding(end = 4.dp)
                                    )
                                    TableHeaderCell(
                                        text = "DEBET / KREDIT",
                                        align = TextAlign.End,
                                        modifier = Modifier.weight(colAmountWeight).padding(end = 12.dp)
                                    )
                                    TableHeaderCell(
                                        text = "SALDO",
                                        align = TextAlign.End,
                                        modifier = Modifier.weight(colBalanceWeight)
                                    )
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                                visibleRows.forEachIndexed { index, row ->
                                    val tx = row.transaction
                                    val isKredit = tx.directionEnum == TransactionDirection.KREDIT
                                    val isBunga = tx.isInterestTransaction
                                    val amountColor = when {
                                        isBunga -> bungaColor
                                        isKredit -> kreditColor
                                        else -> debetColor
                                    }
                                    val stripeBg = if (index % 2 == 1) {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    } else {
                                        Color.Transparent
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(stripeBg)
                                            .clickable { inspectingRow = row }
                                            .padding(horizontal = 12.dp, vertical = 9.dp)
                                            .testTag("passbook_row_${tx.id}"),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        // Line 1: All three tabular values aligned on one crisp horizontal line
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = formatPassbookDate(tx.transactionDateEpochMs),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = ledgerNumberStyle,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.Start,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier
                                                    .weight(colDateWeight)
                                                    .padding(end = 4.dp)
                                            )

                                            Text(
                                                text = if (hideBalances) {
                                                    "••••"
                                                } else {
                                                    (if (isKredit) "+" else "-") +
                                                        formatRupiah(tx.amount, includePrefix = false)
                                                },
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = ledgerNumberStyle,
                                                fontWeight = FontWeight.Bold,
                                                color = amountColor,
                                                textAlign = TextAlign.End,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(colAmountWeight)
                                                    .padding(end = 12.dp)
                                            )

                                            Text(
                                                text = if (hideBalances) {
                                                    "••••••"
                                                } else {
                                                    formatRupiah(row.computedRunningBalance, includePrefix = false)
                                                },
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = ledgerNumberStyle,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                textAlign = TextAlign.End,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(colBalanceWeight)
                                            )
                                        }

                                        // Line 2: Description left + direction tag & OCR/verified indicators flush right
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = tx.description.ifBlank { tx.directionEnum.displayName },
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 11.5.sp,
                                                    lineHeight = 15.sp
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = amountColor.copy(alpha = 0.13f)
                                                ) {
                                                    Text(
                                                        text = when {
                                                            isBunga -> "Bunga"
                                                            isKredit -> "Kredit"
                                                            else -> "Debet"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontSize = 9.5.sp,
                                                            lineHeight = 12.sp
                                                        ),
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = amountColor,
                                                        maxLines = 1,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                                PassbookRowBadges(tx = tx, kreditColor = kreditColor)
                                            }
                                        }
                                    }

                                    if (index < visibleRows.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                                // Compact Footer Total Row (balanced 3-column grid with vertical hairlines)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.4f else 0.55f))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "RINGKASAN (${visibleRows.size} MUTASI)",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            letterSpacing = 0.4.sp
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    val footerNumberStyle = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        fontFeatureSettings = "tnum"
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.Start,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "Total Debet",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = if (hideBalances) "••••" else formatRupiah(filteredDebet, includePrefix = false),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = footerNumberStyle,
                                                fontWeight = FontWeight.Bold,
                                                color = debetColor,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .padding(horizontal = 8.dp)
                                                .width(1.dp)
                                                .height(22.dp)
                                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                                        )
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "Total Kredit",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = if (hideBalances) "••••" else formatRupiah(filteredKredit, includePrefix = false),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = footerNumberStyle,
                                                fontWeight = FontWeight.Bold,
                                                color = kreditColor,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .padding(horizontal = 8.dp)
                                                .width(1.dp)
                                                .height(22.dp)
                                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                                        )
                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "Saldo Akhir",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = if (hideBalances) "••••••" else formatRupiah(liveBalance, includePrefix = false),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = footerNumberStyle,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

                item(key = "bottom_space") { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun PassbookRowBadges(
    tx: SavingsTransaction,
    kreditColor: Color,
    bungaColor: Color = kreditColor,
    showInterestBadge: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showInterestBadge && tx.isInterestTransaction) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = bungaColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "Bunga",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 11.sp
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = bungaColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
        if (tx.sourceEnum == TransactionSource.SCAN_STRUK) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DocumentScanner,
                    contentDescription = "Scan Struk",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = "OCR",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        lineHeight = 12.sp
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1
                )
            }
        }
        if (tx.isSampleTransaction) {
            Text(
                text = "contoh",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        if (tx.verified) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Cocok",
                tint = kreditColor,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    align: TextAlign,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        fontFamily = JetBrainsMonoFontFamily,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.5.sp,
            letterSpacing = 0.4.sp,
            fontFeatureSettings = "tnum"
        ),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
    )
}

@Composable
private fun AccountCoverCard(
    account: CooperativeAccount,
    balance: Long,
    totalKredit: Long,
    totalDebet: Long,
    txCount: Int,
    hideBalances: Boolean,
    onToggleHideBalances: () -> Unit,
    onCopyNumber: () -> Unit
) {
    val glow = cooperativeAccentColor(account.themeColor, dark = true)
    val metaDetails = remember(account.memberName, account.branchOrLocation) {
        listOf(account.memberName.trim(), account.branchOrLocation.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" • ")
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, glow.copy(alpha = 0.45f)),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(cooperativeCardGradient(account.themeColor))
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glow.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.92f, size.height * 0.12f),
                        radius = size.width * 0.45f
                    ),
                    radius = size.width * 0.45f,
                    center = Offset(size.width * 0.92f, size.height * 0.12f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.07f),
                    radius = size.width * 0.30f,
                    center = Offset(size.width * 0.96f, size.height * 0.08f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Row 1: Account name + Contoh pill + account number + visibility toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = account.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (account.isSampleAccount) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.White.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "Contoh",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .clickable(onClick = onCopyNumber)
                                    .padding(vertical = 1.dp)
                                    .testTag("passbook_copy_account_number")
                            ) {
                                Text(
                                    text = account.memberNumber,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Salin nomor rekening",
                                    tint = glow,
                                    modifier = Modifier.size(11.dp)
                                )
                            }

                            if (metaDetails.isNotEmpty()) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.55f)
                                )
                                Icon(
                                    imageVector = if (account.memberName.isNotBlank()) Icons.Filled.Person else Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = metaDetails,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.80f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onToggleHideBalances,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (hideBalances) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (hideBalances) "Tampilkan saldo" else "Sembunyikan saldo",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Row 2: Compact Balance line (true baseline alignment)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (hideBalances) "Rp ••••••••" else formatRupiah(balance),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 21.sp,
                            lineHeight = 25.sp,
                            letterSpacing = (-0.3).sp,
                            fontFeatureSettings = "tnum"
                        ),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .alignByBaseline()
                    )
                    Text(
                        text = "SALDO SAAT INI",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            letterSpacing = 0.4.sp
                        ),
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        modifier = Modifier.alignByBaseline()
                    )
                }

                // Row 3: Unified compact stat strip (Nabung | Tarik | Mutasi — balanced start/center/end)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.24f),
                    border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CoverStatItem(
                            label = "Nabung",
                            value = if (hideBalances) "••••" else formatRupiah(totalKredit, false),
                            color = AccentEmeraldGlow,
                            align = Alignment.Start,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .width(1.dp)
                                .height(20.dp)
                                .background(Color.White.copy(alpha = 0.16f))
                        )
                        CoverStatItem(
                            label = "Tarik",
                            value = if (hideBalances) "••••" else formatRupiah(totalDebet, false),
                            color = DebetTerracottaDark,
                            align = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .width(1.dp)
                                .height(20.dp)
                                .background(Color.White.copy(alpha = 0.16f))
                        )
                        CoverStatItem(
                            label = "Mutasi",
                            value = "$txCount kali",
                            color = Color.White,
                            align = Alignment.End,
                            modifier = Modifier.weight(0.85f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverStatItem(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    align: Alignment.Horizontal = Alignment.Start
) {
    Column(
        modifier = modifier,
        horizontalAlignment = align
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.sp),
            color = Color.White.copy(alpha = 0.70f),
            maxLines = 1
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                fontFeatureSettings = "tnum"
            ),
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
