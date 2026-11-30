package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import com.example.data.CooperativeAccount
import com.example.data.SavingsTransaction
import com.example.data.TransactionDirection
import java.io.FileOutputStream

fun printPassbookPdf(
    context: Context,
    cooperative: CooperativeAccount,
    transactions: List<SavingsTransaction>
) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    val jobName = "Buku_Tabungan_${cooperative.memberNumber}"
    printManager.print(
        jobName,
        PassbookPrintAdapter(context, cooperative, transactions),
        PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()
    )
}

private class PassbookPrintAdapter(
    private val context: Context,
    private val cooperative: CooperativeAccount,
    private val transactions: List<SavingsTransaction>
) : PrintDocumentAdapter() {

    private var pdfDocument: PrintedPdfDocument? = null
    private val rowsPerPage = 24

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
        val pageCount = ((transactions.size.coerceAtLeast(1) - 1) / rowsPerPage) + 1
        val info = PrintDocumentInfo.Builder("Buku_Tabungan_${cooperative.memberNumber}.pdf")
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
        val totalPages = ((transactions.size.coerceAtLeast(1) - 1) / rowsPerPage) + 1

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
            color = Color.rgb(36, 82, 43)
            textSize = 16f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(107, 66, 38)
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(35, 34, 30)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(35, 34, 30)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val linePaint = Paint().apply {
            color = Color.rgb(190, 180, 160)
            strokeWidth = 0.8f
        }
        val headerBgPaint = Paint().apply {
            color = Color.rgb(241, 236, 225)
        }

        var y = 44f
        canvas.drawText("BUKU TABUNGAN ANGGOTA", margin, y, titlePaint)
        y += 16f
        canvas.drawText(
            "${cooperative.name} • ${cooperative.branchOrLocation.ifBlank { "Unit Pusat" }}",
            margin,
            y,
            subtitlePaint
        )
        y += 16f
        canvas.drawText(
            "Anggota: ${cooperative.memberName}   |   No. Rek: ${cooperative.memberNumber}",
            margin,
            y,
            bodyPaint
        )
        y += 14f
        canvas.drawText(
            "Total Saldo: ${formatRupiah(cooperative.totalBalance)}  (Pokok: ${formatRupiah(cooperative.simpananPokok)} • Wajib: ${formatRupiah(cooperative.simpananWajib)} • Sukarela: ${formatRupiah(cooperative.tabunganSukarela)})",
            margin,
            y,
            bodyPaint
        )
        y += 12f
        canvas.drawLine(margin, y, margin + contentWidth, y, linePaint)
        y += 8f

        // Table Header
        canvas.drawRect(margin, y, margin + contentWidth, y + 20f, headerBgPaint)
        val colTgl = margin + 4f
        val colSandi = margin + 58f
        val colDesc = margin + 96f
        val colDebet = margin + 275f
        val colKredit = margin + 355f
        val colSaldo = margin + 440f
        val colParaf = margin + contentWidth - 26f

        val thPaint = Paint(bodyPaint).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        canvas.drawText("Tgl", colTgl, y + 14f, thPaint)
        canvas.drawText("Sandi", colSandi, y + 14f, thPaint)
        canvas.drawText("Keterangan", colDesc, y + 14f, thPaint)
        canvas.drawText("Debet", colDebet, y + 14f, thPaint)
        canvas.drawText("Kredit", colKredit, y + 14f, thPaint)
        canvas.drawText("Saldo", colSaldo, y + 14f, thPaint)
        canvas.drawText("Prf", colParaf, y + 14f, thPaint)
        y += 22f

        val start = pageIndex * rowsPerPage
        val end = (start + rowsPerPage).coerceAtMost(transactions.size)
        for (i in start until end) {
            val tx = transactions[i]
            val rowY = y + 13f
            canvas.drawText(tx.dateLabel, colTgl, rowY, monoPaint)
            canvas.drawText(tx.sandiCode.take(5), colSandi, rowY, monoPaint)
            canvas.drawText(tx.description.take(28), colDesc, rowY, bodyPaint)

            if (tx.directionEnum == TransactionDirection.DEBET) {
                canvas.drawText(formatRupiah(tx.amount, false), colDebet, rowY, monoPaint)
                canvas.drawText("-", colKredit, rowY, monoPaint)
            } else {
                canvas.drawText("-", colDebet, rowY, monoPaint)
                canvas.drawText(formatRupiah(tx.amount, false), colKredit, rowY, monoPaint)
            }
            canvas.drawText(formatRupiah(tx.runningBalance, false), colSaldo, rowY, monoPaint)
            canvas.drawText(if (tx.verified) "OK" else "..", colParaf, rowY, monoPaint)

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
