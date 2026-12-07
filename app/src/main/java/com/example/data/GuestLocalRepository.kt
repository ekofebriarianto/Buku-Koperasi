package com.example.data

import android.content.Context
import com.example.util.formatPassbookDate
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Date
import java.util.UUID

/**
 * 100% on-device local repository for Guest Mode ("Mode Tamu").
 *
 * Persists accounts and transactions atomically in private app internal storage
 * (`filesDir/guest_koperasi_store.json`). Never touches Firebase Auth or Firestore,
 * keeping guest data strictly isolated from Google-authenticated cloud storage.
 */
class GuestLocalRepository(context: Context) : KoperasiDataSource {

    private val appContext = context.applicationContext
    private val storeMutex = Mutex()
    private var loadedFromDisk = false

    private val accountsFlow = MutableStateFlow<List<CooperativeAccount>>(emptyList())
    private val transactionsFlow = MutableStateFlow<List<SavingsTransaction>>(emptyList())

    override val hasPendingCloudWrites: Flow<Boolean> = flowOf(false)

    private val _delayedSyncWarnings = MutableSharedFlow<String>(extraBufferCapacity = 1)
    override val delayedSyncWarnings: SharedFlow<String> = _delayedSyncWarnings.asSharedFlow()

    private fun requireGuestUserId(expectedUserId: String) {
        check(expectedUserId == GUEST_USER_ID) {
            "Operasi mode tamu tidak valid untuk sesi ini."
        }
    }

    private suspend fun ensureLoaded() {
        if (loadedFromDisk) return
        storeMutex.withLock {
            if (loadedFromDisk) return
            val (accs, txs) = readStoreFile(appContext)
            accountsFlow.value = accs
            transactionsFlow.value = txs
            loadedFromDisk = true
        }
    }

    private suspend fun persistLocked(
        accounts: List<CooperativeAccount>,
        transactions: List<SavingsTransaction>
    ) {
        withContext(Dispatchers.IO) {
            val file = storeFile(appContext)
            val tmpFile = File(appContext.filesDir, "$STORE_FILE_NAME.tmp")
            val json = encodeStoreJson(accounts, transactions)
            tmpFile.writeText(json, Charsets.UTF_8)
            if (file.exists() && !tmpFile.renameTo(file)) {
                file.writeText(json, Charsets.UTF_8)
                runCatching { tmpFile.delete() }
            } else if (!file.exists()) {
                if (!tmpFile.renameTo(file)) {
                    file.writeText(json, Charsets.UTF_8)
                    runCatching { tmpFile.delete() }
                }
            }
        }
        accountsFlow.value = accounts
        transactionsFlow.value = transactions
    }

    override fun observeCooperatives(userId: String): Flow<List<CooperativeAccount>> = flow {
        requireGuestUserId(userId)
        ensureLoaded()
        emitAll(accountsFlow.map { list -> list.sortedByDescending { it.totalBalance } })
    }

    override fun observeTransactions(userId: String): Flow<List<SavingsTransaction>> = flow {
        requireGuestUserId(userId)
        ensureLoaded()
        emitAll(transactionsFlow.map { list -> list.sortedByDescending { it.transactionDateEpochMs } })
    }

    override suspend fun backupToCloud(userId: String): Result<CloudSyncSummary> {
        return Result.failure(
            IllegalStateException("Mode Tamu hanya menyimpan data di HP. Masuk dengan Google untuk backup ke Cloud Firebase.")
        )
    }

