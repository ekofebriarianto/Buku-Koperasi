package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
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
import com.example.ui.UiState
import com.example.ui.components.BalanceMovementChart
import com.example.ui.components.CooperativeFormDialog
import com.example.ui.components.TransactionDetailDialog
import com.example.ui.components.cooperativeAccentColor
import com.example.ui.theme.DebetTerracotta
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KreditEmerald
import com.example.update.AppReleaseInfo
import com.example.util.formatRupiah

@Composable
fun DashboardScreen(
    cooperativesState: UiState<List<CooperativeAccount>>,
    transactionsState: UiState<List<SavingsTransaction>>,
    memberDisplayName: String,
    isSaving: Boolean,
    onOpenPassbook: (String) -> Unit,
    onNavigateToScan: (manualMode: Boolean) -> Unit,
    onAddCooperative: (
        name: String,
        memberNumber: String,
        memberName: String,
        branch: String,
        themeColor: CooperativeThemeColor,
        pokok: Long,
        wajib: Long,
        sukarela: Long
    ) -> Unit,
    onUpdateCooperative: (
        coopId: String,
        name: String,
        memberNumber: String,
        memberName: String,
        branch: String,
        themeColor: CooperativeThemeColor
    ) -> Unit,
    onToggleTransactionVerified: (SavingsTransaction) -> Unit,
    onDeleteTransaction: (CooperativeAccount, SavingsTransaction) -> Unit,
    availableUpdate: AppReleaseInfo? = null,
    hasUnseenWhatsNew: Boolean = false,
    onOpenUpdateDialog: () -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilterCoopId by remember { mutableStateOf<String?>(null) }
    var showAddCoopDialog by remember { mutableStateOf(false) }
    var editingCoop by remember { mutableStateOf<CooperativeAccount?>(null) }
    var selectedTx by remember { mutableStateOf<SavingsTransaction?>(null) }

    val cooperatives = (cooperativesState as? UiState.Success)?.data ?: emptyList()
    val transactions = (transactionsState as? UiState.Success)?.data ?: emptyList()

    val filteredCooperatives = remember(cooperatives, selectedFilterCoopId) {
        if (selectedFilterCoopId == null) cooperatives
        else cooperatives.filter { it.id == selectedFilterCoopId }
    }
    val filteredTransactions = remember(transactions, selectedFilterCoopId) {
        if (selectedFilterCoopId == null) transactions
        else transactions.filter { it.cooperativeId == selectedFilterCoopId }
    }

    val totalSaldo = remember(filteredCooperatives) { filteredCooperatives.sumOf { it.totalBalance } }
    val totalPokok = remember(filteredCooperatives) { filteredCooperatives.sumOf { it.simpananPokok } }
    val totalWajib = remember(filteredCooperatives) { filteredCooperatives.sumOf { it.simpananWajib } }
    val totalSukarela = remember(filteredCooperatives) { filteredCooperatives.sumOf { it.tabunganSukarela } }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Top Identity Header
            item {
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
                            contentDescription = "Logo Koperasi Eco-Tembakau Tingwe",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                        )
                        Column {
                            Text(
                                text = "Buku Koperasi",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Halo, $memberDisplayName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = if (availableUpdate != null || hasUnseenWhatsNew) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .clickable(onClick = onOpenUpdateDialog)
                                .testTag("app_update_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = "Cek pembaruan & changelog",
                                    tint = if (availableUpdate != null || hasUnseenWhatsNew) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (availableUpdate != null || hasUnseenWhatsNew) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { showAddCoopDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("add_coop_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Koperasi")
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Keluar akun",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (availableUpdate != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenUpdateDialog)
                            .testTag("dashboard_update_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Column {
                                    Text(
                                        text = "Pembaruan Tersedia: ${availableUpdate.tagName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = "Ketuk untuk melihat What's New dan mengunduh APK terbaru.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                            TextButton(onClick = onOpenUpdateDialog) {
                                Text("Update")
                            }
                        }
                    }
                }
            }

            // Loading / Error States
            if (cooperativesState is UiState.Loading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (cooperativesState is UiState.Error) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = cooperativesState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            // Hero Total Savings Card
            item {
                HeroPortfolioCard(
                    totalSaldo = totalSaldo,
                    totalPokok = totalPokok,
                    totalWajib = totalWajib,
                    totalSukarela = totalSukarela,
                    coopCount = filteredCooperatives.size,
                    onScanStruk = { onNavigateToScan(false) },
                    onManualInput = { onNavigateToScan(true) }
                )
            }

            // Filter Strip by Cooperative
            if (cooperatives.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedFilterCoopId == null,
                            onClick = { selectedFilterCoopId = null },
                            label = { Text("Semua Koperasi (${cooperatives.size})") },
                            modifier = Modifier.testTag("filter_all_coops")
                        )
                        cooperatives.forEach { coop ->
                            FilterChip(
                                selected = selectedFilterCoopId == coop.id,
                                onClick = {
                                    selectedFilterCoopId = if (selectedFilterCoopId == coop.id) null else coop.id
                                },
                                label = { Text(coop.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }
            }

            // Chart + Cooperative Breakdown (side-by-side on wide screens)
            if (isWide) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        BalanceMovementChart(
                            transactions = filteredTransactions,
                            modifier = Modifier.weight(1f)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Rincian Saldo per Koperasi",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            filteredCooperatives.forEach { coop ->
                                CooperativeBreakdownCard(
                                    coop = coop,
                                    onOpenPassbook = { onOpenPassbook(coop.id) },
                                    onEdit = { editingCoop = coop }
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    BalanceMovementChart(transactions = filteredTransactions)
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Saldo per Koperasi",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        TextButton(onClick = { showAddCoopDialog = true }) {
                            Text("+ Tambah")
                        }
                    }
                }

                if (filteredCooperatives.isEmpty() && cooperativesState is UiState.Success) {
                    item {
                        EmptyCooperativeCard(onAdd = { showAddCoopDialog = true })
                    }
                } else {
                    items(filteredCooperatives, key = { it.id }) { coop ->
                        CooperativeBreakdownCard(
                            coop = coop,
                            onOpenPassbook = { onOpenPassbook(coop.id) },
                            onEdit = { editingCoop = coop }
                        )
                    }
                }
            }

            // Recent Transactions
            item {
                Text(
                    text = "Mutasi Terbaru Lintas Koperasi",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (filteredTransactions.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Belum ada transaksi tercatat. Mulai dengan Scan Struk atau Input Manual.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(filteredTransactions.take(10), key = { it.id }) { tx ->
                    RecentTransactionRow(
                        transaction = tx,
                        onClick = { selectedTx = tx }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showAddCoopDialog || editingCoop != null) {
        CooperativeFormDialog(
            existing = editingCoop,
            defaultMemberName = memberDisplayName,
            isSaving = isSaving,
            onDismiss = {
                showAddCoopDialog = false
                editingCoop = null
            },
            onSaveNew = { name, memberNo, memberName, branch, color, pokok, wajib, sukarela ->
                onAddCooperative(name, memberNo, memberName, branch, color, pokok, wajib, sukarela)
                showAddCoopDialog = false
            },
            onUpdateExisting = { id, name, memberNo, memberName, branch, color ->
                onUpdateCooperative(id, name, memberNo, memberName, branch, color)
                editingCoop = null
            }
        )
    }

    val activeTx = selectedTx
    if (activeTx != null) {
        val matchingCoop = cooperatives.firstOrNull { it.id == activeTx.cooperativeId }
        TransactionDetailDialog(
            transaction = activeTx,
            cooperative = matchingCoop,
            onDismiss = { selectedTx = null },
            onToggleVerified = { tx ->
                onToggleTransactionVerified(tx)
                selectedTx = tx.copy(verified = !tx.verified)
            },
            onOpenPassbook = { coopId ->
                selectedTx = null
                onOpenPassbook(coopId)
            },
            onDelete = { coop, tx ->
                selectedTx = null
                onDeleteTransaction(coop, tx)
            }
        )
    }
}

@Composable
private fun HeroPortfolioCard(
    totalSaldo: Long,
    totalPokok: Long,
    totalWajib: Long,
    totalSukarela: Long,
    coopCount: Int,
    onScanStruk: () -> Unit,
    onManualInput: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            primary,
                            Color(0xFF1B3F22),
                            secondary.copy(alpha = 0.92f)
                        )
                    )
                )
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = size.height * 0.65f,
                    center = Offset(size.width * 0.92f, size.height * 0.15f)
                )
                drawCircle(
                    color = Color(0xFFD6A665).copy(alpha = 0.10f),
                    radius = size.height * 0.45f,
                    center = Offset(size.width * 0.08f, size.height * 0.95f)
                )
            }

            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TOTAL TABUNGAN ANGGOTA",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFE7DFC9)
                    )
                    Surface(
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            text = "$coopCount Koperasi Aktif",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = formatRupiah(totalSaldo),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                    modifier = Modifier.testTag("total_balance_text")
                )

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SavingsPill(
                        label = "Pokok",
                        amount = totalPokok,
                        modifier = Modifier.weight(1f)
                    )
                    SavingsPill(
                        label = "Wajib",
                        amount = totalWajib,
                        modifier = Modifier.weight(1f)
                    )
                    SavingsPill(
                        label = "Sukarela",
                        amount = totalSukarela,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onScanStruk,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFF6E2BA),
                            contentColor = Color(0xFF281A06)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("hero_scan_struk_button")
                    ) {
                        Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Scan Struk", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onManualInput,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("hero_manual_input_button")
                    ) {
                        Icon(Icons.Filled.AddCard, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Input Manual")
                    }
                }
            }
        }
    }
}

