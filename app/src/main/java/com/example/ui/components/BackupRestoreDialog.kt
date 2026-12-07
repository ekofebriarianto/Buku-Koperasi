package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BackupStatusInfo
import com.example.data.ParsedBackupData
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.formatRupiah
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupRestoreDialog(
    status: BackupStatusInfo?,
    isBusy: Boolean,
    isCloudBusy: Boolean,
    hasPendingCloudWrites: Boolean,
    lastCloudSyncEpochMs: Long,
    isGuestMode: Boolean = false,
    isSigningInWithGoogle: Boolean = false,
    pendingPreview: ParsedBackupData?,
    feedbackMessage: String?,
    onRefreshStatus: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onFolderPicked: (Uri) -> Unit,
    onResetFolder: () -> Unit,
    onBackupNow: () -> Unit,
    onBackupToCloud: () -> Unit,
    onRestoreFromCloud: () -> Unit,
    onSignInWithGoogle: () -> Unit = {},
    onPreviewLatestBackup: () -> Unit,
    onPreviewFileUri: (Uri) -> Unit,
    onCancelPreview: () -> Unit,
    onConfirmRestore: (replaceExisting: Boolean) -> Unit,
    onGetShareUri: suspend () -> Uri?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var replaceExisting by remember { mutableStateOf(true) }
    val anyBusy = isBusy || isCloudBusy || isSigningInWithGoogle

    LaunchedEffect(Unit) {
        onRefreshStatus()
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            onFolderPicked(treeUri)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { fileUri ->
        if (fileUri != null) {
            onPreviewFileUri(fileUri)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!anyBusy) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Backup,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = if (isGuestMode) "Backup Lokal" else "Backup & Sinkron",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isGuestMode) {
                            "Mode Tamu • Tersimpan lokal di HP (.json)"
                        } else {
                            "Mode lokal otomatis • Cloud hanya saat diminta"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pendingPreview != null) {
                    RestorePreviewCard(
                        preview = pendingPreview,
                        replaceExisting = replaceExisting,
                        isBusy = anyBusy,
                        onSelectMode = { replaceExisting = it },
                        onCancel = onCancelPreview,
                        onConfirm = { onConfirmRestore(replaceExisting) }
                    )
                } else {
                    // On-demand Firebase Cloud Sync Card (gated behind Google Sign-In)
                    if (isGuestMode) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudOff,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "Cloud Firebase",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = "Mode Tamu",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "Mode Tamu menyimpan data 100% lokal di HP dan tidak terhubung ke Firebase. Masuk dengan Google kapan saja untuk Backup/Restore Cloud (data tamu bisa langsung digabungkan).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                OutlinedButton(
                                    onClick = onSignInWithGoogle,
                                    enabled = !anyBusy,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .testTag("backup_dialog_google_sign_in_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Login,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isSigningInWithGoogle) "Menghubungkan..." else "Masuk dengan Google",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
                            border = BorderStroke(
                                1.dp,
                                if (hasPendingCloudWrites) {
                                    MaterialTheme.colorScheme.tertiary.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                hasPendingCloudWrites -> Icons.Filled.CloudOff
                                                lastCloudSyncEpochMs > 0L -> Icons.Filled.CloudDone
                                                else -> Icons.Filled.CloudOff
                                            },
                                            contentDescription = null,
                                            tint = if (hasPendingCloudWrites) {
                                                MaterialTheme.colorScheme.tertiary
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "Cloud Firebase (Manual)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = when {
                                            hasPendingCloudWrites -> MaterialTheme.colorScheme.tertiaryContainer
                                            lastCloudSyncEpochMs > 0L -> MaterialTheme.colorScheme.primaryContainer
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ) {
                                        Text(
                                            text = when {
                                                hasPendingCloudWrites -> "Belum backup"
                                                lastCloudSyncEpochMs > 0L -> "Tersinkron"
                                                else -> "Offline"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = when {
                                                hasPendingCloudWrites -> MaterialTheme.colorScheme.onTertiaryContainer
                                                lastCloudSyncEpochMs > 0L -> MaterialTheme.colorScheme.onPrimaryContainer
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "Koneksi Firebase dimatikan otomatis agar simpan instan & hemat kuota. Hanya aktif saat tombol di bawah ditekan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Text(
                                    text = if (lastCloudSyncEpochMs > 0L) {
                                        "Sinkron cloud terakhir: ${formatDateTimeId(lastCloudSyncEpochMs)}"
                                    } else {
                                        "Belum pernah sinkron ke cloud dari HP ini."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = onBackupToCloud,
                                        enabled = !anyBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .testTag("cloud_backup_button")
                                    ) {
                                        if (isCloudBusy) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Proses...", maxLines = 1)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.CloudUpload,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Backup Cloud", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onRestoreFromCloud,
                                        enabled = !anyBusy,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .testTag("cloud_restore_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CloudDownload,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Restore Cloud", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    // Local Location & Auto-Backup Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Auto-Backup Lokal (HP)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Otomatis menimpa 1 file JSON di HP setiap ada perubahan data (100% offline).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = status?.autoBackupEnabled ?: true,
                                    onCheckedChange = onToggleAutoBackup,
                                    enabled = !anyBusy,
                                    modifier = Modifier.testTag("auto_backup_switch")
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = "Lokasi File",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = status?.let { "${it.folderDisplayPath}/${it.fileName}" }
                                    ?: "Documents/backups/BukuKoperasi/buku_koperasi_backup.json",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            val lastMs = status?.lastBackupEpochMs ?: 0L
                            Text(
                                text = if (lastMs > 0L) {
                                    "Backup terakhir: ${formatDateTimeId(lastMs)} (${status?.lastBackupAccountCount ?: 0} rekening, ${status?.lastBackupTxCount ?: 0} mutasi)"
                                } else {
                                    "Belum ada backup tersimpan di perangkat ini."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { folderPickerLauncher.launch(null) },
                                    enabled = !anyBusy,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("pick_backup_folder_button")
                                ) {
                                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pilih Folder", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (status?.hasCustomFolder == true) {
                                    TextButton(
                                        onClick = onResetFolder,
                                        enabled = !anyBusy,
                                        modifier = Modifier.height(44.dp)
                                    ) {
                                        Text("Default")
                                    }
                                }
                            }
                        }
                    }

                    // Backup action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onBackupNow,
                            enabled = !anyBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("backup_now_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Proses...")
                            } else {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Backup Lokal", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }

                        if (status?.backupFileExists == true) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val uri = onGetShareUri()
                                        if (uri == null || uri.scheme == "file") {
                                            Toast.makeText(
                                                context,
                                                "File tersimpan di ${status.folderDisplayPath}/${status.fileName}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            return@launch
                                        }
                                        runCatching {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/json"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "Bagikan File Backup"))
                                        }.onFailure {
                                            Toast.makeText(context, "Gagal membagikan file backup.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                enabled = !anyBusy,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("share_backup_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Bagikan backup", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    Text(
                        text = "Pulihkan Data (Restore)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Mendukung file backup Buku Koperasi maupun format lama kopera_backup (.json).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (status?.backupFileExists == true) {
                        OutlinedButton(
                            onClick = onPreviewLatestBackup,
                            enabled = !anyBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("restore_latest_button")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Restore dari Backup Terakhir")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            filePickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        enabled = !anyBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("import_json_button")
                    ) {
                        Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pilih File Backup (.json)")
                    }
                }

                if (!feedbackMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = feedbackMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (pendingPreview == null) {
                TextButton(onClick = onDismiss, enabled = !anyBusy) {
                    Text("Tutup")
                }
            }
        }
    )
}

@Composable
private fun RestorePreviewCard(
    preview: ParsedBackupData,
    replaceExisting: Boolean,
    isBusy: Boolean,
    onSelectMode: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Pratinjau Backup Siap Dipulihkan",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Format: ${preview.format.label} • ${preview.accounts.size} rekening • ${preview.transactions.size} mutasi",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            preview.accounts.forEach { acc ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = acc.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOf(acc.memberNumber, acc.branchOrLocation)
                                .filter { it.isNotBlank() }
                                .joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = formatRupiah(acc.totalBalance),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (preview.openingBalanceAccountsCount > 0 || preview.fixedInvalidDatesCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (preview.openingBalanceAccountsCount > 0) {
                            Text(
                                text = "• Saldo awal otomatis ditambahkan pada ${preview.openingBalanceAccountsCount} rekening agar saldo akhir cocok persis dengan backup.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (preview.fixedInvalidDatesCount > 0) {
                            Text(
                                text = "• ${preview.fixedInvalidDatesCount} transaksi bertanggal tidak valid/negatif otomatis disesuaikan ke tanggal terdekat (bisa diedit ulang).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text(
                text = "Mode Pemulihan",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = replaceExisting,
                    onClick = { onSelectMode(true) },
                    label = { Text("Ganti Semua") },
                    modifier = Modifier.weight(1f).testTag("restore_mode_replace")
                )
                FilterChip(
                    selected = !replaceExisting,
                    onClick = { onSelectMode(false) },
                    label = { Text("Tambahkan") },
                    modifier = Modifier.weight(1f).testTag("restore_mode_merge")
                )
            }
            Text(
                text = if (replaceExisting) {
                    "Menghapus data/contoh saat ini lalu menggantinya dengan isi file backup."
                } else {
                    "Menambahkan rekening & mutasi dari backup tanpa menghapus data saat ini."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = onConfirm,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .testTag("confirm_restore_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Pulihkan", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun formatDateTimeId(epochMs: Long): String {
    val locale = Locale.Builder().setLanguage("id").setRegion("ID").build()
    return SimpleDateFormat("dd MMM yyyy, HH:mm", locale).format(Date(epochMs))
}
