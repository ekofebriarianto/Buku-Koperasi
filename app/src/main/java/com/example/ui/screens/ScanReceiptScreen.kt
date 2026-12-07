package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RotateRight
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.CooperativeAccount
import com.example.data.ReceiptTextParser
import com.example.data.SavingsType
import com.example.data.TransactionDirection
import com.example.data.TransactionEntryKind
import com.example.data.TransactionSource
import com.example.ui.OcrUiState
import com.example.ui.theme.AccentGoldGlow
import com.example.ui.theme.AccentGoldStart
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

private val bungaAmountPresets = listOf(
    5_000L to "5rb",
    10_000L to "10rb",
    25_000L to "25rb",
    50_000L to "50rb",
    100_000L to "100rb"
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
        ocrSummary: String?,
        onSaved: () -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()
    val kreditColor = if (isDark) KreditEmeraldDark else KreditEmerald
    val bungaColor = if (isDark) AccentGoldGlow else AccentGoldStart
    val debetColor = if (isDark) DebetTerracottaDark else DebetTerracotta

    var isManualMode by remember(initialManualMode) { mutableStateOf(initialManualMode) }
    var receiptBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var receiptSavedUri by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var permissionNotice by remember { mutableStateOf<String?>(null) }
    var hasStartedScanInThisSession by remember { mutableStateOf(false) }
    var lastHandledOcrRequestId by remember { mutableLongStateOf(0L) }

    var selectedAccountId by remember {
        mutableStateOf(
            cooperatives.firstOrNull { it.id == preselectedAccountId }?.id
                ?: cooperatives.firstOrNull()?.id.orEmpty()
        )
    }
    var accountDropdownExpanded by remember { mutableStateOf(false) }
    var entryKind by remember { mutableStateOf(TransactionEntryKind.NABUNG) }
    val direction = entryKind.direction
    var amountStr by remember { mutableStateOf("") }
    var selectedDateMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var descriptionStr by remember { mutableStateOf("") }
    var ocrSummaryNote by remember { mutableStateOf<String?>(null) }
    var printedBalanceOnReceipt by remember { mutableStateOf<Long?>(null) }
    var showRawOcrText by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    val clearFormFields: (resetAccount: Boolean) -> Unit = { resetAccount ->
        entryKind = TransactionEntryKind.NABUNG
        amountStr = ""
        selectedDateMs = System.currentTimeMillis()
        descriptionStr = ""
        ocrSummaryNote = null
        printedBalanceOnReceipt = null
        showRawOcrText = false
        formError = null
        if (resetAccount && preselectedAccountId.isNullOrBlank()) {
            selectedAccountId = cooperatives.firstOrNull()?.id.orEmpty()
        }
    }

    val clearAllScanAndForm: (resetAccount: Boolean) -> Unit = { resetAccount ->
        clearFormFields(resetAccount)
        receiptBitmap = null
        receiptSavedUri = null
        pendingCameraUri = null
        permissionNotice = null
        hasStartedScanInThisSession = false
        lastHandledOcrRequestId = 0L
        onResetOcr()
    }

    val startFreshScan: (Bitmap, String?) -> Unit = { bmp, savedUri ->
        clearFormFields(true)
        permissionNotice = null
        receiptBitmap = bmp
        receiptSavedUri = savedUri
        hasStartedScanInThisSession = true
        lastHandledOcrRequestId = 0L
        onScanBitmap(bmp)
    }

    LaunchedEffect(cooperatives, preselectedAccountId) {
        if (!preselectedAccountId.isNullOrBlank() && cooperatives.any { it.id == preselectedAccountId }) {
            selectedAccountId = preselectedAccountId
        } else if (selectedAccountId.isBlank() || cooperatives.none { it.id == selectedAccountId }) {
            selectedAccountId = cooperatives.firstOrNull()?.id.orEmpty()
        }
    }

    // Auto-fill form when offline ML Kit OCR completes for a scan started in this session
    LaunchedEffect(ocrState, hasStartedScanInThisSession) {
        if (!hasStartedScanInThisSession) return@LaunchedEffect
        if (ocrState is OcrUiState.Success && ocrState.requestId != lastHandledOcrRequestId) {
            lastHandledOcrRequestId = ocrState.requestId
            val extracted = ocrState.data
            // Rotate preview upright automatically if scanner detected a sideways receipt
            if (extracted.appliedRotationDegrees != 0) {
                val current = receiptBitmap
                if (current != null) {
                    val rotated = withContext(Dispatchers.Default) {
                        rotatePreviewBitmap(current, extracted.appliedRotationDegrees)
                    }
                    receiptBitmap = rotated
                }
            }
            if (preselectedAccountId.isNullOrBlank() && cooperatives.isNotEmpty()) {
                val matched = ReceiptTextParser.matchAccount(extracted, cooperatives)
                if (matched != null) selectedAccountId = matched.id
            }
            // Always overwrite every field cleanly so previous scan/manual input never lingers
            entryKind = TransactionEntryKind.fromDirectionAndSandi(extracted.direction, extracted.sandiCode)
            amountStr = if (extracted.amountRupiah > 0L) extracted.amountRupiah.toString() else ""
            selectedDateMs = if (extracted.dateMatchedOnReceipt) {
                parseIsoDateToEpochMs(extracted.transactionDateIso) ?: System.currentTimeMillis()
            } else {
                System.currentTimeMillis()
            }
            descriptionStr = extracted.description.trim()
            printedBalanceOnReceipt = extracted.printedBalanceRupiah
            ocrSummaryNote = extracted.confidenceNote
            showRawOcrText = false
            formError = null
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
            scope.launch {
                val loaded = loadAndCacheBitmapFromUri(context, uri)
                if (loaded != null) {
                    startFreshScan(loaded.first, loaded.second.toString())
                } else {
                    clearAllScanAndForm(false)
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
            scope.launch {
                val bmp = decodeBitmapFromUri(context, uri)
                if (bmp != null) {
                    startFreshScan(bmp, uri.toString())
                } else {
                    clearAllScanAndForm(false)
                    permissionNotice = "Tidak dapat membaca hasil foto kamera."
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
                        text = "Baca nota bank / koperasi 100% offline di HP atau input manual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !isManualMode,
                    onClick = {
                        if (isManualMode) {
                            clearAllScanAndForm(false)
                            isManualMode = false
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp)) }
                ) {
                    Text("Scan Offline")
                }
                SegmentedButton(
                    selected = isManualMode,
                    onClick = {
                        if (!isManualMode) {
                            clearAllScanAndForm(false)
                            isManualMode = true
                        }
                    },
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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.OfflinePin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Ambil atau Pilih Foto Nota",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "OCR Offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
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
                                scope.launch {
                                    val demo = generateSampleReceiptBitmap(context)
                                    startFreshScan(demo.first, demo.second.toString())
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
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Image(
                                    bitmap = receiptBitmap!!.asImageBitmap(),
                                    contentDescription = "Pratinjau foto struk",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        enabled = ocrState !is OcrUiState.Scanning,
                                        onClick = {
                                            val cur = receiptBitmap ?: return@TextButton
                                            val savedUri = receiptSavedUri
                                            scope.launch {
                                                val rotated = withContext(Dispatchers.Default) {
                                                    rotatePreviewBitmap(cur, 90)
                                                }
                                                clearFormFields(false)
                                                receiptBitmap = rotated
                                                receiptSavedUri = savedUri
                                                hasStartedScanInThisSession = true
                                                lastHandledOcrRequestId = 0L
                                                onScanBitmap(rotated)
                                            }
                                        },
                                        modifier = Modifier.testTag("rotate_rescan_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.RotateRight,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Putar 90° & Scan Ulang", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        val displayedOcrState = if (hasStartedScanInThisSession) ocrState else OcrUiState.Idle
                        when (displayedOcrState) {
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
                                            text = "Membaca nota secara offline (deteksi rotasi otomatis & kontras)...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                            is OcrUiState.Success -> {
                                if (receiptBitmap != null) {
                                    val ext = displayedOcrState.data
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.CheckCircle,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = buildString {
                                                        append("Nota Berhasil Dibaca (Offline)")
                                                        if (ext.appliedRotationDegrees != 0) {
                                                            append(" • Diputar ${ext.appliedRotationDegrees}°")
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                            if (ext.cooperativeName.isNotBlank()) {
                                                OcrMetaLine(
                                                    label = "Instansi",
                                                    value = if (ext.branchName.isNotBlank()) {
                                                        "${ext.cooperativeName} (${ext.branchName})"
                                                    } else ext.cooperativeName
                                                )
                                            }
                                            if (ext.accountNumber.isNotBlank()) {
                                                OcrMetaLine(label = "No. Rek", value = ext.accountNumber)
                                            }
                                            if (ext.printedBalanceRupiah != null) {
                                                OcrMetaLine(
                                                    label = "Saldo Struk",
                                                    value = formatRupiah(ext.printedBalanceRupiah)
                                                )
                                            }
                                            if (ext.officerName.isNotBlank()) {
                                                OcrMetaLine(label = "Petugas", value = ext.officerName)
                                            }
                                            if (ext.referenceId.isNotBlank()) {
                                                OcrMetaLine(label = "TransID/Ref", value = ext.referenceId)
                                            }
                                            if (ext.amountRupiah <= 0L || !ext.dateMatchedOnReceipt) {
                                                Text(
                                                    text = "Periksa kembali nominal/tanggal di bawah sebelum menyimpan.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                            if (ext.rawOcrText.isNotBlank()) {
                                                TextButton(
                                                    onClick = { showRawOcrText = !showRawOcrText },
                                                    modifier = Modifier.testTag("toggle_raw_ocr_button")
                                                ) {
                                                    Icon(
                                                        imageVector = if (showRawOcrText) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = if (showRawOcrText) "Sembunyikan Teks OCR" else "Lihat Teks Mentah OCR",
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                                AnimatedVisibility(visible = showRawOcrText) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) {
                                                        Text(
                                                            text = ext.rawOcrText,
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.padding(10.dp)
                                                        )
                                                    }
                                                }
                                            }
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
                                        text = displayedOcrState.message,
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
                    val hasAnyInput = amountStr.isNotEmpty() ||
                        descriptionStr.isNotEmpty() ||
                        receiptBitmap != null ||
                        printedBalanceOnReceipt != null ||
                        (hasStartedScanInThisSession && ocrState !is OcrUiState.Idle)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isManualMode) "Form Catatan Tabungan" else "Konfirmasi & Koreksi Hasil Scan",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (hasAnyInput && !isSaving) {
                            TextButton(
                                onClick = { clearAllScanAndForm(false) },
                                modifier = Modifier.testTag("scan_reset_form_button")
                            ) {
                                Text("Reset", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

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

                    val activeAccentColor = when (entryKind) {
                        TransactionEntryKind.NABUNG -> kreditColor
                        TransactionEntryKind.BUNGA -> bungaColor
                        TransactionEntryKind.TARIK -> debetColor
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TransactionEntryKind.entries.forEach { kind ->
                            val selected = entryKind == kind
                            val chipColor = when (kind) {
                                TransactionEntryKind.NABUNG -> kreditColor
                                TransactionEntryKind.BUNGA -> bungaColor
                                TransactionEntryKind.TARIK -> debetColor
                            }
                            val chipTag = when (kind) {
                                TransactionEntryKind.NABUNG -> "scan_dir_kredit"
                                TransactionEntryKind.BUNGA -> "scan_dir_bunga"
                                TransactionEntryKind.TARIK -> "scan_dir_debet"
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
                                    .height(52.dp)
                                    .testTag(chipTag)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = kind.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) chipColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = kind.subLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.5.sp,
                                            lineHeight = 11.sp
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

                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it.filter(Char::isDigit).take(10) },
                        label = {
                            Text(
                                if (entryKind == TransactionEntryKind.BUNGA) "Nominal Bunga (Rp)" else "Nominal (Rp)"
                            )
                        },
                        placeholder = {
                            Text(
                                if (entryKind == TransactionEntryKind.BUNGA) "Contoh: 15000" else "Contoh: 250000"
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_amount_input")
                    )

                    val activePresets = if (entryKind == TransactionEntryKind.BUNGA) {
                        bungaAmountPresets
                    } else {
                        scanAmountPresets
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
                        placeholder = {
                            Text(
                                when (entryKind) {
                                    TransactionEntryKind.NABUNG -> "Cth: Setor tabungan mingguan / transfer ATM"
                                    TransactionEntryKind.BUNGA -> "Cth: Bunga tabungan bulanan / bagi hasil"
                                    TransactionEntryKind.TARIK -> "Cth: Tarik tunai keperluan harian"
                                }
                            )
                        },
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
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (entryKind == TransactionEntryKind.BUNGA) {
                                            "Estimasi Saldo (+ Bunga)"
                                        } else {
                                            "Estimasi Saldo Baru"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatRupiah(projected),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = activeAccentColor
                                    )
                                }
                                val strukBal = printedBalanceOnReceipt
                                if (strukBal != null) {
                                    val diff = strukBal - projected
                                    Text(
                                        text = if (diff == 0L) {
                                            "✓ Cocok persis dengan saldo di struk (${formatRupiah(strukBal)})"
                                        } else {
                                            "Saldo tercetak di struk: ${formatRupiah(strukBal)} (selisih ${formatRupiah(kotlin.math.abs(diff))})"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (diff == 0L) kreditColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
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
                                Toast.makeText(context.applicationContext, "Belum tersimpan: pilih rekening tujuan.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val nominal = amountStr.toLongOrNull() ?: 0L
                            if (nominal <= 0L) {
                                formError = "Masukkan nominal lebih dari Rp 0."
                                Toast.makeText(context.applicationContext, "Belum tersimpan: masukkan nominal lebih dari Rp 0.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            if (direction == TransactionDirection.DEBET && nominal > acc.totalBalance) {
                                formError = "Saldo rekening tidak mencukupi untuk penarikan ini."
                                Toast.makeText(context.applicationContext, "Belum tersimpan: saldo rekening tidak mencukupi.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            formError = null
                            val txSource = if (!isManualMode && receiptBitmap != null) {
                                TransactionSource.SCAN_STRUK
                            } else {
                                TransactionSource.MANUAL
                            }
                            onSaveTransaction(
                                acc,
                                selectedDateMs,
                                entryKind.sandiCode,
                                descriptionStr.trim().ifBlank { entryKind.defaultDescription },
                                SavingsType.TABUNGAN_SUKARELA,
                                direction,
                                nominal,
                                txSource,
                                if (txSource == TransactionSource.SCAN_STRUK) receiptSavedUri else null,
                                if (txSource == TransactionSource.SCAN_STRUK) ocrSummaryNote else null
                            ) {
                                clearAllScanAndForm(false)
                            }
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

@Composable
private fun OcrMetaLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

private fun rotatePreviewBitmap(source: Bitmap, degrees: Int): Bitmap {
    if (degrees % 360 == 0) return source
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}

private fun createTempReceiptUri(context: Context): Uri {
    val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
    val file = File(dir, "struk_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private fun readExifRotationDegrees(context: Context, uri: Uri): Int {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    } catch (_: Exception) {
        0
    }
}

private fun decodeSampledWithExif(context: Context, uri: Uri, maxDim: Int = 2200): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    }
    var sampleSize = 1
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    while (longest / sampleSize > maxDim * 2) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, opts)
    } ?: return null

    val exifRot = readExifRotationDegrees(context, uri)
    if (exifRot == 0) return raw
    val rotated = rotatePreviewBitmap(raw, exifRot)
    if (rotated !== raw) raw.recycle()
    return rotated
}

private suspend fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? =
    withContext(Dispatchers.IO) {
        try {
            decodeSampledWithExif(context, uri)
        } catch (_: Exception) {
            null
        }
    }

private suspend fun loadAndCacheBitmapFromUri(context: Context, uri: Uri): Pair<Bitmap, Uri>? =
    withContext(Dispatchers.IO) {
        try {
            val bmp = decodeSampledWithExif(context, uri) ?: return@withContext null
            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val outFile = File(dir, "picked_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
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
        canvas.drawColor(AndroidColor.rgb(248, 249, 250))

        val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(20, 24, 30)
            textSize = 27f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(40, 46, 54)
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(20, 24, 30)
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val boldBodyPaint = Paint(bodyPaint).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        val cx = width / 2f
        val todayIso = formatIsoDate(System.currentTimeMillis())
        canvas.drawText("STRUK TRANSAKSI SETORAN", cx, 96f, headPaint)
        canvas.drawText("BPR BKK Tasikmadu", cx, 134f, headPaint)
        canvas.drawText("KC Jaten", cx, 170f, subPaint)

        var y = 245f
        val rows = listOf(
            "TransID  : 9111802031226021116" to false,
            "Rekening : 02103004102" to false,
            "Tanggal  : $todayIso 11:25:08" to false,
            "Nama     : EKO FEBRI ARIANTO" to false,
            "Jumlah   : Rp. 100.000" to true,
            "Saldo    : Rp. 1.104.355" to false
        )
        rows.forEach { (line, isBold) ->
            canvas.drawText(line, 64f, y, if (isBold) boldBodyPaint else bodyPaint)
            y += 52f
        }

        y += 30f
        canvas.drawText("Struk ini merupakan bukti", 64f, y, bodyPaint)
        y += 40f
        canvas.drawText("transaksi yang sah.", 64f, y, bodyPaint)

        y += 96f
        canvas.drawText("Collector          Nasabah", 64f, y, bodyPaint)
        y += 80f
        canvas.drawText("BRAN0201           EKO FEBRI ARIANTO", 64f, y, bodyPaint)
        y += 72f
        canvas.drawText("Call Center (027)1495966", 64f, y, bodyPaint)
        y += 70f
        canvas.drawText("petugas : BRAN0201", 64f, y, bodyPaint)
        y += 56f
        canvas.drawText("--- Struk untuk nasabah ---", cx, y, subPaint)

        val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val file = File(dir, "contoh_struk_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { fos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        bmp to uri
    }
