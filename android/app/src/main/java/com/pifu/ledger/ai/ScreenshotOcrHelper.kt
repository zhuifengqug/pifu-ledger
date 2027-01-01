package com.pifu.ledger.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.pifu.ledger.domain.model.MoneyFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device offline Chinese OCR using Google ML Kit.
 * Extracts text from WeChat/Alipay payment screenshots and paper receipts in ~300ms locally,
 * then hands the clean text to deepseek-v4.1-flash-1214 (or falls back to local regex when offline).
 */
object ScreenshotOcrHelper {

    suspend fun recognizeTextFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeDownsampledBitmap(context, uri, maxDim = 1600)
                ?: error("无法读取该图片")
            try {
                recognizeBitmap(bitmap)
            } finally {
                bitmap.recycle()
            }
        }
    }

    private suspend fun recognizeBitmap(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                recognizer.close()
                // Sort text blocks top-to-bottom so payment summary reads naturally
                val ordered = visionText.textBlocks
                    .sortedBy { it.boundingBox?.top ?: 0 }
                    .joinToString("\n") { it.text.trim() }
                    .trim()
                if (cont.isActive) cont.resume(ordered)
            }
            .addOnFailureListener { e ->
                recognizer.close()
                if (cont.isActive) cont.resumeWithException(e)
            }
    }

    private fun decodeDownsampledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val w = opts.outWidth
        val h = opts.outHeight
        if (w <= 0 || h <= 0) return null

        var sample = 1
        while (w / sample > maxDim || h / sample > maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        }
    }

    /**
     * Offline regex fallback when no AI API key is configured or device is offline.
     */
    fun extractOfflineFallback(ocrText: String): AiExtractedBill? {
        val lines = ocrText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        val priorityMoney = listOf(
            Regex("(?:实付|实付款|支付金额|付款金额|合计|总计|应付)[:：\\s]*[¥￥]?\\s*([\\d,]+(?:\\.\\d{1,2})?)"),
            Regex("[¥￥]\\s*([\\d,]+(?:\\.\\d{1,2})?)"),
            Regex("^-?([\\d,]+\\.\\d{2})$")
        )
        var amountYuan: String? = null
        for (regex in priorityMoney) {
            val match = regex.find(ocrText)
            if (match != null) {
                val cand = match.groupValues[1]
                val cents = MoneyFormat.parseToCents(cand)
                if (cents != null && cents > 0L) {
                    amountYuan = MoneyFormat.formatPlainDecimal(cents)
                    break
                }
            }
        }
        if (amountYuan == null) return null

        val isTransfer = ocrText.contains("花呗还款") || ocrText.contains("零钱通") || ocrText.contains("余额宝")
        val isIncome = !isTransfer && (ocrText.contains("收款") || ocrText.contains("退款") || ocrText.contains("已入账"))
        val type = when {
            isTransfer -> "TRANSFER"
            isIncome -> "INCOME"
            else -> "EXPENSE"
        }

        val skipWords = setOf("支付成功", "付款成功", "完成", "交易成功", "微信支付", "支付宝", "账单详情", "实付款")
        val merchant = lines.firstOrNull { line ->
            line.length in 2..24 &&
                skipWords.none { line.equals(it, ignoreCase = true) } &&
                !line.matches(Regex("^[¥￥+-]?[\\d,.元]+$")) &&
                !line.contains("202")
        } ?: "截图消费"

        val accountHint = when {
            ocrText.contains("花呗") -> "花呗"
            ocrText.contains("支付宝") -> "支付宝"
            ocrText.contains("微信") || ocrText.contains("零钱") -> "微信零钱"
            else -> ""
        }

        return AiExtractedBill(
            type = type,
            amountYuan = amountYuan,
            merchant = merchant,
            category = "",
            accountHint = accountHint,
            note = "离线OCR截图识账",
            confidence = 0.72f
        )
    }
}
