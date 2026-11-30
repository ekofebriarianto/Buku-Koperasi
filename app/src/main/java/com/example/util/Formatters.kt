package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val indonesiaLocale = Locale("in", "ID")
private val passbookDateFormat = SimpleDateFormat("dd/MM/yy", indonesiaLocale)
private val fullDateFormat = SimpleDateFormat("dd MMM yyyy", indonesiaLocale)
private val isoDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

fun formatRupiah(amount: Long, includePrefix: Boolean = true): String {
    val nf = NumberFormat.getNumberInstance(indonesiaLocale)
    val formatted = nf.format(amount)
    return if (includePrefix) "Rp $formatted" else formatted
}

fun formatPassbookDate(epochMs: Long): String {
    return passbookDateFormat.format(Date(epochMs))
}

fun formatFullDate(epochMs: Long): String {
    return fullDateFormat.format(Date(epochMs))
}

fun parseIsoDateToEpochMs(isoDate: String?): Long? {
    if (isoDate.isNullOrBlank()) return null
    return try {
        isoDateFormat.parse(isoDate.trim())?.time
    } catch (_: Exception) {
        null
    }
}

fun formatIsoDate(epochMs: Long): String {
    return isoDateFormat.format(Date(epochMs))
}