    override suspend fun restoreFromCloud(userId: String): Result<CloudSyncSummary> {
        return Result.failure(
            IllegalStateException("Mode Tamu tidak terhubung ke Cloud. Masuk dengan Google untuk restore dari Cloud Firebase.")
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
    ): Result<WriteResult<String>> = try {
        requireGuestUserId(userId)
        val cleanName = name.trim().take(80)
        val cleanAccountNo = accountNumber.trim().take(40)
        val cleanOwnerName = ownerName.trim().ifEmpty { DEFAULT_GUEST_DISPLAY_NAME }.take(60)
        val cleanAddress = address.trim().take(160)
        require(cleanName.isNotEmpty()) { "Nama bank / koperasi wajib diisi." }
        require(cleanAccountNo.isNotEmpty()) { "Nomor rekening wajib diisi." }
        require(initialBalance in 0L..MAX_BALANCE) { "Saldo awal tidak valid." }

        val coopId = "coop_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val nowMs = System.currentTimeMillis()
        val nowTs = Timestamp(Date(nowMs))

        val newAcc = CooperativeAccount(
            id = coopId,
            userId = GUEST_USER_ID,
            name = cleanName,
            memberNumber = cleanAccountNo,
            memberName = cleanOwnerName,
            branchOrLocation = cleanAddress,
            themeColorKey = themeColor.name,
            simpananPokok = 0L,
            simpananWajib = 0L,
            tabunganSukarela = initialBalance,
            totalBalance = initialBalance,
            createdAt = nowTs,
            updatedAt = nowTs
        )

        ensureLoaded()
        storeMutex.withLock {
            val nextAccounts = accountsFlow.value + newAcc
            val nextTxs = if (initialBalance > 0L) {
                val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                transactionsFlow.value + SavingsTransaction(
                    id = txId,
                    userId = GUEST_USER_ID,
                    cooperativeId = coopId,
                    cooperativeName = cleanName,
                    transactionDateEpochMs = nowMs,
                    dateLabel = formatPassbookDate(nowMs),
                    sandiCode = "SLD",
                    description = "Saldo Awal Rekening",
                    savingsType = SavingsType.TABUNGAN_SUKARELA.name,
                    direction = TransactionDirection.KREDIT.name,
                    amount = initialBalance,
                    runningBalance = initialBalance,
                    verified = true,
                    source = TransactionSource.MANUAL.name,
                    createdAt = nowTs,
                    updatedAt = nowTs
                )
            } else {
                transactionsFlow.value
            }
            persistLocked(nextAccounts, nextTxs)
        }
        Result.success(WriteResult(coopId, syncedToCloud = false, queuedWhileOffline = true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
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
    ): Result<WriteResult<Unit>> = try {
        requireGuestUserId(userId)
        val cleanName = name.trim().take(80)
        val cleanAccountNo = accountNumber.trim().take(40)
        val cleanOwnerName = ownerName.trim().ifEmpty { DEFAULT_GUEST_DISPLAY_NAME }.take(60)
        val cleanAddress = address.trim().take(160)
        require(accountId.isNotBlank()) { "ID rekening tidak valid." }
        require(cleanName.isNotEmpty() && cleanAccountNo.isNotEmpty()) {
            "Nama bank/koperasi dan nomor rekening wajib diisi."
        }

        val nowTs = Timestamp(Date(System.currentTimeMillis()))
        ensureLoaded()
        storeMutex.withLock {
            val nextAccounts = accountsFlow.value.map { acc ->
                if (acc.id == accountId) {
                    acc.copy(
                        name = cleanName,
                        memberNumber = cleanAccountNo,
                        memberName = cleanOwnerName,
                        branchOrLocation = cleanAddress,
                        themeColorKey = themeColor.name,
                        updatedAt = nowTs
                    )
                } else {
                    acc
                }
            }
            val nextTxs = transactionsFlow.value.map { tx ->
                if (tx.cooperativeId == accountId && tx.cooperativeName != cleanName) {
                    tx.copy(cooperativeName = cleanName, updatedAt = nowTs)
                } else {
                    tx
                }
            }
            persistLocked(nextAccounts, nextTxs)
        }
        Result.success(WriteResult(Unit, syncedToCloud = false, queuedWhileOffline = true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteAccountAndTransactions(
        userId: String,
        accountId: String,
        knownTransactionIds: List<String>
    ): Result<WriteResult<Unit>> = try {
        requireGuestUserId(userId)
        require(accountId.isNotBlank()) { "ID rekening tidak valid." }
        val knownSet = knownTransactionIds.toSet()
        ensureLoaded()
        storeMutex.withLock {
            val nextAccounts = accountsFlow.value.filterNot { it.id == accountId }
            val nextTxs = transactionsFlow.value.filterNot {
                it.cooperativeId == accountId || it.id in knownSet
            }
            persistLocked(nextAccounts, nextTxs)
        }
        Result.success(WriteResult(Unit, syncedToCloud = false, queuedWhileOffline = true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteAllSampleData(userId: String): Result<WriteResult<Int>> = try {
        requireGuestUserId(userId)
        ensureLoaded()
        val deletedCount = storeMutex.withLock {
            val sampleCoopIds = accountsFlow.value
                .filter { it.isSampleAccount }
                .map { it.id }
                .toSet()
            val nextAccounts = accountsFlow.value.filterNot { it.id in sampleCoopIds }
            val nextTxs = transactionsFlow.value.filterNot {
                it.cooperativeId in sampleCoopIds || it.isSampleTransaction
            }
            persistLocked(nextAccounts, nextTxs)
            sampleCoopIds.size
        }
        Result.success(WriteResult(deletedCount, syncedToCloud = false, queuedWhileOffline = true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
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
    ): Result<WriteResult<String>> = try {
        requireGuestUserId(userId)
        require(account.id.isNotBlank()) { "Rekening tujuan harus dipilih." }
        require(amount in 1L..MAX_BALANCE) { "Nominal harus lebih dari Rp 0." }

        val cleanDesc = description.trim().take(160).ifEmpty {
            if (direction == TransactionDirection.KREDIT) "Setoran Tabungan" else "Penarikan Tabungan"
        }
        val cleanSandi = sandiCode.trim().uppercase().take(12).ifEmpty { direction.defaultSandi }
        val safeDateMs = transactionDateEpochMs.coerceAtLeast(1L)
        val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val nowTs = Timestamp(Date(System.currentTimeMillis()))

        ensureLoaded()
        storeMutex.withLock {
            val liveAccount = accountsFlow.value.firstOrNull { it.id == account.id } ?: account
            if (direction == TransactionDirection.DEBET && amount > liveAccount.totalBalance) {
                throw IllegalArgumentException("Saldo rekening tidak mencukupi untuk penarikan ini.")
            }
            val safeCoopName = liveAccount.name.trim().ifEmpty { "Rekening" }.take(80)
            val currentAccTxs = transactionsFlow.value.filter { it.cooperativeId == liveAccount.id }

            val pendingNewTx = SavingsTransaction(
                id = txId,
                userId = GUEST_USER_ID,
                cooperativeId = liveAccount.id,
                cooperativeName = safeCoopName,
                transactionDateEpochMs = safeDateMs,
                dateLabel = formatPassbookDate(safeDateMs),
                sandiCode = cleanSandi,
                description = cleanDesc,
                savingsType = savingsType.name,
                direction = direction.name,
                amount = amount,
                verified = true,
                source = source.name,
                receiptImageLocalUri = receiptImageLocalUri?.trim()?.take(500)?.ifBlank { null },
                ocrSummary = ocrSummary?.trim()?.take(200)?.ifBlank { null },
                createdAt = nowTs,
                updatedAt = nowTs
            )

            val recomputed = computeChronologicalPassbook(currentAccTxs + pendingNewTx)
            val runningMap = recomputed.associate {
                it.transaction.id to it.computedRunningBalance.coerceIn(0L, MAX_BALANCE)
            }
            val newTotal = if (currentAccTxs.isEmpty() && liveAccount.totalBalance > 0L) {
                if (direction == TransactionDirection.KREDIT) liveAccount.totalBalance + amount
                else (liveAccount.totalBalance - amount).coerceAtLeast(0L)
            } else {
                recomputed.lastOrNull()?.computedRunningBalance ?: 0L
            }.coerceIn(0L, MAX_BALANCE)

            val nextAccounts = accountsFlow.value.map { acc ->
                if (acc.id == liveAccount.id) {
                    acc.copy(
                        simpananPokok = 0L,
                        simpananWajib = 0L,
                        tabunganSukarela = newTotal,
                        totalBalance = newTotal,
                        updatedAt = nowTs
                    )
                } else {
                    acc
                }
            }
            val savedNewTx = pendingNewTx.copy(runningBalance = runningMap[txId] ?: newTotal)
            val nextTxs = transactionsFlow.value.map { tx ->
                val newRun = runningMap[tx.id]
                if (tx.cooperativeId == liveAccount.id && newRun != null && tx.runningBalance != newRun) {
                    tx.copy(runningBalance = newRun, updatedAt = nowTs)
                } else {
                    tx
                }
            } + savedNewTx

            persistLocked(nextAccounts, nextTxs)
        }
        Result.success(WriteResult(txId, syncedToCloud = false, queuedWhileOffline = true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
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
    ): Result<WriteResult<Unit>> = try {
        requireGuestUserId(userId)
        require(originalTransaction.id.isNotBlank()) { "ID transaksi tidak valid." }
        require(newAmount in 1L..MAX_BALANCE) { "Nominal harus lebih dari Rp 0." }

        val cleanDesc = newDescription.trim().take(160).ifEmpty {
            if (newDirection == TransactionDirection.KREDIT) "Setoran Tabungan" else "Penarikan Tabungan"
        }
        val cleanSandi = newSandiCode.trim().uppercase().take(12).ifEmpty { newDirection.defaultSandi }
        val safeDateMs = newDateEpochMs.coerceAtLeast(1L)
        val nowTs = Timestamp(Date(System.currentTimeMillis()))

        ensureLoaded()
        storeMutex.withLock {
            val accTxs = transactionsFlow.value
                .filter { it.cooperativeId == account.id }
                .map { tx ->
                    if (tx.id == originalTransaction.id) {
                        tx.copy(
                            transactionDateEpochMs = safeDateMs,
                            dateLabel = formatPassbookDate(safeDateMs),
                            direction = newDirection.name,
                            amount = newAmount,
                            description = cleanDesc,
                            sandiCode = cleanSandi,
                            updatedAt = nowTs
                        )
                    } else {
                        tx
                    }
                }
            val recomputed = computeChronologicalPassbook(accTxs)
            val updatedAccTxById = recomputed.associate { row ->
                val run = row.computedRunningBalance.coerceIn(0L, MAX_BALANCE)
                row.transaction.id to row.transaction.copy(runningBalance = run)
            }
            val newTotal = (recomputed.lastOrNull()?.computedRunningBalance ?: 0L)
                .coerceIn(0L, MAX_BALANCE)

            val nextAccounts = accountsFlow.value.map { acc ->
                if (acc.id == account.id) {
                    acc.copy(
                        simpananPokok = 0L,
                        simpananWajib = 0L,
                        tabunganSukarela = newTotal,
                        totalBalance = newTotal,
                        updatedAt = nowTs
                    )
                } else {
                    acc
                }
            }
            val nextTxs = transactionsFlow.value.map { tx ->
                updatedAccTxById[tx.id] ?: tx
            }
            persistLocked(nextAccounts, nextTxs)
        }
        Result.success(WriteResult(Unit, syncedToCloud = false, queuedWhileOffline = true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun toggleTransactionVerified(
        userId: String,
        transactionId: String,
        newVerified: Boolean
    ): Result<WriteResult<Unit>> = try {
        requireGuestUserId(userId)
        require(transactionId.isNotBlank()) { "ID transaksi tidak valid." }
        val nowTs = Timestamp(Date(System.currentTimeMillis()))
        ensureLoaded()
        storeMutex.withLock {
            val nextTxs = transactionsFlow.value.map { tx ->
                if (tx.id == transactionId) {
                    tx.copy(verified = newVerified, updatedAt = nowTs)
                } else {
                    tx
                }
            }
            persistLocked(accountsFlow.value, nextTxs)
        }
        Result.success(WriteResult(Unit, syncedToCloud = false, queuedWhileOffline = true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun deleteTransactionAndAdjustBalance(
        userId: String,
        account: CooperativeAccount,
        existingAccountTransactions: List<SavingsTransaction>,
        transaction: SavingsTransaction
    ): Result<WriteResult<Unit>> = try {
        requireGuestUserId(userId)
        val nowTs = Timestamp(Date(System.currentTimeMillis()))
        ensureLoaded()
        storeMutex.withLock {
            val remainingAccTxs = transactionsFlow.value
                .filter { it.cooperativeId == account.id && it.id != transaction.id }
            val recomputed = computeChronologicalPassbook(remainingAccTxs)
            val runningMap = recomputed.associate {
                it.transaction.id to it.computedRunningBalance.coerceIn(0L, MAX_BALANCE)
            }
            val newTotal = (recomputed.lastOrNull()?.computedRunningBalance ?: 0L)
                .coerceIn(0L, MAX_BALANCE)

            val nextAccounts = accountsFlow.value.map { acc ->
                if (acc.id == account.id) {
                    acc.copy(
                        simpananPokok = 0L,
                        simpananWajib = 0L,
                        tabunganSukarela = newTotal,
                        totalBalance = newTotal,
                        updatedAt = nowTs
                    )
                } else {
                    acc
                }
            }
            val nextTxs = transactionsFlow.value
                .filterNot { it.id == transaction.id }
                .map { tx ->
                    val newRun = runningMap[tx.id]
                    if (tx.cooperativeId == account.id && newRun != null && tx.runningBalance != newRun) {
                        tx.copy(runningBalance = newRun, updatedAt = nowTs)
                    } else {
                        tx
                    }
                }
            persistLocked(nextAccounts, nextTxs)
        }
        Result.success(WriteResult(Unit, syncedToCloud = false, queuedWhileOffline = true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun seedSampleData(
        userId: String,
        ownerDisplayName: String,
        onlyIfEmpty: Boolean
    ): Result<WriteResult<Boolean>> = try {
        requireGuestUserId(userId)
        ensureLoaded()
        val seeded = storeMutex.withLock {
            if (onlyIfEmpty && accountsFlow.value.isNotEmpty()) {
                return@withLock false
            }
            val cleanOwner = ownerDisplayName.trim().ifEmpty { DEFAULT_GUEST_DISPLAY_NAME }.take(60)
            val now = Calendar.getInstance()
            val nowTs = Timestamp(Date(System.currentTimeMillis()))
            fun daysAgoMs(days: Int): Long {
                val cal = (now.clone() as Calendar)
                cal.add(Calendar.DAY_OF_YEAR, -days)
                return cal.timeInMillis
            }

            val acc1Id = "coop_sample_tingwe"
            val acc1Name = "Koperasi Eco-Tembakau Tingwe"
            val acc2Id = "coop_sample_ksp_mandiri"
            val acc2Name = "KSP Sejahtera Mandiri"
            val acc3Id = "coop_sample_bri_unit"
            val acc3Name = "Bank BRI Unit Kota"

            val sampleAccounts = listOf(
                CooperativeAccount(
                    id = acc1Id,
                    userId = GUEST_USER_ID,
                    name = acc1Name,
                    memberNumber = "KOP-TW-0148-992",
                    memberName = cleanOwner,
                    branchOrLocation = "Jl. Raya Parakan No. 18, Temanggung",
                    themeColorKey = CooperativeThemeColor.LEAF_GREEN.name,
                    tabunganSukarela = 4_250_000L,
                    totalBalance = 4_250_000L,
                    createdAt = nowTs,
                    updatedAt = nowTs
                ),
                CooperativeAccount(
                    id = acc2Id,
                    userId = GUEST_USER_ID,
                    name = acc2Name,
                    memberNumber = "2024-8812-0041",
                    memberName = cleanOwner,
                    branchOrLocation = "Jl. Diponegoro No. 45, Magelang",
                    themeColorKey = CooperativeThemeColor.TEAL_HERITAGE.name,
                    tabunganSukarela = 2_650_000L,
                    totalBalance = 2_650_000L,
                    createdAt = nowTs,
                    updatedAt = nowTs
                ),
                CooperativeAccount(
                    id = acc3Id,
                    userId = GUEST_USER_ID,
                    name = acc3Name,
                    memberNumber = "0102-01-048291-50-7",
                    memberName = cleanOwner,
                    branchOrLocation = "Jl. Jend. Sudirman No. 12, Temanggung",
                    themeColorKey = CooperativeThemeColor.HARVEST_GOLD.name,
                    tabunganSukarela = 3_100_000L,
                    totalBalance = 3_100_000L,
                    createdAt = nowTs,
                    updatedAt = nowTs
                )
            )

            fun seedTx(
                id: String,
                coopId: String,
                coopName: String,
                daysAgo: Int,
                sandi: String,
                desc: String,
                dir: TransactionDirection,
                amount: Long,
                running: Long
            ): SavingsTransaction {
                val dateMs = daysAgoMs(daysAgo)
                return SavingsTransaction(
                    id = id,
                    userId = GUEST_USER_ID,
                    cooperativeId = coopId,
                    cooperativeName = coopName,
                    transactionDateEpochMs = dateMs,
                    dateLabel = formatPassbookDate(dateMs),
                    sandiCode = sandi,
                    description = desc,
                    savingsType = SavingsType.TABUNGAN_SUKARELA.name,
                    direction = dir.name,
                    amount = amount,
                    runningBalance = running,
                    verified = true,
                    source = TransactionSource.SEED.name,
                    createdAt = nowTs,
                    updatedAt = nowTs
                )
            }

            val sampleTxs = listOf(
                seedTx("tx_seed_s01", acc1Id, acc1Name, 95, "SLD", "Setoran Awal Buku Tabungan", TransactionDirection.KREDIT, 1_000_000L, 1_000_000L),
                seedTx("tx_seed_s02", acc1Id, acc1Name, 70, "STR", "Nabung Mingguan Tunai", TransactionDirection.KREDIT, 750_000L, 1_750_000L),
                seedTx("tx_seed_s03", acc1Id, acc1Name, 45, "STR", "Setoran Hasil Usaha", TransactionDirection.KREDIT, 1_500_000L, 3_250_000L),
                seedTx("tx_seed_s04", acc1Id, acc1Name, 28, "TRK", "Tarik Tunai Kebutuhan Mendadak", TransactionDirection.DEBET, 500_000L, 2_750_000L),
                seedTx("tx_seed_s05", acc1Id, acc1Name, 11, "STR", "Setoran Rutin Bulanan", TransactionDirection.KREDIT, 1_000_000L, 3_750_000L),
                seedTx("tx_seed_s06", acc1Id, acc1Name, 3, "STR", "Nabung via Loket Koperasi", TransactionDirection.KREDIT, 500_000L, 4_250_000L),
                seedTx("tx_seed_s07", acc2Id, acc2Name, 80, "SLD", "Pembukaan Rekening Tabungan", TransactionDirection.KREDIT, 800_000L, 800_000L),
                seedTx("tx_seed_s08", acc2Id, acc2Name, 42, "STR", "Setoran Tabungan Bulanan", TransactionDirection.KREDIT, 1_200_000L, 2_000_000L),
                seedTx("tx_seed_s09", acc2Id, acc2Name, 19, "TRK", "Tarik Sebagian Saldo", TransactionDirection.DEBET, 350_000L, 1_650_000L),
                seedTx("tx_seed_s10", acc2Id, acc2Name, 5, "STR", "Nabung Akhir Pekan", TransactionDirection.KREDIT, 1_000_000L, 2_650_000L),
                seedTx("tx_seed_s11", acc3Id, acc3Name, 60, "SLD", "Saldo Awal Simpedes", TransactionDirection.KREDIT, 1_500_000L, 1_500_000L),
                seedTx("tx_seed_s12", acc3Id, acc3Name, 30, "STR", "Transfer Sisihan Gaji", TransactionDirection.KREDIT, 1_250_000L, 2_750_000L),
                seedTx("tx_seed_s13", acc3Id, acc3Name, 14, "TRK", "Tarik ATM", TransactionDirection.DEBET, 400_000L, 2_350_000L),
                seedTx("tx_seed_s14", acc3Id, acc3Name, 2, "STR", "Setor Tunai Agen BRILink", TransactionDirection.KREDIT, 750_000L, 3_100_000L)
            )

            val sampleAccIds = sampleAccounts.map { it.id }.toSet()
            val sampleTxIds = sampleTxs.map { it.id }.toSet()
            val nextAccounts = accountsFlow.value.filterNot { it.id in sampleAccIds } + sampleAccounts
            val nextTxs = transactionsFlow.value.filterNot { it.id in sampleTxIds } + sampleTxs
            persistLocked(nextAccounts, nextTxs)
            true
        }
        Result.success(WriteResult(seeded, syncedToCloud = false, queuedWhileOffline = true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun restoreBackupData(
        userId: String,
        backup: ParsedBackupData,
        replaceExisting: Boolean
    ): Result<WriteResult<Pair<Int, Int>>> = try {
        requireGuestUserId(userId)
        require(backup.accounts.isNotEmpty()) { "File backup tidak memiliki data rekening." }
        val nowTs = Timestamp(Date(System.currentTimeMillis()))
        val uniqueSuffix = UUID.randomUUID().toString().replace("-", "").take(6)
        val accountIdRemap = mutableMapOf<String, String>()

        val importedAccounts = backup.accounts.map { acc ->
            val targetId = if (replaceExisting) {
                acc.id.take(120)
            } else {
                "${acc.id.take(100)}_$uniqueSuffix"
            }
            accountIdRemap[acc.id] = targetId
            val cleanBalance = acc.totalBalance.coerceIn(0L, MAX_BALANCE)
            CooperativeAccount(
                id = targetId,
                userId = GUEST_USER_ID,
                name = acc.name.trim().ifBlank { "Rekening" }.take(80),
                memberNumber = acc.memberNumber.trim().ifBlank { "-" }.take(40),
                memberName = acc.memberName.trim().ifBlank { DEFAULT_GUEST_DISPLAY_NAME }.take(60),
                branchOrLocation = acc.branchOrLocation.trim().take(160),
                themeColorKey = acc.themeColor.name,
                simpananPokok = 0L,
                simpananWajib = 0L,
                tabunganSukarela = cleanBalance,
                totalBalance = cleanBalance,
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }

        val importedTxs = backup.transactions.mapIndexedNotNull { idx, tx ->
            val targetCoopId = accountIdRemap[tx.cooperativeId] ?: return@mapIndexedNotNull null
            val targetTxId = if (replaceExisting) {
                tx.id.take(120)
            } else {
                "${tx.id.take(92)}_${uniqueSuffix}_$idx"
            }
            val safeDate = tx.transactionDateEpochMs.coerceAtLeast(1L)
            SavingsTransaction(
                id = targetTxId,
                userId = GUEST_USER_ID,
                cooperativeId = targetCoopId,
                cooperativeName = tx.cooperativeName.trim().ifBlank { "Rekening" }.take(80),
                transactionDateEpochMs = safeDate,
                dateLabel = tx.dateLabel.ifBlank { formatPassbookDate(safeDate) }.take(20),
                sandiCode = tx.sandiCode.trim().uppercase().ifBlank { tx.direction.defaultSandi }.take(12),
                description = tx.description.trim().ifBlank { tx.direction.displayName }.take(160),
                savingsType = tx.savingsType.name,
                direction = tx.direction.name,
                amount = tx.amount.coerceIn(1L, MAX_BALANCE),
                runningBalance = tx.runningBalance.coerceIn(0L, MAX_BALANCE),
                verified = tx.verified,
                source = tx.source.name,
                ocrSummary = tx.ocrSummary?.take(200),
                createdAt = nowTs,
                updatedAt = nowTs
            )
        }

        ensureLoaded()
        storeMutex.withLock {
            val nextAccounts = if (replaceExisting) importedAccounts else accountsFlow.value + importedAccounts
            val nextTxs = if (replaceExisting) importedTxs else transactionsFlow.value + importedTxs
            persistLocked(nextAccounts, nextTxs)
        }
        Result.success(
            WriteResult(
                value = importedAccounts.size to importedTxs.size,
                syncedToCloud = false,
                queuedWhileOffline = true
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        const val GUEST_USER_ID = "guest_local"
        const val DEFAULT_GUEST_DISPLAY_NAME = "Tamu (Lokal)"
        private const val STORE_FILE_NAME = "guest_koperasi_store.json"
        private const val MAX_BALANCE = 10_000_000_000L

        private fun storeFile(context: Context): File =
            File(context.applicationContext.filesDir, STORE_FILE_NAME)

        suspend fun readGuestDataSummary(context: Context): Pair<Int, Int>? {
            val (accs, txs) = readStoreFile(context)
            return if (accs.isNotEmpty()) accs.size to txs.size else null
        }

        suspend fun exportGuestAsParsedBackup(
            context: Context,
            defaultOwnerName: String
        ): ParsedBackupData? {
            val (accs, txs) = readStoreFile(context)
            if (accs.isEmpty()) return null
            val rawJson = BackupManager.encodeBackupJson(accs, txs)
            return runCatching {
                BackupManager.parseBackupJson(rawJson, defaultOwnerName)
            }.getOrNull()
        }

        suspend fun clearGuestStore(context: Context) = withContext(Dispatchers.IO) {
            runCatching { storeFile(context).delete() }
            runCatching { File(context.applicationContext.filesDir, "$STORE_FILE_NAME.tmp").delete() }
        }

        private suspend fun readStoreFile(
            context: Context
        ): Pair<List<CooperativeAccount>, List<SavingsTransaction>> = withContext(Dispatchers.IO) {
            val file = storeFile(context)
            if (!file.exists() || file.length() <= 0L) {
                return@withContext emptyList<CooperativeAccount>() to emptyList()
            }
            runCatching {
                val root = JSONObject(file.readText(Charsets.UTF_8))
                val accArray = root.optJSONArray("accounts") ?: JSONArray()
                val accounts = buildList {
                    for (i in 0 until accArray.length()) {
                        val obj = accArray.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "").ifBlank { continue }
                        val balance = obj.optLong("totalBalance", 0L).coerceIn(0L, MAX_BALANCE)
                        val createdMs = obj.optLong("createdAtMs", 0L)
                        val updatedMs = obj.optLong("updatedAtMs", 0L)
                        add(
                            CooperativeAccount(
                                id = id,
                                userId = GUEST_USER_ID,
                                name = obj.optString("name", "Rekening").take(80),
                                memberNumber = obj.optString("memberNumber", "-").take(40),
                                memberName = obj.optString("memberName", DEFAULT_GUEST_DISPLAY_NAME).take(60),
                                branchOrLocation = obj.optString("branchOrLocation", "").take(160),
                                themeColorKey = CooperativeThemeColor.safeFrom(obj.optString("themeColorKey")).name,
                                simpananPokok = 0L,
                                simpananWajib = 0L,
                                tabunganSukarela = balance,
                                totalBalance = balance,
                                createdAt = if (createdMs > 0L) Timestamp(Date(createdMs)) else null,
                                updatedAt = if (updatedMs > 0L) Timestamp(Date(updatedMs)) else null
                            )
                        )
                    }
                }
                val txArray = root.optJSONArray("transactions") ?: JSONArray()
                val transactions = buildList {
                    for (i in 0 until txArray.length()) {
                        val obj = txArray.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "").ifBlank { continue }
                        val coopId = obj.optString("cooperativeId", "").ifBlank { continue }
                        val dateMs = obj.optLong("transactionDateEpochMs", 1L).coerceAtLeast(1L)
                        val direction = TransactionDirection.safeFrom(obj.optString("direction"))
                        val createdMs = obj.optLong("createdAtMs", 0L)
                        val updatedMs = obj.optLong("updatedAtMs", 0L)
                        val uri = obj.optString("receiptImageLocalUri", "").ifBlank { null }
                        val ocr = obj.optString("ocrSummary", "").ifBlank { null }
                        add(
                            SavingsTransaction(
                                id = id,
                                userId = GUEST_USER_ID,
                                cooperativeId = coopId,
                                cooperativeName = obj.optString("cooperativeName", "Rekening").take(80),
                                transactionDateEpochMs = dateMs,
                                dateLabel = obj.optString("dateLabel", "").ifBlank { formatPassbookDate(dateMs) },
                                sandiCode = obj.optString("sandiCode", direction.defaultSandi).take(12),
                                description = obj.optString("description", direction.displayName).take(160),
                                savingsType = SavingsType.safeFrom(obj.optString("savingsType")).name,
                                direction = direction.name,
                                amount = obj.optLong("amount", 1L).coerceIn(1L, MAX_BALANCE),
                                runningBalance = obj.optLong("runningBalance", 0L).coerceIn(0L, MAX_BALANCE),
                                verified = obj.optBoolean("verified", true),
                                source = TransactionSource.safeFrom(obj.optString("source")).name,
                                receiptImageLocalUri = uri,
                                ocrSummary = ocr,
                                createdAt = if (createdMs > 0L) Timestamp(Date(createdMs)) else null,
                                updatedAt = if (updatedMs > 0L) Timestamp(Date(updatedMs)) else null
                            )
                        )
                    }
                }
                accounts to transactions
            }.getOrElse {
                emptyList<CooperativeAccount>() to emptyList()
            }
        }

        private fun encodeStoreJson(
            accounts: List<CooperativeAccount>,
            transactions: List<SavingsTransaction>
        ): String {
            val root = JSONObject()
            root.put("schemaVersion", 1)
            root.put("updatedAtMs", System.currentTimeMillis())

            val accArray = JSONArray()
            accounts.forEach { acc ->
                accArray.put(
                    JSONObject().apply {
                        put("id", acc.id)
                        put("name", acc.name)
                        put("memberNumber", acc.memberNumber)
                        put("memberName", acc.memberName)
                        put("branchOrLocation", acc.branchOrLocation)
                        put("themeColorKey", acc.themeColor.name)
                        put("totalBalance", acc.totalBalance)
                        acc.createdAt?.toDate()?.time?.let { put("createdAtMs", it) }
                        acc.updatedAt?.toDate()?.time?.let { put("updatedAtMs", it) }
                    }
                )
            }
            root.put("accounts", accArray)

            val txArray = JSONArray()
            transactions.forEach { tx ->
                txArray.put(
                    JSONObject().apply {
                        put("id", tx.id)
                        put("cooperativeId", tx.cooperativeId)
                        put("cooperativeName", tx.cooperativeName)
                        put("transactionDateEpochMs", tx.transactionDateEpochMs)
                        put("dateLabel", tx.dateLabel)
                        put("sandiCode", tx.sandiCode)
                        put("description", tx.description)
                        put("savingsType", tx.savingsTypeEnum.name)
                        put("direction", tx.directionEnum.name)
                        put("amount", tx.amount)
                        put("runningBalance", tx.runningBalance)
                        put("verified", tx.verified)
                        put("source", tx.sourceEnum.name)
                        if (!tx.receiptImageLocalUri.isNullOrBlank()) {
                            put("receiptImageLocalUri", tx.receiptImageLocalUri)
                        }
                        if (!tx.ocrSummary.isNullOrBlank()) {
                            put("ocrSummary", tx.ocrSummary)
                        }
                        tx.createdAt?.toDate()?.time?.let { put("createdAtMs", it) }
                        tx.updatedAt?.toDate()?.time?.let { put("updatedAtMs", it) }
                    }
                )
            }
            root.put("transactions", txArray)
            return root.toString()
        }
    }
}
