package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.CooperativeAccount
import com.example.data.CooperativeThemeColor
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import com.example.data.computeChronologicalPassbook
import com.example.ui.UiState
import com.example.ui.components.AccountFormDialog
import com.example.ui.components.ActivityFilter
import com.example.ui.components.BalanceMovementChart
import com.example.ui.components.CompactAccountRowCard
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DashboardBentoInsights
import com.example.ui.components.GroupedActivityTimeline
import com.example.ui.components.LiquidVaultHeroCard
import com.example.ui.components.PassbookDeckCard
import com.example.ui.components.QuickActionPillRow
import com.example.ui.components.StickyMiniBalanceBar
import com.example.ui.components.TransactionDetailDialog
import com.example.ui.components.TransactionFormDialog
import com.example.ui.components.timeOfDayGreeting
import com.example.ui.theme.AccentCyanGlow
import com.example.ui.theme.AccentEmeraldGlow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.update.AppReleaseInfo
import java.util.Calendar
import kotlin.math.roundToInt

private const val DASHBOARD_PREFS_NAME = "buku_koperasi_user_prefs"
private const val KEY_ACCOUNTS_DECK_VIEW = "dashboard_accounts_deck_view"
private const val KEY_SHOW_DASHBOARD_CHART = "show_dashboard_chart"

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
    hasPendingCloudWrites: Boolean = false,
    isCloudSyncBusy: Boolean = false,
    isGuestMode: Boolean = false,
    isSigningInWithGoogle: Boolean = false,
    onSignInWithGoogle: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit,
    onOpenBackupDialog: () -> Unit,
    onRestoreFromCloud: () -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val uiPrefs = remember(context) {
        context.applicationContext.getSharedPreferences(DASHBOARD_PREFS_NAME, Context.MODE_PRIVATE)
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<CooperativeAccount?>(null) }
    var deletingAccount by remember { mutableStateOf<CooperativeAccount?>(null) }
    var askDeleteAllSamples by remember { mutableStateOf(false) }
    var inspectingTx by remember { mutableStateOf<SavingsTransaction?>(null) }
    var editingTx by remember { mutableStateOf<Pair<CooperativeAccount, SavingsTransaction>?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }

    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var useDeckView by remember {
        mutableStateOf(uiPrefs.getBoolean(KEY_ACCOUNTS_DECK_VIEW, true))
    }
    var showTrendChart by remember {
        mutableStateOf(uiPrefs.getBoolean(KEY_SHOW_DASHBOARD_CHART, true))
    }
    var activityFilter by remember { mutableStateOf(ActivityFilter.ALL) }

    val toggleDeckView: (Boolean) -> Unit = { deck ->
        useDeckView = deck
        uiPrefs.edit().putBoolean(KEY_ACCOUNTS_DECK_VIEW, deck).apply()
    }
    val setTrendChartVisible: (Boolean) -> Unit = { visible ->
        showTrendChart = visible
        uiPrefs.edit().putBoolean(KEY_SHOW_DASHBOARD_CHART, visible).apply()
    }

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
    val monthlyNetDelta = remember(transactions) {
        val monthStart = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        transactions.filter { it.transactionDateEpochMs >= monthStart }.sumOf { tx ->
            if (tx.directionEnum == TransactionDirection.KREDIT) tx.amount else -tx.amount
        }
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
    val sortedRecentTransactions = remember(transactions) {
        transactions.sortedByDescending { it.transactionDateEpochMs }
    }
    val greeting = remember { timeOfDayGreeting() }

    val copyAccountNumber = { number: String ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Nomor Rekening", number))
        Toast.makeText(context, "Nomor rekening disalin: $number", Toast.LENGTH_SHORT).show()
    }

    val defaultOwnerLabel = if (isGuestMode) "Pemilik Rekening" else memberDisplayName

    // Dialogs
    if (showAddDialog) {
        AccountFormDialog(
            defaultOwnerName = defaultOwnerLabel,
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
            defaultOwnerName = defaultOwnerLabel,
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

    val listState = rememberLazyListState()
    val showStickyMiniBar by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 220
        }
    }
    val topBarElevation by animateDpAsState(
        targetValue = if (listState.canScrollBackward) 4.dp else 0.dp,
        label = "dashboard_topbar_elevation"
    )

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 720.dp
        val cardWidth = if (isWide) 320.dp else (maxWidth - 52.dp).coerceIn(248.dp, 336.dp)

        // Subtle atmospheric ambient glow backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AccentEmeraldGlow.copy(alpha = if (isDark) 0.085f else 0.09f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.06f),
                    radius = size.width * 0.7f
                ),
                radius = size.width * 0.7f,
                center = Offset(size.width * 0.88f, size.height * 0.06f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AccentCyanGlow.copy(alpha = if (isDark) 0.06f else 0.065f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.08f, size.height * 0.28f),
                    radius = size.width * 0.55f
                ),
                radius = size.width * 0.55f,
                center = Offset(size.width * 0.08f, size.height * 0.28f)
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Pinned sleek greeting header + auto-morphing mini balance strip on scroll
            Surface(
                color = MaterialTheme.colorScheme.background.copy(
                    alpha = if (showStickyMiniBar) 0.96f else 0.0f
                ),
                shadowElevation = if (showStickyMiniBar) topBarElevation else 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 960.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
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
                                Surface(
                                    shape = CircleShape,
                                    border = BorderStroke(
                                        1.5.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.logo_koperasi_tingwe),
                                        contentDescription = "Logo Buku Koperasi",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = greeting,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    if (isGuestMode) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "Mode Tamu",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Surface(
                                                onClick = onSignInWithGoogle,
                                                enabled = !isSigningInWithGoogle,
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                border = BorderStroke(
                                                    0.7.dp,
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                                )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.PersonOutline,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(11.dp)
                                                    )
                                                    Text(
                                                        text = if (isSigningInWithGoogle) "..." else "Login",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = memberDisplayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = onOpenBackupDialog,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .testTag("header_backup_button")
                                ) {
                                    Box {
                                        Icon(
                                            imageVector = Icons.Filled.Backup,
                                            contentDescription = when {
                                                isGuestMode -> "Backup Lokal (Mode Tamu)"
                                                hasPendingCloudWrites -> "Backup & Sinkron (ada perubahan lokal belum di-backup ke cloud)"
                                                else -> "Backup & Sinkron Cloud"
                                            },
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        if (!isGuestMode && hasPendingCloudWrites) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.tertiary)
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    onClick = onOpenUpdateDialog,
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (availableUpdate != null || hasUnseenWhatsNew) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                                    },
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.testTag("version_pill_button")
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = if (availableUpdate != null || hasUnseenWhatsNew) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }

                                Box {
                                    IconButton(
                                        onClick = { menuExpanded = true },
                                        modifier = Modifier
                                            .size(38.dp)
                                            .testTag("dashboard_menu_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.MoreVert,
                                            contentDescription = "Menu lainnya",
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = menuExpanded,
                                        onDismissRequest = { menuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Filled.Backup, contentDescription = null) },
                                            text = {
                                                Text(
                                                    if (isGuestMode) "Backup Lokal (.json)" else "Backup & Sinkron Cloud"
                                                )
                                            },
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
                                        if (isGuestMode) {
                                            DropdownMenuItem(
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.Login,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                text = {
                                                    Text(
                                                        if (isSigningInWithGoogle) "Menghubungkan Google..." else "Masuk dengan Google",
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                },
                                                enabled = !isSigningInWithGoogle,
                                                onClick = {
                                                    menuExpanded = false
                                                    onSignInWithGoogle()
                                                },
                                                modifier = Modifier.testTag("menu_google_sign_in_item")
                                            )
                                        }
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                                            text = {
                                                Text(if (isGuestMode) "Keluar Mode Tamu" else "Keluar Akun Google")
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                onSignOut()
                                            },
                                            modifier = Modifier.testTag("menu_sign_out_item")
                                        )
                                    }
                                }
                            }
                        }

                        // Fluid collapsing mini balance bar when hero scrolls out of view
                        AnimatedVisibility(
                            visible = showStickyMiniBar && accounts.isNotEmpty(),
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            StickyMiniBalanceBar(
                                totalBalance = totalCombinedBalance,
                                accountCount = accounts.size,
                                hideBalances = hideBalances,
                                onToggleHideBalances = onToggleHideBalances,
                                onQuickScan = { onNavigateToScan(false) }
                            )
                        }
                    }

                    if (showStickyMiniBar) {
                        HorizontalDivider(
                            thickness = 0.7.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            // Main fluid scrollable canvas
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Living Hero Vault Card
                item(key = "hero_vault") {
                    LiquidVaultHeroCard(
                        totalBalance = totalCombinedBalance,
                        totalKredit = totalKredit,
                        totalDebet = totalDebet,
                        monthlyNetDelta = monthlyNetDelta,
                        accountCount = accounts.size,
                        hideBalances = hideBalances,
                        onToggleHideBalances = onToggleHideBalances,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // 2. Organic Quick Action Pill Strip
                item(key = "quick_actions") {
                    QuickActionPillRow(
                        onScanClick = { onNavigateToScan(false) },
                        onManualClick = { onNavigateToScan(true) },
                        onAddAccountClick = { showAddDialog = true },
                        onBackupClick = onOpenBackupDialog,
                        hasPendingCloudWrites = hasPendingCloudWrites,
                        isGuestMode = isGuestMode,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }

                // Update Banner (only when available)
                if (availableUpdate != null) {
                    item(key = "update_banner") {
                        Surface(
                            onClick = onOpenUpdateDialog,
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("update_available_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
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

                // Slim Sample Data Notice Pill
                if (hasSampleData) {
                    item(key = "sample_banner") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (isDark) 0.5f else 0.72f),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Mode contoh aktif — bisa diedit atau hapus semua.",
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
                                        text = "Hapus",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Section Header: Rekening Saya + Flexible View Toggle (Deck / List) + Search
                item(key = "accounts_header") {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Rekening Saya",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (useDeckView && accounts.size > 1 && !isWide) {
                                        "Geser kartu • ketuk untuk buka buku kas"
                                    } else {
                                        "Ketuk rekening untuk buka buku kas"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (accounts.size > 2) {
                                    IconButton(
                                        onClick = {
                                            searchExpanded = !searchExpanded
                                            if (!searchExpanded) searchQuery = ""
                                        },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .testTag("toggle_search_account_button")
                                    ) {
                                        Icon(
                                            imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                                            contentDescription = "Cari rekening",
                                            tint = if (searchExpanded) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                if (accounts.isNotEmpty() && !isWide) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Row(modifier = Modifier.padding(2.dp)) {
                                            ViewModeToggleIcon(
                                                icon = Icons.Filled.ViewCarousel,
                                                selected = useDeckView,
                                                contentDescription = "Tampilan kartu geser",
                                                onClick = { toggleDeckView(true) },
                                                testTag = "accounts_view_deck_button"
                                            )
                                            ViewModeToggleIcon(
                                                icon = Icons.AutoMirrored.Filled.ViewList,
                                                selected = !useDeckView,
                                                contentDescription = "Tampilan daftar ringkas",
                                                onClick = { toggleDeckView(false) },
                                                testTag = "accounts_view_list_button"
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    onClick = { showAddDialog = true },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.testTag("header_add_account_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "Tambah rekening",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(6.dp)
                                            .size(18.dp)
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = searchExpanded && accounts.size > 2,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Cari nama bank/koperasi, nomor, alamat...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = if (searchQuery.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Hapus pencarian")
                                        }
                                    }
                                } else null,
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_account_input")
                            )
                        }
                    }
                }

                // 4. Flexible Accounts Showcase (Deck Carousel OR Compact List OR 2-Col Tablet Grid)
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
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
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
                                EmptyAccountsCard(
                                    isSaving = isSaving,
                                    isCloudSyncBusy = isCloudSyncBusy,
                                    isGuestMode = isGuestMode,
                                    isSigningInWithGoogle = isSigningInWithGoogle,
                                    onAddAccount = { showAddDialog = true },
                                    onLoadSampleData = onLoadSampleData,
                                    onSignInWithGoogle = onSignInWithGoogle,
                                    onRestoreFromCloud = onRestoreFromCloud,
                                    onOpenBackupDialog = onOpenBackupDialog,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        } else if (filteredAccounts.isEmpty()) {
                            item(key = "empty_search") {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                ) {
                                    Text(
                                        text = "Tidak ada rekening yang cocok dengan \"$searchQuery\".",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(20.dp)
                                    )
                                }
                            }
                        } else if (useDeckView && !isWide) {
                            item(key = "accounts_deck_carousel") {
                                val deckState = rememberLazyListState()
                                val snapFling = rememberSnapFlingBehavior(lazyListState = deckState)
                                val activeIndex by remember {
                                    derivedStateOf { deckState.firstVisibleItemIndex }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    LazyRow(
                                        state = deckState,
                                        flingBehavior = snapFling,
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(filteredAccounts, key = { it.id }) { acc ->
                                            val accTxs = txByAccount[acc.id].orEmpty()
                                            val share = if (totalCombinedBalance > 0L) {
                                                ((acc.totalBalance.toFloat() / totalCombinedBalance.toFloat()) * 100f)
                                                    .roundToInt()
                                                    .coerceIn(0, 100)
                                            } else 0
                                            PassbookDeckCard(
                                                account = acc,
                                                transactions = accTxs,
                                                sharePercent = share,
                                                hideBalances = hideBalances,
                                                onClick = { onOpenPassbook(acc.id) },
                                                onCopyNumber = { copyAccountNumber(acc.memberNumber) },
                                                onEdit = { editingAccount = acc },
                                                onDelete = { deletingAccount = acc },
                                                modifier = Modifier.width(
                                                    if (filteredAccounts.size == 1) {
                                                        (this@BoxWithConstraints.maxWidth - 32.dp).coerceAtLeast(240.dp)
                                                    } else {
                                                        cardWidth
                                                    }
                                                )
                                            )
                                        }

                                        // Playful end-of-deck quick-add card
                                        item(key = "add_deck_placeholder") {
                                            Surface(
                                                onClick = { showAddDialog = true },
                                                shape = RoundedCornerShape(24.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                border = BorderStroke(
                                                    1.2.dp,
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                                ),
                                                modifier = Modifier
                                                    .width(126.dp)
                                                    .height(174.dp)
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(14.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = MaterialTheme.colorScheme.primaryContainer,
                                                        modifier = Modifier.size(42.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = Icons.Filled.Add,
                                                                contentDescription = "Tambah rekening baru",
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(22.dp)
                                                            )
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(10.dp))
                                                    Text(
                                                        text = "Tambah\nRekening",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Dynamic pill dot indicator
                                    if (filteredAccounts.size > 1) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            filteredAccounts.forEachIndexed { idx, _ ->
                                                val isActive = idx == activeIndex.coerceIn(0, filteredAccounts.lastIndex)
                                                val dotW by animateDpAsState(
                                                    targetValue = if (isActive) 20.dp else 6.dp,
                                                    label = "deck_dot_width"
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .padding(horizontal = 3.dp)
                                                        .height(6.dp)
                                                        .width(dotW)
                                                        .clip(RoundedCornerShape(999.dp))
                                                        .background(
                                                            if (isActive) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.outlineVariant
                                                            }
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (isWide) {
                            val pairs = filteredAccounts.chunked(2)
                            items(pairs, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEach { acc ->
                                        val accTxs = txByAccount[acc.id].orEmpty()
                                        val share = if (totalCombinedBalance > 0L) {
                                            ((acc.totalBalance.toFloat() / totalCombinedBalance.toFloat()) * 100f)
                                                .roundToInt()
                                                .coerceIn(0, 100)
                                        } else 0
                                        PassbookDeckCard(
                                            account = acc,
                                            transactions = accTxs,
                                            sharePercent = share,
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
                                val share = if (totalCombinedBalance > 0L) {
                                    ((acc.totalBalance.toFloat() / totalCombinedBalance.toFloat()) * 100f)
                                        .roundToInt()
                                        .coerceIn(0, 100)
                                } else 0
                                CompactAccountRowCard(
                                    account = acc,
                                    transactions = accTxs,
                                    sharePercent = share,
                                    hideBalances = hideBalances,
                                    onClick = { onOpenPassbook(acc.id) },
                                    onCopyNumber = { copyAccountNumber(acc.memberNumber) },
                                    onEdit = { editingAccount = acc },
                                    onDelete = { deletingAccount = acc },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }

                // 5. Asymmetric Bento Insights (Interactive Portfolio Donut + Savings Rhythm Pulse)
                if (accounts.isNotEmpty()) {
                    item(key = "bento_insights") {
                        DashboardBentoInsights(
                            accounts = accounts,
                            transactions = transactions,
                            totalBalance = totalCombinedBalance,
                            totalKredit = totalKredit,
                            hideBalances = hideBalances,
                            showTrendChart = showTrendChart,
                            onToggleTrendChart = { setTrendChartVisible(!showTrendChart) },
                            onOpenPassbook = onOpenPassbook,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                // 6. Collapsible Combined Balance Trend Chart (persisted state)
                if (transactions.size >= 2) {
                    item(key = "growth_chart") {
                        BalanceMovementChart(
                            transactions = transactions,
                            title = "Tren Saldo Gabungan",
                            hideAmounts = hideBalances,
                            isExpanded = showTrendChart,
                            onToggleExpanded = { setTrendChartVisible(it) },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                // 7. Grouped Activity Timeline with interactive filter pills
                if (sortedRecentTransactions.isNotEmpty()) {
                    item(key = "recent_timeline") {
                        GroupedActivityTimeline(
                            transactions = sortedRecentTransactions,
                            filter = activityFilter,
                            onSelectFilter = { activityFilter = it },
                            hideBalances = hideBalances,
                            onInspectTransaction = { inspectingTx = it },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewModeToggleIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 30.dp, height = 26.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(15.dp)
        )
    }
}

@Composable
private fun EmptyAccountsCard(
    isSaving: Boolean,
    isCloudSyncBusy: Boolean,
    isGuestMode: Boolean,
    isSigningInWithGoogle: Boolean,
    onAddAccount: () -> Unit,
    onLoadSampleData: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onRestoreFromCloud: () -> Unit,
    onOpenBackupDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(58.dp)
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
                text = "Mulai Buku Tabungan Anda",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Tambahkan rekening koperasi atau bank pribadi Anda, atau muat data contoh untuk langsung mencoba tampilan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onAddAccount,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_add_account_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tambah")
                }
                OutlinedButton(
                    onClick = onLoadSampleData,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("empty_load_sample_button")
                ) {
                    Text("Muat Contoh")
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isGuestMode) {
                    TextButton(
                        onClick = onSignInWithGoogle,
                        enabled = !isSaving && !isSigningInWithGoogle,
                        modifier = Modifier.testTag("empty_google_sign_in_button")
                    ) {
                        if (isSigningInWithGoogle) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Menghubungkan...")
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Masuk Google")
                        }
                    }
                } else {
                    TextButton(
                        onClick = onRestoreFromCloud,
                        enabled = !isSaving && !isCloudSyncBusy,
                        modifier = Modifier.testTag("empty_restore_cloud_button")
                    ) {
                        if (isCloudSyncBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Mengunduh...")
                        } else {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore Cloud")
                        }
                    }
                }
                TextButton(
                    onClick = onOpenBackupDialog,
                    enabled = !isSaving && !isCloudSyncBusy,
                    modifier = Modifier.testTag("empty_restore_backup_button")
                ) {
                    Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Restore File (.json)")
                }
            }
        }
    }
}
