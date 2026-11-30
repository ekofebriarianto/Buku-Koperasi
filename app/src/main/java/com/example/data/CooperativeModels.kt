package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CooperativeThemeColor(val label: String) {
    LEAF_GREEN("Hijau Daun"),
    TOBACCO_BROWN("Cokelat Kayu"),
    HARVEST_GOLD("Emas Panen"),
    TEAL_HERITAGE("Toska Desa");

    companion object {
        fun safeFrom(raw: String?): CooperativeThemeColor =
            entries.firstOrNull { it.name == raw } ?: LEAF_GREEN
    }
}

enum class SavingsType(val displayName: String, val shortLabel: String, val defaultSandi: String) {
    SIMPANAN_POKOK("Simpanan Pokok", "Pokok", "SMP"),
    SIMPANAN_WAJIB("Simpanan Wajib", "Wajib", "SMW"),
    TABUNGAN_SUKARELA("Tabungan Sukarela", "Sukarela", "STR");

    companion object {
        fun safeFrom(raw: String?): SavingsType =
            entries.firstOrNull { it.name == raw } ?: TABUNGAN_SUKARELA
    }
}

enum class TransactionDirection(val displayName: String, val defaultSandi: String) {
    KREDIT("Setoran (Kredit)", "STR"),
    DEBET("Penarikan (Debet)", "TRK");

    companion object {
        fun safeFrom(raw: String?): TransactionDirection =
            entries.firstOrNull { it.name == raw } ?: KREDIT
    }
}

enum class TransactionSource(val label: String) {
    SCAN_STRUK("Scan Struk AI"),
    MANUAL("Input Manual"),
    SEED("Saldo Awal");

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
}
