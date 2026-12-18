package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import java.net.URLDecoder
import java.util.Locale

data class UpiParsedInfo(
    val upiId: String,
    val payeeName: String = ""
)

object UpiQrGenerator {

    fun buildUpiUri(
        upiId: String,
        payeeName: String,
        amountPaise: Long,
        transactionNote: String
    ): String {
        val cleanId = upiId.trim()
        if (cleanId.isBlank() || !cleanId.contains("@")) return ""
        val builder = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", cleanId)
            .appendQueryParameter("pn", payeeName.ifBlank { "Shree Sai Steels and Gifts" })
            .appendQueryParameter("cu", "INR")
        if (amountPaise > 0L) {
            val formattedAmount = BillingCalculator.paiseToRupeesDecimal(amountPaise).toPlainString()
            builder.appendQueryParameter("am", formattedAmount)
        }
        if (transactionNote.isNotBlank()) {
            builder.appendQueryParameter("tn", transactionNote.take(60))
        }
        return builder.build().toString()
    }

    fun extractUpiFromUriText(raw: String): UpiParsedInfo? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        if (!trimmed.contains("pa=", ignoreCase = true) && trimmed.contains("@") && !trimmed.contains("://")) {
            val simpleVpa = trimmed.substringBefore(" ").trim()
            if (simpleVpa.contains("@") && !simpleVpa.contains("/")) {
                return UpiParsedInfo(upiId = simpleVpa, payeeName = "")
            }
        }
        val queryStart = trimmed.indexOf('?')
        val query = if (queryStart >= 0 && queryStart + 1 < trimmed.length) {
            trimmed.substring(queryStart + 1)
        } else {
            trimmed
        }
        val params = mutableMapOf<String, String>()
        query.split('&').forEach { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val key = pair.substring(0, eqIdx).lowercase(Locale.US).trim()
                val rawVal = pair.substring(eqIdx + 1)
                val decoded = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal).trim()
                params[key] = decoded
            }
        }
        val pa = params["pa"]?.trim().orEmpty()
        if (pa.isBlank() || !pa.contains("@")) return null
        val pn = params["pn"]?.trim().orEmpty()
        return UpiParsedInfo(upiId = pa, payeeName = pn)
    }

    fun decodeUpiFromImageUri(context: Context, uri: Uri): UpiParsedInfo? {
        return runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
            var sampleSize = 1
            while (options.outWidth / sampleSize > 1200 || options.outHeight / sampleSize > 1200) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            try {
                val w = bitmap.width
                val h = bitmap.height
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                val source = RGBLuminanceSource(w, h, pixels)
                val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
                val hints = mapOf(DecodeHintType.TRY_HARDER to true)
                val result = MultiFormatReader().decode(binaryBitmap, hints)
                extractUpiFromUriText(result.text.orEmpty())
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bmp
        }.getOrNull()
    }
}
