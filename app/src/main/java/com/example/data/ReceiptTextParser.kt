package com.example.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure bounding-box line fragment emitted by on-device OCR (ML Kit Text.Line).
 * Keeping this framework-free allows fast local JVM unit testing.
 */
data class OcrTextBox(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val centerY: Float get() = (top + bottom) / 2f
}

/**
 * Structured transaction data extracted offline from a bank/cooperative receipt.
 */
data class ExtractedReceiptData(
    val cooperativeName: String,
    val branchName: String = "",
    val accountNumber: String = "",
    val customerName: String = "",
    val referenceId: String = "",
    val officerName: String = "",
    val transactionDateIso: String,
    val dateMatchedOnReceipt: Boolean = false,
    val direction: TransactionDirection,
    val directionMatchedOnReceipt: Boolean = false,
    val savingsType: SavingsType,
    val amountRupiah: Long,
    val printedBalanceRupiah: Long? = null,
    val sandiCode: String,
    val description: String,
    val confidenceNote: String,
    val rawOcrText: String = "",
    val appliedRotationDegrees: Int = 0,
    val usedContrastEnhancement: Boolean = false,
    val qualityScore: Int = 0
)

/**
 * High-accuracy offline parser tailored for Indonesian thermal receipts & bank/koperasi slips
 * (including BPR BKK, KSU/KSP/BMT, ATM slips, and standard transfer receipts).
 */
object ReceiptTextParser {

    private val INDONESIAN_MONTHS = mapOf(
        "jan" to 1, "januari" to 1, "january" to 1,
        "feb" to 2, "februari" to 2, "february" to 2, "peb" to 2, "pebruari" to 2,
        "mar" to 3, "maret" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "mei" to 5, "may" to 5,
        "jun" to 6, "juni" to 6, "june" to 6,
        "jul" to 7, "juli" to 7, "july" to 7,
        "agu" to 8, "agt" to 8, "agustus" to 8, "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "okt" to 10, "oktober" to 10, "oct" to 10, "october" to 10,
        "nov" to 11, "nop" to 11, "november" to 11, "nopember" to 11,
        "des" to 12, "desember" to 12, "dec" to 12, "december" to 12
    )

    private val RECEIPT_KEYWORDS = listOf(
        "STRUK", "SLIP", "BUKTI", "TRANSAKSI", "SETOR", "TARIK", "PENARIKAN",
        "REKENING", "NO.REK", "NOREK", "TANGGAL", "TGL", "JUMLAH", "NOMINAL",
        "TOTAL", "SALDO", "NASABAH", "ANGGOTA", "TRANSID", "PETUGAS",
        "COLLECTOR", "KOLEKTOR", "TELLER", "KOPERASI", "BPR", "BKK", "KSU",
        "KSP", "BMT", "RP", "TUNAI", "KREDIT", "DEBET", "TABUNGAN"
    )

    private val TITLE_NOISE_REGEX = Regex(
        """^(STRUK|SLIP|BUKTI|RESI|NOTA|KWITANSI|KUITANSI)\b.*""",
        RegexOption.IGNORE_CASE
    )

    private val INSTITUTION_REGEX = Regex(
        """\b(BPR|BKK|KSU|KSP|KSPPS|BMT|KOPERASI|KOPKAR|KOPDIT|CREDIT\s+UNION|BANK|BRI|BCA|BNI|MANDIRI|BSI|BTN|CIMB|DANAMON|PERMATA|JATENG|SYARIAH|SYARI'AH)\b""",
        RegexOption.IGNORE_CASE
    )

    private val BRANCH_REGEX = Regex(
        """^(KC\.?|KCP\.?|CAB\.?|CABANG|UNIT|KAS|KANTOR)\s+.+""",
        RegexOption.IGNORE_CASE
    )

    private val NON_AMOUNT_LINE_REGEX = Regex(
        """\b(SALDO|SISA|TRANS\s*ID|TRX\s*ID|REKENING|NO\.?\s*REK|NOREK|CALL\s*CENTER|TELP|TELEPON|PHONE|FAX|HP|WA|WHATSAPP|NPWP|TANGGAL|TGL|DATE|WAKTU|JAM|REF(?:ERENSI)?|STAN|TRACE|TERMINAL|PETUGAS|COLLECTOR|KOLEKTOR|KODE\s*TRANSAKSI|NO\.?\s*ANGGOTA)\b""",
        RegexOption.IGNORE_CASE
    )

