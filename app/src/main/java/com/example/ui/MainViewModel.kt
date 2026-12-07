package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.BackupManager
import com.example.data.BackupStatusInfo
import com.example.data.CooperativeAccount
import com.example.data.CooperativeThemeColor
import com.example.data.ExtractedReceiptData
import com.example.data.GuestLocalRepository
import com.example.data.KoperasiDataSource
import com.example.data.ParsedBackupData
import com.example.data.ReceiptOcrRepository
import com.example.data.SavingsTransaction
import com.example.data.SavingsType
import com.example.data.TransactionDirection
import com.example.data.TransactionSource
import com.example.data.friendlyFirestoreErrorMessage
import com.example.update.GitHubUpdateRepository
import com.example.update.UpdateCheckResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface OcrUiState {
    data object Idle : OcrUiState
    data object Scanning : OcrUiState
    data class Success(
        val data: ExtractedReceiptData,
        val requestId: Long = System.nanoTime()
    ) : OcrUiState
    data class Error(
        val message: String,
        val requestId: Long = System.nanoTime()
    ) : OcrUiState
}

data class StatusToastEvent(
    val id: Long = System.nanoTime(),
    val message: String,
    val isLong: Boolean = false
)

class MainViewModel(
    appContext: Context,
    private val repository: KoperasiDataSource,
    private val ocrRepository: ReceiptOcrRepository,
    private val updateRepository: GitHubUpdateRepository,
    private val currentUserId: String,
    private val memberDisplayName: String,
    val isGuestMode: Boolean = false
) : ViewModel() {

    private val appContext = appContext.applicationContext
    private val appPrefs = this.appContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val backupManager = BackupManager(this.appContext, isGuestMode = isGuestMode)
    private var autoBackupJob: Job? = null
    private var lastAutoBackupSignature: String? = null
    private var ocrScanJob: Job? = null
    private var activeOcrRequestId: Long = 0L

    val cooperativesState: StateFlow<UiState<List<CooperativeAccount>>> =
        repository.observeCooperatives(currentUserId)
            .map<List<CooperativeAccount>, UiState<List<CooperativeAccount>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing accounts", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat daftar rekening."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val transactionsState: StateFlow<UiState<List<SavingsTransaction>>> =
        repository.observeTransactions(currentUserId)
            .map<List<SavingsTransaction>, UiState<List<SavingsTransaction>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing transactions", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat riwayat tabungan."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _ocrState = MutableStateFlow<OcrUiState>(OcrUiState.Idle)
    val ocrState: StateFlow<OcrUiState> = _ocrState.asStateFlow()

    private val _statusToast = MutableStateFlow<StatusToastEvent?>(null)
    val statusToast: StateFlow<StatusToastEvent?> = _statusToast.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _hideBalances = MutableStateFlow(appPrefs.getBoolean(KEY_HIDE_BALANCES, false))
    val hideBalances: StateFlow<Boolean> = _hideBalances.asStateFlow()

    private val _configuredRepo = MutableStateFlow(updateRepository.getConfiguredRepo())
    val configuredRepo: StateFlow<String> = _configuredRepo.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateResult = MutableStateFlow<UpdateCheckResult?>(null)
    val updateResult: StateFlow<UpdateCheckResult?> = _updateResult.asStateFlow()

    private val _hasUnseenWhatsNew = MutableStateFlow(
        updateRepository.getLastSeenWhatsNewVersion() != BuildConfig.VERSION_NAME
    )
    val hasUnseenWhatsNew: StateFlow<Boolean> = _hasUnseenWhatsNew.asStateFlow()

    private val _skippedVersion = MutableStateFlow(updateRepository.getSkippedVersion())
    val skippedVersion: StateFlow<String> = _skippedVersion.asStateFlow()

    private val _backupStatus = MutableStateFlow<BackupStatusInfo?>(null)
    val backupStatus: StateFlow<BackupStatusInfo?> = _backupStatus.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _pendingRestorePreview = MutableStateFlow<ParsedBackupData?>(null)
    val pendingRestorePreview: StateFlow<ParsedBackupData?> = _pendingRestorePreview.asStateFlow()

    private val _backupFeedback = MutableStateFlow<String?>(null)
    val backupFeedback: StateFlow<String?> = _backupFeedback.asStateFlow()

    private val _isCloudSyncBusy = MutableStateFlow(false)
    val isCloudSyncBusy: StateFlow<Boolean> = _isCloudSyncBusy.asStateFlow()

    private val lastCloudSyncKey: String get() = "last_cloud_sync_$currentUserId"

    private val _lastCloudSyncEpochMs = MutableStateFlow(appPrefs.getLong(lastCloudSyncKey, 0L))
    val lastCloudSyncEpochMs: StateFlow<Long> = _lastCloudSyncEpochMs.asStateFlow()

    val hasPendingCloudWrites: StateFlow<Boolean> = repository.hasPendingCloudWrites
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = false
        )

    private val _guestMigrationSummary = MutableStateFlow<Pair<Int, Int>?>(null)
    val guestMigrationSummary: StateFlow<Pair<Int, Int>?> = _guestMigrationSummary.asStateFlow()

    private val seedKey: String get() = "seed_handled_$currentUserId"

    init {
        if (_configuredRepo.value.isNotBlank()) {
            checkForUpdates()
        }
        refreshBackupStatus()
        observeAutoBackup()
        observeDelayedSyncWarnings()
        if (!isGuestMode) {
            checkPendingGuestMigration()
        }
    }

    private fun checkPendingGuestMigration() {
        viewModelScope.launch {
            _guestMigrationSummary.value = GuestLocalRepository.readGuestDataSummary(appContext)
        }
    }

    fun dismissGuestMigrationPrompt() {
        _guestMigrationSummary.value = null
    }

    fun migrateGuestDataToGoogleAccount(clearGuestAfterMerge: Boolean = true) {
        if (isGuestMode || _isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val parsed = GuestLocalRepository.exportGuestAsParsedBackup(
                    context = appContext,
                    defaultOwnerName = memberDisplayName
                )
                if (parsed == null) {
                    _guestMigrationSummary.value = null
                    return@launch
                }
                val res = repository.restoreBackupData(
                    userId = currentUserId,
                    backup = parsed,
                    replaceExisting = false
                )
                res.onSuccess { writeResult ->
                    val (accCount, txCount) = writeResult.value
                    if (clearGuestAfterMerge) {
                        GuestLocalRepository.clearGuestStore(appContext)
                    }
                    _guestMigrationSummary.value = null
                    lastAutoBackupSignature = null
                    postToast("Data tamu digabungkan: $accCount rekening & $txCount mutasi.")
                }.onFailure { err ->
                    val msg = friendlyFirestoreErrorMessage(err, "Gagal menggabungkan data tamu.")
                    postToast("Gagal memindahkan data tamu: $msg", isLong = true)
                }
            } finally {
                _isSaving.value = false
            }
        }
    }

    private fun postToast(message: String, isLong: Boolean = false) {
        _statusToast.value = StatusToastEvent(
            id = System.nanoTime(),
            message = message,
            isLong = isLong
        )
    }

    private fun observeDelayedSyncWarnings() {
        viewModelScope.launch {
            repository.delayedSyncWarnings.collect { warning ->
                postToast(warning, isLong = true)
            }
        }
    }

    private fun observeAutoBackup() {
        viewModelScope.launch {
            combine(cooperativesState, transactionsState) { coops, txs -> coops to txs }
                .collect { (coops, txs) ->
                    if (!backupManager.isAutoBackupEnabled()) return@collect
                    val accList = (coops as? UiState.Success)?.data ?: return@collect
                    val txList = (txs as? UiState.Success)?.data ?: return@collect
                    if (accList.isEmpty() && txList.isEmpty()) return@collect

                    val signature = buildDataSignature(accList, txList)
                    if (signature == lastAutoBackupSignature) return@collect

                    autoBackupJob?.cancel()
                    autoBackupJob = launch {
                        delay(AUTO_BACKUP_DEBOUNCE_MS)
                        backupManager.writeBackupOverwriting(accList, txList)
                            .onSuccess { status ->
                                lastAutoBackupSignature = signature
                                _backupStatus.value = status
                            }
                            .onFailure { err ->
                                Log.w(TAG, "Auto-backup skipped: ${err.message}")
                            }
                    }
                }
        }
    }

    private fun buildDataSignature(
        accounts: List<CooperativeAccount>,
        transactions: List<SavingsTransaction>
    ): String {
        val accPart = accounts.sortedBy { it.id }.joinToString("|") {
            "${it.id}:${it.name}:${it.memberNumber}:${it.branchOrLocation}:${it.memberName}:${it.themeColorKey}:${it.totalBalance}"
        }
        val txPart = transactions.sortedBy { it.id }.joinToString("|") {
            "${it.id}:${it.cooperativeId}:${it.transactionDateEpochMs}:${it.direction}:${it.amount}:${it.description}:${it.verified}"
        }
        return "$accPart##$txPart".hashCode().toString() + "_${accounts.size}_${transactions.size}"
    }

    fun refreshBackupStatus() {
        viewModelScope.launch {
            _backupStatus.value = backupManager.getStatus()
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        backupManager.setAutoBackupEnabled(enabled)
        refreshBackupStatus()
        if (enabled) {
            lastAutoBackupSignature = null
            runManualBackup(silent = true)
        }
    }

    fun onBackupFolderPicked(treeUri: Uri) {
        viewModelScope.launch {
            val ok = backupManager.saveCustomTreeUri(treeUri)
            if (ok) {
                _backupFeedback.value = "Folder backup disimpan. Menyalin backup terbaru..."
                runManualBackup(silent = false)
            } else {
                _backupFeedback.value = "Gagal menyimpan izin folder. Coba pilih folder lain."
            }
        }
    }

    fun resetBackupFolderToDefault() {
        backupManager.clearCustomTreeUri()
        _backupFeedback.value = "Lokasi backup dikembalikan ke Documents/backups/BukuKoperasi."
        refreshBackupStatus()
    }

    fun runManualBackup(silent: Boolean = false) {
        val accList = (cooperativesState.value as? UiState.Success)?.data.orEmpty()
        val txList = (transactionsState.value as? UiState.Success)?.data.orEmpty()
        if (accList.isEmpty() && txList.isEmpty()) {
            if (!silent) {
                _backupFeedback.value = "Belum ada data rekening atau transaksi untuk di-backup."
            }
            return
        }
        viewModelScope.launch {
            if (!silent) _isBackupBusy.value = true
            try {
                backupManager.writeBackupOverwriting(accList, txList)
                    .onSuccess { status ->
                        lastAutoBackupSignature = buildDataSignature(accList, txList)
                        _backupStatus.value = status
                        if (!silent) {
                            _backupFeedback.value =
                                "Backup berhasil disimpan (menimpa file lama): ${status.folderDisplayPath}/${status.fileName}"
                            postToast("Backup tersimpan.")
                        }
                    }
                    .onFailure { err ->
                        if (!silent) {
                            val msg = err.localizedMessage ?: "Gagal menyimpan file backup."
                            _backupFeedback.value = msg
                            postToast("Backup belum tersimpan: $msg", isLong = true)
                        }
                    }
            } finally {
                if (!silent) _isBackupBusy.value = false
            }
        }
    }

    fun previewRestoreFromLatestFile() {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupFeedback.value = null
            try {
                backupManager.readLatestBackup(memberDisplayName)
                    .onSuccess { parsed ->
                        _pendingRestorePreview.value = parsed
                    }
                    .onFailure { err ->
                        _backupFeedback.value = err.localizedMessage ?: "Gagal membaca file backup."
                    }
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    fun previewRestoreFromUri(uri: Uri) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupFeedback.value = null
            try {
                backupManager.readBackupFromUri(uri, memberDisplayName)
                    .onSuccess { parsed ->
                        _pendingRestorePreview.value = parsed
                    }
                    .onFailure { err ->
                        _backupFeedback.value = err.localizedMessage ?: "File backup JSON tidak valid."
                    }
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    fun clearRestorePreview() {
        _pendingRestorePreview.value = null
    }

    fun clearBackupFeedback() {
        _backupFeedback.value = null
    }

    fun confirmRestoreBackup(replaceExisting: Boolean, onDone: () -> Unit = {}) {
        if (_isSaving.value || _isBackupBusy.value) return
        val parsed = _pendingRestorePreview.value ?: return
        viewModelScope.launch {
            _isBackupBusy.value = true
            _isSaving.value = true
            val res = try {
                repository.restoreBackupData(
                    userId = currentUserId,
                    backup = parsed,
                    replaceExisting = replaceExisting
                )
            } finally {
                _isSaving.value = false
                _isBackupBusy.value = false
            }
            res.onSuccess { writeResult ->
                val (accCount, txCount) = writeResult.value
                appPrefs.edit().putBoolean(seedKey, true).apply()
                _pendingRestorePreview.value = null
                lastAutoBackupSignature = null
                _backupFeedback.value = null
                postToast("Restore tersimpan di HP: $accCount rekening & $txCount mutasi.")
                onDone()
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal memulihkan data backup.")
                _backupFeedback.value = msg
                postToast("Restore belum tersimpan: $msg", isLong = true)
            }
        }
    }

    fun backupToCloud() {
        if (isGuestMode) {
            val msg = "Mode Tamu hanya menyimpan data di HP. Masuk dengan Google untuk Backup Cloud."
            _backupFeedback.value = msg
            postToast(msg, isLong = true)
            return
        }
        if (_isCloudSyncBusy.value || _isBackupBusy.value || _isSaving.value) return
        viewModelScope.launch {
            _isCloudSyncBusy.value = true
            _backupFeedback.value = "Menghubungkan ke Firebase & mengunggah perubahan lokal..."
            val res = try {
                repository.backupToCloud(currentUserId)
            } finally {
                _isCloudSyncBusy.value = false
            }
            res.onSuccess { summary ->
                appPrefs.edit().putLong(lastCloudSyncKey, summary.syncedAtEpochMs).apply()
                _lastCloudSyncEpochMs.value = summary.syncedAtEpochMs
                val msg = "Backup cloud berhasil (${summary.accountCount} rekening, ${summary.transactionCount} mutasi). Koneksi cloud dimatikan kembali."
                _backupFeedback.value = msg
                postToast("Backup cloud berhasil (${summary.accountCount} rekening, ${summary.transactionCount} mutasi).")
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal backup ke cloud.")
                _backupFeedback.value = "Backup cloud gagal: $msg"
                postToast("Gagal backup cloud: $msg", isLong = true)
            }
        }
    }

    fun restoreFromCloud(onDone: () -> Unit = {}) {
        if (isGuestMode) {
            val msg = "Mode Tamu tidak terhubung ke Cloud. Masuk dengan Google untuk Restore Cloud."
            _backupFeedback.value = msg
            postToast(msg, isLong = true)
            return
        }
        if (_isCloudSyncBusy.value || _isBackupBusy.value || _isSaving.value) return
        viewModelScope.launch {
            _isCloudSyncBusy.value = true
            _backupFeedback.value = "Menghubungkan ke Firebase & mengunduh data dari cloud..."
            val res = try {
                repository.restoreFromCloud(currentUserId)
            } finally {
                _isCloudSyncBusy.value = false
            }
            res.onSuccess { summary ->
                appPrefs.edit()
                    .putLong(lastCloudSyncKey, summary.syncedAtEpochMs)
                    .putBoolean(seedKey, true)
                    .apply()
                _lastCloudSyncEpochMs.value = summary.syncedAtEpochMs
                lastAutoBackupSignature = null
                val msg = if (summary.accountCount == 0 && summary.transactionCount == 0) {
                    "Data di cloud masih kosong. Koneksi cloud dimatikan kembali."
                } else {
                    "Restore cloud berhasil: ${summary.accountCount} rekening & ${summary.transactionCount} mutasi dimuat ke HP. Koneksi cloud dimatikan kembali."
                }
                _backupFeedback.value = msg
                postToast(
                    if (summary.accountCount == 0 && summary.transactionCount == 0) {
                        "Data di cloud masih kosong."
                    } else {
                        "Restore cloud berhasil: ${summary.accountCount} rekening & ${summary.transactionCount} mutasi."
                    }
                )
                onDone()
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal restore dari cloud.")
                _backupFeedback.value = "Restore cloud gagal: $msg"
                postToast("Gagal restore cloud: $msg", isLong = true)
            }
        }
    }

    suspend fun getShareableBackupUri(): Uri? = backupManager.findLatestBackupUri()

    fun toggleHideBalances() {
        val next = !_hideBalances.value
        _hideBalances.value = next
        appPrefs.edit().putBoolean(KEY_HIDE_BALANCES, next).apply()
    }

    fun loadSampleDataManually() {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = try {
                repository.seedSampleData(
                    userId = currentUserId,
                    ownerDisplayName = memberDisplayName,
                    onlyIfEmpty = false
                )
            } finally {
                _isSaving.value = false
            }
            res.onSuccess {
                appPrefs.edit().putBoolean(seedKey, true).apply()
                postToast("Data contoh dimuat ke HP.")
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal memuat data contoh.")
                postToast("Belum tersimpan: $msg", isLong = true)
            }
        }
    }

    fun deleteAllSampleData(onSuccess: () -> Unit = {}) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = try {
                repository.deleteAllSampleData(currentUserId)
            } finally {
                _isSaving.value = false
            }
            res.onSuccess { writeResult ->
                val count = writeResult.value
                appPrefs.edit().putBoolean(seedKey, true).apply()
                val text = if (count > 0) {
                    "$count rekening contoh dihapus di HP."
                } else {
                    "Tidak ada data contoh tersisa."
                }
                postToast(text)
                onSuccess()
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal menghapus data contoh.")
                postToast("Gagal menghapus: $msg", isLong = true)
            }
        }
    }

    fun clearStatusToast() {
        _statusToast.value = null
    }

    fun markWhatsNewSeen() {
        updateRepository.markWhatsNewSeen(BuildConfig.VERSION_NAME)
        _hasUnseenWhatsNew.value = false
    }

    fun checkForUpdates(repoInput: String? = null) {
        viewModelScope.launch {
            if (repoInput != null) {
                updateRepository.saveConfiguredRepo(repoInput)
                _configuredRepo.value = updateRepository.getConfiguredRepo()
            }
            _isCheckingUpdate.value = true
            try {
                val result = updateRepository.checkLatestRelease(
                    currentVersionName = BuildConfig.VERSION_NAME,
                    overrideRepoSlug = _configuredRepo.value
                )
                _updateResult.value = result
            } finally {
                _isCheckingUpdate.value = false
            }
        }
    }

    fun skipUpdateVersion(versionName: String) {
        updateRepository.skipVersion(versionName)
        _skippedVersion.value = versionName
    }

    fun resetOcrState() {
        ocrScanJob?.cancel()
        ocrScanJob = null
        activeOcrRequestId = 0L
        _ocrState.value = OcrUiState.Idle
    }

    fun scanReceiptBitmap(bitmap: Bitmap) {
        ocrScanJob?.cancel()
        val requestId = System.nanoTime()
        activeOcrRequestId = requestId
        _ocrState.value = OcrUiState.Scanning
        ocrScanJob = viewModelScope.launch {
            try {
                val result = ocrRepository.extractFromReceipt(bitmap)
                if (activeOcrRequestId != requestId) return@launch
                result.onSuccess { extracted ->
                    _ocrState.value = OcrUiState.Success(
                        data = extracted,
                        requestId = requestId
                    )
                }.onFailure { err ->
                    _ocrState.value = OcrUiState.Error(
                        message = err.localizedMessage ?: "Gagal membaca struk. Anda tetap bisa mengisi form secara manual.",
                        requestId = requestId
                    )
                }
            } catch (e: CancellationException) {
                if (activeOcrRequestId == requestId) {
                    _ocrState.value = OcrUiState.Idle
                }
                throw e
            } catch (e: Exception) {
                if (activeOcrRequestId == requestId) {
                    _ocrState.value = OcrUiState.Error(
                        message = e.localizedMessage ?: "Gagal membaca struk. Anda tetap bisa mengisi form secara manual.",
                        requestId = requestId
                    )
                }
            }
        }
    }

    fun addAccount(
        name: String,
        accountNumber: String,
        ownerName: String,
        address: String,
        themeColor: CooperativeThemeColor,
        initialBalance: Long,
        onSuccess: (String) -> Unit = {}
    ) {
        if (_isSaving.value) return
        viewModelScope.launch {
            _isSaving.value = true
            val res = try {
                repository.addAccount(
                    userId = currentUserId,
                    name = name,
                    accountNumber = accountNumber,
                    ownerName = ownerName,
                    address = address,
                    themeColor = themeColor,
                    initialBalance = initialBalance
                )
            } finally {
                _isSaving.value = false
            }
            res.onSuccess { writeResult ->
                appPrefs.edit().putBoolean(seedKey, true).apply()
                postToast("Rekening \"$name\" tersimpan di HP.")
                onSuccess(writeResult.value)
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal menambah rekening.")
                postToast("Belum tersimpan: $msg", isLong = true)
            }
        }
    }

    fun updateAccount(
        accountId: String,
        name: String,
        accountNumber: String,
        ownerName: String,
        address: String,
        themeColor: CooperativeThemeColor,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        val currentTxs = (transactionsState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isSaving.value = true
            val res = try {
                repository.updateAccount(
                    userId = currentUserId,
                    accountId = accountId,
                    name = name,
                    accountNumber = accountNumber,
                    ownerName = ownerName,
                    address = address,
                    themeColor = themeColor,
                    existingTransactions = currentTxs
                )
            } finally {
                _isSaving.value = false
            }
            res.onSuccess { writeResult ->
                postToast("Perubahan rekening tersimpan di HP.")
                onSuccess()
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal memperbarui rekening.")
                postToast("Belum tersimpan: $msg", isLong = true)
            }
        }
    }

    fun deleteAccount(
        account: CooperativeAccount,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        val knownTxIds = (transactionsState.value as? UiState.Success)?.data
            .orEmpty()
            .filter { it.cooperativeId == account.id }
            .map { it.id }
        viewModelScope.launch {
            _isSaving.value = true
            val res = try {
                repository.deleteAccountAndTransactions(
                    userId = currentUserId,
                    accountId = account.id,
                    knownTransactionIds = knownTxIds
                )
            } finally {
                _isSaving.value = false
            }
            res.onSuccess { writeResult ->
                appPrefs.edit().putBoolean(seedKey, true).apply()
                postToast("Rekening \"${account.name}\" dihapus di HP.")
                onSuccess()
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal menghapus rekening.")
                postToast("Gagal menghapus: $msg", isLong = true)
            }
        }
    }

    fun recordTransaction(
        account: CooperativeAccount,
        transactionDateEpochMs: Long,
        sandiCode: String,
        description: String,
        savingsType: SavingsType,
        direction: TransactionDirection,
        amount: Long,
        source: TransactionSource,
        receiptImageLocalUri: String? = null,
        ocrSummary: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        val accountTxs = (transactionsState.value as? UiState.Success)?.data
            .orEmpty()
            .filter { it.cooperativeId == account.id }
        viewModelScope.launch {
            _isSaving.value = true
            val res = try {
                repository.recordTransaction(
                    userId = currentUserId,
                    account = account,
                    existingAccountTransactions = accountTxs,
                    transactionDateEpochMs = transactionDateEpochMs,
                    sandiCode = sandiCode,
                    description = description,
                    savingsType = savingsType,
                    direction = direction,
                    amount = amount,
                    source = source,
                    receiptImageLocalUri = receiptImageLocalUri,
                    ocrSummary = ocrSummary
                )
            } finally {
                _isSaving.value = false
            }
            res.onSuccess { writeResult ->
                postToast(
                    if (writeResult.queuedWhileOffline) {
                        "Tersimpan di HP (${account.name})."
                    } else {
                        "Tersimpan ke ${account.name}."
                    }
                )
                onSuccess()
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal menyimpan catatan.")
                postToast("Belum tersimpan: $msg", isLong = true)
            }
        }
    }

    fun updateTransaction(
        account: CooperativeAccount,
        originalTransaction: SavingsTransaction,
        newDateEpochMs: Long,
        newDirection: TransactionDirection,
        newAmount: Long,
        newDescription: String,
        newSandiCode: String = newDirection.defaultSandi,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        val accountTxs = (transactionsState.value as? UiState.Success)?.data
            .orEmpty()
            .filter { it.cooperativeId == account.id }
        viewModelScope.launch {
            _isSaving.value = true
            val res = try {
                repository.updateTransaction(
                    userId = currentUserId,
                    account = account,
                    existingAccountTransactions = accountTxs,
                    originalTransaction = originalTransaction,
                    newDateEpochMs = newDateEpochMs,
                    newDirection = newDirection,
                    newAmount = newAmount,
                    newDescription = newDescription,
                    newSandiCode = newSandiCode
                )
            } finally {
                _isSaving.value = false
            }
            res.onSuccess { writeResult ->
                postToast("Transaksi tersimpan & saldo diperbarui.")
                onSuccess()
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal memperbarui transaksi.")
                postToast("Belum tersimpan: $msg", isLong = true)
            }
        }
    }

    fun toggleTransactionVerified(transaction: SavingsTransaction) {
        viewModelScope.launch {
            val nextVerified = !transaction.verified
            repository.toggleTransactionVerified(currentUserId, transaction.id, nextVerified)
                .onSuccess {
                    val label = if (nextVerified) "Ditandai cocok dengan buku fisik." else "Tanda cocok dibatalkan."
                    postToast(label)
                }
                .onFailure { err ->
                    val msg = friendlyFirestoreErrorMessage(err, "Gagal mengubah status centang.")
                    postToast("Belum tersimpan: $msg", isLong = true)
                }
        }
    }

    fun deleteTransaction(
        account: CooperativeAccount,
        transaction: SavingsTransaction,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSaving.value) return
        val accountTxs = (transactionsState.value as? UiState.Success)?.data
            .orEmpty()
            .filter { it.cooperativeId == account.id }
        viewModelScope.launch {
            _isSaving.value = true
            val res = try {
                repository.deleteTransactionAndAdjustBalance(
                    userId = currentUserId,
                    account = account,
                    existingAccountTransactions = accountTxs,
                    transaction = transaction
                )
            } finally {
                _isSaving.value = false
            }
            res.onSuccess { writeResult ->
                postToast("Transaksi dihapus & saldo disesuaikan.")
                onSuccess()
            }.onFailure { err ->
                val msg = friendlyFirestoreErrorMessage(err, "Gagal menghapus transaksi.")
                postToast("Gagal menghapus: $msg", isLong = true)
            }
        }
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val PREFS_NAME = "buku_koperasi_user_prefs"
        const val KEY_HIDE_BALANCES = "hide_balances"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val AUTO_BACKUP_DEBOUNCE_MS = 1800L
    }
}
