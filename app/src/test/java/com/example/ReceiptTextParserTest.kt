package com.example

import com.example.data.CooperativeAccount
import com.example.data.OcrTextBox
import com.example.data.ReceiptTextParser
import com.example.data.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptTextParserTest {

    private val userAccounts = listOf(
        CooperativeAccount(
            id = "acc_bpr",
            name = "BPR BKK Tasikmadu",
            memberNumber = "0020203000412",
            memberName = "Eko Febri Arianto",
            branchOrLocation = "KC. Jaten",
            totalBalance = 953_640L
        ),
        CooperativeAccount(
            id = "acc_jafar",
            name = "KSU Ja'far Medika Syari'ah",
            memberNumber = "TMFH004084",
            memberName = "Eko Febri Arianto",
            branchOrLocation = "Tasikmadu",
            totalBalance = 601_548L
        )
    )

    @Test
    fun parseAttachedBprBkkThermalReceipt_splitColumnsWithOcrDoubleDash() {
        // Simulates ML Kit splitting labels, colons, and values into separate bounding boxes
        // exactly like the attached BPR BKK Tasikmadu thermal receipt photo.
        val boxes = listOf(
            OcrTextBox("STRUK TRANSAKSI SETORAN", 120, 40, 620, 76),
            OcrTextBox("BPR BKK Tasikmadu", 180, 82, 560, 118),
            OcrTextBox("KC Jaten", 280, 124, 460, 158),
            // Two-column split (slight camera tilt of 2-4 px)
            OcrTextBox("TransID", 60, 210, 210, 246),
            OcrTextBox(": 9111802031226021116", 250, 212, 680, 248),
            OcrTextBox("Rekening", 60, 258, 220, 294),
            OcrTextBox(":", 250, 259, 265, 295),
            OcrTextBox("02103004102", 275, 260, 540, 296),
            OcrTextBox("Tanggal", 60, 306, 210, 342),
            OcrTextBox(": 2026--12-03 11:25:08", 250, 308, 670, 344),
            OcrTextBox("Nama", 60, 354, 170, 390),
            OcrTextBox(": EKO FEBRI ARIANTO", 250, 355, 640, 391),
            OcrTextBox("Jumlah", 60, 402, 195, 438),
            OcrTextBox(": Rp. 100.000", 250, 405, 530, 441),
            OcrTextBox("Saldo", 60, 450, 180, 486),
            OcrTextBox(": Rp. 1.104.355", 250, 451, 570, 487),
            OcrTextBox("Struk ini merupakan bukti", 60, 530, 590, 564),
            OcrTextBox("transaksi yang sah.", 60, 570, 460, 604),
            OcrTextBox("Collector", 60, 660, 250, 694),
            OcrTextBox("Nasabah", 420, 661, 610, 695),
            OcrTextBox("BRAN0201", 60, 740, 240, 774),
            OcrTextBox("EKO FEBRI ARIANTO", 420, 742, 700, 776),
            OcrTextBox("Call Center (027)1495966", 60, 820, 560, 854),
            OcrTextBox("petugas : BRAN0201", 60, 900, 420, 934),
            OcrTextBox("03/12/26 11:25:31", 60, 942, 410, 976),
            OcrTextBox("--- Struk untuk nasabah ---", 130, 1010, 600, 1044)
        )

        val result = ReceiptTextParser.parseFromBoxes(boxes, todayIso = "2026-12-05")

        assertEquals("BPR BKK Tasikmadu", result.cooperativeName)
        assertEquals("KC Jaten", result.branchName)
        assertEquals("9111802031226021116", result.referenceId)
        assertEquals("02103004102", result.accountNumber)
        assertEquals("2026-12-03", result.transactionDateIso)
        assertTrue(result.dateMatchedOnReceipt)
        assertEquals("EKO FEBRI ARIANTO", result.customerName)
        assertEquals(TransactionDirection.KREDIT, result.direction)
        assertEquals("STR", result.sandiCode)
        assertEquals(100_000L, result.amountRupiah)
        assertEquals(1_104_355L, result.printedBalanceRupiah)
        assertEquals("BRAN0201", result.officerName)
        assertTrue("High confidence score expected, was ${result.qualityScore}", result.qualityScore >= 105)

        val matched = ReceiptTextParser.matchAccount(result, userAccounts)
        assertNotNull(matched)
        assertEquals("acc_bpr", matched!!.id)
    }

    @Test
    fun parseNoisyOcrAndKsuJafarWithdrawalReceipt() {
        val lines = listOf(
            "BUKTI PENARIKAN TABUNGAN",
            "KSU Ja'far Medika Syari'ah",
            "Tasikmadu",
            "No. Rek : TMFHO04084",
            "Tgl : 15/11/26 09:10",
            "Nominal : Rp. 25O.000,-",
            "Saldo Akhir : Rp. 601.548",
            "Petugas : FAHMA HERRATY"
        )

        val result = ReceiptTextParser.parseLines(lines, todayIso = "2026-12-05")

        assertEquals("TMFH004084", result.accountNumber)
        assertEquals("2026-11-15", result.transactionDateIso)
        assertEquals(TransactionDirection.DEBET, result.direction)
        assertEquals("TRK", result.sandiCode)
        assertEquals(250_000L, result.amountRupiah)
        assertEquals(601_548L, result.printedBalanceRupiah)
        assertEquals("FAHMA HERRATY", result.officerName)

        val matched = ReceiptTextParser.matchAccount(result, userAccounts)
        assertNotNull(matched)
        assertEquals("acc_jafar", matched!!.id)
    }

    @Test
    fun parseFooterDmyDateAndIndonesianMonthName() {
        assertEquals("2026-12-03", ReceiptTextParser.parseDateFromText("03/12/26 11:25:31"))
        assertEquals("2026-12-03", ReceiptTextParser.parseDateFromText("Tanggal : 03 Des 2026"))
        assertEquals("2026-08-17", ReceiptTextParser.parseDateFromText("17 Agustus 2026"))
        assertEquals(50_000L, ReceiptTextParser.parseRupiahDigits("50.000,00"))
        assertEquals(1_250_000L, ReceiptTextParser.parseRupiahDigits("1.25O.000,-"))
    }
}
