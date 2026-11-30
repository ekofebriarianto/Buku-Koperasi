package com.example.data

import android.content.Context
import com.example.R
import com.example.util.formatPassbookDate
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.UUID

class KoperasiRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Sesi pengguna berubah; operasi lintas akun ditolak." }
        }
        return uid
    }

    fun observeCooperatives(userId: String): Flow<List<CooperativeAccount>> = flow {
        require(userId.isNotBlank()) { "User ID tidak boleh kosong." }
        val path = "users/$userId/cooperatives"
        emitAll(
            db.collection("users").document(userId).collection("cooperatives")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CooperativeAccount::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.totalBalance }
                }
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

    fun observeTransactions(userId: String): Flow<List<SavingsTransaction>> = flow {
        require(userId.isNotBlank()) { "User ID tidak boleh kosong." }
        val path = "users/$userId/transactions"
        emitAll(
            db.collection("users").document(userId).collection("transactions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavingsTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.transactionDateEpochMs }
                }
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

    suspend fun addCooperative(
        userId: String,
        name: String,
        memberNumber: String,
        memberName: String,
        branchOrLocation: String,
        themeColor: CooperativeThemeColor,
        initialPokok: Long,
        initialWajib: Long,
        initialSukarela: Long
    ): Result<String> {
        val cleanName = name.trim().take(80)
        val cleanMemberNo = memberNumber.trim().take(40)
        val cleanMemberName = memberName.trim().take(60)
        val cleanBranch = branchOrLocation.trim().take(80)
        val coopId = "coop_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val docPath = "users/$userId/cooperatives/$coopId"

        return try {
            val uid = requireUserId(userId)
            require(cleanName.isNotEmpty()) { "Nama koperasi wajib diisi." }
            require(cleanMemberNo.isNotEmpty()) { "Nomor anggota wajib diisi." }
            require(cleanMemberName.isNotEmpty()) { "Nama anggota wajib diisi." }
            require(initialPokok >= 0L && initialWajib >= 0L && initialSukarela >= 0L) {
                "Saldo awal tidak boleh negatif."
            }

            val total = initialPokok + initialWajib + initialSukarela
            val batch = db.batch()
            val coopRef = db.collection("users").document(uid).collection("cooperatives").document(coopId)
            val coopPayload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "memberNumber" to cleanMemberNo,
                "memberName" to cleanMemberName,
                "branchOrLocation" to cleanBranch,
                "themeColorKey" to themeColor.name,
                "simpananPokok" to initialPokok,
                "simpananWajib" to initialWajib,
                "tabunganSukarela" to initialSukarela,
                "totalBalance" to total,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(coopRef, coopPayload)

            if (total > 0L) {
                val nowMs = System.currentTimeMillis()
                val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                val txRef = db.collection("users").document(uid).collection("transactions").document(txId)
                val primaryBucket = when {
                    initialSukarela > 0L -> SavingsType.TABUNGAN_SUKARELA
                    initialWajib > 0L -> SavingsType.SIMPANAN_WAJIB
                    else -> SavingsType.SIMPANAN_POKOK
                }
                batch.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "cooperativeId" to coopId,
                        "cooperativeName" to cleanName,
                        "transactionDateEpochMs" to nowMs,
                        "dateLabel" to formatPassbookDate(nowMs),
                        "sandiCode" to "SLD",
                        "description" to "Pembukaan & Saldo Awal Buku Tabungan",
                        "savingsType" to primaryBucket.name,
                        "direction" to TransactionDirection.KREDIT.name,
                        "amount" to total,
                        "runningBalance" to total,
                        "verified" to true,
                        "source" to TransactionSource.MANUAL.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(coopId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCooperativeMetadata(
        userId: String,
        coopId: String,
        name: String,
        memberNumber: String,
        memberName: String,
        branchOrLocation: String,
        themeColor: CooperativeThemeColor
    ): Result<Unit> {
        val docPath = "users/$userId/cooperatives/$coopId"
        return try {
            val uid = requireUserId(userId)
            val cleanName = name.trim().take(80)
            val cleanMemberNo = memberNumber.trim().take(40)
            val cleanMemberName = memberName.trim().take(60)
            val cleanBranch = branchOrLocation.trim().take(80)
            require(coopId.isNotBlank()) { "ID koperasi tidak valid." }
            require(cleanName.isNotEmpty() && cleanMemberNo.isNotEmpty() && cleanMemberName.isNotEmpty()) {
                "Nama koperasi, nomor anggota, dan nama anggota wajib diisi."
            }

            db.collection("users").document(uid).collection("cooperatives").document(coopId)
                .update(
                    mapOf(
                        "name" to cleanName,
                        "memberNumber" to cleanMemberNo,
                        "memberName" to cleanMemberName,
                        "branchOrLocation" to cleanBranch,
                        "themeColorKey" to themeColor.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordTransaction(
        userId: String,
        cooperative: CooperativeAccount,
        transactionDateEpochMs: Long,
        sandiCode: String,
        description: String,
        savingsType: SavingsType,
        direction: TransactionDirection,
        amount: Long,
        source: TransactionSource,
        receiptImageLocalUri: String? = null,
        ocrSummary: String? = null
    ): Result<String> {
        val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val docPath = "users/$userId/transactions/$txId"
        return try {
            val uid = requireUserId(userId)
            require(cooperative.id.isNotBlank()) { "Koperasi tujuan harus dipilih." }
            require(amount in 1L..10_000_000_000L) { "Nominal harus lebih dari Rp 0." }
            val cleanDesc = description.trim().take(160).ifEmpty { direction.displayName }
            val cleanSandi = sandiCode.trim().uppercase().take(12).ifEmpty { direction.defaultSandi }

            var newPokok = cooperative.simpananPokok
            var newWajib = cooperative.simpananWajib
            var newSukarela = cooperative.tabunganSukarela

            if (direction == TransactionDirection.KREDIT) {
                when (savingsType) {
                    SavingsType.SIMPANAN_POKOK -> newPokok += amount
                    SavingsType.SIMPANAN_WAJIB -> newWajib += amount
                    SavingsType.TABUNGAN_SUKARELA -> newSukarela += amount
                }
            } else {
                when (savingsType) {
                    SavingsType.SIMPANAN_POKOK -> {
                        require(newPokok >= amount) { "Saldo Simpanan Pokok tidak mencukupi untuk penarikan ini." }
                        newPokok -= amount
                    }
                    SavingsType.SIMPANAN_WAJIB -> {
                        require(newWajib >= amount) { "Saldo Simpanan Wajib tidak mencukupi untuk penarikan ini." }
                        newWajib -= amount
                    }
                    SavingsType.TABUNGAN_SUKARELA -> {
                        require(newSukarela >= amount) { "Saldo Tabungan Sukarela tidak mencukupi untuk penarikan ini." }
                        newSukarela -= amount
                    }
                }
            }

            val newTotal = newPokok + newWajib + newSukarela
            val safeDateMs = transactionDateEpochMs.coerceAtLeast(1L)

            val batch = db.batch()
            val coopRef = db.collection("users").document(uid).collection("cooperatives").document(cooperative.id)
            batch.update(
                coopRef,
                mapOf(
                    "simpananPokok" to newPokok,
                    "simpananWajib" to newWajib,
                    "tabunganSukarela" to newSukarela,
                    "totalBalance" to newTotal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val txRef = db.collection("users").document(uid).collection("transactions").document(txId)
            val txPayload = buildMap<String, Any?> {
                put("userId", uid)
                put("cooperativeId", cooperative.id)
                put("cooperativeName", cooperative.name.take(80))
                put("transactionDateEpochMs", safeDateMs)
                put("dateLabel", formatPassbookDate(safeDateMs))
                put("sandiCode", cleanSandi)
                put("description", cleanDesc)
                put("savingsType", savingsType.name)
                put("direction", direction.name)
                put("amount", amount)
                put("runningBalance", newTotal)
                put("verified", source == TransactionSource.SEED)
                put("source", source.name)
                if (!receiptImageLocalUri.isNullOrBlank()) {
                    put("receiptImageLocalUri", receiptImageLocalUri.take(500))
                }
                if (!ocrSummary.isNullOrBlank()) {
                    put("ocrSummary", ocrSummary.take(200))
                }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }.filterValues { it != null } as Map<String, Any>

            batch.set(txRef, txPayload)
            batch.commit().await()
            Result.success(txId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTransactionVerified(
        userId: String,
        transactionId: String,
        newVerified: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireUserId(userId)
            require(transactionId.isNotBlank()) { "ID transaksi tidak valid." }
            db.collection("users").document(uid).collection("transactions").document(transactionId)
                .update(
                    mapOf(
                        "verified" to newVerified,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTransactionAndAdjustBalance(
        userId: String,
        cooperative: CooperativeAccount,
        transaction: SavingsTransaction
    ): Result<Unit> {
        val docPath = "users/$userId/transactions/${transaction.id}"
        return try {
            val uid = requireUserId(userId)
            var newPokok = cooperative.simpananPokok
            var newWajib = cooperative.simpananWajib
            var newSukarela = cooperative.tabunganSukarela

            val delta = if (transaction.directionEnum == TransactionDirection.KREDIT) {
                -transaction.amount
            } else {
                transaction.amount
            }

            when (transaction.savingsTypeEnum) {
                SavingsType.SIMPANAN_POKOK -> newPokok = (newPokok + delta).coerceAtLeast(0L)
                SavingsType.SIMPANAN_WAJIB -> newWajib = (newWajib + delta).coerceAtLeast(0L)
                SavingsType.TABUNGAN_SUKARELA -> newSukarela = (newSukarela + delta).coerceAtLeast(0L)
            }
            val newTotal = newPokok + newWajib + newSukarela

            val batch = db.batch()
            val coopRef = db.collection("users").document(uid).collection("cooperatives").document(cooperative.id)
            batch.update(
                coopRef,
                mapOf(
                    "simpananPokok" to newPokok,
                    "simpananWajib" to newWajib,
                    "tabunganSukarela" to newSukarela,
                    "totalBalance" to newTotal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val txRef = db.collection("users").document(uid).collection("transactions").document(transaction.id)
            batch.delete(txRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun seedInitialDataIfEmpty(userId: String, memberDisplayName: String): Result<Unit> {
        val path = "users/$userId/cooperatives"
        return try {
            val uid = requireUserId(userId)
            val existing = db.collection("users").document(uid).collection("cooperatives")
                .limit(1)
                .get()
                .await()
            if (!existing.isEmpty) {
                return Result.success(Unit)
            }

            val cleanMemberName = memberDisplayName.trim().ifEmpty { "Anggota Koperasi" }.take(60)
            val now = Calendar.getInstance()
            fun daysAgoMs(days: Int): Long {
                val cal = (now.clone() as Calendar)
                cal.add(Calendar.DAY_OF_YEAR, -days)
                return cal.timeInMillis
            }

            val batch = db.batch()

            // 1. Koperasi Eco-Tembakau Tingwe
            val coop1Id = "coop_eco_tembakau_tingwe"
            val coop1Name = "Koperasi Eco-Tembakau Tingwe"
            batch.set(
                db.collection("users").document(uid).collection("cooperatives").document(coop1Id),
                mapOf(
                    "userId" to uid,
                    "name" to coop1Name,
                    "memberNumber" to "KOP-TW-2023-0148",
                    "memberName" to cleanMemberName,
                    "branchOrLocation" to "Unit Temanggung Selatan",
                    "themeColorKey" to CooperativeThemeColor.LEAF_GREEN.name,
                    "simpananPokok" to 500_000L,
                    "simpananWajib" to 1_500_000L,
                    "tabunganSukarela" to 3_450_000L,
                    "totalBalance" to 5_450_000L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 2. Koperasi Simpan Pinjam Desa Makmur
            val coop2Id = "coop_ksp_desa_makmur"
            val coop2Name = "KSP Desa Makmur"
            batch.set(
                db.collection("users").document(uid).collection("cooperatives").document(coop2Id),
                mapOf(
                    "userId" to uid,
                    "name" to coop2Name,
                    "memberNumber" to "KSP-DM-2021-0892",
                    "memberName" to cleanMemberName,
                    "branchOrLocation" to "Desa Wonoboyo",
                    "themeColorKey" to CooperativeThemeColor.TOBACCO_BROWN.name,
                    "simpananPokok" to 250_000L,
                    "simpananWajib" to 1_100_000L,
                    "tabunganSukarela" to 1_850_000L,
                    "totalBalance" to 3_200_000L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // 3. Koperasi Tani Lestari Nusantara
            val coop3Id = "coop_tani_lestari"
            val coop3Name = "Koperasi Tani Lestari"
            batch.set(
                db.collection("users").document(uid).collection("cooperatives").document(coop3Id),
                mapOf(
                    "userId" to uid,
                    "name" to coop3Name,
                    "memberNumber" to "KTN-2024-0317",
                    "memberName" to cleanMemberName,
                    "branchOrLocation" to "Cabang Parakan",
                    "themeColorKey" to CooperativeThemeColor.HARVEST_GOLD.name,
                    "simpananPokok" to 300_000L,
                    "simpananWajib" to 750_000L,
                    "tabunganSukarela" to 1_250_000L,
                    "totalBalance" to 2_300_000L,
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
                val type: SavingsType,
                val dir: TransactionDirection,
                val amount: Long,
                val running: Long,
                val verified: Boolean
            )

            val seedTransactions = listOf(
                // Coop 1 history (ends at 5.450.000)
                SeedTx("tx_seed_01", coop1Id, coop1Name, 140, "SMP", "Setoran Simpanan Pokok Anggota Baru", SavingsType.SIMPANAN_POKOK, TransactionDirection.KREDIT, 500_000L, 500_000L, true),
                SeedTx("tx_seed_02", coop1Id, coop1Name, 110, "SMW", "Simpanan Wajib Triwulan I-III", SavingsType.SIMPANAN_WAJIB, TransactionDirection.KREDIT, 1_250_000L, 1_750_000L, true),
                SeedTx("tx_seed_03", coop1Id, coop1Name, 75, "STR", "Hasil Panen Tembakau Rajangan Kering", SavingsType.TABUNGAN_SUKARELA, TransactionDirection.KREDIT, 2_800_000L, 4_550_000L, true),
                SeedTx("tx_seed_04", coop1Id, coop1Name, 48, "TRK", "Penarikan Pembelian Pupuk Organik", SavingsType.TABUNGAN_SUKARELA, TransactionDirection.DEBET, 600_000L, 3_950_000L, true),
                SeedTx("tx_seed_05", coop1Id, coop1Name, 22, "SHU", "Pembagian SHU Anggota Tahun Buku", SavingsType.TABUNGAN_SUKARELA, TransactionDirection.KREDIT, 750_000L, 4_700_000L, true),
                SeedTx("tx_seed_06", coop1Id, coop1Name, 9, "SMW", "Setoran Simpanan Wajib Bulan Berjalan", SavingsType.SIMPANAN_WAJIB, TransactionDirection.KREDIT, 250_000L, 4_950_000L, true),
                SeedTx("tx_seed_07", coop1Id, coop1Name, 2, "STR", "Setoran Rutin Tingwe Eco-Pack", SavingsType.TABUNGAN_SUKARELA, TransactionDirection.KREDIT, 500_000L, 5_450_000L, false),

                // Coop 2 history (ends at 3.200.000)
                SeedTx("tx_seed_08", coop2Id, coop2Name, 125, "SMP", "Simpanan Pokok & Administrasi", SavingsType.SIMPANAN_POKOK, TransactionDirection.KREDIT, 250_000L, 250_000L, true),
                SeedTx("tx_seed_09", coop2Id, coop2Name, 64, "SMW", "Akumulasi Simpanan Wajib Desa", SavingsType.SIMPANAN_WAJIB, TransactionDirection.KREDIT, 1_100_000L, 1_350_000L, true),
                SeedTx("tx_seed_10", coop2Id, coop2Name, 30, "STR", "Tabungan Panen Palawija", SavingsType.TABUNGAN_SUKARELA, TransactionDirection.KREDIT, 2_250_000L, 3_600_000L, true),
                SeedTx("tx_seed_11", coop2Id, coop2Name, 12, "TRK", "Penarikan Dana Kegiatan Warga", SavingsType.TABUNGAN_SUKARELA, TransactionDirection.DEBET, 400_000L, 3_200_000L, true),

                // Coop 3 history (ends at 2.300.000)
                SeedTx("tx_seed_12", coop3Id, coop3Name, 90, "SMP", "Simpanan Pokok Tani Lestari", SavingsType.SIMPANAN_POKOK, TransactionDirection.KREDIT, 300_000L, 300_000L, true),
                SeedTx("tx_seed_13", coop3Id, coop3Name, 35, "SMW", "Simpanan Wajib Kelompok Tani", SavingsType.SIMPANAN_WAJIB, TransactionDirection.KREDIT, 750_000L, 1_050_000L, true),
                SeedTx("tx_seed_14", coop3Id, coop3Name, 5, "STR", "Setoran Hasil Kemitraan Bibit", SavingsType.TABUNGAN_SUKARELA, TransactionDirection.KREDIT, 1_250_000L, 2_300_000L, true)
            )

            seedTransactions.forEach { tx ->
                val dateMs = daysAgoMs(tx.daysAgo)
                batch.set(
                    db.collection("users").document(uid).collection("transactions").document(tx.id),
                    mapOf(
                        "userId" to uid,
                        "cooperativeId" to tx.coopId,
                        "cooperativeName" to tx.coopName,
                        "transactionDateEpochMs" to dateMs,
                        "dateLabel" to formatPassbookDate(dateMs),
                        "sandiCode" to tx.sandi,
                        "description" to tx.desc,
                        "savingsType" to tx.type.name,
                        "direction" to tx.dir.name,
                        "amount" to tx.amount,
                        "runningBalance" to tx.running,
                        "verified" to tx.verified,
                        "source" to TransactionSource.SEED.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
