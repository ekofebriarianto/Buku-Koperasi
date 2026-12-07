package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.CooperativeAccount
import com.example.data.CooperativeThemeColor
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import com.example.data.TransactionEntryKind
import com.example.ui.theme.AccentBronzeGlow
import com.example.ui.theme.AccentBronzeStart
import com.example.ui.theme.AccentCyanGlow
import com.example.ui.theme.AccentCyanStart
import com.example.ui.theme.AccentEmeraldGlow
import com.example.ui.theme.AccentEmeraldStart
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
import com.example.util.formatFullDate
import com.example.util.formatRupiah

private val quickAmountPresets = listOf(
    50_000L to "50rb",
    100_000L to "100rb",
    200_000L to "200rb",
    500_000L to "500rb",
    1_000_000L to "1jt"
)

private val dialogBungaAmountPresets = listOf(
    5_000L to "5rb",
    10_000L to "10rb",
    25_000L to "25rb",
    50_000L to "50rb",
    100_000L to "100rb"
)

fun cooperativeAccentColor(themeColor: CooperativeThemeColor, dark: Boolean = false): Color =
    when (themeColor) {
        CooperativeThemeColor.LEAF_GREEN -> if (dark) AccentEmeraldGlow else AccentEmeraldStart
        CooperativeThemeColor.TEAL_HERITAGE -> if (dark) AccentCyanGlow else AccentCyanStart
        CooperativeThemeColor.HARVEST_GOLD -> if (dark) AccentGoldGlow else AccentGoldStart
        CooperativeThemeColor.TOBACCO_BROWN -> if (dark) AccentBronzeGlow else AccentBronzeStart
    }

fun cooperativeCardGradient(themeColor: CooperativeThemeColor): Brush =
    when (themeColor) {
        CooperativeThemeColor.LEAF_GREEN -> Brush.linearGradient(
            listOf(VaultMidnightStart, VaultMidnightEnd, AccentEmeraldStart.copy(alpha = 0.85f))
        )
        CooperativeThemeColor.TEAL_HERITAGE -> Brush.linearGradient(
            listOf(VaultMidnightStart, VaultMidnightMid, AccentCyanStart.copy(alpha = 0.85f))
        )
        CooperativeThemeColor.HARVEST_GOLD -> Brush.linearGradient(
            listOf(VaultMidnightStart, AccentGoldStart.copy(alpha = 0.55f), AccentGoldStart.copy(alpha = 0.9f))
        )
        CooperativeThemeColor.TOBACCO_BROWN -> Brush.linearGradient(
            listOf(VaultMidnightStart, AccentBronzeStart.copy(alpha = 0.6f), AccentBronzeStart.copy(alpha = 0.92f))
        )
    }

