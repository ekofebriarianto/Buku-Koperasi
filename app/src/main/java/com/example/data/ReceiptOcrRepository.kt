package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class ExtractedReceiptData(
    val cooperativeName: String,
    val transactionDateIso: String,
    val direction: TransactionDirection,
    val savingsType: SavingsType,
    val amountRupiah: Long,
    val sandiCode: String,
    val description: String,
    val confidenceNote: String
)

class ReceiptOcrRepository {

    private val receiptSchema = Schema.obj(
        properties = mapOf(
            "cooperativeName" to Schema.string(description = "Nama bank, koperasi, atau unit tempat transaksi pada struk"),
            "transactionDateIso" to Schema.string(description = "Tanggal transaksi format YYYY-MM-DD, gunakan tanggal hari ini jika tidak terbaca"),
            "direction" to Schema.enumeration(
                values = listOf("KREDIT", "DEBET"),
                description = "KREDIT jika setor/nabung/transfer masuk/bunga/SHU, DEBET jika tarik tunai/keluar"
            ),
            "savingsType" to Schema.enumeration(
                values = listOf("SIMPANAN_POKOK", "SIMPANAN_WAJIB", "TABUNGAN_SUKARELA"),
                description = "Gunakan TABUNGAN_SUKARELA secara default untuk tabungan umum"
            ),
            "amountRupiah" to Schema.integer(description = "Nominal uang dalam Rupiah bulat positif tanpa titik/koma"),
            "sandiCode" to Schema.string(description = "Kode sandi singkat 3 huruf: STR (setor), TRK (tarik), TRF (transfer), SHU, atau BNG"),
            "description" to Schema.string(description = "Ringkasan keterangan transaksi singkat dalam Bahasa Indonesia"),
            "confidenceNote" to Schema.string(description = "Catatan singkat bagian mana yang terbaca atau perlu dicek ulang")
        )
    )

    private val model by lazy {
        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = receiptSchema
        }
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = config
        )
    }

    suspend fun extractFromReceipt(bitmap: Bitmap): Result<ExtractedReceiptData> {
        return try {
            val scaledBitmap = scaleBitmapForAi(bitmap, maxDim = 1280)
            val promptText = """
                Anda adalah asisten pencatat buku tabungan pribadi (bank & koperasi Indonesia).
                Baca foto struk / slip setoran / bukti ATM / bukti transfer berikut secara teliti.
                Ekstrak:
                1. Nama bank atau koperasi tempat transaksi (contoh: Koperasi Tingwe, KSP Sejahtera, Bank BRI, BCA, Mandiri, BMT, dll).
                2. Tanggal transaksi dalam format YYYY-MM-DD.
                3. Arah transaksi: KREDIT (setor, setoran tunai, nabung, masuk, SHU, bunga) atau DEBET (tarik, tarik tunai, penarikan, keluar).
                4. Jenis simpanan: gunakan TABUNGAN_SUKARELA untuk tabungan umum, atau SIMPANAN_POKOK/SIMPANAN_WAJIB jika tertulis jelas.
                5. Nominal angka Rupiah bulat (tanpa Rp, titik, atau koma).
                6. Kode sandi singkat 3 huruf (STR/TRK/TRF/SHU).
                7. Keterangan singkat yang mudah dipahami penabung dan catatan kejelasan struk.
            """.trimIndent()

            val response = withTimeout(60_000L) {
                model.generateContent(
                    content {
                        image(scaledBitmap)
                        text(promptText)
                    }
                )
            }

            val rawJson = response.text
                ?: return Result.failure(IllegalStateException("AI tidak mengembalikan hasil baca struk."))

            val json = JSONObject(rawJson)
            val parsed = ExtractedReceiptData(
                cooperativeName = json.optString("cooperativeName", "").trim(),
                transactionDateIso = json.optString("transactionDateIso", "").trim(),
                direction = TransactionDirection.safeFrom(json.optString("direction", "KREDIT")),
                savingsType = SavingsType.safeFrom(json.optString("savingsType", "TABUNGAN_SUKARELA")),
                amountRupiah = json.optLong("amountRupiah", 0L).coerceAtLeast(0L),
                sandiCode = json.optString("sandiCode", "STR").trim().uppercase().take(12),
                description = json.optString("description", "Setoran Tabungan").trim().take(160),
                confidenceNote = json.optString("confidenceNote", "Struk berhasil dipindai.").trim().take(200)
            )
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Receipt OCR timed out", e)
            Result.failure(Exception("Pemindaian struk melebihi batas waktu 60 detik. Silakan coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Receipt OCR failed", e)
            Result.failure(e)
        }
    }

    private fun scaleBitmapForAi(source: Bitmap, maxDim: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= maxDim && height <= maxDim) return source
        val ratio = width.toFloat() / height.toFloat()
        val targetW: Int
        val targetH: Int
        if (width >= height) {
            targetW = maxDim
            targetH = (maxDim / ratio).toInt().coerceAtLeast(1)
        } else {
            targetH = maxDim
            targetW = (maxDim * ratio).toInt().coerceAtLeast(1)
        }
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private companion object {
        const val TAG = "ReceiptOcrRepo"
    }
}
