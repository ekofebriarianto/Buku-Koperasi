package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import com.example.data.ComputedPassbookRow
import com.example.data.CooperativeAccount
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import com.example.data.computeChronologicalPassbook
import java.io.FileOutputStream

fun printPassbookPdf(
    context: Context,
    cooperative: CooperativeAccount,
    transactions: List<SavingsTransaction>
) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    val rows = computeChronologicalPassbook(transactions)
    val safeName = cooperative.memberNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
    val jobName = "Buku_Tabungan_$safeName"
    printManager.print(
        jobName,
        PassbookPrintAdapter(context, cooperative, rows),
        PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
    )
}

private class PassbookPrintAdapter(
    private val context: Context,
    private val account: CooperativeAccount,
    private val rows: List<ComputedPassbookRow>
) : PrintDocumentAdapter() {

    private var pdfDocument: PrintedPdfDocument? = null
    private val rowsPerPage = 26

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        pdfDocument = PrintedPdfDocument(context, newAttributes)
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val pageCount = ((rows.size.coerceAtLeast(1) - 1) / rowsPerPage) + 1
        val safeName = account.memberNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val info = PrintDocumentInfo.Builder("Buku_Tabungan_$safeName.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pageCount)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        val doc = pdfDocument ?: return
        val totalPages = ((rows.size.coerceAtLeast(1) - 1) / rowsPerPage) + 1

        try {
            for (pageIdx in 0 until totalPages) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    doc.close()
                    pdfDocument = null
                    return
                }
                val page = doc.startPage(pageIdx)
                drawPassbookPage(page.canvas, pageIdx, totalPages)
                doc.finishPage(page)
            }
            doc.writeTo(FileOutputStream(destination.fileDescriptor))
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        } finally {
            doc.close()
            pdfDocument = null
        }
    }

    private fun drawPassbookPage(canvas: Canvas, pageIndex: Int, totalPages: Int) {
        val pageWidth = canvas.width.toFloat()
        val margin = 36f
        val contentWidth = pageWidth - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(4, 120, 87)
            textSize = 15.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = 9.2f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 8.4f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val linePaint = Paint().apply {
            color = Color.rgb(203, 213, 225)
            strokeWidth = 0.8f
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(226, 238, 244)
        }

        val totalKredit = rows.filter { it.transaction.directionEnum == TransactionDirection.KREDIT }
            .sumOf { it.transaction.amount }
        val totalDebet = rows.filter { it.transaction.directionEnum == TransactionDirection.DEBET }
            .sumOf { it.transaction.amount }
        val finalSaldo = rows.lastOrNull()?.computedRunningBalance ?: account.totalBalance

        var y = 42f
        canvas.drawText("REKAP BUKU TABUNGAN PRIBADI", margin, y, titlePaint)
        y += 16f
        canvas.drawText(account.name, margin, y, subtitlePaint)
        y += 14f
        canvas.drawText(
            "No. Rekening: ${account.memberNumber}   |   Atas Nama: ${account.memberName}",
            margin,
            y,
            bodyPaint
        )
        if (account.branchOrLocation.isNotBlank()) {
            y += 13f
            canvas.drawText("Alamat: ${account.branchOrLocation.take(90)}", margin, y, bodyPaint)
        }
        y += 14f
        canvas.drawText(
            "Saldo Akhir: ${formatRupiah(finalSaldo)}   •   Total Setor: ${formatRupiah(totalKredit)}   •   Total Tarik: ${formatRupiah(totalDebet)}",
            margin,
            y,
            bodyPaint
        )
        y += 12f
        canvas.drawLine(margin, y, margin + contentWidth, y, linePaint)
        y += 8f

        canvas.drawRect(margin, y, margin + contentWidth, y + 20f, headerBgPaint)
        val colTgl = margin + 4f
        val colDesc = margin + 62f
        val colDebet = margin + 270f
        val colKredit = margin + 352f
        val colSaldo = margin + 434f
        val colCek = margin + contentWidth - 22f

        val thPaint = Paint(bodyPaint).apply {
            color = Color.rgb(15, 23, 42)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("Tgl", colTgl, y + 14f, thPaint)
        canvas.drawText("Keterangan", colDesc, y + 14f, thPaint)
        canvas.drawText("Debet", colDebet, y + 14f, thPaint)
        canvas.drawText("Kredit", colKredit, y + 14f, thPaint)
        canvas.drawText("Saldo", colSaldo, y + 14f, thPaint)
        canvas.drawText("Cek", colCek, y + 14f, thPaint)
        y += 22f

        val start = pageIndex * rowsPerPage
        val end = (start + rowsPerPage).coerceAtMost(rows.size)
        for (i in start until end) {
            val row = rows[i]
            val tx = row.transaction
            val rowY = y + 13f
            canvas.drawText(formatPassbookDate(tx.transactionDateEpochMs), colTgl, rowY, monoPaint)
            canvas.drawText(tx.description.take(36), colDesc, rowY, bodyPaint)

            if (tx.directionEnum == TransactionDirection.DEBET) {
                canvas.drawText(formatRupiah(tx.amount, false), colDebet, rowY, monoPaint)
                canvas.drawText("-", colKredit, rowY, monoPaint)
            } else {
                canvas.drawText("-", colDebet, rowY, monoPaint)
                canvas.drawText(formatRupiah(tx.amount, false), colKredit, rowY, monoPaint)
            }
            canvas.drawText(formatRupiah(row.computedRunningBalance, false), colSaldo, rowY, monoPaint)
            canvas.drawText(if (tx.verified) "OK" else "..", colCek, rowY, monoPaint)

            y += 20f
            canvas.drawLine(margin, y, margin + contentWidth, y, linePaint)
        }

        val footerY = canvas.height - 24f
        canvas.drawText(
            "Dicetak dari Buku Koperasi • Halaman ${pageIndex + 1} / $totalPages",
            margin,
            footerY,
            bodyPaint
        )
    }
}