    private val PRIMARY_AMOUNT_LABEL_REGEX = Regex(
        """\b(JUMLAH(?:\s+(?:SETOR(?:AN)?|TARIK(?:AN)?|TRANSAKSI|UANG))?|JML\.?|TOTAL(?:\s+(?:SETOR(?:AN)?|TARIK(?:AN)?|TRANSAKSI|BAYAR))?|NOMINAL|NILAI(?:\s+TRANSAKSI)?|SETOR(?:AN)?\s+TUNAI|TARIK(?:AN)?\s+TUNAI|AMOUNT|MUTASI|TUNAI|KREDIT|DEBET|DEBIT)\b""",
        RegexOption.IGNORE_CASE
    )

    private val BALANCE_LABEL_REGEX = Regex(
        """\b(SALDO(?:\s+(?:AKHIR|SEKARANG|BARU|TABUNGAN|TERSEDIA|SAAT\s+INI))?|SISA\s+SALDO)\b""",
        RegexOption.IGNORE_CASE
    )

    private val OPENING_BALANCE_REGEX = Regex(
        """\bSALDO\s+(?:AWAL|SEBELUM(?:NYA)?|LAMA)\b""",
        RegexOption.IGNORE_CASE
    )

    private val ACCOUNT_LABEL_REGEX = Regex(
        """(?:^|\b)(?:NO\.?\s*REK(?:ENING)?|NOREK|REKENING|REK\.?|NO\.?\s*ANG(?:GOTA)?|ACCOUNT|A/C)\s*[:;=\-]?\s*(.*)$""",
        RegexOption.IGNORE_CASE
    )

    private val REF_LABEL_REGEX = Regex(
        """(?:^|\b)(?:TRANS\s*ID|TRX\s*ID|NO\.?\s*TRX|NO\.?\s*REF(?:ERENSI)?|REF(?:ERENSI)?|ID\s*TRANSAKSI|NO\.?\s*BUKTI|NO\.?\s*SLIP|STAN|RRN)\s*[:;=\-]?\s*(.*)$""",
        RegexOption.IGNORE_CASE
    )

    private val CUSTOMER_LABEL_REGEX = Regex(
        """(?:^|\b)NAMA(?:\s+(?:NASABAH|ANGGOTA|PEMILIK|PENABUNG))?\s*[:;=]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )

    private val OFFICER_LABEL_REGEX = Regex(
        """(?:^|\b)(?:PETUGAS|COLLECTOR|KOLEKTOR|TELLER|KASIR|OPERATOR|USER\s*ID)\s*[:;=]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )

    private val DATE_LABEL_REGEX = Regex(
        """\b(TANGGAL|TGL|DATE|WAKTU|TRX\s*DATE)\b""",
        RegexOption.IGNORE_CASE
    )

    private val ISO_DATE_REGEX = Regex(
        """\b(20[1-4][0-9]|[12][0-9]{3})\s*[-/.=~–—]{1,3}\s*([0-1]?[0-9])\s*[-/.=~–—]{1,3}\s*([0-3]?[0-9])\b"""
    )

    private val DMY_DATE_REGEX = Regex(
        """\b([0-3]?[0-9])\s*[-/.=~–—]{1,3}\s*([0-1]?[0-9])\s*[-/.=~–—]{1,3}\s*(20[1-4][0-9]|[1-4][0-9])\b"""
    )

    private val TEXT_MONTH_DATE_REGEX = Regex(
        """\b([0-3]?[0-9])[\s\-/.]+([A-Za-z]{3,10})[\s\-/.,]+(20[1-4][0-9]|[1-4][0-9])\b"""
    )

    private val RP_AMOUNT_REGEX = Regex(
        """(?:R[pP]|IDR)\s*\.?\s*([0-9OoIl|SsBbZz][0-9OoIl|SsBbZz.,\s]{1,18})(?:/-|,-|\b|$)"""
    )

    /**
     * Groups ML Kit OCR lines that share the same horizontal visual row into a single
     * left-to-right string. This fixes the #1 accuracy failure on thermal receipts where
     * ML Kit splits "Jumlah" and ": Rp. 100.000" into separate text blocks.
     */
    fun reconstructVisualRows(boxes: List<OcrTextBox>): List<String> {
        val cleaned = boxes.filter { it.text.isNotBlank() }
        if (cleaned.isEmpty()) return emptyList()

        val sortedByY = cleaned.sortedWith(compareBy<OcrTextBox> { it.centerY }.thenBy { it.left })
        val groups = mutableListOf<MutableList<OcrTextBox>>()

        for (box in sortedByY) {
            var bestGroup: MutableList<OcrTextBox>? = null
            var bestDist = Float.MAX_VALUE

            for (group in groups) {
                val avgY = group.map { it.centerY }.average().toFloat()
                val avgH = group.map { it.height }.average().toFloat()
                val tolerance = max(10f, min(avgH, box.height.toFloat()) * 0.62f)
                val dist = abs(box.centerY - avgY)
                if (dist <= tolerance && dist < bestDist) {
                    bestDist = dist
                    bestGroup = group
                }
            }

            if (bestGroup != null) {
                bestGroup.add(box)
            } else {
                groups.add(mutableListOf(box))
            }
        }

        return groups
            .sortedBy { g -> g.map { it.centerY }.average() }
            .map { group ->
                group.sortedBy { it.left }
                    .joinToString(" ") { it.text.trim() }
                    .replace(Regex("""\s+"""), " ")
                    .replace(Regex("""\s+([:;])"""), " $1")
                    .trim()
            }
            .filter { it.isNotBlank() }
    }

