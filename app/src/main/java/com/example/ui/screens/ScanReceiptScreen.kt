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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.ui.theme.DebetTerracotta
import com.example.ui.theme.DebetTerracottaDark
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KreditEmerald
import com.example.ui.theme.KreditEmeraldDark
import com.example.util.formatFullDate
import com.example.util.formatIsoDate
import com.example.util.formatRupiah
import com.example.util.parseIsoDateToEpochMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val scanAmountPresets = listOf(
    50_000L to "50rb",
    100_000L to "100rb",
    200_000L to "200rb",
    500_000L to "500rb",
    1_000_000L to "1jt"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanReceiptScreen(
    cooperatives: List<CooperativeAccount>,
    preselectedAccountId: String? = null,
    initialManualMode: Boolean,
    ocrState: OcrUiState,
    isSaving: Boolean,
    onBack: (() -> Unit)? = null,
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
    val isDark = isSystemInDarkTheme()
    val kreditColor = if (isDark) KreditEmeraldDark else KreditEmerald
    val debetColor = if (isDark) DebetTerracottaDark else DebetTerracotta

    var isManualMode by remember(initialManualMode) { mutableStateOf(initialManualMode) }
    var receiptBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var receiptSavedUri by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var permissionNotice by remember { mutableStateOf<String?>(null) }

    var selectedAccountId by remember(cooperatives, preselectedAccountId) {
        mutableStateOf(
            cooperatives.firstOrNull { it.id == preselectedAccountId }?.id
                ?: cooperatives.firstOrNull()?.id.orEmpty()
        )
    }
    var accountDropdownExpanded by remember { mutableStateOf(false) }
    var direction by remember { mutableStateOf(TransactionDirection.KREDIT) }
    var amountStr by remember { mutableStateOf("") }
    var selectedDateMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var descriptionStr by remember { mutableStateOf("") }
    var ocrSummaryNote by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(preselectedAccountId) {
        if (!preselectedAccountId.isNullOrBlank() && cooperatives.any { it.id == preselectedAccountId }) {
            selectedAccountId = preselectedAccountId
        }
    }

    // Auto-fill form when AI OCR completes
    LaunchedEffect(ocrState) {
        if (ocrState is OcrUiState.Success) {
            val extracted = ocrState.data
            if (preselectedAccountId.isNullOrBlank() && extracted.cooperativeName.isNotBlank() && cooperatives.isNotEmpty()) {
                val matched = cooperatives.firstOrNull { acc ->
                    acc.name.contains(extracted.cooperativeName, ignoreCase = true) ||
                        extracted.cooperativeName.contains(acc.name, ignoreCase = true) ||
                        extracted.cooperativeName.split(" ").any { word ->
                            word.length >= 4 && acc.name.contains(word, ignoreCase = true)
                        }
                }
                if (matched != null) selectedAccountId = matched.id
            }
            direction = extracted.direction
            if (extracted.amountRupiah > 0L) {
                amountStr = extracted.amountRupiah.toString()
            }
            parseIsoDateToEpochMs(extracted.transactionDateIso)?.let { parsed ->
                selectedDateMs = parsed
            }
            if (extracted.description.isNotBlank()) {
                descriptionStr = extracted.description
            }
            ocrSummaryNote = extracted.confidenceNote
        }
    }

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
            permissionNotice = "Izin kamera ditolak. Anda tetap bisa memilih foto dari galeri atau pakai Struk Contoh."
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("scan_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                }
                Column {
                    Text(
                        text = "Scan Struk & Catat",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Baca slip bank / koperasi otomatis dengan AI atau input manual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !isManualMode,
                    onClick = { isManualMode = false },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp)) }
                ) {
                    Text("Scan Struk AI")
                }
                SegmentedButton(
                    selected = isManualMode,
                    onClick = { isManualMode = true },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp)) }
                ) {
                    Text("Input Manual")
                }
            }

            AnimatedVisibility(visible = !isManualMode) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Ambil atau Pilih Foto Struk",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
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
                                shape = RoundedCornerShape(14.dp),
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("demo_receipt_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Uji Scan dengan Slip Contoh")
                        }

                        if (permissionNotice != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp),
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
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }

                        when (ocrState) {
                            OcrUiState.Idle -> Unit
                            OcrUiState.Scanning -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp)
                                        Text(
                                            text = "AI sedang membaca tanggal, bank/koperasi & nominal...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                            is OcrUiState.Success -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(14.dp),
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
                                                text = "Struk Berhasil Dibaca!",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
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
                                    shape = RoundedCornerShape(14.dp),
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

            // Form Konfirmasi / Manual
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isManualMode) "Form Catatan Tabungan" else "Konfirmasi & Koreksi Hasil Scan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    val selectedAccount = cooperatives.firstOrNull { it.id == selectedAccountId }
                        ?: cooperatives.firstOrNull()

                    if (cooperatives.isEmpty()) {
                        Text(
                            text = "Tambahkan rekening bank / koperasi terlebih dahulu di halaman Rekening.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = accountDropdownExpanded,
                            onExpandedChange = { accountDropdownExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = selectedAccount?.name.orEmpty(),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Rekening Tujuan") },
                                supportingText = selectedAccount?.let {
                                    {
                                        Text(
                                            "${it.memberNumber} • Saldo ${formatRupiah(it.totalBalance)}",
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }
                                },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountDropdownExpanded)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("scan_account_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = accountDropdownExpanded,
                                onDismissRequest = { accountDropdownExpanded = false }
                            ) {
                                cooperatives.forEach { acc ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(acc.name, fontWeight = FontWeight.SemiBold)
                                                Text(
                                                    text = "${acc.memberNumber} • ${formatRupiah(acc.totalBalance)}",
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedAccountId = acc.id
                                            accountDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isKredit = direction == TransactionDirection.KREDIT
                        FilterChip(
                            selected = isKredit,
                            onClick = { direction = TransactionDirection.KREDIT },
                            label = {
                                Text(
                                    "Nabung (Kredit)",
                                    fontWeight = if (isKredit) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = kreditColor.copy(alpha = 0.18f),
                                selectedLabelColor = kreditColor
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("scan_dir_kredit")
                        )
                        FilterChip(
                            selected = !isKredit,
                            onClick = { direction = TransactionDirection.DEBET },
                            label = {
                                Text(
                                    "Tarik (Debet)",
                                    fontWeight = if (!isKredit) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = debetColor.copy(alpha = 0.18f),
                                selectedLabelColor = debetColor
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("scan_dir_debet")
                        )
                    }

                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter(Char::isDigit).take(10) },
                        label = { Text("Nominal (Rp)") },
                        placeholder = { Text("Contoh: 250000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_amount_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        scanAmountPresets.forEach { (value, label) ->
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

                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("scan_date_picker_button")
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Tanggal: ${formatFullDate(selectedDateMs)} (${formatIsoDate(selectedDateMs)})",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedTextField(
                        value = descriptionStr,
                        onValueChange = { if (it.length <= 160) descriptionStr = it },
                        label = { Text("Keterangan / Catatan") },
                        placeholder = { Text("Cth: Setor tabungan mingguan / transfer ATM") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_description_input")
                    )

                    val parsedAmount = amountStr.toLongOrNull() ?: 0L
                    if (selectedAccount != null && parsedAmount > 0L) {
                        val projected = if (direction == TransactionDirection.KREDIT) {
                            selectedAccount.totalBalance + parsedAmount
                        } else {
                            (selectedAccount.totalBalance - parsedAmount).coerceAtLeast(0L)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Estimasi Saldo Baru",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatRupiah(projected),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (direction == TransactionDirection.KREDIT) kreditColor else debetColor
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
                        enabled = !isSaving && selectedAccount != null,
                        onClick = {
                            val acc = selectedAccount
                            if (acc == null) {
                                formError = "Pilih rekening tujuan."
                                return@Button
                            }
                            val nominal = amountStr.toLongOrNull() ?: 0L
                            if (nominal <= 0L) {
                                formError = "Masukkan nominal lebih dari Rp 0."
                                return@Button
                            }
                            formError = null
                            val txSource = if (!isManualMode && receiptBitmap != null) {
                                TransactionSource.SCAN_STRUK
                            } else {
                                TransactionSource.MANUAL
                            }
                            val defaultDesc = if (direction == TransactionDirection.KREDIT) {
                                "Setor Tabungan"
                            } else {
                                "Tarik Tabungan"
                            }
                            onSaveTransaction(
                                acc,
                                selectedDateMs,
                                direction.defaultSandi,
                                descriptionStr.trim().ifBlank { defaultDesc },
                                SavingsType.TABUNGAN_SUKARELA,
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
                            Text("Menyimpan...")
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
        val height = 940
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(AndroidColor.rgb(246, 250, 252))

        val borderPaint = Paint().apply {
            color = AndroidColor.rgb(15, 23, 42)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRect(28f, 28f, width - 28f, height - 28f, borderPaint)

        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(4, 120, 87)
            textSize = 29f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(71, 85, 105)
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(15, 23, 42)
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val boldBodyPaint = Paint(bodyPaint).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = 28f
        }

        val cx = width / 2f
        val todayIso = formatIsoDate(System.currentTimeMillis())
        canvas.drawText("KOPERASI ECO-TEMBAKAU TINGWE", cx, 102f, headPaint)
        canvas.drawText("Jl. Raya Parakan No. 18, Temanggung", cx, 136f, subPaint)
        canvas.drawText("SLIP SETORAN TABUNGAN", cx, 184f, subPaint)
        canvas.drawLine(60f, 210f, width - 60f, 210f, borderPaint)

        var y = 270f
        val lines = listOf(
            "Tanggal     : $todayIso",
            "No. Rek     : 2024-01-00148",
            "Jenis       : SETOR TUNAI (KREDIT)",
            "Keterangan  : Setor Tabungan Mingguan",
            "              Dari Hasil Penjualan"
        )
        lines.forEach { line ->
            canvas.drawText(line, 64f, y, bodyPaint)
            y += 48f
        }

        canvas.drawLine(60f, y + 12f, width - 60f, y + 12f, borderPaint)
        y += 74f
        canvas.drawText("TOTAL SETOR : Rp 350.000", 64f, y, boldBodyPaint)
        y += 66f
        canvas.drawText("Status      : BERHASIL / LUNAS", 64f, y, bodyPaint)
        y += 88f
        canvas.drawText("Teller      : Loket 02 - Rina", 64f, y, bodyPaint)

        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "contoh_struk_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { fos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        bmp to uri
    }
