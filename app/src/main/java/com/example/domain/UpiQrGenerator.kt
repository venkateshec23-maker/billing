package com.example.domain

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

object UpiQrGenerator {

    fun buildUpiUri(
        upiId: String,
        payeeName: String,
        amount: Double,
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
        if (amount > 0.0) {
            builder.appendQueryParameter("am", String.format(java.util.Locale.US, "%.2f", amount))
        }
        if (transactionNote.isNotBlank()) {
            builder.appendQueryParameter("tn", transactionNote.take(60))
        }
        return builder.build().toString()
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