    fun parseFromBoxes(
        boxes: List<OcrTextBox>,
        rawFallbackText: String = "",
        todayIso: String = defaultTodayIso()
    ): ExtractedReceiptData {
        val visualRows = reconstructVisualRows(boxes)
        val rows = if (visualRows.isNotEmpty()) {
            visualRows
        } else {
            rawFallbackText.lines().map { it.trim() }.filter { it.isNotBlank() }
        }
        return parseLines(
            lines = rows,
            rawDisplayText = if (visualRows.isNotEmpty()) visualRows.joinToString("\n") else rawFallbackText.trim(),
            todayIso = todayIso
        )
    }

    fun parseLines(
        lines: List<String>,
        rawDisplayText: String = lines.joinToString("\n"),
        todayIso: String = defaultTodayIso()
    ): ExtractedReceiptData {
        val cleanLines = lines.map { normalizeWhitespace(it) }.filter { it.isNotBlank() }
        val fullUpper = cleanLines.joinToString("\n").uppercase(Locale.ROOT)

        val (coopName, branchName) = extractInstitution(cleanLines)
        val accountNumber = extractAccountNumber(cleanLines)
        val referenceId = extractReferenceId(cleanLines)
        val customerName = extractCustomerName(cleanLines)
        val officerName = extractOfficerName(cleanLines)
        val (dateIso, dateMatched) = extractDate(cleanLines, todayIso)
        val (direction, sandiCode, savingsType, dirMatched) = extractDirectionAndType(fullUpper)
        val printedBalance = extractPrintedBalance(cleanLines)
        val amount = extractTransactionAmount(cleanLines, printedBalance)

        val keywordHits = RECEIPT_KEYWORDS.count { kw -> fullUpper.contains(kw) }
        var score = 0
        if (amount > 0L) score += 45
        if (dateMatched) score += 25
        if (printedBalance != null) score += 15
        if (accountNumber.isNotBlank()) score += 15
        if (coopName.isNotBlank()) score += 15
        if (referenceId.isNotBlank()) score += 8
        if (officerName.isNotBlank()) score += 5
        if (dirMatched) score += 10
        score += min(keywordHits * 3, 24)

        val description = buildDescription(
            direction = direction,
            sandiCode = sandiCode,
            accountNumber = accountNumber,
            officerName = officerName,
            referenceId = referenceId
        )

        val summaryParts = mutableListOf<String>()
        summaryParts.add("OCR Offline")
        if (coopName.isNotBlank()) {
            summaryParts.add(if (branchName.isNotBlank()) "$coopName ($branchName)" else coopName)
        }
        if (accountNumber.isNotBlank()) summaryParts.add("Rek: $accountNumber")
        if (printedBalance != null) summaryParts.add("Saldo struk: ${formatPlainRupiah(printedBalance)}")
        if (referenceId.isNotBlank()) summaryParts.add("Ref: $referenceId")

        val missing = mutableListOf<String>()
        if (amount <= 0L) missing.add("nominal")
        if (!dateMatched) missing.add("tanggal")
        if (missing.isNotEmpty()) {
            summaryParts.add("Perlu cek: ${missing.joinToString(", ")}")
        }

        return ExtractedReceiptData(
            cooperativeName = coopName.take(80),
            branchName = branchName.take(80),
            accountNumber = accountNumber.take(40),
            customerName = customerName.take(60),
            referenceId = referenceId.take(40),
            officerName = officerName.take(40),
            transactionDateIso = dateIso,
            dateMatchedOnReceipt = dateMatched,
            direction = direction,
            directionMatchedOnReceipt = dirMatched,
            savingsType = savingsType,
            amountRupiah = amount,
            printedBalanceRupiah = printedBalance,
            sandiCode = sandiCode.take(12),
            description = description.take(160),
            confidenceNote = summaryParts.joinToString(" • ").take(200),
            rawOcrText = rawDisplayText.trim(),
            qualityScore = score
        )
    }

