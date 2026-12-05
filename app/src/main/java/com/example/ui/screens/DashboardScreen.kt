package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.CooperativeAccount
import com.example.data.CooperativeThemeColor
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import com.example.data.computeChronologicalPassbook
import com.example.ui.UiState
import com.example.ui.components.AccountFormDialog
import com.example.ui.components.BalanceMovementChart
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.TransactionDetailDialog
import com.example.ui.components.TransactionFormDialog
import com.example.ui.components.cooperativeAccentColor
import com.example.ui.components.cooperativeCardGradient
import com.example.ui.theme.AccentCyanGlow
import com.example.ui.theme.AccentEmeraldGlow
import com.example.ui.theme.DebetTerracotta
import com.example.ui.theme.DebetTerracottaDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KreditEmerald
import com.example.ui.theme.KreditEmeraldDark
import com.example.ui.theme.VaultMidnightEnd
import com.example.ui.theme.VaultMidnightMid
import com.example.ui.theme.VaultMidnightStart
import com.example.update.AppReleaseInfo
import com.example.util.formatFullDate
import com.example.util.formatPassbookDate
import com.example.util.formatRupiah

@Composable
fun DashboardScreen(
    cooperativesState: UiState<List<CooperativeAccount>>,
    transactionsState: UiState<List<SavingsTransaction>>,
    memberDisplayName: String,
    hideBalances: Boolean,
    isSaving: Boolean,
    onToggleHideBalances: () -> Unit,
    onOpenPassbook: (accountId: String) -> Unit,
    onNavigateToScan: (manualMode: Boolean) -> Unit,
    onAddAccount: (
        name: String,
        accountNumber: String,
        ownerName: String,
        address: String,
        themeColor: CooperativeThemeColor,
        initialBalance: Long
    ) -> Unit,
    onUpdateAccount: (
        accountId: String,
        name: String,
        accountNumber: String,
        ownerName: String,
        address: String,
        themeColor: CooperativeThemeColor
    ) -> Unit,
    onDeleteAccount: (CooperativeAccount) -> Unit,
    onDeleteAllSampleData: () -> Unit,
    onLoadSampleData: () -> Unit,
    onUpdateTransaction: (
        account: CooperativeAccount,
        original: SavingsTransaction,
        dateMs: Long,
        direction: TransactionDirection,
        amount: Long,
        description: String,
        sandiCode: String
    ) -> Unit,
    onToggleTransactionVerified: (SavingsTransaction) -> Unit,
    onDeleteTransaction: (CooperativeAccount, SavingsTransaction) -> Unit,
    availableUpdate: AppReleaseInfo?,
    hasUnseenWhatsNew: Boolean,
    onOpenUpdateDialog: () -> Unit,
    onOpenBackupDialog: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()

    var showAddDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<CooperativeAccount?>(null) }
    var deletingAccount by remember { mutableStateOf<CooperativeAccount?>(null) }
    var askDeleteAllSamples by remember { mutableStateOf(false) }
    var inspectingTx by remember { mutableStateOf<SavingsTransaction?>(null) }
    var editingTx by remember { mutableStateOf<Pair<CooperativeAccount, SavingsTransaction>?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val accounts = (cooperativesState as? UiState.Success)?.data.orEmpty()
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()

    val txByAccount = remember(transactions) { transactions.groupBy { it.cooperativeId } }
    val runningBalanceMap = remember(txByAccount) {
        buildMap<String, Long> {
            txByAccount.values.forEach { list ->
                computeChronologicalPassbook(list).forEach { row ->
                    put(row.transaction.id, row.computedRunningBalance)
                }
            }
        }
    }

    val totalCombinedBalance = remember(accounts) { accounts.sumOf { it.totalBalance } }
    val totalKredit = remember(transactions) {
        transactions.filter { it.directionEnum == TransactionDirection.KREDIT }.sumOf { it.amount }
    }
    val totalDebet = remember(transactions) {
        transactions.filter { it.directionEnum == TransactionDirection.DEBET }.sumOf { it.amount }
    }
    val hasSampleData = remember(accounts) { accounts.any { it.isSampleAccount } }
    val filteredAccounts = remember(accounts, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) accounts
        else accounts.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.memberNumber.contains(q, ignoreCase = true) ||
                it.branchOrLocation.contains(q, ignoreCase = true)
        }
    }
    val recentTransactions = remember(transactions) {
        transactions.sortedByDescending { it.transactionDateEpochMs }.take(6)
    }

    val copyAccountNumber = { number: String ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Nomor Rekening", number))
        Toast.makeText(context, "Nomor rekening disalin: $number", Toast.LENGTH_SHORT).show()
    }

    // Dialogs
    if (showAddDialog) {
        AccountFormDialog(
            defaultOwnerName = memberDisplayName,
            isSaving = isSaving,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, number, owner, address, color, initialBal ->
                onAddAccount(name, number, owner, address, color, initialBal)
                showAddDialog = false
            }
        )
    }

    editingAccount?.let { acc ->
        AccountFormDialog(
            initial = acc,
            defaultOwnerName = memberDisplayName,
            isSaving = isSaving,
            onDismiss = { editingAccount = null },
            onDeleteRequest = {
                editingAccount = null
                deletingAccount = acc
            },
            onConfirm = { name, number, owner, address, color, _ ->
                onUpdateAccount(acc.id, name, number, owner, address, color)
                editingAccount = null
            }
        )
    }

    deletingAccount?.let { acc ->
        ConfirmDeleteDialog(
            title = "Hapus Rekening?",
            message = "Rekening \"${acc.name}\" (${acc.memberNumber}) beserta seluruh riwayat tabungannya akan dihapus permanen.",
            confirmLabel = "Hapus Rekening",
            onDismiss = { deletingAccount = null },
            onConfirm = {
                onDeleteAccount(acc)
                deletingAccount = null
            }
        )
    }

    if (askDeleteAllSamples) {
        ConfirmDeleteDialog(
            title = "Hapus Semua Data Contoh?",
            message = "Semua rekening contoh dan riwayat mutasi bawaannya akan dihapus. Data rekening pribadi Anda tidak terpengaruh.",
            confirmLabel = "Hapus Contoh",
            onDismiss = { askDeleteAllSamples = false },
            onConfirm = {
                onDeleteAllSampleData()
                askDeleteAllSamples = false
            }
        )
    }

    inspectingTx?.let { tx ->
        val parentAcc = accounts.firstOrNull { it.id == tx.cooperativeId }
        TransactionDetailDialog(
            transaction = tx,
            computedRunningBalance = runningBalanceMap[tx.id],
            onDismiss = { inspectingTx = null },
            onEdit = {
                inspectingTx = null
                if (parentAcc != null) editingTx = parentAcc to tx
            },
            onToggleVerified = {
                onToggleTransactionVerified(tx)
                inspectingTx = null
            },
            onDelete = {
                if (parentAcc != null) onDeleteTransaction(parentAcc, tx)
                inspectingTx = null
            }
        )
    }

    editingTx?.let { (acc, tx) ->
        TransactionFormDialog(
            account = acc,
            initial = tx,
            isSaving = isSaving,
            onDismiss = { editingTx = null },
            onConfirm = { dateMs, dir, amount, desc, sandi ->
                onUpdateTransaction(acc, tx, dateMs, dir, amount, desc, sandi)
                editingTx = null
            }
        )
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 720.dp

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 960.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top App Header
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.logo_koperasi_tingwe),
                            contentDescription = "Logo Buku Koperasi",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Buku Koperasi",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Tabungan Pribadi • $memberDisplayName",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenBackupDialog,
                            modifier = Modifier.testTag("header_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Backup,
                                contentDescription = "Backup & Restore",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        Surface(
                            onClick = onOpenUpdateDialog,
                            shape = RoundedCornerShape(999.dp),
                            color = if (availableUpdate != null || hasUnseenWhatsNew) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("version_pill_button")
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (availableUpdate != null || hasUnseenWhatsNew) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.testTag("dashboard_menu_button")
                            ) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Menu lainnya")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Filled.Backup, contentDescription = null) },
                                    text = { Text("Backup & Restore") },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenBackupDialog()
                                    },
                                    modifier = Modifier.testTag("menu_backup_restore_item")
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Filled.Restore, contentDescription = null) },
                                    text = { Text("Muat Data Contoh") },
                                    onClick = {
                                        menuExpanded = false
                                        onLoadSampleData()
                                    }
                                )
                                if (hasSampleData) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.DeleteSweep,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        text = {
                                            Text(
                                                "Hapus Semua Contoh",
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            askDeleteAllSamples = true
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
                                    text = { Text("Cek Update & Changelog") },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenUpdateDialog()
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                                    text = { Text("Keluar Akun Google") },
                                    onClick = {
                                        menuExpanded = false
                                        onSignOut()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Update Banner
            if (availableUpdate != null) {
                item(key = "update_banner") {
                    Surface(
                        onClick = onOpenUpdateDialog,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_available_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Update v${availableUpdate.versionName} tersedia",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Ketuk untuk melihat apa yang baru & unduh APK.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Hero Combined Balance Vault Card
            item(key = "hero_balance") {
                FuturisticVaultHeroCard(
                    totalBalance = totalCombinedBalance,
                    totalKredit = totalKredit,
                    totalDebet = totalDebet,
                    accountCount = accounts.size,
                    hideBalances = hideBalances,
                    onToggleHideBalances = onToggleHideBalances,
                    onScanClick = { onNavigateToScan(false) },
                    onAddAccountClick = { showAddDialog = true }
                )
            }

            // Slim Sample Data Notice Banner
            if (hasSampleData) {
                item(key = "sample_banner") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (isDark) 0.55f else 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Ada rekening contoh — bisa diedit atau dihapus semua.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { askDeleteAllSamples = true },
                                enabled = !isSaving,
                                modifier = Modifier.testTag("delete_all_samples_button")
                            ) {
                                Text(
                                    text = "Hapus Contoh",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // Section Header: Daftar Rekening
            item(key = "accounts_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Daftar Rekening",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Ketuk rekening untuk buka buku tabungan & input mutasi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { showAddDialog = true },
                            modifier = Modifier.testTag("header_add_account_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tambah", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (accounts.size > 3) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Cari nama bank/koperasi, nomor, alamat...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_account_input")
                        )
                    }
                }
            }

            // Accounts List / States
            when (cooperativesState) {
                is UiState.Loading -> {
                    item(key = "loading_accounts") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is UiState.Error -> {
                    item(key = "error_accounts") {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = cooperativesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (accounts.isEmpty()) {
                        item(key = "empty_accounts") {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.AccountBalance,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Belum Ada Rekening Tabungan",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Tambahkan rekening koperasi atau bank tempat Anda menabung, atau muat data contoh untuk mencoba.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = { showAddDialog = true },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("empty_add_account_button")
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Tambah Rekening")
                                        }
                                        OutlinedButton(
                                            onClick = onLoadSampleData,
                                            enabled = !isSaving,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("empty_load_sample_button")
                                        ) {
                                            Text("Muat Contoh")
                                        }
                                    }
                                    TextButton(
                                        onClick = onOpenBackupDialog,
                                        enabled = !isSaving,
                                        modifier = Modifier.testTag("empty_restore_backup_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Backup,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Restore dari File Backup (.json)")
                                    }
                                }
                            }
                        }
                    } else if (isWide) {
                        val pairs = filteredAccounts.chunked(2)
                        items(pairs, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { acc ->
                                    val accTxs = txByAccount[acc.id].orEmpty()
                                    AccountPassbookCard(
                                        account = acc,
                                        txCount = accTxs.size,
                                        lastTxEpochMs = accTxs.maxOfOrNull { it.transactionDateEpochMs },
                                        hideBalances = hideBalances,
                                        onClick = { onOpenPassbook(acc.id) },
                                        onCopyNumber = { copyAccountNumber(acc.memberNumber) },
                                        onEdit = { editingAccount = acc },
                                        onDelete = { deletingAccount = acc },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    } else {
                        items(filteredAccounts, key = { it.id }) { acc ->
                            val accTxs = txByAccount[acc.id].orEmpty()
                            AccountPassbookCard(
                                account = acc,
                                txCount = accTxs.size,
                                lastTxEpochMs = accTxs.maxOfOrNull { it.transactionDateEpochMs },
                                hideBalances = hideBalances,
                                onClick = { onOpenPassbook(acc.id) },
                                onCopyNumber = { copyAccountNumber(acc.memberNumber) },
                                onEdit = { editingAccount = acc },
                                onDelete = { deletingAccount = acc }
                            )
                        }
                    }
                }
            }

            // Combined Balance Growth Chart
            if (transactions.size >= 2) {
                item(key = "growth_chart") {
                    BalanceMovementChart(
                        transactions = transactions,
                        title = "Tren Saldo Gabungan",
                        hideAmounts = hideBalances
                    )
                }
            }

            // Recent Activity
            if (recentTransactions.isNotEmpty()) {
                item(key = "recent_header") {
                    Text(
                        text = "Aktivitas Terbaru",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(recentTransactions, key = { "recent_${it.id}" }) { tx ->
                    val isKredit = tx.directionEnum == TransactionDirection.KREDIT
                    val amtColor = if (isKredit) {
                        if (isDark) KreditEmeraldDark else KreditEmerald
                    } else {
                        if (isDark) DebetTerracottaDark else DebetTerracotta
                    }
                    Surface(
                        onClick = { inspectingTx = tx },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recent_tx_${tx.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = amtColor.copy(alpha = 0.14f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isKredit) {
                                            Icons.AutoMirrored.Filled.TrendingUp
                                        } else {
                                            Icons.AutoMirrored.Filled.TrendingDown
                                        },
                                        contentDescription = tx.directionEnum.shortLabel,
                                        tint = amtColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.description.ifBlank { tx.directionEnum.displayName },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${tx.cooperativeName} • ${formatFullDate(tx.transactionDateEpochMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (hideBalances) {
                                        "Rp ••••"
                                    } else {
                                        (if (isKredit) "+" else "-") + formatRupiah(tx.amount)
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = amtColor
                                )
                                Text(
                                    text = tx.directionEnum.shortLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun FuturisticVaultHeroCard(
    totalBalance: Long,
    totalKredit: Long,
    totalDebet: Long,
    accountCount: Int,
    hideBalances: Boolean,
    onToggleHideBalances: () -> Unit,
    onScanClick: () -> Unit,
    onAddAccountClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, AccentEmeraldGlow.copy(alpha = 0.35f)),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(VaultMidnightStart, VaultMidnightMid, VaultMidnightEnd)
                    )
                )
        ) {
            // Subtle luminous radial aura & geometric arcs
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AccentEmeraldGlow.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.14f),
                        radius = size.width * 0.55f
                    ),
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.88f, size.height * 0.14f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AccentCyanGlow.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.1f, size.height * 0.92f),
                        radius = size.width * 0.45f
                    ),
                    radius = size.width * 0.45f,
                    center = Offset(size.width * 0.1f, size.height * 0.92f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.05f),
                    radius = size.width * 0.36f,
                    center = Offset(size.width * 0.96f, size.height * 0.08f),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = AccentEmeraldGlow.copy(alpha = 0.08f),
                    radius = size.width * 0.52f,
                    center = Offset(size.width * 0.96f, size.height * 0.08f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "TOTAL SALDO GABUNGAN",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.72f),
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = AccentEmeraldGlow.copy(alpha = 0.18f),
                            border = BorderStroke(0.8.dp, AccentEmeraldGlow.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "$accountCount Rekening",
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentEmeraldGlow,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleHideBalances,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("toggle_hide_balance_button")
                    ) {
                        Icon(
                            imageVector = if (hideBalances) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (hideBalances) "Tampilkan saldo" else "Sembunyikan saldo",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                Text(
                    text = if (hideBalances) "Rp ••••••••" else formatRupiah(totalBalance),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("hero_total_balance_text")
                )

                // Mini stat row (Total Setor & Total Tarik)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroMiniStat(
                        label = "Total Nabung",
                        value = if (hideBalances) "Rp ••••" else formatRupiah(totalKredit),
                        accent = AccentEmeraldGlow,
                        modifier = Modifier.weight(1f)
                    )
                    HeroMiniStat(
                        label = "Total Tarik",
                        value = if (hideBalances) "Rp ••••" else formatRupiah(totalDebet),
                        accent = DebetTerracottaDark,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Primary Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onScanClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentEmeraldGlow,
                            contentColor = VaultMidnightStart
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("hero_scan_button")
                    ) {
                        Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scan Struk", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onAddAccountClick,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("hero_add_account_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Rekening", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMiniStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.06f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.12f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.68f)
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AccountPassbookCard(
    account: CooperativeAccount,
    txCount: Int,
    lastTxEpochMs: Long?,
    hideBalances: Boolean,
    onClick: () -> Unit,
    onCopyNumber: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val accent = cooperativeAccentColor(account.themeColor, dark = isDark)
    val glow = cooperativeAccentColor(account.themeColor, dark = true)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = if (isDark) 0.42f else 0.28f)),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("account_card_${account.id}")
    ) {
        Column {
            // Luminous futuristic top strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .background(cooperativeCardGradient(account.themeColor))
            )

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(cooperativeCardGradient(account.themeColor))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountBalance,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = account.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (account.isSampleAccount) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = glow.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "Contoh",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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
                                .padding(vertical = 2.dp)
                        ) {
                            Text(
                                text = account.memberNumber,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Salin nomor rekening",
                                tint = accent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    Row {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("edit_account_${account.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Edit rekening",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("delete_account_${account.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Hapus rekening",
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (account.branchOrLocation.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = account.branchOrLocation,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Saldo Rekening",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (hideBalances) "Rp ••••••" else formatRupiah(account.totalBalance),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "$txCount mutasi",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = lastTxEpochMs?.let { "Terakhir ${formatPassbookDate(it)}" } ?: "Belum ada mutasi",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
