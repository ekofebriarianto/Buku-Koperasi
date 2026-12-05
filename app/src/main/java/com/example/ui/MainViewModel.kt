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
import com.example.data.KoperasiRepository
import com.example.data.ParsedBackupData
import com.example.data.ReceiptOcrRepository
import com.example.data.SavingsTransaction
import com.example.data.SavingsType
import com.example.data.TransactionDirection
import com.example.data.TransactionSource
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
    data class Success(val data: ExtractedReceiptData) : OcrUiState
    data class Error(val message: String) : OcrUiState
}

class MainViewModel(
    appContext: Context,
    private val repository: KoperasiRepository,
    private val ocrRepository: ReceiptOcrRepository,
    private val updateRepository: GitHubUpdateRepository,
    private val currentUserId: String,
    private val memberDisplayName: String
) : ViewModel() {

    private val appPrefs = appContext.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val backupManager = BackupManager(appContext)
    private var autoBackupJob: Job? = null
    private var lastAutoBackupSignature: String? = null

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

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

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

    private val seedKey: String get() = "seed_handled_$currentUserId"

    init {
        seedInitialDataOnce()
        if (_configuredRepo.value.isNotBlank()) {
            checkForUpdates()
        }
        refreshBackupStatus()
        observeAutoBackup()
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
            backupManager.writeBackupOverwriting(accList, txList)
                .onSuccess { status ->
                    lastAutoBackupSignature = buildDataSignature(accList, txList)
                    _backupStatus.value = status
                    if (!silent) {
                        _backupFeedback.value =
                            "Backup berhasil disimpan (menimpa file lama): ${status.folderDisplayPath}/${status.fileName}"
                    }
                }
                .onFailure { err ->
                    if (!silent) {
                        _backupFeedback.value = err.localizedMessage ?: "Gagal menyimpan file backup."
                    }
                }
            if (!silent) _isBackupBusy.value = false
        }
    }

    fun previewRestoreFromLatestFile() {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupFeedback.value = null
            backupManager.readLatestBackup(memberDisplayName)
                .onSuccess { parsed ->
                    _pendingRestorePreview.value = parsed
                }
                .onFailure { err ->
                    _backupFeedback.value = err.localizedMessage ?: "Gagal membaca file backup."
                }
            _isBackupBusy.value = false
        }
    }

    fun previewRestoreFromUri(uri: Uri) {
        viewModelScope.launch {
            _isBackupBusy.value = true
            _backupFeedback.value = null
            backupManager.readBackupFromUri(uri, memberDisplayName)
                .onSuccess { parsed ->
                    _pendingRestorePreview.value = parsed
                }
                .onFailure { err ->
                    _backupFeedback.value = err.localizedMessage ?: "File backup JSON tidak valid."
                }
            _isBackupBusy.value = false
        }
    }

    fun clearRestorePreview() {
        _pendingRestorePreview.value = null
    }

    fun clearBackupFeedback() {
        _backupFeedback.value = null
    }

    fun confirmRestoreBackup(replaceExisting: Boolean, onDone: () -> Unit = {}) {
        val parsed = _pendingRestorePreview.value ?: return
        viewModelScope.launch {
            _isBackupBusy.value = true
            _isSaving.value = true
            val res = repository.restoreBackupData(
                userId = currentUserId,
                backup = parsed,
                replaceExisting = replaceExisting
            )
            _isSaving.value = false
            _isBackupBusy.value = false
            res.onSuccess { (accCount, txCount) ->
                appPrefs.edit().putBoolean(seedKey, true).apply()
                _pendingRestorePreview.value = null
                lastAutoBackupSignature = null
                _backupFeedback.value = null
                _statusBanner.value = "Restore berhasil: $accCount rekening & $txCount mutasi dipulihkan."
                onDone()
            }.onFailure { err ->
                _backupFeedback.value = err.localizedMessage ?: "Gagal memulihkan data backup."
            }
        }
    }

    suspend fun getShareableBackupUri(): Uri? = backupManager.findLatestBackupUri()

    private fun seedInitialDataOnce() {
        if (appPrefs.getBoolean(seedKey, false)) return
        viewModelScope.launch {
            repository.seedSampleData(
                userId = currentUserId,
                ownerDisplayName = memberDisplayName,
                onlyIfEmpty = true
            ).onSuccess {
                appPrefs.edit().putBoolean(seedKey, true).apply()
            }.onFailure { error ->
                Log.w(TAG, "Initial seed skipped or failed: ${error.message}")
            }
        }
    }

    fun toggleHideBalances() {
        val next = !_hideBalances.value
        _hideBalances.value = next
        appPrefs.edit().putBoolean(KEY_HIDE_BALANCES, next).apply()
    }

    fun loadSampleDataManually() {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.seedSampleData(
                userId = currentUserId,
                ownerDisplayName = memberDisplayName,
                onlyIfEmpty = false
            )
            _isSaving.value = false
            res.onSuccess {
                appPrefs.edit().putBoolean(seedKey, true).apply()
                _statusBanner.value = "Data contoh berhasil dimuat. Anda bisa edit atau hapus kapan saja."
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal memuat data contoh."
            }
        }
    }

    fun deleteAllSampleData(onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.deleteAllSampleData(currentUserId)
            _isSaving.value = false
            res.onSuccess { count ->
                appPrefs.edit().putBoolean(seedKey, true).apply()
                _statusBanner.value = if (count > 0) {
                    "$count rekening contoh & riwayatnya berhasil dihapus."
                } else {
                    "Tidak ada data contoh tersisa."
                }
                onSuccess()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal menghapus data contoh."
            }
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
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
            val result = updateRepository.checkLatestRelease(
                currentVersionName = BuildConfig.VERSION_NAME,
                overrideRepoSlug = _configuredRepo.value
            )
            _updateResult.value = result
            _isCheckingUpdate.value = false
        }
    }

    fun skipUpdateVersion(versionName: String) {
        updateRepository.skipVersion(versionName)
        _skippedVersion.value = versionName
    }

    fun resetOcrState() {
        _ocrState.value = OcrUiState.Idle
    }

    fun scanReceiptBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            _ocrState.value = OcrUiState.Scanning
            val result = ocrRepository.extractFromReceipt(bitmap)
            result.onSuccess { extracted ->
                _ocrState.value = OcrUiState.Success(extracted)
            }.onFailure { err ->
                _ocrState.value = OcrUiState.Error(
                    err.localizedMessage ?: "Gagal membaca struk. Anda tetap bisa mengisi form secara manual."
                )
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
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.addAccount(
                userId = currentUserId,
                name = name,
                accountNumber = accountNumber,
                ownerName = ownerName,
                address = address,
                themeColor = themeColor,
                initialBalance = initialBalance
            )
            _isSaving.value = false
            res.onSuccess { newId ->
                appPrefs.edit().putBoolean(seedKey, true).apply()
                _statusBanner.value = "Rekening \"$name\" berhasil ditambahkan."
                onSuccess(newId)
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal menambah rekening."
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
        val currentTxs = (transactionsState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.updateAccount(
                userId = currentUserId,
                accountId = accountId,
                name = name,
                accountNumber = accountNumber,
                ownerName = ownerName,
                address = address,
                themeColor = themeColor,
                existingTransactions = currentTxs
            )
            _isSaving.value = false
            res.onSuccess {
                _statusBanner.value = "Data rekening berhasil diperbarui."
                onSuccess()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal memperbarui rekening."
            }
        }
    }

    fun deleteAccount(
        account: CooperativeAccount,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.deleteAccountAndTransactions(
                userId = currentUserId,
                accountId = account.id
            )
            _isSaving.value = false
            res.onSuccess {
                appPrefs.edit().putBoolean(seedKey, true).apply()
                _statusBanner.value = "Rekening \"${account.name}\" berhasil dihapus."
                onSuccess()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal menghapus rekening."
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
        val accountTxs = (transactionsState.value as? UiState.Success)?.data
            .orEmpty()
            .filter { it.cooperativeId == account.id }
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.recordTransaction(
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
            _isSaving.value = false
            res.onSuccess {
                _statusBanner.value = "Catatan berhasil disimpan ke ${account.name}."
                onSuccess()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal menyimpan catatan."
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
        val accountTxs = (transactionsState.value as? UiState.Success)?.data
            .orEmpty()
            .filter { it.cooperativeId == account.id }
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.updateTransaction(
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
            _isSaving.value = false
            res.onSuccess {
                _statusBanner.value = "Transaksi berhasil diperbarui & saldo dihitung ulang."
                onSuccess()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal memperbarui transaksi."
            }
        }
    }

    fun toggleTransactionVerified(transaction: SavingsTransaction) {
        viewModelScope.launch {
            val nextVerified = !transaction.verified
            repository.toggleTransactionVerified(currentUserId, transaction.id, nextVerified)
                .onSuccess {
                    _statusBanner.value = if (nextVerified) {
                        "Mutasi ditandai sudah cocok dengan buku fisik."
                    } else {
                        "Tanda cocok mutasi dibatalkan."
                    }
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Gagal mengubah status centang."
                }
        }
    }

    fun deleteTransaction(
        account: CooperativeAccount,
        transaction: SavingsTransaction,
        onSuccess: () -> Unit = {}
    ) {
        val accountTxs = (transactionsState.value as? UiState.Success)?.data
            .orEmpty()
            .filter { it.cooperativeId == account.id }
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.deleteTransactionAndAdjustBalance(
                userId = currentUserId,
                account = account,
                existingAccountTransactions = accountTxs,
                transaction = transaction
            )
            _isSaving.value = false
            res.onSuccess {
                _statusBanner.value = "Transaksi dihapus & saldo disesuaikan."
                onSuccess()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal menghapus transaksi."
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