    /**
     * Fuzzy-matches extracted receipt metadata to the user's saved accounts.
     * Handles real-world OCR/thermal slips where account numbers have dots, dashes,
     * abbreviated leading zeros (e.g. 02103004102 vs 0020203000412), or O/0 confusion (TMFHO04084).
     */
    fun matchAccount(
        extracted: ExtractedReceiptData,
        accounts: List<CooperativeAccount>
    ): CooperativeAccount? {
        if (accounts.isEmpty()) return null

        val extAccNorm = normalizeAccountForComparison(extracted.accountNumber)
        val extNameNorm = normalizeAlphaText(extracted.cooperativeName)
        val extBranchNorm = normalizeAlphaText(extracted.branchName)
        val extRawNorm = normalizeAlphaText(extracted.rawOcrText)

        var bestAcc: CooperativeAccount? = null
        var bestScore = 0

        for (acc in accounts) {
            var score = 0
            val accNumNorm = normalizeAccountForComparison(acc.memberNumber)
            val accNameNorm = normalizeAlphaText(acc.name)
            val accBranchNorm = normalizeAlphaText(acc.branchOrLocation)

            // 1. Account number comparison
            if (extAccNorm.length >= 4 && accNumNorm.length >= 4) {
                when {
                    extAccNorm == accNumNorm -> score += 100
                    accNumNorm.contains(extAccNorm) || extAccNorm.contains(accNumNorm) -> score += 80
                    extAccNorm.takeLast(5) == accNumNorm.takeLast(5) -> score += 65
                    extAccNorm.takeLast(4) == accNumNorm.takeLast(4) -> score += 45
                    else -> {
                        val sim = stringSimilarity(extAccNorm, accNumNorm)
                        if (sim >= 0.72f) score += (sim * 70).toInt()
                    }
                }
            }

            // 2. Institution name match
            if (extNameNorm.isNotBlank() && accNameNorm.isNotBlank()) {
                when {
                    extNameNorm == accNameNorm -> score += 85
                    accNameNorm.contains(extNameNorm) || extNameNorm.contains(accNameNorm) -> score += 65
                    else -> {
                        val accTokens = meaningfulTokens(accNameNorm)
                        val extTokens = meaningfulTokens(extNameNorm)
                        val hits = accTokens.count { t -> extTokens.any { e -> e == t || (e.length >= 4 && t.length >= 4 && stringSimilarity(e, t) >= 0.78f) } }
                        score += hits * 22
                    }
                }
            } else if (extRawNorm.isNotBlank() && accNameNorm.isNotBlank()) {
                val accTokens = meaningfulTokens(accNameNorm)
                val hits = accTokens.count { t -> extRawNorm.contains(t) }
                score += hits * 16
            }

            // 3. Branch / address overlap
            if (accBranchNorm.isNotBlank()) {
                val branchTokens = meaningfulTokens(accBranchNorm)
                val branchSource = if (extBranchNorm.isNotBlank()) "$extBranchNorm $extRawNorm" else extRawNorm
                val hits = branchTokens.count { t -> branchSource.contains(t) }
                score += min(hits * 12, 24)
            }

            if (score > bestScore) {
                bestScore = score
                bestAcc = acc
            }
        }

        return if (bestScore >= 32) bestAcc else null
    }

    private fun extractInstitution(lines: List<String>): Pair<String, String> {
        val headerLimit = min(lines.size, 8)
        var institution = ""
        var branch = ""

        for (i in 0 until headerLimit) {
            val line = lines[i]
            if (line.contains(":") && !INSTITUTION_REGEX.containsMatchIn(line.substringBefore(":"))) {
                continue
            }
            if (TITLE_NOISE_REGEX.matches(line)) continue
            if (institution.isBlank() && INSTITUTION_REGEX.containsMatchIn(line)) {
                institution = line
                    .replace(Regex("""^[^A-Za-z0-9]+|[^A-Za-z0-9'.()]+$"""), "")
                    .trim()
                val next = lines.getOrNull(i + 1).orEmpty()
                if (next.isNotBlank() && BRANCH_REGEX.matches(next) && !next.contains(":")) {
                    branch = next.trim()
                }
                break
            }
        }

        if (branch.isBlank()) {
            for (i in 0 until headerLimit) {
                val line = lines[i]
                if (BRANCH_REGEX.matches(line) && !line.contains(":")) {
                    branch = line.trim()
                    break
                }
            }
        }

        // Fallback: pick first clean short header line right after "STRUK ..." if present
        if (institution.isBlank()) {
            for (i in 0 until min(lines.size, 4)) {
                val line = lines[i]
                if (TITLE_NOISE_REGEX.matches(line) || line.contains(":")) continue
                val letters = line.count { it.isLetter() }
                if (letters >= 5 && line.length in 5..55) {
                    institution = line
                    break
                }
            }
        }

        return institution to branch
    }

