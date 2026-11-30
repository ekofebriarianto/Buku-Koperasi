package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.CooperativeAccount
import com.example.data.CooperativeThemeColor
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import com.example.ui.theme.DebetTerracotta
import com.example.ui.theme.HarvestGoldTertiary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KreditEmerald
import com.example.ui.theme.LeafGreenPrimary
import com.example.ui.theme.TealHeritage
import com.example.ui.theme.TobaccoBrownSecondary
import com.example.util.formatFullDate
import com.example.util.formatRupiah

fun cooperativeAccentColor(themeColor: CooperativeThemeColor): Color = when (themeColor) {
    CooperativeThemeColor.LEAF_GREEN -> LeafGreenPrimary
    CooperativeThemeColor.TOBACCO_BROWN -> TobaccoBrownSecondary
    CooperativeThemeColor.HARVEST_GOLD -> HarvestGoldTertiary
    CooperativeThemeColor.TEAL_HERITAGE -> TealHeritage
}

@Composable
fun CooperativeFormDialog(
    existing: CooperativeAccount?,
    defaultMemberName: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSaveNew: (
        name: String,
        memberNumber: String,
        memberName: String,
        branch: String,
        themeColor: CooperativeThemeColor,
        pokok: Long,
        wajib: Long,
        sukarela: Long
    ) -> Unit,
    onUpdateExisting: (
        coopId: String,
        name: String,
        memberNumber: String,
        memberName: String,
        branch: String,
        themeColor: CooperativeThemeColor
    ) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var memberNumber by remember { mutableStateOf(existing?.memberNumber ?: "") }
    var memberName by remember { mutableStateOf(existing?.memberName ?: defaultMemberName) }
    var branch by remember { mutableStateOf(existing?.branchOrLocation ?: "") }
    var selectedColor by remember { mutableStateOf(existing?.themeColor ?: CooperativeThemeColor.LEAF_GREEN) }
    var pokokStr by remember { mutableStateOf("") }
    var wajibStr by remember { mutableStateOf("") }
    var sukarelaStr by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) "Tambah Koperasi Baru" else "Edit Identitas Koperasi",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Koperasi") },
                    placeholder = { Text("Contoh: Koperasi Tani Makmur") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coop_name_input")
                )
                OutlinedTextField(
                    value = memberNumber,
                    onValueChange = { memberNumber = it },
                    label = { Text("Nomor Rekening / Anggota") },
                    placeholder = { Text("Contoh: KOP-2026-0042") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coop_member_no_input")
                )
                OutlinedTextField(
                    value = memberName,
                    onValueChange = { memberName = it },
                    label = { Text("Nama Anggota di Buku") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = branch,
                    onValueChange = { branch = it },
                    label = { Text("Unit / Desa / Cabang") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Warna Identitas Buku",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CooperativeThemeColor.entries.forEach { option ->
                        val isChosen = option == selectedColor
                        Surface(
                            shape = CircleShape,
                            color = cooperativeAccentColor(option),
                            border = if (isChosen) {
                                androidx.compose.foundation.BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface)
                            } else null,
                            modifier = Modifier
                                .size(38.dp)
                                .clickable { selectedColor = option }
                        ) {}
                    }
                }

                if (existing == null) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "Saldo Awal (Opsional, dalam Rupiah)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = pokokStr,
                        onValueChange = { pokokStr = it.filter(Char::isDigit) },
                        label = { Text("Simpanan Pokok (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = wajibStr,
                        onValueChange = { wajibStr = it.filter(Char::isDigit) },
                        label = { Text("Simpanan Wajib (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = sukarelaStr,
                        onValueChange = { sukarelaStr = it.filter(Char::isDigit) },
                        label = { Text("Tabungan Sukarela (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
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
                    if (name.isBlank() || memberNumber.isBlank() || memberName.isBlank()) {
                        validationError = "Nama koperasi, nomor anggota, dan nama anggota wajib diisi."
                        return@Button
                    }
                    if (existing == null) {
                        onSaveNew(
                            name,
                            memberNumber,
                            memberName,
                            branch,
                            selectedColor,
                            pokokStr.toLongOrNull() ?: 0L,
                            wajibStr.toLongOrNull() ?: 0L,
                            sukarelaStr.toLongOrNull() ?: 0L
                        )
                    } else {
                        onUpdateExisting(existing.id, name, memberNumber, memberName, branch, selectedColor)
                    }
                },
                modifier = Modifier.testTag("save_coop_button")
            ) {
                Text(if (isSaving) "Menyimpan..." else "Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun TransactionDetailDialog(
    transaction: SavingsTransaction,
    cooperative: CooperativeAccount?,
    onDismiss: () -> Unit,
    onToggleVerified: (SavingsTransaction) -> Unit,
    onOpenPassbook: (String) -> Unit,
    onDelete: ((CooperativeAccount, SavingsTransaction) -> Unit)? = null
) {
    val isKredit = transaction.directionEnum == TransactionDirection.KREDIT
    val amountColor = if (isKredit) KreditEmerald else DebetTerracotta

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = amountColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = transaction.sandiCode,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = amountColor,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = transaction.directionEnum.displayName,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = (if (isKredit) "+" else "-") + formatRupiah(transaction.amount),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.headlineMedium,
                    color = amountColor
                )

                DetailLine("Koperasi", transaction.cooperativeName)
                DetailLine("Tanggal", formatFullDate(transaction.transactionDateEpochMs))
                DetailLine("Jenis Tabungan", transaction.savingsTypeEnum.displayName)
                DetailLine("Saldo Berjalan", formatRupiah(transaction.runningBalance))
                DetailLine("Sumber Catatan", transaction.sourceEnum.label)
                DetailLine("Keterangan", transaction.description)

                if (!transaction.ocrSummary.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Catatan Scan Struk AI",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = transaction.ocrSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                if (!transaction.receiptImageLocalUri.isNullOrBlank()) {
                    Text(
                        text = "Lampiran Bukti Struk",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AsyncImage(
                        model = Uri.parse(transaction.receiptImageLocalUri),
                        contentDescription = "Foto struk transaksi",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }

                Surface(
                    color = if (transaction.verified) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleVerified(transaction) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (transaction.verified) Icons.Filled.Verified else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (transaction.verified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (transaction.verified) "Sudah Diparaf / Terverifikasi" else "Belum Diparaf (Ketuk untuk Paraf)",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }

                if (cooperative != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(cooperative, transaction) },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Hapus Mutasi & Sesuaikan Saldo")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onOpenPassbook(transaction.cooperativeId) }) {
                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buku Tabungan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.38f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.62f)
        )
    }
}
