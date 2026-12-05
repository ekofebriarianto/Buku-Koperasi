package com.example.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * 100% offline, on-device receipt OCR using bundled Google ML Kit Text Recognition v2.
 *
 * Features for maximum accuracy on thermal bank & cooperative slips:
 * 1. Auto-orientation detection across 0°, 90°, 270°, and 180° (fixes sideways camera photos).
 * 2. Spatial horizontal row reconstruction from ML Kit line bounding boxes (fixes 2-column
 *    thermal layouts where labels and values are split into separate text blocks).
 * 3. Automatic high-contrast grayscale enhancement pass when faded thermal print or shadows
 *    cause missing amount or date fields on the initial pass.
 */
class ReceiptOcrRepository {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun extractFromReceipt(bitmap: Bitmap): Result<ExtractedReceiptData> {
        return withContext(Dispatchers.Default) {
            try {
                val baseBitmap = scaleBitmapForOcr(bitmap, maxDim = MAX_OCR_DIMENSION)

                // Pass 1: evaluate upright (0°), then rotate automatically if sideways/low-score.
                val candidateAngles = listOf(0, 90, 270, 180)
                var best: ExtractedReceiptData? = null

                for (angle in candidateAngles) {
                    val rotated = if (angle == 0) baseBitmap else rotateBitmap(baseBitmap, angle)
                    val parsed = runOcrPass(
                        bitmap = rotated,
                        rotationDegrees = angle,
                        enhanced = false
                    )
                    if (rotated !== baseBitmap) rotated.recycle()

                    if (best == null || parsed.qualityScore > best.qualityScore) {
                        best = parsed
                    }
                    // Fast path: found amount + date + strong receipt structure -> stop rotating
                    if (isHighConfidence(parsed)) {
                        break
                    }
                }

                var finalResult = best
                    ?: return@withContext Result.failure(
                        IllegalStateException("Teks pada foto struk tidak terbaca. Pastikan foto jelas dan tidak buram.")
                    )

                // Pass 2: if amount or date is still missing (e.g. faded thermal ribbon or heavy shadow),
                // re-run the best orientation with grayscale high-contrast normalization.
                if (finalResult.amountRupiah <= 0L || !finalResult.dateMatchedOnReceipt) {
                    val bestAngle = finalResult.appliedRotationDegrees
                    val oriented = if (bestAngle == 0) baseBitmap else rotateBitmap(baseBitmap, bestAngle)
                    val enhancedBmp = enhanceThermalContrast(oriented)
                    if (oriented !== baseBitmap) oriented.recycle()

                    val enhancedParsed = runOcrPass(
                        bitmap = enhancedBmp,
                        rotationDegrees = bestAngle,
                        enhanced = true
                    )
                    enhancedBmp.recycle()

                    if (enhancedParsed.qualityScore > finalResult.qualityScore ||
                        (finalResult.amountRupiah <= 0L && enhancedParsed.amountRupiah > 0L)
                    ) {
                        finalResult = mergeBetterFields(primary = enhancedParsed, secondary = finalResult)
                    } else if (!finalResult.dateMatchedOnReceipt && enhancedParsed.dateMatchedOnReceipt) {
                        finalResult = mergeBetterFields(primary = finalResult, secondary = enhancedParsed)
                    }
                }

                if (baseBitmap !== bitmap) baseBitmap.recycle()

                if (finalResult.rawOcrText.isBlank()) {
                    return@withContext Result.failure(
                        IllegalStateException("Tidak ada teks yang terdeteksi pada gambar. Coba foto lebih dekat dengan pencahayaan cukup.")
                    )
                }

                Result.success(finalResult)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Offline OCR failed", e)
                Result.failure(
                    Exception(e.localizedMessage ?: "Gagal memindai struk secara offline.")
                )
            }
        }
    }