    private fun extractAccountNumber(lines: List<String>): String {
        for (i in lines.indices) {
            val line = lines[i]
            if (line.contains("nama", ignoreCase = true) && !line.contains("rek", ignoreCase = true)) continue
            val m = ACCOUNT_LABEL_REGEX.find(line) ?: continue
            var candidate = m.groupValues[1].trim()
            if (candidate.isBlank() || candidate.all { !it.isLetterOrDigit() }) {
                candidate = lines.getOrNull(i + 1).orEmpty().trim()
            }
            val cleaned = cleanAccountCandidate(candidate)
            if (cleaned.isNotBlank()) return cleaned
        }
        return ""
    }

    private fun cleanAccountCandidate(raw: String): String {
        if (raw.isBlank()) return ""
        val lower = raw.lowercase(Locale.ROOT)
        if (lower.startsWith("petugas") || lower.startsWith("nasabah") || lower.startsWith("collector")) {
            return ""
        }
        // Take the first account-like token (supports 002.02.03.0004112, 2024-01-00148, TMFH004084, 02103004102)
        val tokenRegex = Regex("""([A-Za-z]{0,6}[0-9OoIl]{3,}[0-9A-Za-zOoIl.\-/]{1,22})""")
        val compact = raw.replace(Regex("""(?<=\d)\s+(?=\d)"""), "")
        val match = tokenRegex.find(compact) ?: return ""
        val token = match.groupValues[1].trim('.', '-', '/', ' ')
        // Heal O->0 / I->1 inside or directly adjacent to digit clusters (e.g. TMFHO04084 -> TMFH004084)
        val healed = buildString {
            var seenDigit = false
            for (i in token.indices) {
                val ch = token[i]
                if (ch.isDigit()) seenDigit = true
                val followedByDigit = (i + 1 until token.length).firstOrNull { token[it] != 'O' && token[it] != 'o' && token[it] != 'I' && token[it] != 'l' }
                    ?.let { token[it].isDigit() } == true
                val mapped = if (seenDigit || (followedByDigit && i >= 2)) {
                    when (ch) {
                        'O', 'o' -> '0'
                        'I', 'l' -> '1'
                        else -> ch.uppercaseChar()
                    }
                } else {
                    ch.uppercaseChar()
                }
                append(mapped)
            }
        }
        val digitCount = healed.count { it.isDigit() }
        // Must have at least 4 digits and not look like a date (2026-12-03)
        if (digitCount < 4) return ""
        if (ISO_DATE_REGEX.matches(healed) || DMY_DATE_REGEX.matches(healed)) return ""
        return healed
    }

    private fun extractReferenceId(lines: List<String>): String {
        for (i in lines.indices) {
            val line = lines[i]
            val m = REF_LABEL_REGEX.find(line) ?: continue
            var candidate = m.groupValues[1].trim()
            if (candidate.isBlank()) {
                candidate = lines.getOrNull(i + 1).orEmpty().trim()
            }
            val token = candidate.split(Regex("""\s+""")).firstOrNull().orEmpty()
                .trim(':', ';', '.', ',')
            val digitCount = token.count { it.isDigit() }
            if (token.length >= 4 && digitCount >= 3 && !token.equals("transaksi", ignoreCase = true)) {
                return token.take(40)
            }
        }
        return ""
    }

    private fun extractCustomerName(lines: List<String>): String {
        for (line in lines) {
            val lower = line.lowercase(Locale.ROOT)
            if (lower.contains("petugas") || lower.contains("bank") || lower.contains("koperasi") || lower.contains("teller")) {
                continue
            }
            val m = CUSTOMER_LABEL_REGEX.find(line) ?: continue
            val value = m.groupValues[1].trim(':', ';', ' ', '-')
            if (value.count { it.isLetter() } >= 3) {
                return value.take(60)
            }
        }
        return ""
    }

    private fun extractOfficerName(lines: List<String>): String {
        for (line in lines) {
            val m = OFFICER_LABEL_REGEX.find(line) ?: continue
            val value = m.groupValues[1].trim(':', ';', ' ', '-')
            if (value.isNotBlank() && value.length in 2..40) {
                return value
            }
        }
        // Fallback: header row "Collector ... Nasabah" followed by code row "BRAN0201 ... EKO FEBRI"
        for (i in lines.indices) {
            if (lines[i].contains("collector", ignoreCase = true) ||
                lines[i].contains("kolektor", ignoreCase = true)
            ) {
                val next = lines.getOrNull(i + 1).orEmpty().trim()
                val firstToken = next.split(Regex("""\s+""")).firstOrNull().orEmpty()
                if (firstToken.length in 4..16 && firstToken.any { it.isLetter() } && firstToken.any { it.isDigit() }) {
                    return firstToken.uppercase(Locale.ROOT)
                }
            }
        }
        return ""
    }

