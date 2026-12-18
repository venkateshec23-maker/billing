package com.example.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.model.Invoice
import com.example.model.ShopSettings
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WhatsAppShareHelper {

    fun buildInvoiceMessage(invoice: Invoice, settings: ShopSettings): String {
        val dateStr = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault())
            .format(Date(invoice.createdAtMillis))
        return buildString {
            appendLine("Namaskara!")
            appendLine()
            appendLine("Thank you for shopping at ${settings.shopNameEn}.")
            appendLine()
            appendLine("Your bill details:")
            appendLine()
            appendLine("Invoice No: ${invoice.invoiceNumber}")
            appendLine("Date: $dateStr")
            if (invoice.items.isNotEmpty()) {
                appendLine()
                invoice.items.take(12).forEachIndexed { index, item ->
                    val qty = BillingCalculator.formatQuantity(item.quantity, item.unit, settings.weightPrecision)
                    val rate = BillingCalculator.formatInr(item.rate)
                    val total = BillingCalculator.formatInr(item.lineTotal)
                    appendLine("${index + 1}. ${item.displayName()} — $qty × $rate = $total")
                }
                if (invoice.items.size > 12) {
                    appendLine("... +${invoice.items.size - 12} more items")
                }
                appendLine()
            }
            appendLine("Total Amount: ${BillingCalculator.formatInr(invoice.grandTotal)}")
            appendLine("Paid: ${BillingCalculator.formatInr(invoice.paidAmount)}")
            appendLine("Balance: ${BillingCalculator.formatInr(invoice.balanceAmount)}")
            appendLine()
            appendLine("Thank you for visiting our shop!")
            appendLine()
            appendLine(settings.shopNameEn)
            appendLine(settings.address)
            append("Contact: ${settings.contacts}")
        }
    }

    fun openWhatsAppChatWithText(context: Context, mobile: String, message: String) {
        val digits = mobile.filter { it.isDigit() }
        val normalized = when {
            digits.length == 10 -> "91$digits"
            digits.startsWith("0") && digits.length == 11 -> "91${digits.drop(1)}"
            else -> digits
        }
        val url = if (normalized.isNotBlank()) {
            "https://wa.me/$normalized?text=${Uri.encode(message)}"
        } else {
            "https://wa.me/?text=${Uri.encode(message)}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun sharePdfFile(context: Context, pdfFile: File, message: String, chooserTitle: String = "Share Invoice PDF") {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }
}
