package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CooperativeThemeColor(val label: String) {
    LEAF_GREEN("Emerald"),
    TEAL_HERITAGE("Cyber Cyan"),
    HARVEST_GOLD("Solar Gold"),
    TOBACCO_BROWN("Titanium Bronze");

    companion object {
        fun safeFrom(raw: String?): CooperativeThemeColor =
            entries.firstOrNull { it.name == raw } ?: LEAF_GREEN
    }
}

enum class SavingsType(val displayName: String, val shortLabel: String, val defaultSandi: String) {
    SIMPANAN_POKOK("Simpanan Pokok", "Pokok", "SMP"),
    SIMPANAN_WAJIB("Simpanan Wajib", "Wajib", "SMW"),
    TABUNGAN_SUKARELA("Tabungan", "Tabungan", "STR");

    companion object {
        fun safeFrom(raw: String?): SavingsType =
            entries.firstOrNull { it.name == raw } ?: TABUNGAN_SUKARELA
    }
}

const val SANDI_BUNGA = "BNG"

enum class TransactionDirection(val displayName: String, val shortLabel: String, val defaultSandi: String) {
    KREDIT("Setor / Nabung (Kredit)", "Kredit", "STR"),
    DEBET("Tarik / Keluar (Debet)", "Debet", "TRK");

    companion object {
        fun safeFrom(raw: String?): TransactionDirection =
            entries.firstOrNull { it.name == raw } ?: KREDIT
    }
}

enum class TransactionEntryKind(
    val label: String,
    val subLabel: String,
    val direction: TransactionDirection,
    val sandiCode: String,
    val defaultDescription: String
) {
    NABUNG("Nabung", "Kredit", TransactionDirection.KREDIT, "STR", "Setor Tabungan"),
    BUNGA("Bunga", "Kredit", TransactionDirection.KREDIT, SANDI_BUNGA, "Bunga Tabungan"),
    TARIK("Tarik", "Debet", TransactionDirection.DEBET, "TRK", "Tarik Tabungan");

    companion object {
        fun fromTransaction(tx: SavingsTransaction): TransactionEntryKind =
            fromDirectionAndSandi(tx.directionEnum, tx.sandiCode)

        fun fromDirectionAndSandi(
            direction: TransactionDirection,
            sandiCode: String?
        ): TransactionEntryKind = when {
            direction == TransactionDirection.DEBET -> TARIK
            sandiCode.equals(SANDI_BUNGA, ignoreCase = true) -> BUNGA
            else -> NABUNG
        }
    }
}

enum class TransactionSource(val label: String) {
    SCAN_STRUK("Scan Struk"),
    MANUAL("Input Manual"),
    SEED("Contoh");

    companion object {
        fun safeFrom(raw: String?): TransactionSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

@Keep
@IgnoreExtraProperties
data class CooperativeAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val memberNumber: String = "",
    val memberName: String = "",
    val branchOrLocation: String = "",
    val themeColorKey: String = CooperativeThemeColor.LEAF_GREEN.name,
    val simpananPokok: Long = 0L,
    val simpananWajib: Long = 0L,
    val tabunganSukarela: Long = 0L,
    val totalBalance: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val themeColor: CooperativeThemeColor
        get() = CooperativeThemeColor.safeFrom(themeColorKey)

    val isSampleAccount: Boolean
        get() = id.startsWith("coop_sample_") ||
            id == "coop_eco_tembakau_tingwe" ||
            id == "coop_ksp_desa_makmur" ||
            id == "coop_tani_lestari"
}

@Keep
@IgnoreExtraProperties
data class SavingsTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cooperativeId: String = "",
    val cooperativeName: String = "",
    val transactionDateEpochMs: Long = 0L,
    val dateLabel: String = "",
    val sandiCode: String = "STR",
    val description: String = "",
    val savingsType: String = SavingsType.TABUNGAN_SUKARELA.name,
    val direction: String = TransactionDirection.KREDIT.name,
    val amount: Long = 0L,
    val runningBalance: Long = 0L,
    val verified: Boolean = true,
    val source: String = TransactionSource.MANUAL.name,
    val receiptImageLocalUri: String? = null,
    val ocrSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val savingsTypeEnum: SavingsType
        get() = SavingsType.safeFrom(savingsType)

    val directionEnum: TransactionDirection
        get() = TransactionDirection.safeFrom(direction)

    val sourceEnum: TransactionSource
        get() = TransactionSource.safeFrom(source)

    val isInterestTransaction: Boolean
        get() = directionEnum == TransactionDirection.KREDIT &&
            sandiCode.equals(SANDI_BUNGA, ignoreCase = true)

    val isSampleTransaction: Boolean
        get() = sourceEnum == TransactionSource.SEED || id.startsWith("tx_seed_")
}

data class ComputedPassbookRow(
    val transaction: SavingsTransaction,
    val computedRunningBalance: Long
)

/**
 * Computes accurate chronological running balances for an account's transactions.
 * Handles backdated entries, edits, and deletions without ever showing stale running balances.
 */
fun computeChronologicalPassbook(
    transactions: List<SavingsTransaction>
): List<ComputedPassbookRow> {
    val sorted = transactions.sortedWith(
        compareBy<SavingsTransaction> { it.transactionDateEpochMs }
            .thenBy { it.createdAt?.toDate()?.time ?: 0L }
            .thenBy { it.id }
    )
    var running = 0L
    return sorted.map { tx ->
        running = if (tx.directionEnum == TransactionDirection.KREDIT) {
            running + tx.amount
        } else {
            (running - tx.amount).coerceAtLeast(0L)
        }
        ComputedPassbookRow(
            transaction = tx,
            computedRunningBalance = running
        )
    }
}