    private fun extractDate(lines: List<String>, todayIso: String): Pair<String, Boolean> {
        // Priority 1: explicitly labeled date lines (e.g. "Tanggal : 2026-12-03 11:25:08")
        for (i in lines.indices) {
            val line = lines[i]
            if (!DATE_LABEL_REGEX.containsMatchIn(line)) continue
            parseDateFromText(line)?.let { return it to true }
            lines.getOrNull(i + 1)?.let { next ->
                parseDateFromText(next)?.let { return it to true }
            }
        }
        // Priority 2: any line on receipt containing a valid date (e.g. footer "03/12/26 11:25:31")
        for (line in lines) {
            // Skip lines that are clearly phone numbers or TransIDs
            if (line.contains("call center", ignoreCase = true) ||
                line.contains("transid", ignoreCase = true)
            ) {
                continue
            }
            parseDateFromText(line)?.let { return it to true }
        }
        return todayIso to false
    }

    internal fun parseDateFromText(raw: String): String? {
        if (raw.isBlank()) return null

        // Text month format first (so we don't mutate month letters via digit healing)
        TEXT_MONTH_DATE_REGEX.find(raw)?.let { m ->
            val day = m.groupValues[1].toIntOrNull()
            val monthName = m.groupValues[2].lowercase(Locale.ROOT)
            val yearRaw = m.groupValues[3].toIntOrNull()
            val month = INDONESIAN_MONTHS[monthName]
            if (day != null && month != null && yearRaw != null) {
                val year = if (yearRaw < 100) 2000 + yearRaw else yearRaw
                formatValidIso(year, month, day)?.let { return it }
            }
        }

        // Heal common OCR confusions inside numeric date runs
        val healed = raw.replace(Regex("""(?<=[0-9\-/.])[Oo](?=[0-9\-/.])"""), "0")
            .replace(Regex("""(?<=[0-9\-/.])[Il|](?=[0-9\-/.])"""), "1")

        ISO_DATE_REGEX.find(healed)?.let { m ->
            val year = m.groupValues[1].toIntOrNull()
            val month = m.groupValues[2].toIntOrNull()
            val day = m.groupValues[3].toIntOrNull()
            if (year != null && month != null && day != null) {
                formatValidIso(year, month, day)?.let { return it }
            }
        }

        DMY_DATE_REGEX.find(healed)?.let { m ->
            val first = m.groupValues[1].toIntOrNull()
            val second = m.groupValues[2].toIntOrNull()
            val yearRaw = m.groupValues[3].toIntOrNull()
            if (first != null && second != null && yearRaw != null) {
                val year = if (yearRaw < 100) 2000 + yearRaw else yearRaw
                // Indonesia uses DD/MM/YY(YY) by default; only swap if first > 12 isn't issue and second > 12
                formatValidIso(year, second, first)?.let { return it }
                formatValidIso(year, first, second)?.let { return it }
            }
        }

        return null
    }