@Composable
fun AccountFormDialog(
    initial: CooperativeAccount? = null,
    defaultOwnerName: String = "",
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onDeleteRequest: (() -> Unit)? = null,
    onConfirm: (
        name: String,
        accountNumber: String,
        ownerName: String,
        address: String,
        themeColor: CooperativeThemeColor,
        initialBalance: Long
    ) -> Unit
) {
    val isEdit = initial != null
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var accountNumber by remember(initial) { mutableStateOf(initial?.memberNumber ?: "") }
    var address by remember(initial) { mutableStateOf(initial?.branchOrLocation ?: "") }
    var ownerName by remember(initial, defaultOwnerName) {
        mutableStateOf(initial?.memberName?.ifBlank { defaultOwnerName } ?: defaultOwnerName)
    }
    var selectedColor by remember(initial) {
        mutableStateOf(initial?.themeColor ?: CooperativeThemeColor.LEAF_GREEN)
    }
    var initialBalanceStr by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (isEdit) "Edit Rekening" else "Tambah Rekening Baru",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 80) name = it },
                    label = { Text("Nama Bank / Koperasi *") },
                    placeholder = { Text("Cth: KSP Sejahtera / Bank BRI") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_name_input")
                )

                OutlinedTextField(
                    value = accountNumber,
                    onValueChange = { if (it.length <= 40) accountNumber = it },
                    label = { Text("Nomor Rekening *") },
                    placeholder = { Text("Cth: 0123-01-045678-50-9") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_number_input")
                )

                OutlinedTextField(
                    value = address,
                    onValueChange = { if (it.length <= 160) address = it },
                    label = { Text("Alamat Bank / Koperasi") },
                    placeholder = { Text("Cth: Jl. Diponegoro No. 45, Temanggung") },
                    maxLines = 2,
                    supportingText = { Text("${address.length}/160") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_address_input")
                )

                OutlinedTextField(
                    value = ownerName,
                    onValueChange = { if (it.length <= 60) ownerName = it },
                    label = { Text("Atas Nama (Pemilik)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_owner_input")
                )

                if (!isEdit) {
                    OutlinedTextField(
                        value = initialBalanceStr,
                        onValueChange = { initialBalanceStr = it.filter(Char::isDigit).take(10) },
                        label = { Text("Saldo Awal (Rp, opsional)") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_initial_balance_input")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Warna Kartu Rekening",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CooperativeThemeColor.entries.forEach { colorOption ->
                            val swatch = cooperativeAccentColor(colorOption, dark = true)
                            val isSelected = selectedColor == colorOption
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(cooperativeCardGradient(colorOption))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) swatch else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape
                                        )
                                        .clickable { selectedColor = colorOption }
                                        .testTag("color_swatch_${colorOption.name.lowercase()}")
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Dipilih: ${colorOption.label}",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = colorOption.label.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (isEdit && onDeleteRequest != null) {
                    HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                    OutlinedButton(
                        onClick = onDeleteRequest,
                        enabled = !isSaving,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("delete_account_in_form_button")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Hapus Rekening Ini")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val cleanName = name.trim()
                    val cleanNumber = accountNumber.trim()
                    if (cleanName.isBlank()) {
                        validationError = "Nama bank / koperasi wajib diisi."
                        return@Button
                    }
                    if (cleanNumber.isBlank()) {
                        validationError = "Nomor rekening wajib diisi."
                        return@Button
                    }
                    validationError = null
                    val initialBal = initialBalanceStr.toLongOrNull() ?: 0L
                    onConfirm(
                        cleanName,
                        cleanNumber,
                        ownerName.trim().ifBlank { defaultOwnerName.ifBlank { "Pemilik Rekening" } },
                        address.trim(),
                        selectedColor,
                        initialBal
                    )
                },
                modifier = Modifier.testTag("save_account_button")
            ) {
                Text(if (isSaving) "Menyimpan..." else if (isEdit) "Simpan" else "Tambah")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Batal")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionFormDialog(
    account: CooperativeAccount,
    initial: SavingsTransaction? = null,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (
        dateEpochMs: Long,
        direction: TransactionDirection,
        amount: Long,
        description: String,
        sandiCode: String
    ) -> Unit
) {
    val isEdit = initial != null
    val isDark = isSystemInDarkTheme()
    val kreditColor = if (isDark) KreditEmeraldDark else KreditEmerald
    val bungaColor = if (isDark) AccentGoldGlow else AccentGoldStart
    val debetColor = if (isDark) DebetTerracottaDark else DebetTerracotta

    var selectedDateMs by remember(initial) {
        mutableLongStateOf(initial?.transactionDateEpochMs ?: System.currentTimeMillis())
    }
    var showDatePicker by remember { mutableStateOf(false) }
    val initialKind = remember(initial) {
        initial?.let { TransactionEntryKind.fromTransaction(it) } ?: TransactionEntryKind.NABUNG
    }
    var entryKind by remember(initial) {
        mutableStateOf(initialKind)
    }
    val direction = entryKind.direction
    var amountStr by remember(initial) {
        mutableStateOf(initial?.amount?.toString() ?: "")
    }
    var description by remember(initial) {
        mutableStateOf(initial?.description ?: "")
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedDateMs = it }
                        showDatePicker = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text(
                    text = if (isEdit) "Edit Transaksi" else "Catat Transaksi",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${account.name} • ${account.memberNumber}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val activeColor = when (entryKind) {
                    TransactionEntryKind.NABUNG -> kreditColor
                    TransactionEntryKind.BUNGA -> bungaColor
                    TransactionEntryKind.TARIK -> debetColor
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TransactionEntryKind.entries.forEach { kind ->
                        val selected = entryKind == kind
                        val chipColor = when (kind) {
                            TransactionEntryKind.NABUNG -> kreditColor
                            TransactionEntryKind.BUNGA -> bungaColor
                            TransactionEntryKind.TARIK -> debetColor
                        }
                        val chipTag = when (kind) {
                            TransactionEntryKind.NABUNG -> "dialog_dir_kredit"
                            TransactionEntryKind.BUNGA -> "dialog_dir_bunga"
                            TransactionEntryKind.TARIK -> "dialog_dir_debet"
                        }
                        Surface(
                            onClick = { entryKind = kind },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                chipColor.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = if (selected) 1.2.dp else 1.dp,
                                color = if (selected) {
                                    chipColor.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag(chipTag)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = kind.label,
                                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) chipColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = kind.subLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        lineHeight = 10.sp
                                    ),
                                    color = if (selected) {
                                        chipColor.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("dialog_date_picker_button")
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tanggal: ${formatFullDate(selectedDateMs)}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium
                    )
                }

                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it.filter(Char::isDigit).take(10) },
                    label = { Text("Nominal (Rp) *") },
                    placeholder = { Text("Cth: 250000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_amount_input")
                )

                val activePresets = if (entryKind == TransactionEntryKind.BUNGA) {
                    dialogBungaAmountPresets
                } else {
                    quickAmountPresets
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activePresets.forEach { (value, label) ->
                        AssistChip(
                            onClick = { amountStr = value.toString() },
                            label = {
                                Text(
                                    text = label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 160) description = it },
                    label = { Text("Keterangan / Catatan") },
                    placeholder = {
                        Text(
                            when (entryKind) {
                                TransactionEntryKind.NABUNG -> "Cth: Nabung rutin gajian"
                                TransactionEntryKind.BUNGA -> "Cth: Bunga tabungan bulanan / bagi hasil"
                                TransactionEntryKind.TARIK -> "Cth: Tarik tunai keperluan harian"
                            }
                        )
                    },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_description_input")
                )

                val previewNominal = amountStr.toLongOrNull() ?: 0L
                if (previewNominal > 0L) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (entryKind) {
                                    TransactionEntryKind.NABUNG -> "Masuk"
                                    TransactionEntryKind.BUNGA -> "Bunga (Masuk)"
                                    TransactionEntryKind.TARIK -> "Keluar"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = (if (direction == TransactionDirection.KREDIT) "+ " else "- ") +
                                    formatRupiah(previewNominal),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = activeColor
                            )
                        }
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val nominal = amountStr.toLongOrNull() ?: 0L
                    if (nominal <= 0L) {
                        validationError = "Masukkan nominal lebih dari Rp 0."
                        return@Button
                    }
                    validationError = null
                    val resolvedSandi = if (initial != null && entryKind == initialKind && initial.sandiCode.isNotBlank()) {
                        initial.sandiCode
                    } else {
                        entryKind.sandiCode
                    }
                    onConfirm(
                        selectedDateMs,
                        direction,
                        nominal,
                        description.trim().ifBlank { entryKind.defaultDescription },
                        resolvedSandi
                    )
                },
                modifier = Modifier.testTag("dialog_save_tx_button")
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun TransactionDetailDialog(
    transaction: SavingsTransaction,
    computedRunningBalance: Long? = null,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onToggleVerified: () -> Unit,
    onDelete: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val isKredit = transaction.directionEnum == TransactionDirection.KREDIT
    val isBunga = transaction.isInterestTransaction
    val amountColor = when {
        isBunga -> if (isDark) AccentGoldGlow else AccentGoldStart
        isKredit -> if (isDark) KreditEmeraldDark else KreditEmerald
        else -> if (isDark) DebetTerracottaDark else DebetTerracotta
    }
    var askDeleteConfirm by remember { mutableStateOf(false) }

    if (askDeleteConfirm) {
        ConfirmDeleteDialog(
            title = "Hapus Transaksi?",
            message = "Mutasi \"${transaction.description}\" sebesar ${formatRupiah(transaction.amount)} akan dihapus dan saldo rekening otomatis dihitung ulang.",
            confirmLabel = "Hapus",
            onDismiss = { askDeleteConfirm = false },
            onConfirm = {
                askDeleteConfirm = false
                onDelete()
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Detail Mutasi",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = transaction.cooperativeName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = amountColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (isBunga) "BUNGA" else transaction.directionEnum.shortLabel.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = amountColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = (if (isKredit) "+ " else "- ") + formatRupiah(transaction.amount),
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = amountColor
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Saldo setelah mutasi: ${formatRupiah(computedRunningBalance ?: transaction.runningBalance)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                DetailRow(label = "Tanggal", value = formatFullDate(transaction.transactionDateEpochMs))
                DetailRow(label = "Keterangan", value = transaction.description.ifBlank { "-" })
                DetailRow(label = "Sumber", value = transaction.sourceEnum.label)
                DetailRow(
                    label = "Status Buku Fisik",
                    value = if (transaction.verified) "Cocok (✓)" else "Belum dicek"
                )

                if (!transaction.ocrSummary.isNullOrBlank()) {
                    DetailRow(label = "Ringkasan Scan", value = transaction.ocrSummary)
                }

                if (!transaction.receiptImageLocalUri.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Foto Struk",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AsyncImage(
                        model = transaction.receiptImageLocalUri,
                        contentDescription = "Foto struk transaksi",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                OutlinedButton(
                    onClick = onToggleVerified,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("tx_detail_toggle_verify")
                ) {
                    Icon(
                        imageVector = if (transaction.verified) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (transaction.verified) "Batalkan Centang Cocok" else "Tandai Cocok Buku Fisik")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("tx_detail_edit_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit")
                    }
                    OutlinedButton(
                        onClick = { askDeleteConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("tx_detail_delete_button")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Hapus")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    confirmLabel: String = "Hapus",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        icon = {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
