package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val indonesiaLocale: Locale = Locale.Builder()
    .setLanguage("id")
    .setRegion("ID")
    .build()

fun formatRupiah(amount: Long, includePrefix: Boolean = true): String {
    val nf = NumberFormat.getNumberInstance(indonesiaLocale)
    val formatted = nf.format(amount)
    return if (includePrefix) "Rp $formatted" else formatted
}

fun formatPassbookDate(epochMs: Long): String {
    return SimpleDateFormat("dd/MM/yy", indonesiaLocale).format(Date(epochMs))
}

fun formatFullDate(epochMs: Long): String {
    return SimpleDateFormat("dd MMM yyyy", indonesiaLocale).format(Date(epochMs))
}

fun parseIsoDateToEpochMs(isoDate: String?): Long? {
    if (isoDate.isNullOrBlank()) return null
    return try {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
        }.parse(isoDate.trim())?.time
    } catch (_: Exception) {
        null
    }
}

fun formatIsoDate(epochMs: Long): String {
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochMs))
}