    private suspend fun runOcrPass(
        bitmap: Bitmap,
        rotationDegrees: Int,
        enhanced: Boolean
    ): ExtractedReceiptData {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        val visionText = recognizer.process(inputImage).awaitResult()
        val boxes = extractBoxes(visionText)
        val parsed = ReceiptTextParser.parseFromBoxes(
            boxes = boxes,
            rawFallbackText = visionText.text
        )
        return parsed.copy(
            appliedRotationDegrees = rotationDegrees,
            usedContrastEnhancement = enhanced
        )
    }

    private fun extractBoxes(visionText: Text): List<OcrTextBox> {
        val out = mutableListOf<OcrTextBox>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val rect = line.boundingBox
                val text = line.text.trim()
                if (rect != null && text.isNotBlank()) {
                    out.add(
                        OcrTextBox(
                            text = text,
                            left = rect.left,
                            top = rect.top,
                            right = rect.right,
                            bottom = rect.bottom
                        )
                    )
                }
            }
        }
        return out
    }

    private fun isHighConfidence(data: ExtractedReceiptData): Boolean {
        return data.amountRupiah > 0L &&
            data.dateMatchedOnReceipt &&
            (data.accountNumber.isNotBlank() || data.cooperativeName.isNotBlank()) &&
            data.qualityScore >= 105
    }

    private fun mergeBetterFields(
        primary: ExtractedReceiptData,
        secondary: ExtractedReceiptData
    ): ExtractedReceiptData {
        return primary.copy(
            cooperativeName = primary.cooperativeName.ifBlank { secondary.cooperativeName },
            branchName = primary.branchName.ifBlank { secondary.branchName },
            accountNumber = primary.accountNumber.ifBlank { secondary.accountNumber },
            customerName = primary.customerName.ifBlank { secondary.customerName },
            referenceId = primary.referenceId.ifBlank { secondary.referenceId },
            officerName = primary.officerName.ifBlank { secondary.officerName },
            transactionDateIso = if (primary.dateMatchedOnReceipt) primary.transactionDateIso else secondary.transactionDateIso,
            dateMatchedOnReceipt = primary.dateMatchedOnReceipt || secondary.dateMatchedOnReceipt,
            amountRupiah = if (primary.amountRupiah > 0L) primary.amountRupiah else secondary.amountRupiah,
            printedBalanceRupiah = primary.printedBalanceRupiah ?: secondary.printedBalanceRupiah
        )
    }

    private fun scaleBitmapForOcr(source: Bitmap, maxDim: Int): Bitmap {
        val width = source.width
        val height = source.height
        val longest = maxOf(width, height)
        if (longest in MIN_OCR_DIMENSION..maxDim) return source

        val scale = if (longest > maxDim) {
            maxDim.toFloat() / longest.toFloat()
        } else {
            // Gently upscale tiny screenshots/receipts so ML Kit reads small thermal dots accurately
            (MIN_OCR_DIMENSION.toFloat() / longest.toFloat()).coerceAtMost(2.0f)
        }
        val targetW = (width * scale).toInt().coerceAtLeast(1)
        val targetH = (height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun rotateBitmap(source: Bitmap, degrees: Int): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /**
     * Converts to high-contrast grayscale tuned for faded thermal printer receipts
     * with uneven indoor lighting or shadows.
     */
    private fun enhanceThermalContrast(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val contrast = 1.65f
        val brightness = -42f

        val grayMatrix = ColorMatrix().apply { setSaturation(0f) }
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, brightness,
                0f, contrast, 0f, 0f, brightness,
                0f, 0f, contrast, 0f, brightness,
                0f, 0f, 0f, 1f, 0f
            )
        )
        grayMatrix.postConcat(contrastMatrix)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(grayMatrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private suspend fun <T> Task<T>.awaitResult(): T =
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener { err ->
                if (cont.isActive) cont.resumeWithException(err)
            }
            addOnCanceledListener {
                if (cont.isActive) cont.cancel()
            }
        }

    private companion object {
        const val TAG = "OfflineReceiptOcr"
        const val MAX_OCR_DIMENSION = 1800
        const val MIN_OCR_DIMENSION = 900
    }
}