@Composable
private fun SavingsPill(
    label: String,
    amount: Long,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.Black.copy(alpha = 0.22f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE7DFC9)
            )
            Text(
                text = formatRupiah(amount, includePrefix = false),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CooperativeBreakdownCard(
    coop: CooperativeAccount,
    onOpenPassbook: () -> Unit,
    onEdit: () -> Unit
) {
    val accent = cooperativeAccentColor(coop.themeColor)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPassbook)
            .testTag("coop_card_${coop.id}")
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(7.dp)
                    .height(152.dp)
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = coop.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${coop.memberNumber} • ${coop.branchOrLocation.ifBlank { "Unit Utama" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit ${coop.name}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = "Saldo Tabungan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatRupiah(coop.totalBalance),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            color = accent
                        )
                    }
                    Surface(
                        color = accent.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Buku Kas",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniBucketChip("Pokok", coop.simpananPokok, Modifier.weight(1f))
                    MiniBucketChip("Wajib", coop.simpananWajib, Modifier.weight(1f))
                    MiniBucketChip("Sukarela", coop.tabunganSukarela, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MiniBucketChip(label: String, value: Long, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatRupiah(value, includePrefix = false),
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecentTransactionRow(
    transaction: SavingsTransaction,
    onClick: () -> Unit
) {
    val isKredit = transaction.directionEnum == TransactionDirection.KREDIT
    val amountColor = if (isKredit) KreditEmerald else DebetTerracotta

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("recent_tx_${transaction.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = amountColor.copy(alpha = 0.13f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = transaction.sandiCode.take(3),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge,
                        color = amountColor
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = transaction.description,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (transaction.verified) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = "Terverifikasi",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = "${transaction.cooperativeName} • ${transaction.savingsTypeEnum.shortLabel} • ${transaction.dateLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = (if (isKredit) "+" else "-") + formatRupiah(transaction.amount, includePrefix = false),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall,
                    color = amountColor
                )
                Text(
                    text = "Saldo ${formatRupiah(transaction.runningBalance, includePrefix = false)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyCooperativeCard(onAdd: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = "Belum Ada Koperasi Terdaftar",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Tambahkan buku tabungan koperasi pertama Anda untuk mulai mencatat setoran dan tarikan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onAdd) {
                Text("Tambah Koperasi")
            }
        }
    }
}
