package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.CooperativeAccount
import com.example.data.SavingsType
import com.example.data.TransactionDirection
import com.example.data.TransactionSource
import com.example.ui.OcrUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.formatIsoDate
import com.example.util.formatRupiah
import com.example.util.parseIsoDateToEpochMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanReceiptScreen(
    cooperatives: List<CooperativeAccount>,
    initialManualMode: Boolean,
    ocrState: OcrUiState,
    isSaving: Boolean,
    onScanBitmap: (Bitmap) -> Unit,
    onResetOcr: () -> Unit,
    onSaveTransaction: (
        cooperative: CooperativeAccount,
        dateEpochMs: Long,
        sandiCode: String,
        description: String,
        savingsType: SavingsType,
        direction: TransactionDirection,
        amount: Long,
        source: TransactionSource,
        receiptImageLocalUri: String?,
        ocrSummary: String?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isManualMode by remember(initialManualMode) { mutableStateOf(initialManualMode) }
    var receiptBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var receiptSavedUri by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var permissionNotice by remember { mutableStateOf<String?>(null) }

    // Form fields
    var selectedCoopId by remember(cooperatives) {
        mutableStateOf(cooperatives.firstOrNull()?.id ?: "")
    }
    var coopDropdownExpanded by remember { mutableStateOf(false) }
    var direction by remember { mutableStateOf(TransactionDirection.KREDIT) }
    var savingsType by remember { mutableStateOf(SavingsType.TABUNGAN_SUKARELA) }
    var amountStr by remember { mutableStateOf("") }
    var dateIsoStr by remember { mutableStateOf(formatIsoDate(System.currentTimeMillis())) }
    var sandiStr by remember { mutableStateOf("STR") }
    var descriptionStr by remember { mutableStateOf("") }
    var ocrSummaryNote by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    // Populate form automatically when Gemini OCR completes
    LaunchedEffect(ocrState) {
        if (ocrState is OcrUiState.Success) {
            val extracted = ocrState.data
            if (extracted.cooperativeName.isNotBlank() && cooperatives.isNotEmpty()) {
                val matched = cooperatives.firstOrNull { coop ->
                    coop.name.contains(extracted.cooperativeName, ignoreCase = true) ||
                        extracted.cooperativeName.contains(coop.name, ignoreCase = true) ||
                        extracted.cooperativeName.split(" ").any { word ->
                            word.length >= 4 && coop.name.contains(word, ignoreCase = true)
                        }
                }
                if (matched != null) selectedCoopId = matched.id
            }
            direction = extracted.direction
            savingsType = extracted.savingsType
            if (extracted.amountRupiah > 0L) {
                amountStr = extracted.amountRupiah.toString()
            }
            if (extracted.transactionDateIso.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                dateIsoStr = extracted.transactionDateIso
            }
            if (extracted.sandiCode.isNotBlank()) {
                sandiStr = extracted.sandiCode
            }
            if (extracted.description.isNotBlank()) {
                descriptionStr = extracted.description
            }
            ocrSummaryNote = extracted.confidenceNote
        }
    }

    // Zero-permission Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            permissionNotice = null
            scope.launch {
                val loaded = loadAndCacheBitmapFromUri(context, uri)
                if (loaded != null) {
                    receiptBitmap = loaded.first
                    receiptSavedUri = loaded.second.toString()
                    onScanBitmap(loaded.first)
                } else {
                    permissionNotice = "Tidak dapat membaca file gambar yang dipilih."
                }
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            permissionNotice = null
            scope.launch {
                val bmp = decodeBitmapFromUri(context, uri)
                if (bmp != null) {
                    receiptBitmap = bmp
                    receiptSavedUri = uri.toString()
                    onScanBitmap(bmp)
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = createTempReceiptUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            permissionNotice = "Izin kamera ditolak. Anda tetap bisa memilih foto dari galeri atau gunakan Contoh Struk."
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "Catat Transaksi Koperasi",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Pindai struk otomatis dengan AI atau catat langsung secara manual.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !isManualMode,
                    onClick = { isManualMode = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp)) }
                ) {
                    Text("Scan Struk (OCR)")
                }
                SegmentedButton(
                    selected = isManualMode,
                    onClick = { isManualMode = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp)) }
                ) {
                    Text("Input Manual Cepat")
                }
            }

            AnimatedVisibility(visible = !isManualMode) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = MaterialTheme.shapes.large,
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Ambil atau Unggah Foto Struk",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pick_receipt_photo_button")
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Galeri")
                            }

                            OutlinedButton(
                                onClick = {
                                    val hasCam = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasCam) {
                                        val uri = createTempReceiptUri(context)
                                        pendingCameraUri = uri
                                        takePictureLauncher.launch(uri)
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("camera_receipt_button")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Kamera")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                permissionNotice = null
                                scope.launch {
                                    val demo = generateSampleReceiptBitmap(context)
                                    receiptBitmap = demo.first
                                    receiptSavedUri = demo.second.toString()
                                    onScanBitmap(demo.first)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("demo_receipt_button")
                        ) {
                            Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Uji Scan dengan Struk Contoh Tingwe")
                        }

                        if (permissionNotice != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = permissionNotice!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (receiptBitmap != null) {
                            Image(
                                bitmap = receiptBitmap!!.asImageBitmap(),
                                contentDescription = "Pratinjau foto struk",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }

                        when (ocrState) {
                            OcrUiState.Idle -> Unit
                            OcrUiState.Scanning -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                        Text(
                                            text = "Membaca tanggal, nama koperasi & nominal dengan AI...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                            is OcrUiState.Success -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column {
                                            Text(
                                                text = "Struk Berhasil Diekstrak!",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = ocrState.data.confidenceNote,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                            is OcrUiState.Error -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = ocrState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Form Konfirmasi Cepat (Always visible so user can review OCR or type manually)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large,
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isManualMode) "Form Input Transaksi Cepat" else "Form Konfirmasi & Koreksi Hasil Scan",
                        style = MaterialTheme.typography.titleMedium
                    )

                    val selectedCoop = cooperatives.firstOrNull { it.id == selectedCoopId } ?: cooperatives.firstOrNull()

                    if (cooperatives.isEmpty()) {
                        Text(
                            text = "Tambahkan koperasi terlebih dahulu di menu Beranda sebelum mencatat transaksi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = coopDropdownExpanded,
                            onExpandedChange = { coopDropdownExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = selectedCoop?.name ?: "",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Koperasi Tujuan") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = coopDropdownExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )
                            ExposedDropdownMenu(
                                expanded = coopDropdownExpanded,
                                onDismissRequest = { coopDropdownExpanded = false }
                            ) {
                                cooperatives.forEach { coop ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(coop.name, style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    "${coop.memberNumber} • Saldo ${formatRupiah(coop.totalBalance)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedCoopId = coop.id
                                            coopDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "Jenis Transaksi",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TransactionDirection.entries.forEach { dir ->
                            FilterChip(
                                selected = direction == dir,
                                onClick = {
                                    direction = dir
                                    sandiStr = if (dir == TransactionDirection.DEBET) "TRK" else savingsType.defaultSandi
                                },
                                label = { Text(dir.displayName) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "Kategori Tabungan",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SavingsType.entries.forEach { st ->
                            FilterChip(
                                selected = savingsType == st,
                                onClick = {
                                    savingsType = st
                                    if (direction == TransactionDirection.KREDIT) {
                                        sandiStr = st.defaultSandi
                                    }
                                },
                                label = { Text(st.displayName) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter(Char::isDigit) },
                        label = { Text("Nominal (Rp)") },
                        placeholder = { Text("Contoh: 250000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_amount_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = dateIsoStr,
                            onValueChange = { dateIsoStr = it },
                            label = { Text("Tanggal (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = sandiStr,
                            onValueChange = { sandiStr = it.uppercase().take(6) },
                            label = { Text("Sandi") },
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }

                    OutlinedTextField(
                        value = descriptionStr,
                        onValueChange = { descriptionStr = it },
                        label = { Text("Keterangan Mutasi") },
                        placeholder = { Text("Contoh: Setoran rutin panen tembakau") },
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_description_input")
                    )

                    // Live projected balance preview
                    val parsedAmount = amountStr.toLongOrNull() ?: 0L
                    if (selectedCoop != null && parsedAmount > 0L) {
                        val projected = if (direction == TransactionDirection.KREDIT) {
                            selectedCoop.totalBalance + parsedAmount
                        } else {
                            (selectedCoop.totalBalance - parsedAmount).coerceAtLeast(0L)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Proyeksi Saldo Baru",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatRupiah(projected),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (formError != null) {
                        Text(
                            text = formError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Button(
                        enabled = !isSaving && selectedCoop != null,
                        onClick = {
                            val coop = selectedCoop
                            if (coop == null) {
                                formError = "Pilih koperasi tujuan."
                                return@Button
                            }
                            val nominal = amountStr.toLongOrNull() ?: 0L
                            if (nominal <= 0L) {
                                formError = "Masukkan nominal lebih dari Rp 0."
                                return@Button
                            }
                            val epochMs = parseIsoDateToEpochMs(dateIsoStr) ?: System.currentTimeMillis()
                            formError = null
                            val txSource = if (!isManualMode && receiptBitmap != null) {
                                TransactionSource.SCAN_STRUK
                            } else {
                                TransactionSource.MANUAL
                            }
                            onSaveTransaction(
                                coop,
                                epochMs,
                                sandiStr.ifBlank { direction.defaultSandi },
                                descriptionStr.ifBlank { "${direction.displayName} ${savingsType.shortLabel}" },
                                savingsType,
                                direction,
                                nominal,
                                txSource,
                                receiptSavedUri,
                                ocrSummaryNote
                            )
                            amountStr = ""
                            descriptionStr = ""
                            receiptBitmap = null
                            receiptSavedUri = null
                            ocrSummaryNote = null
                            onResetOcr()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_tx_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Menyimpan ke Buku...")
                        } else {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Simpan ke Buku Tabungan", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun createTempReceiptUri(context: Context): Uri {
    val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
    val file = File(dir, "struk_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private suspend fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? =
    withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } catch (_: Exception) {
            null
        }
    }

private suspend fun loadAndCacheBitmapFromUri(context: Context, uri: Uri): Pair<Bitmap, Uri>? =
    withContext(Dispatchers.IO) {
        try {
            val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext null
            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val outFile = File(dir, "picked_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }
            val savedUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            bmp to savedUri
        } catch (_: Exception) {
            null
        }
    }

private suspend fun generateSampleReceiptBitmap(context: Context): Pair<Bitmap, Uri> =
    withContext(Dispatchers.IO) {
        val width = 760
        val height = 980
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(AndroidColor.rgb(252, 249, 241))

        val borderPaint = Paint().apply {
            color = AndroidColor.rgb(60, 55, 45)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRect(28f, 28f, width - 28f, height - 28f, borderPaint)

        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(36, 82, 43)
            textSize = 30f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(80, 60, 45)
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(30, 30, 30)
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val boldBodyPaint = Paint(bodyPaint).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 28f
        }

        val cx = width / 2f
        canvas.drawText("KOPERASI ECO-TEMBAKAU TINGWE", cx, 100f, headPaint)
        canvas.drawText("Unit Temanggung Selatan", cx, 134f, subPaint)
        canvas.drawText("BUKTI SETORAN TABUNGAN ANGGOTA", cx, 180f, subPaint)
        canvas.drawLine(60f, 205f, width - 60f, 205f, borderPaint)

        var y = 265f
        val lines = listOf(
            "Tanggal     : 2026-11-29",
            "No. Anggota : KOP-TW-2023-0148",
            "Transaksi   : SETORAN (KREDIT)",
            "Kategori    : Tabungan Sukarela",
            "Keterangan  : Setoran Hasil Rajangan",
            "              Tembakau Tingwe Grade A"
        )
        lines.forEach { line ->
            canvas.drawText(line, 64f, y, bodyPaint)
            y += 46f
        }

        canvas.drawLine(60f, y + 10f, width - 60f, y + 10f, borderPaint)
        y += 70f
        canvas.drawText("TOTAL SETOR : Rp 450.000", 64f, y, boldBodyPaint)
        y += 65f
        canvas.drawText("Status      : LUNAS / SAH", 64f, y, bodyPaint)
        y += 90f
        canvas.drawText("Petugas Kasir: Pak Darmo", 64f, y, bodyPaint)

        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "contoh_struk_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { fos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        bmp to uri
    }
