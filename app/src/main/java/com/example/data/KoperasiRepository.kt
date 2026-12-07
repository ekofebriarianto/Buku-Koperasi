package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.R
import com.example.util.formatPassbookDate
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

data class WriteResult<out T>(
    val value: T,
    val syncedToCloud: Boolean,
    val queuedWhileOffline: Boolean = false
)

data class CloudSyncSummary(
    val accountCount: Int,
    val transactionCount: Int,
    val syncedAtEpochMs: Long
)

class KoperasiRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val appContext: Context? = null
) : KoperasiDataSource {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext
    )

    private val cloudSyncMutex = Mutex()
    @Volatile
    private var isCloudSessionActive: Boolean = false
    private val lastCloudMutationError = AtomicReference<Throwable?>(null)

    private val _coopPendingWrites = MutableStateFlow(false)
    private val _txPendingWrites = MutableStateFlow(false)
    override val hasPendingCloudWrites: Flow<Boolean> = combine(
        _coopPendingWrites,
        _txPendingWrites
    ) { coopPending, txPending -> coopPending || txPending }.distinctUntilChanged()

    private val _delayedSyncWarnings = MutableSharedFlow<String>(extraBufferCapacity = 4)
    override val delayedSyncWarnings: SharedFlow<String> = _delayedSyncWarnings.asSharedFlow()

    init {
        // Keep Firestore disconnected by default so opening/using the app stays 100% local,
        // saves instantaneously, and never burns continuous cloud reads/writes in the background.
        runCatching { db.disableNetwork() }
    }

    private fun isDeviceOnline(): Boolean {
        val ctx = appContext ?: return true
        return runCatching {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    /**
     * Local-first write: while Firestore network is disabled (default mode), commit()
     * atomically writes to the persistent on-device SQLite cache in milliseconds and
     * queues the mutation locally until the user explicitly triggers Cloud Backup/Sync.
     */
    private suspend fun Task<Void>.awaitWriteOrQueueOffline(
        timeoutMs: Long = WRITE_ACK_TIMEOUT_MS,
        operationType: OperationType,
        path: String
    ): Pair<Boolean, Boolean> {
        val shouldAwaitServer = isCloudSessionActive && isDeviceOnline() && timeoutMs > 0L

        if (shouldAwaitServer) {
            val acked = withTimeoutOrNull(timeoutMs) {
                await()
                true
            }
            if (acked == true) return true to false
        }

        if (isComplete) {
            if (isSuccessful) return true to false
            throw exception ?: IllegalStateException("Gagal menyimpan data.")
        }

        addOnFailureListener { delayedError ->
            handleFirestoreError(delayedError, operationType, path)
            val fsErr = generateSequence<Throwable>(delayedError) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null || fsErr.code in TERMINAL_SYNC_ERROR_CODES) {
                lastCloudMutationError.compareAndSet(null, delayedError)
                if (!isCloudSessionActive) {
                    _delayedSyncWarnings.tryEmit(
                        "Gagal sinkron ke server: ${friendlyFirestoreErrorMessage(delayedError, "Perubahan ditolak server.")}"
                    )
                }
            }
        }
        return false to true
    }

    private suspend fun Query.getWithCacheFallback(
        timeoutMs: Long = READ_TIMEOUT_MS
    ): QuerySnapshot? {
        if (!isCloudSessionActive || !isDeviceOnline()) {
            return withTimeoutOrNull(CACHE_READ_TIMEOUT_MS) {
                runCatching { get(Source.CACHE).await() }.getOrNull()
            }
        }
        val fromServerOrDefault = try {
            withTimeoutOrNull(timeoutMs) {
                get().await()
            }
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                e.code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
            ) {
                null
            } else {
                throw e
            }
        }
        return fromServerOrDefault ?: withTimeoutOrNull(CACHE_READ_TIMEOUT_MS) {
            runCatching { get(Source.CACHE).await() }.getOrNull()
        }
    }

    /**
     * Temporarily enables Firestore network ONLY to upload all pending local changes
     * to Firebase Cloud, verifies server reachability with a single 1-doc read, then
     * immediately disconnects again.
     */
    override suspend fun backupToCloud(userId: String): Result<CloudSyncSummary> = cloudSyncMutex.withLock {
        val path = "users/$userId/cooperatives"
        return try {
            val uid = requireUserId(userId)
            if (!isDeviceOnline()) {
                return Result.failure(
                    IllegalStateException("Tidak ada koneksi internet. Hubungkan internet dulu untuk backup ke cloud.")
                )
            }
            lastCloudMutationError.set(null)
            isCloudSessionActive = true
            try {
                withTimeoutOrNull(CLOUD_OP_TIMEOUT_MS) {
                    db.enableNetwork().await()
                    true
                } ?: throw IllegalStateException("Gagal membuka koneksi ke Firebase (timeout).")

                withTimeoutOrNull(CLOUD_OP_TIMEOUT_MS) {
                    db.waitForPendingWrites().await()
                    true
                } ?: throw IllegalStateException("Upload ke cloud terlalu lambat (timeout). Coba lagi saat sinyal stabil.")

                val rejectedError = lastCloudMutationError.getAndSet(null)
                if (rejectedError != null) {
                    throw rejectedError
                }

                // Minimal 1-read verification so auth / App Check / rules rejection is always caught
                withTimeoutOrNull(CLOUD_OP_TIMEOUT_MS) {
                    coopsCol(uid).limit(1).get(Source.SERVER).await()
                } ?: throw IllegalStateException("Server Firebase tidak merespons (timeout). Coba lagi.")

                val localCoops = withTimeoutOrNull(CACHE_READ_TIMEOUT_MS) {
                    runCatching { coopsCol(uid).get(Source.CACHE).await() }.getOrNull()
                }
                val localTxs = withTimeoutOrNull(CACHE_READ_TIMEOUT_MS) {
                    runCatching { txCol(uid).get(Source.CACHE).await() }.getOrNull()
                }
                _coopPendingWrites.value = localCoops?.metadata?.hasPendingWrites() ?: false
                _txPendingWrites.value = localTxs?.metadata?.hasPendingWrites() ?: false

                Result.success(
                    CloudSyncSummary(
                        accountCount = localCoops?.size() ?: 0,
                        transactionCount = localTxs?.size() ?: 0,
                        syncedAtEpochMs = System.currentTimeMillis()
                    )
                )
            } finally {
                isCloudSessionActive = false
                withContext(NonCancellable) {
                    runCatching {
                        withTimeoutOrNull(DISABLE_NETWORK_TIMEOUT_MS) {
                            db.disableNetwork().await()
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Temporarily enables Firestore network ONLY to download all accounts and transactions
     * from Firebase Cloud into the local SQLite cache, then immediately disconnects again.
     */
    override suspend fun restoreFromCloud(userId: String): Result<CloudSyncSummary> = cloudSyncMutex.withLock {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            if (!isDeviceOnline()) {
                return Result.failure(
                    IllegalStateException("Tidak ada koneksi internet. Hubungkan internet dulu untuk restore dari cloud.")
                )
            }
            lastCloudMutationError.set(null)
            isCloudSessionActive = true
            try {
                withTimeoutOrNull(CLOUD_OP_TIMEOUT_MS) {
                    db.enableNetwork().await()
                    true
                } ?: throw IllegalStateException("Gagal membuka koneksi ke Firebase (timeout).")

                val serverCoops = withTimeoutOrNull(CLOUD_OP_TIMEOUT_MS) {
                    coopsCol(uid).get(Source.SERVER).await()
                } ?: throw IllegalStateException("Gagal mengunduh rekening dari cloud (timeout).")

                val serverTxs = withTimeoutOrNull(CLOUD_OP_TIMEOUT_MS) {
                    txCol(uid).get(Source.SERVER).await()
                } ?: throw IllegalStateException("Gagal mengunduh mutasi dari cloud (timeout).")

                _coopPendingWrites.value = serverCoops.metadata.hasPendingWrites()
                _txPendingWrites.value = serverTxs.metadata.hasPendingWrites()

                Result.success(
                    CloudSyncSummary(
                        accountCount = serverCoops.size(),
                        transactionCount = serverTxs.size(),
                        syncedAtEpochMs = System.currentTimeMillis()
                    )
                )
            } finally {
                isCloudSessionActive = false
                withContext(NonCancellable) {
                    runCatching {
                        withTimeoutOrNull(DISABLE_NETWORK_TIMEOUT_MS) {
                            db.disableNetwork().await()
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Sesi pengguna berubah; operasi lintas akun ditolak." }
        }
        return uid
    }

    private fun coopsCol(uid: String) =
        db.collection("users").document(uid).collection("cooperatives")

    private fun txCol(uid: String) =
        db.collection("users").document(uid).collection("transactions")

    override fun observeCooperatives(userId: String): Flow<List<CooperativeAccount>> = flow {
        require(userId.isNotBlank()) { "User ID tidak boleh kosong." }
        val path = "users/$userId/cooperatives"
        emitAll(
            coopsCol(userId)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    _coopPendingWrites.value = snapshot.metadata.hasPendingWrites()
                    snapshot.toObjects(
                        CooperativeAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.totalBalance }
                }
                .distinctUntilChanged()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observeTransactions(userId: String): Flow<List<SavingsTransaction>> = flow {
        require(userId.isNotBlank()) { "User ID tidak boleh kosong." }
        val path = "users/$userId/transactions"
        emitAll(
            txCol(userId)
                .snapshots(MetadataChanges.INCLUDE)
                .map { snapshot ->
                    _txPendingWrites.value = snapshot.metadata.hasPendingWrites()
                    snapshot.toObjects(
                        SavingsTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.transactionDateEpochMs }
                }
                .distinctUntilChanged()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun addAccount(
        userId: String,
        name: String,
        accountNumber: String,
        ownerName: String,
        address: String,
        themeColor: CooperativeThemeColor,
        initialBalance: Long
    ): Result<WriteResult<String>> {
        val cleanName = name.trim().take(80)
        val cleanAccountNo = accountNumber.trim().take(40)
        val cleanOwnerName = ownerName.trim().ifEmpty { "Pemilik Rekening" }.take(60)
        val cleanAddress = address.trim().take(160)
        val coopId = "coop_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val docPath = "users/$userId/cooperatives/$coopId"

        return try {
            val uid = requireUserId(userId)
            require(cleanName.isNotEmpty()) { "Nama bank / koperasi wajib diisi." }
            require(cleanAccountNo.isNotEmpty()) { "Nomor rekening wajib diisi." }
            require(initialBalance in 0L..10_000_000_000L) {
                "Saldo awal tidak valid."
            }

            val batch = db.batch()
            val coopRef = coopsCol(uid).document(coopId)
            val coopPayload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "memberNumber" to cleanAccountNo,
                "memberName" to cleanOwnerName,
                "branchOrLocation" to cleanAddress,
                "themeColorKey" to themeColor.name,
                "simpananPokok" to 0L,
                "simpananWajib" to 0L,
                "tabunganSukarela" to initialBalance,
                "totalBalance" to initialBalance,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(coopRef, coopPayload)

            if (initialBalance > 0L) {
                val nowMs = System.currentTimeMillis()
                val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                val txRef = txCol(uid).document(txId)
                batch.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "cooperativeId" to coopId,
                        "cooperativeName" to cleanName,
                        "transactionDateEpochMs" to nowMs,
                        "dateLabel" to formatPassbookDate(nowMs),
                        "sandiCode" to "SLD",
                        "description" to "Saldo Awal Rekening",
                        "savingsType" to SavingsType.TABUNGAN_SUKARELA.name,
                        "direction" to TransactionDirection.KREDIT.name,
                        "amount" to initialBalance,
                        "runningBalance" to initialBalance,
                        "verified" to true,
                        "source" to TransactionSource.MANUAL.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                operationType = OperationType.CREATE,
                path = docPath
            )
            Result.success(WriteResult(coopId, synced, offline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateAccount(
        userId: String,
        accountId: String,
        name: String,
        accountNumber: String,
        ownerName: String,
        address: String,
        themeColor: CooperativeThemeColor,
        existingTransactions: List<SavingsTransaction>
    ): Result<WriteResult<Unit>> {
        val docPath = "users/$userId/cooperatives/$accountId"
        return try {
            val uid = requireUserId(userId)
            val cleanName = name.trim().take(80)
            val cleanAccountNo = accountNumber.trim().take(40)
            val cleanOwnerName = ownerName.trim().ifEmpty { "Pemilik Rekening" }.take(60)
            val cleanAddress = address.trim().take(160)
            require(accountId.isNotBlank()) { "ID rekening tidak valid." }
            require(cleanName.isNotEmpty() && cleanAccountNo.isNotEmpty()) {
                "Nama bank/koperasi dan nomor rekening wajib diisi."
            }

            val batch = db.batch()
            batch.update(
                coopsCol(uid).document(accountId),
                mapOf(
                    "name" to cleanName,
                    "memberNumber" to cleanAccountNo,
                    "memberName" to cleanOwnerName,
                    "branchOrLocation" to cleanAddress,
                    "themeColorKey" to themeColor.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val affectedTxs = existingTransactions.filter {
                it.cooperativeId == accountId && it.cooperativeName != cleanName
            }
            affectedTxs.take(400).forEach { tx ->
                batch.update(
                    txCol(uid).document(tx.id),
                    mapOf(
                        "cooperativeName" to cleanName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                operationType = OperationType.UPDATE,
                path = docPath
            )
            Result.success(WriteResult(Unit, synced, offline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteAccountAndTransactions(
        userId: String,
        accountId: String,
        knownTransactionIds: List<String>
    ): Result<WriteResult<Unit>> {
        val docPath = "users/$userId/cooperatives/$accountId"
        return try {
            val uid = requireUserId(userId)
            require(accountId.isNotBlank()) { "ID rekening tidak valid." }

            val txRefs = if (knownTransactionIds.isNotEmpty()) {
                knownTransactionIds.distinct().map { txCol(uid).document(it) }
            } else {
                txCol(uid)
                    .whereEqualTo("cooperativeId", accountId)
                    .getWithCacheFallback()
                    ?.documents
                    ?.map { it.reference }
                    .orEmpty()
            }

            var allSynced = true
            var anyOffline = false
            txRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                    timeoutMs = if (allSynced) WRITE_ACK_TIMEOUT_MS else OFFLINE_QUEUE_GRACE_MS,
                    operationType = OperationType.DELETE,
                    path = docPath
                )
                if (!synced) allSynced = false
                if (offline) anyOffline = true
            }

            val (coopSynced, coopOffline) = coopsCol(uid).document(accountId).delete().awaitWriteOrQueueOffline(
                timeoutMs = if (allSynced) WRITE_ACK_TIMEOUT_MS else OFFLINE_QUEUE_GRACE_MS,
                operationType = OperationType.DELETE,
                path = docPath
            )
            if (!coopSynced) allSynced = false
            if (coopOffline) anyOffline = true
            Result.success(WriteResult(Unit, allSynced, anyOffline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteAllSampleData(userId: String): Result<WriteResult<Int>> {
        val path = "users/$userId/cooperatives"
        return try {
            val uid = requireUserId(userId)
            val allCoops = coopsCol(uid).getWithCacheFallback()?.documents.orEmpty()
            val sampleCoopIds = allCoops
                .filter { doc ->
                    val id = doc.id
                    id.startsWith("coop_sample_") ||
                        id == "coop_eco_tembakau_tingwe" ||
                        id == "coop_ksp_desa_makmur" ||
                        id == "coop_tani_lestari"
                }
                .map { it.id }
                .toSet()

            val allTxs = txCol(uid).getWithCacheFallback()?.documents.orEmpty()
            val refsToDelete = buildList {
                allTxs.forEach { doc ->
                    val coopId = doc.getString("cooperativeId").orEmpty()
                    val source = doc.getString("source").orEmpty()
                    if (coopId in sampleCoopIds || source == TransactionSource.SEED.name || doc.id.startsWith("tx_seed_")) {
                        add(doc.reference)
                    }
                }
                allCoops.forEach { doc ->
                    if (doc.id in sampleCoopIds) {
                        add(doc.reference)
                    }
                }
            }

            var allSynced = true
            var anyOffline = false
            refsToDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                    timeoutMs = if (allSynced) WRITE_ACK_TIMEOUT_MS else OFFLINE_QUEUE_GRACE_MS,
                    operationType = OperationType.DELETE,
                    path = path
                )
                if (!synced) allSynced = false
                if (offline) anyOffline = true
            }

            Result.success(WriteResult(sampleCoopIds.size, allSynced, anyOffline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun recordTransaction(
        userId: String,
        account: CooperativeAccount,
        existingAccountTransactions: List<SavingsTransaction>,
        transactionDateEpochMs: Long,
        sandiCode: String,
        description: String,
        savingsType: SavingsType,
        direction: TransactionDirection,
        amount: Long,
        source: TransactionSource,
        receiptImageLocalUri: String?,
        ocrSummary: String?
    ): Result<WriteResult<String>> {
        val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val docPath = "users/$userId/transactions/$txId"
        return try {
            val uid = requireUserId(userId)
            require(account.id.isNotBlank()) { "Rekening tujuan harus dipilih." }
            require(amount in 1L..10_000_000_000L) { "Nominal harus lebih dari Rp 0." }
            if (direction == TransactionDirection.DEBET && amount > account.totalBalance) {
                throw IllegalArgumentException("Saldo rekening tidak mencukupi untuk penarikan ini.")
            }

            val cleanDesc = description.trim().take(160).ifEmpty {
                if (direction == TransactionDirection.KREDIT) "Setoran Tabungan" else "Penarikan Tabungan"
            }
            val cleanSandi = sandiCode.trim().uppercase().take(12).ifEmpty { direction.defaultSandi }
            val safeDateMs = transactionDateEpochMs.coerceAtLeast(1L)

            val safeCoopName = account.name.trim().ifEmpty { "Rekening" }.take(80)
            val pendingNewTx = SavingsTransaction(
                id = txId,
                userId = uid,
                cooperativeId = account.id,
                cooperativeName = safeCoopName,
                transactionDateEpochMs = safeDateMs,
                dateLabel = formatPassbookDate(safeDateMs),
                sandiCode = cleanSandi,
                description = cleanDesc,
                savingsType = savingsType.name,
                direction = direction.name,
                amount = amount,
                verified = true,
                source = source.name
            )

            val recomputed = computeChronologicalPassbook(existingAccountTransactions + pendingNewTx)
            val newTxRunning = recomputed.firstOrNull { it.transaction.id == txId }?.computedRunningBalance
                ?: if (direction == TransactionDirection.KREDIT) account.totalBalance + amount
                else (account.totalBalance - amount).coerceAtLeast(0L)

            val newTotal = if (existingAccountTransactions.isEmpty() && account.totalBalance > 0L) {
                if (direction == TransactionDirection.KREDIT) account.totalBalance + amount
                else (account.totalBalance - amount).coerceAtLeast(0L)
            } else {
                recomputed.lastOrNull()?.computedRunningBalance ?: 0L
            }.coerceIn(0L, 10_000_000_000L)

            val batch = db.batch()
            batch.update(
                coopsCol(uid).document(account.id),
                mapOf(
                    "simpananPokok" to 0L,
                    "simpananWajib" to 0L,
                    "tabunganSukarela" to newTotal,
                    "totalBalance" to newTotal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val txPayload = buildMap<String, Any> {
                put("userId", uid)
                put("cooperativeId", account.id)
                put("cooperativeName", safeCoopName)
                put("transactionDateEpochMs", safeDateMs)
                put("dateLabel", formatPassbookDate(safeDateMs))
                put("sandiCode", cleanSandi)
                put("description", cleanDesc)
                put("savingsType", savingsType.name)
                put("direction", direction.name)
                put("amount", amount)
                put("runningBalance", newTxRunning.coerceIn(0L, 10_000_000_000L))
                put("verified", true)
                put("source", source.name)
                if (!receiptImageLocalUri.isNullOrBlank()) {
                    put("receiptImageLocalUri", receiptImageLocalUri.take(500))
                }
                if (!ocrSummary.isNullOrBlank()) {
                    put("ocrSummary", ocrSummary.take(200))
                }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            batch.set(txCol(uid).document(txId), txPayload)

            // Sync running balances for any existing entries whose balance shifted (e.g., backdated tx)
            recomputed
                .filter { it.transaction.id != txId && it.transaction.runningBalance != it.computedRunningBalance }
                .take(400)
                .forEach { row ->
                    batch.update(
                        txCol(uid).document(row.transaction.id),
                        mapOf(
                            "runningBalance" to row.computedRunningBalance.coerceIn(0L, 10_000_000_000L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

            val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                operationType = OperationType.WRITE,
                path = docPath
            )
            Result.success(WriteResult(txId, synced, offline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateTransaction(
        userId: String,
        account: CooperativeAccount,
        existingAccountTransactions: List<SavingsTransaction>,
        originalTransaction: SavingsTransaction,
        newDateEpochMs: Long,
        newDirection: TransactionDirection,
        newAmount: Long,
        newDescription: String,
        newSandiCode: String
    ): Result<WriteResult<Unit>> {
        val docPath = "users/$userId/transactions/${originalTransaction.id}"
        return try {
            val uid = requireUserId(userId)
            require(originalTransaction.id.isNotBlank()) { "ID transaksi tidak valid." }
            require(newAmount in 1L..10_000_000_000L) { "Nominal harus lebih dari Rp 0." }

            val cleanDesc = newDescription.trim().take(160).ifEmpty {
                if (newDirection == TransactionDirection.KREDIT) "Setoran Tabungan" else "Penarikan Tabungan"
            }
            val cleanSandi = newSandiCode.trim().uppercase().take(12).ifEmpty { newDirection.defaultSandi }
            val safeDateMs = newDateEpochMs.coerceAtLeast(1L)

            val updatedList = existingAccountTransactions.map { tx ->
                if (tx.id == originalTransaction.id) {
                    tx.copy(
                        transactionDateEpochMs = safeDateMs,
                        dateLabel = formatPassbookDate(safeDateMs),
                        direction = newDirection.name,
                        amount = newAmount,
                        description = cleanDesc,
                        sandiCode = cleanSandi
                    )
                } else {
                    tx
                }
            }

            val recomputed = computeChronologicalPassbook(updatedList)
            val editedRunning = recomputed.firstOrNull { it.transaction.id == originalTransaction.id }
                ?.computedRunningBalance ?: 0L
            val newTotal = (recomputed.lastOrNull()?.computedRunningBalance ?: 0L)
                .coerceIn(0L, 10_000_000_000L)

            val batch = db.batch()
            batch.update(
                txCol(uid).document(originalTransaction.id),
                mapOf(
                    "transactionDateEpochMs" to safeDateMs,
                    "dateLabel" to formatPassbookDate(safeDateMs),
                    "sandiCode" to cleanSandi,
                    "description" to cleanDesc,
                    "direction" to newDirection.name,
                    "amount" to newAmount,
                    "savingsType" to originalTransaction.savingsTypeEnum.name,
                    "runningBalance" to editedRunning.coerceIn(0L, 10_000_000_000L),
                    "verified" to originalTransaction.verified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            recomputed
                .filter { it.transaction.id != originalTransaction.id && it.transaction.runningBalance != it.computedRunningBalance }
                .take(400)
                .forEach { row ->
                    batch.update(
                        txCol(uid).document(row.transaction.id),
                        mapOf(
                            "runningBalance" to row.computedRunningBalance.coerceIn(0L, 10_000_000_000L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

            batch.update(
                coopsCol(uid).document(account.id),
                mapOf(
                    "simpananPokok" to 0L,
                    "simpananWajib" to 0L,
                    "tabunganSukarela" to newTotal,
                    "totalBalance" to newTotal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                operationType = OperationType.UPDATE,
                path = docPath
            )
            Result.success(WriteResult(Unit, synced, offline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleTransactionVerified(
        userId: String,
        transactionId: String,
        newVerified: Boolean
    ): Result<WriteResult<Unit>> {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireUserId(userId)
            require(transactionId.isNotBlank()) { "ID transaksi tidak valid." }
            val (synced, offline) = txCol(uid).document(transactionId)
                .update(
                    mapOf(
                        "verified" to newVerified,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .awaitWriteOrQueueOffline(
                    operationType = OperationType.UPDATE,
                    path = docPath
                )
            Result.success(WriteResult(Unit, synced, offline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteTransactionAndAdjustBalance(
        userId: String,
        account: CooperativeAccount,
        existingAccountTransactions: List<SavingsTransaction>,
        transaction: SavingsTransaction
    ): Result<WriteResult<Unit>> {
        val docPath = "users/$userId/transactions/${transaction.id}"
        return try {
            val uid = requireUserId(userId)
            val remaining = existingAccountTransactions.filter { it.id != transaction.id }
            val recomputed = computeChronologicalPassbook(remaining)
            val newTotal = (recomputed.lastOrNull()?.computedRunningBalance ?: 0L)
                .coerceIn(0L, 10_000_000_000L)

            val batch = db.batch()
            batch.delete(txCol(uid).document(transaction.id))
            batch.update(
                coopsCol(uid).document(account.id),
                mapOf(
                    "simpananPokok" to 0L,
                    "simpananWajib" to 0L,
                    "tabunganSukarela" to newTotal,
                    "totalBalance" to newTotal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            recomputed
                .filter { it.transaction.runningBalance != it.computedRunningBalance }
                .take(400)
                .forEach { row ->
                    batch.update(
                        txCol(uid).document(row.transaction.id),
                        mapOf(
                            "runningBalance" to row.computedRunningBalance.coerceIn(0L, 10_000_000_000L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

            val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                operationType = OperationType.DELETE,
                path = docPath
            )
            Result.success(WriteResult(Unit, synced, offline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun seedSampleData(
        userId: String,
        ownerDisplayName: String,
        onlyIfEmpty: Boolean
    ): Result<WriteResult<Boolean>> {
        val path = "users/$userId/cooperatives"
        return try {
            val uid = requireUserId(userId)
            if (onlyIfEmpty) {
                val existing = coopsCol(uid).limit(1).getWithCacheFallback()
                if (existing != null && !existing.isEmpty) {
                    return Result.success(WriteResult(false, syncedToCloud = true))
                }
            }

            val cleanOwner = ownerDisplayName.trim().ifEmpty { "Pemilik Rekening" }.take(60)
            val now = Calendar.getInstance()
            fun daysAgoMs(days: Int): Long {
                val cal = (now.clone() as Calendar)
                cal.add(Calendar.DAY_OF_YEAR, -days)
                return cal.timeInMillis
            }

            val batch = db.batch()

            // 1. Koperasi Eco-Tembakau Tingwe
            val acc1Id = "coop_sample_tingwe"
            val acc1Name = "Koperasi Eco-Tembakau Tingwe"
            batch.set(
                coopsCol(uid).document(acc1Id),
                mapOf(
                    "userId" to uid,
                    "name" to acc1Name,
                    "memberNumber" to "KOP-TW-0148-992",
                    "memberName" to cleanOwner,
                    "branchOrLocation" to "Jl. Raya Parakan No. 18, Temanggung",
                    "themeColorKey" to CooperativeThemeColor.LEAF_GREEN.name,
                    "simpananPokok" to 0L,
                    "simpananWajib" to 0L,
                    "tabunganSukarela" to 4_250_000L,
                    "totalBalance" to 4_250_000L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 2. KSP Sejahtera Mandiri
            val acc2Id = "coop_sample_ksp_mandiri"
            val acc2Name = "KSP Sejahtera Mandiri"
            batch.set(
                coopsCol(uid).document(acc2Id),
                mapOf(
                    "userId" to uid,
                    "name" to acc2Name,
                    "memberNumber" to "2024-8812-0041",
                    "memberName" to cleanOwner,
                    "branchOrLocation" to "Jl. Diponegoro No. 45, Magelang",
                    "themeColorKey" to CooperativeThemeColor.TEAL_HERITAGE.name,
                    "simpananPokok" to 0L,
                    "simpananWajib" to 0L,
                    "tabunganSukarela" to 2_650_000L,
                    "totalBalance" to 2_650_000L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 3. Bank BRI Unit Kota
            val acc3Id = "coop_sample_bri_unit"
            val acc3Name = "Bank BRI Unit Kota"
            batch.set(
                coopsCol(uid).document(acc3Id),
                mapOf(
                    "userId" to uid,
                    "name" to acc3Name,
                    "memberNumber" to "0102-01-048291-50-7",
                    "memberName" to cleanOwner,
                    "branchOrLocation" to "Jl. Jend. Sudirman No. 12, Temanggung",
                    "themeColorKey" to CooperativeThemeColor.HARVEST_GOLD.name,
                    "simpananPokok" to 0L,
                    "simpananWajib" to 0L,
                    "tabunganSukarela" to 3_100_000L,
                    "totalBalance" to 3_100_000L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            data class SeedTx(
                val id: String,
                val coopId: String,
                val coopName: String,
                val daysAgo: Int,
                val sandi: String,
                val desc: String,
                val dir: TransactionDirection,
                val amount: Long,
                val running: Long
            )

            val seedTransactions = listOf(
                // Rekening 1 -> 4.250.000
                SeedTx("tx_seed_s01", acc1Id, acc1Name, 95, "SLD", "Setoran Awal Buku Tabungan", TransactionDirection.KREDIT, 1_000_000L, 1_000_000L),
                SeedTx("tx_seed_s02", acc1Id, acc1Name, 70, "STR", "Nabung Mingguan Tunai", TransactionDirection.KREDIT, 750_000L, 1_750_000L),
                SeedTx("tx_seed_s03", acc1Id, acc1Name, 45, "STR", "Setoran Hasil Usaha", TransactionDirection.KREDIT, 1_500_000L, 3_250_000L),
                SeedTx("tx_seed_s04", acc1Id, acc1Name, 28, "TRK", "Tarik Tunai Kebutuhan Mendadak", TransactionDirection.DEBET, 500_000L, 2_750_000L),
                SeedTx("tx_seed_s05", acc1Id, acc1Name, 11, "STR", "Setoran Rutin Bulanan", TransactionDirection.KREDIT, 1_000_000L, 3_750_000L),
                SeedTx("tx_seed_s06", acc1Id, acc1Name, 3, "STR", "Nabung via Loket Koperasi", TransactionDirection.KREDIT, 500_000L, 4_250_000L),

                // Rekening 2 -> 2.650.000
                SeedTx("tx_seed_s07", acc2Id, acc2Name, 80, "SLD", "Pembukaan Rekening Tabungan", TransactionDirection.KREDIT, 800_000L, 800_000L),
                SeedTx("tx_seed_s08", acc2Id, acc2Name, 42, "STR", "Setoran Tabungan Bulanan", TransactionDirection.KREDIT, 1_200_000L, 2_000_000L),
                SeedTx("tx_seed_s09", acc2Id, acc2Name, 19, "TRK", "Tarik Sebagian Saldo", TransactionDirection.DEBET, 350_000L, 1_650_000L),
                SeedTx("tx_seed_s10", acc2Id, acc2Name, 5, "STR", "Nabung Akhir Pekan", TransactionDirection.KREDIT, 1_000_000L, 2_650_000L),

                // Rekening 3 -> 3.100.000
                SeedTx("tx_seed_s11", acc3Id, acc3Name, 60, "SLD", "Saldo Awal Simpedes", TransactionDirection.KREDIT, 1_500_000L, 1_500_000L),
                SeedTx("tx_seed_s12", acc3Id, acc3Name, 30, "STR", "Transfer Sisihan Gaji", TransactionDirection.KREDIT, 1_250_000L, 2_750_000L),
                SeedTx("tx_seed_s13", acc3Id, acc3Name, 14, "TRK", "Tarik ATM", TransactionDirection.DEBET, 400_000L, 2_350_000L),
                SeedTx("tx_seed_s14", acc3Id, acc3Name, 2, "STR", "Setor Tunai Agen BRILink", TransactionDirection.KREDIT, 750_000L, 3_100_000L)
            )

            seedTransactions.forEach { tx ->
                val dateMs = daysAgoMs(tx.daysAgo)
                batch.set(
                    txCol(uid).document(tx.id),
                    mapOf(
                        "userId" to uid,
                        "cooperativeId" to tx.coopId,
                        "cooperativeName" to tx.coopName,
                        "transactionDateEpochMs" to dateMs,
                        "dateLabel" to formatPassbookDate(dateMs),
                        "sandiCode" to tx.sandi,
                        "description" to tx.desc,
                        "savingsType" to SavingsType.TABUNGAN_SUKARELA.name,
                        "direction" to tx.dir.name,
                        "amount" to tx.amount,
                        "runningBalance" to tx.running,
                        "verified" to true,
                        "source" to TransactionSource.SEED.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                operationType = OperationType.WRITE,
                path = path
            )
            Result.success(WriteResult(true, synced, offline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun restoreBackupData(
        userId: String,
        backup: ParsedBackupData,
        replaceExisting: Boolean
    ): Result<WriteResult<Pair<Int, Int>>> {
        val path = "users/$userId/cooperatives"
        return try {
            val uid = requireUserId(userId)
            require(backup.accounts.isNotEmpty()) {
                "File backup tidak memiliki data rekening."
            }

            var allSynced = true
            var anyOffline = false
            if (replaceExisting) {
                val existingTxs = txCol(uid).getWithCacheFallback(RESTORE_ACK_TIMEOUT_MS)?.documents.orEmpty()
                existingTxs.map { it.reference }.chunked(350).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it) }
                    val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                        timeoutMs = if (allSynced) RESTORE_ACK_TIMEOUT_MS else OFFLINE_QUEUE_GRACE_MS,
                        operationType = OperationType.DELETE,
                        path = path
                    )
                    if (!synced) allSynced = false
                    if (offline) anyOffline = true
                }
                val existingCoops = coopsCol(uid).getWithCacheFallback(RESTORE_ACK_TIMEOUT_MS)?.documents.orEmpty()
                existingCoops.map { it.reference }.chunked(350).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it) }
                    val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                        timeoutMs = if (allSynced) RESTORE_ACK_TIMEOUT_MS else OFFLINE_QUEUE_GRACE_MS,
                        operationType = OperationType.DELETE,
                        path = path
                    )
                    if (!synced) allSynced = false
                    if (offline) anyOffline = true
                }
            }

            // If merging, generate fresh IDs so we never overwrite or hit update-rule key checks on existing docs
            val accountIdRemap = mutableMapOf<String, String>()
            val uniqueSuffix = UUID.randomUUID().toString().replace("-", "").take(6)

            val accountsToWrite = backup.accounts.map { acc ->
                val targetId = if (replaceExisting) {
                    acc.id.take(120)
                } else {
                    "${acc.id.take(100)}_$uniqueSuffix"
                }
                accountIdRemap[acc.id] = targetId
                acc.copy(id = targetId)
            }

            // 1. Write all cooperative accounts FIRST so `existsAfter` rules pass for all transaction batches
            accountsToWrite.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { acc ->
                    val cleanBalance = acc.totalBalance.coerceIn(0L, 10_000_000_000L)
                    batch.set(
                        coopsCol(uid).document(acc.id),
                        mapOf(
                            "userId" to uid,
                            "name" to acc.name.trim().ifBlank { "Rekening" }.take(80),
                            "memberNumber" to acc.memberNumber.trim().ifBlank { "-" }.take(40),
                            "memberName" to acc.memberName.trim().ifBlank { "Pemilik Rekening" }.take(60),
                            "branchOrLocation" to acc.branchOrLocation.trim().take(160),
                            "themeColorKey" to acc.themeColor.name,
                            "simpananPokok" to 0L,
                            "simpananWajib" to 0L,
                            "tabunganSukarela" to cleanBalance,
                            "totalBalance" to cleanBalance,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                    timeoutMs = if (allSynced) RESTORE_ACK_TIMEOUT_MS else OFFLINE_QUEUE_GRACE_MS,
                    operationType = OperationType.WRITE,
                    path = path
                )
                if (!synced) allSynced = false
                if (offline) anyOffline = true
            }

            // 2. Write transactions in chunks of 350 (well below Firestore's 500-op batch limit)
            val validTxs = backup.transactions.mapIndexedNotNull { idx, tx ->
                val targetCoopId = accountIdRemap[tx.cooperativeId] ?: return@mapIndexedNotNull null
                val targetTxId = if (replaceExisting) {
                    tx.id.take(120)
                } else {
                    "${tx.id.take(92)}_${uniqueSuffix}_$idx"
                }
                tx.copy(id = targetTxId, cooperativeId = targetCoopId)
            }

            validTxs.chunked(350).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { tx ->
                    val safeDate = tx.transactionDateEpochMs.coerceAtLeast(1L)
                    val safeAmount = tx.amount.coerceIn(1L, 10_000_000_000L)
                    val safeRunning = tx.runningBalance.coerceIn(0L, 10_000_000_000L)
                    val payload = buildMap<String, Any> {
                        put("userId", uid)
                        put("cooperativeId", tx.cooperativeId)
                        put("cooperativeName", tx.cooperativeName.trim().ifBlank { "Rekening" }.take(80))
                        put("transactionDateEpochMs", safeDate)
                        put("dateLabel", tx.dateLabel.ifBlank { formatPassbookDate(safeDate) }.take(20))
                        put("sandiCode", tx.sandiCode.trim().uppercase().ifBlank { tx.direction.defaultSandi }.take(12))
                        put("description", tx.description.trim().ifBlank { tx.direction.displayName }.take(160))
                        put("savingsType", tx.savingsType.name)
                        put("direction", tx.direction.name)
                        put("amount", safeAmount)
                        put("runningBalance", safeRunning)
                        put("verified", tx.verified)
                        put("source", tx.source.name)
                        if (!tx.ocrSummary.isNullOrBlank()) {
                            put("ocrSummary", tx.ocrSummary.take(200))
                        }
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    batch.set(txCol(uid).document(tx.id), payload)
                }
                val (synced, offline) = batch.commit().awaitWriteOrQueueOffline(
                    timeoutMs = if (allSynced) RESTORE_ACK_TIMEOUT_MS else OFFLINE_QUEUE_GRACE_MS,
                    operationType = OperationType.WRITE,
                    path = path
                )
                if (!synced) allSynced = false
                if (offline) anyOffline = true
            }

            Result.success(WriteResult(accountsToWrite.size to validTxs.size, allSynced, anyOffline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private companion object {
        const val WRITE_ACK_TIMEOUT_MS = 450L
        const val OFFLINE_QUEUE_GRACE_MS = 0L
        const val RESTORE_ACK_TIMEOUT_MS = 1_500L
        const val READ_TIMEOUT_MS = 2_000L
        const val CACHE_READ_TIMEOUT_MS = 2_000L
        const val CLOUD_OP_TIMEOUT_MS = 20_000L
        const val DISABLE_NETWORK_TIMEOUT_MS = 3_000L

        val TERMINAL_SYNC_ERROR_CODES = setOf(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            FirebaseFirestoreException.Code.UNAUTHENTICATED,
            FirebaseFirestoreException.Code.INVALID_ARGUMENT,
            FirebaseFirestoreException.Code.FAILED_PRECONDITION
        )
    }
}
