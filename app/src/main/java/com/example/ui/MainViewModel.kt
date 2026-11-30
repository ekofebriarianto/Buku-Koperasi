package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CooperativeAccount
import com.example.data.CooperativeThemeColor
import com.example.data.ExtractedReceiptData
import com.example.data.KoperasiRepository
import com.example.data.ReceiptOcrRepository
import com.example.data.SavingsTransaction
import com.example.data.SavingsType
import com.example.data.TransactionDirection
import com.example.BuildConfig
import com.example.data.TransactionSource
import com.example.update.AppReleaseInfo
import com.example.update.GitHubUpdateRepository
import com.example.update.UpdateCheckResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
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
    private val repository: KoperasiRepository,
    private val ocrRepository: ReceiptOcrRepository,
    private val updateRepository: GitHubUpdateRepository,
    private val currentUserId: String,
    private val memberDisplayName: String
) : ViewModel() {

    val cooperativesState: StateFlow<UiState<List<CooperativeAccount>>> =
        repository.observeCooperatives(currentUserId)
            .map<List<CooperativeAccount>, UiState<List<CooperativeAccount>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cooperatives", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat daftar koperasi."))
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
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat riwayat mutasi."))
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

    private var hasAttemptedSeed = false

    init {
        seedInitialDataOnce()
        if (_configuredRepo.value.isNotBlank()) {
            checkForUpdates()
        }
    }

    private fun seedInitialDataOnce() {
        if (hasAttemptedSeed) return
        hasAttemptedSeed = true
        viewModelScope.launch {
            repository.seedInitialDataIfEmpty(currentUserId, memberDisplayName)
                .onFailure { error ->
                    Log.w(TAG, "Initial seed skipped or failed: ${error.message}")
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
                    err.localizedMessage ?: "Gagal membaca struk. Anda tetap dapat mengisi form secara manual."
                )
            }
        }
    }

    fun addCooperative(
        name: String,
        memberNumber: String,
        memberName: String,
        branchOrLocation: String,
        themeColor: CooperativeThemeColor,
        initialPokok: Long,
        initialWajib: Long,
        initialSukarela: Long,
        onSuccess: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.addCooperative(
                userId = currentUserId,
                name = name,
                memberNumber = memberNumber,
                memberName = memberName,
                branchOrLocation = branchOrLocation,
                themeColor = themeColor,
                initialPokok = initialPokok,
                initialWajib = initialWajib,
                initialSukarela = initialSukarela
            )
            _isSaving.value = false
            res.onSuccess { newId ->
                _statusBanner.value = "Koperasi \"$name\" berhasil ditambahkan."
                onSuccess(newId)
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal menyimpan koperasi."
            }
        }
    }

    fun updateCooperativeMetadata(
        coopId: String,
        name: String,
        memberNumber: String,
        memberName: String,
        branchOrLocation: String,
        themeColor: CooperativeThemeColor,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.updateCooperativeMetadata(
                userId = currentUserId,
                coopId = coopId,
                name = name,
                memberNumber = memberNumber,
                memberName = memberName,
                branchOrLocation = branchOrLocation,
                themeColor = themeColor
            )
            _isSaving.value = false
            res.onSuccess {
                _statusBanner.value = "Data koperasi berhasil diperbarui."
                onSuccess()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal memperbarui koperasi."
            }
        }
    }

    fun recordTransaction(
        cooperative: CooperativeAccount,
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
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.recordTransaction(
                userId = currentUserId,
                cooperative = cooperative,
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
                _statusBanner.value = "Transaksi berhasil dicatat ke buku ${cooperative.name}."
                onSuccess()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal mencatat transaksi."
            }
        }
    }

    fun toggleTransactionVerified(transaction: SavingsTransaction) {
        viewModelScope.launch {
            val nextVerified = !transaction.verified
            repository.toggleTransactionVerified(currentUserId, transaction.id, nextVerified)
                .onSuccess {
                    _statusBanner.value = if (nextVerified) {
                        "Mutasi ${transaction.sandiCode} telah diparaf / diverifikasi."
                    } else {
                        "Status paraf mutasi ${transaction.sandiCode} dibatalkan."
                    }
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Gagal mengubah status paraf."
                }
        }
    }

    fun deleteTransaction(cooperative: CooperativeAccount, transaction: SavingsTransaction, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val res = repository.deleteTransactionAndAdjustBalance(currentUserId, cooperative, transaction)
            _isSaving.value = false
            res.onSuccess {
                _statusBanner.value = "Mutasi dihapus dan saldo koperasi disesuaikan."
                onSuccess()
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Gagal menghapus mutasi."
            }
        }
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