    private fun formatValidIso(year: Int, month: Int, day: Int): String? {
        if (year !in 2015..2040 || month !in 1..12) return null
        val maxDay = when (month) {
            2 -> if ((year % 4 == 0 && year % 100 != 0) || year % 400 == 0) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        if (day !in 1..maxDay) return null
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    private data class DirectionMatch(
        val direction: TransactionDirection,
        val sandi: String,
        val savingsType: SavingsType,
        val matched: Boolean
    )

    private fun extractDirectionAndType(fullUpper: String): DirectionMatch {
        val savingsType = when {
            fullUpper.contains("SIMPANAN POKOK") -> SavingsType.SIMPANAN_POKOK
            fullUpper.contains("SIMPANAN WAJIB") -> SavingsType.SIMPANAN_WAJIB
            else -> SavingsType.TABUNGAN_SUKARELA
        }

        val hasDebet = listOf(
            "PENARIKAN", "TARIK TUNAI", "TARIK TABUNGAN", "TARIKAN",
            "WITHDRAWAL", "AMBIL TUNAI", "DEBET", "DEBIT", "POTONGAN", "TRANSAKSI TARIK"
        ).any { fullUpper.contains(it) }

        val hasKredit = listOf(
            "SETORAN", "SETOR TUNAI", "SETOR TABUNGAN", "TRANSAKSI SETOR",
            "DEPOSIT", "NABUNG", "MENABUNG", "KREDIT", "CREDIT", "MASUK"
        ).any { fullUpper.contains(it) }

        val hasBunga = listOf("BUNGA", "BAGI HASIL", "NISBAH", "JASA SIMPANAN")
            .any { fullUpper.contains(it) }
        val hasShu = fullUpper.contains("SHU") || fullUpper.contains("SISA HASIL USAHA")
        val hasTransfer = fullUpper.contains("TRANSFER")

        return when {
            hasDebet && !hasKredit -> DirectionMatch(TransactionDirection.DEBET, "TRK", savingsType, true)
            hasShu -> DirectionMatch(TransactionDirection.KREDIT, "SHU", savingsType, true)
            hasBunga && !hasKredit -> DirectionMatch(TransactionDirection.KREDIT, "BNG", savingsType, true)
            hasKredit -> DirectionMatch(
                TransactionDirection.KREDIT,
                if (hasTransfer) "TRF" else "STR",
                savingsType,
                true
            )
            hasDebet -> DirectionMatch(TransactionDirection.DEBET, "TRK", savingsType, true)
            else -> DirectionMatch(TransactionDirection.KREDIT, "STR", savingsType, false)
        }
    }

    private fun extractPrintedBalance(lines: List<String>): Long? {
        var fallbackOpening: Long? = null
        for (i in lines.indices) {
            val line = lines[i]
            if (!BALANCE_LABEL_REGEX.containsMatchIn(line)) continue
            val isOpening = OPENING_BALANCE_REGEX.containsMatchIn(line)
            val amt = extractMoneyFromLine(line, requireRpPrefix = false)
                ?: lines.getOrNull(i + 1)?.let { next ->
                    if (!PRIMARY_AMOUNT_LABEL_REGEX.containsMatchIn(next)) {
                        extractMoneyFromLine(next, requireRpPrefix = true)
                    } else null
                }
            if (amt != null && amt >= 0L) {
                if (!isOpening) return amt
                if (fallbackOpening == null) fallbackOpening = amt
            }
        }
        return fallbackOpening
    }

    private fun extractTransactionAmount(lines: List<String>, printedBalance: Long?): Long {
        // Priority 1: explicitly labeled amount lines (Jumlah, Total Setor, Nominal, Setor Tunai, etc.)
        for (i in lines.indices) {
            val line = lines[i]
            if (BALANCE_LABEL_REGEX.containsMatchIn(line)) continue
            if (line.contains("biaya", ignoreCase = true) || line.contains("admin", ignoreCase = true)) continue
            val m = PRIMARY_AMOUNT_LABEL_REGEX.find(line) ?: continue
            // Look at substring after the label so we ignore stray header numbers
            val afterLabel = line.substring(m.range.last + 1)
            val direct = extractMoneyFromLine(afterLabel, requireRpPrefix = false)
                ?: extractMoneyFromLine(line, requireRpPrefix = true)
            if (direct != null && direct >= 100L) {
                return direct
            }
            // Peek next line if label had no value on same row
            val next = lines.getOrNull(i + 1).orEmpty()
            if (next.isNotBlank() && !BALANCE_LABEL_REGEX.containsMatchIn(next) &&
                !NON_AMOUNT_LINE_REGEX.containsMatchIn(next)
            ) {
                val peeked = extractMoneyFromLine(next, requireRpPrefix = false)
                if (peeked != null && peeked >= 100L) return peeked
            }
        }

        // Priority 2: any non-saldo, non-admin line containing explicit "Rp" / "IDR"
        val rpCandidates = mutableListOf<Long>()
        for (line in lines) {
            if (NON_AMOUNT_LINE_REGEX.containsMatchIn(line)) continue
            if (line.contains("biaya", ignoreCase = true) || line.contains("admin", ignoreCase = true)) continue
            val amt = extractMoneyFromLine(line, requireRpPrefix = true)
            if (amt != null && amt >= 100L) {
                if (printedBalance != null && amt == printedBalance) continue
                rpCandidates.add(amt)
            }
        }
        if (rpCandidates.isNotEmpty()) {
            return rpCandidates.first()
        }

        // Priority 3: well-formatted thousand-grouped number (e.g. "100.000" or "50,000") on neutral line
        val groupedRegex = Regex("""\b([1-9][0-9]{0,2}(?:[.,][0-9]{3})+)(?:[.,]00|,-|/-)?\b""")
        for (line in lines) {
            if (NON_AMOUNT_LINE_REGEX.containsMatchIn(line)) continue
            if (line.contains("biaya", ignoreCase = true) || line.contains("admin", ignoreCase = true)) continue
            val m = groupedRegex.find(line) ?: continue
            val parsed = parseRupiahDigits(m.groupValues[1])
            if (parsed != null && parsed >= 100L && parsed != printedBalance) {
                return parsed
            }
        }

        return 0L
    }

    internal fun extractMoneyFromLine(text: String, requireRpPrefix: Boolean): Long? {
        if (text.isBlank()) return null

        // First try explicit Rp / IDR match
        RP_AMOUNT_REGEX.find(text)?.let { m ->
            parseRupiahDigits(m.groupValues[1])?.let { return it }
        }
        if (requireRpPrefix) return null

        // Otherwise match after ':' or standalone formatted number
        val afterColon = if (text.contains(":")) text.substringAfter(":") else text
        val cleaned = afterColon.trim()
        // Thousand-grouped number e.g. 100.000 or 1.104.355 or 100,000.00
        val grouped = Regex("""([0-9OoIl]{1,3}(?:[.,][0-9OoIl]{3})+(?:[.,][0-9]{2})?)""")
        grouped.find(cleaned)?.let { m ->
            parseRupiahDigits(m.groupValues[1])?.let { return it }
        }
        // Plain integer nominal (3..10 digits, not starting with 0 unless literally 0)
        val plain = Regex("""\b([1-9][0-9]{2,9})(?:[.,]00|,-|/-)?\b""")
        plain.find(cleaned)?.let { m ->
            val v = m.groupValues[1].toLongOrNull()
            if (v != null && v in 100L..10_000_000_000L) return v
        }
        return null
    }

    internal fun parseRupiahDigits(raw: String): Long? {
        var s = raw.trim()
            .replace(" ", "")
            .replace(Regex("""(?:/-|,-|–|-)$"""), "")

        // Heal common OCR mistakes inside numeric amounts
        s = s.map { ch ->
            when (ch) {
                'O', 'o' -> '0'
                'I', 'l', '|' -> '1'
                'S', 's' -> '5'
                'B' -> '8'
                'Z', 'z' -> '2'
                else -> ch
            }
        }.joinToString("")

        // Strip trailing decimal cents: ",00" or ".00" (or ",50" -> round down to rupiah)
        s = when {
            Regex(""".*,([0-9]{2})$""").matches(s) -> s.dropLast(3)
            Regex(""".*\.([0-9]{2})$""").matches(s) -> s.dropLast(3)
            else -> s
        }

        val digitsOnly = s.filter { it.isDigit() }
        if (digitsOnly.isEmpty() || digitsOnly.length > 11) return null
        val value = digitsOnly.toLongOrNull() ?: return null
        return value.takeIf { it in 0L..10_000_000_000L }
    }

    private fun buildDescription(
        direction: TransactionDirection,
        sandiCode: String,
        accountNumber: String,
        officerName: String,
        referenceId: String
    ): String {
        val label = when {
            sandiCode == "BNG" -> "Bunga / Bagi Hasil"
            sandiCode == "SHU" -> "SHU"
            direction == TransactionDirection.DEBET -> "Penarikan"
            else -> "Setoran"
        }
        val parts = mutableListOf("Scan Struk - $label")
        if (accountNumber.isNotBlank()) parts.add("Rek: $accountNumber")
        if (officerName.isNotBlank()) parts.add("Petugas: $officerName")
        if (referenceId.isNotBlank() && parts.joinToString(" • ").length < 110) {
            parts.add("Ref: $referenceId")
        }
        return parts.joinToString(" • ").take(160)
    }

    private fun normalizeWhitespace(s: String): String =
        s.replace('\u00A0', ' ').replace(Regex("""\s+"""), " ").trim()

    private fun normalizeAccountForComparison(raw: String): String =
        raw.uppercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }
            .map { ch ->
                when (ch) {
                    'O' -> '0'
                    'I', 'L' -> '1'
                    else -> ch
                }
            }
            .joinToString("")

    private fun normalizeAlphaText(raw: String): String =
        raw.uppercase(Locale.ROOT)
            .replace("'", "")
            .replace(Regex("""[^A-Z0-9]+"""), " ")
            .trim()

    private fun meaningfulTokens(normalized: String): List<String> {
        val stopWords = setOf("PT", "CV", "KC", "KCP", "JL", "JALAN", "NO", "CABANG", "UNIT", "BANK", "KOPERASI")
        return normalized.split(" ")
            .filter { it.length >= 3 && it !in stopWords }
            .distinct()
    }

    private fun stringSimilarity(a: String, b: String): Float {
        if (a == b) return 1f
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1f
        val dist = levenshtein(a, b)
        return (1f - dist.toFloat() / maxLen.toFloat()).coerceIn(0f, 1f)
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }

    private fun formatPlainRupiah(amount: Long): String {
        val s = abs(amount).toString()
        val grouped = s.reversed().chunked(3).joinToString(".").reversed()
        return if (amount < 0) "-Rp $grouped" else "Rp $grouped"
    }

    private fun defaultTodayIso(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
