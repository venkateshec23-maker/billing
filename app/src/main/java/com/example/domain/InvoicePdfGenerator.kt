package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.R
import com.example.model.Customer
import com.example.model.Invoice
import com.example.model.ShopSettings
import com.example.model.UdariEntry
import com.example.model.WarrantyStatus
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object InvoicePdfGenerator {

    private const val PAGE_WIDTH = 595 // A4 width in PostScript points
    private const val PAGE_HEIGHT = 842 // A4 height in PostScript points
    private const val MARGIN = 32f

    // Maroon & Gold A4 invoice branding as specified
    private val maroonColor = Color.rgb(122, 18, 34)  // Deep Royal Maroon
    private val goldColor = Color.rgb(202, 148, 30)   // Rich Temple Gold
    private val softCream = Color.rgb(255, 252, 245)  // Ivory Paper Tint
    private val softGoldBg = Color.rgb(254, 245, 220) // Pale Gold Box
    private val darkInk = Color.rgb(31, 22, 14)
    private val mutedInk = Color.rgb(106, 86, 72)
    private val lineGray = Color.rgb(225, 206, 178)

    fun generateInvoicePdf(
        context: Context,
        invoice: Invoice,
        settings: ShopSettings
    ): File {
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val safeName = invoice.invoiceNumber.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val file = File(dir, "Invoice_$safeName.pdf")

        val doc = PdfDocument()
        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        var page = doc.startPage(pageInfo)
        var canvas = page.canvas

        val logoBmp = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.shop_logo)
        }.getOrNull()

        var y = drawInvoiceHeader(canvas, invoice, settings, logoBmp)
        y = drawTableHeader(canvas, y, invoice.gstInvoice)

        val rowPaint = Paint().apply { color = darkInk; textSize = 9.2f; isAntiAlias = true }
        val subPaint = Paint().apply { color = mutedInk; textSize = 7.6f; isAntiAlias = true }
        val rightPaint = Paint(rowPaint).apply { textAlign = Paint.Align.RIGHT }
        val borderPaint = Paint().apply { color = lineGray; strokeWidth = 0.8f }

        val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

        invoice.items.forEachIndexed { idx, item ->
            val hasWarrantyOrSerial = item.serialNumber.isNotBlank() || item.warrantyMonths > 0
            val rowHeight = if (hasWarrantyOrSerial) 36f else 28f

            if (y > PAGE_HEIGHT - 175f) {
                doc.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
                page = doc.startPage(pageInfo)
                canvas = page.canvas
                y = MARGIN + 10f
                y = drawTableHeader(canvas, y, invoice.gstInvoice)
            }

            if (idx % 2 == 1) {
                val bg = Paint().apply { color = softCream }
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowHeight, bg)
            }

            val textY = y + 12f
            canvas.drawText("${idx + 1}", MARGIN + 6f, textY, rowPaint)

            val displayTitle = item.displayName()
            val itemTitle = if (settings.includeKannadaOnInvoice && item.kannadaName.isNotBlank()) {
                "$displayTitle (${item.kannadaName})"
            } else {
                displayTitle
            }
            canvas.drawText(itemTitle.take(36), MARGIN + 26f, textY, rowPaint)

            val meta = buildString {
                if (item.weightBreakdown.isNotBlank()) {
                    append(item.weightBreakdown)
                    if (item.categoryName.isNotBlank()) append(" • ")
                }
                append(item.categoryName)
                if (item.hsnCode.isNotBlank()) append(" • HSN:${item.hsnCode}")
                if (item.itemDiscountPaise > 0L) append(" • Disc:${BillingCalculator.formatInr(item.itemDiscountPaise)}")
            }
            canvas.drawText(meta.take(66), MARGIN + 26f, textY + 10f, subPaint)

            if (hasWarrantyOrSerial) {
                val wParts = mutableListOf<String>()
                if (item.serialNumber.isNotBlank()) wParts.add("S/N: ${item.serialNumber}")
                if (item.warrantyMonths > 0) {
                    val status = BillingCalculator.computeWarrantyStatus(invoice.createdAtMillis, item.warrantyMonths)
                    val expiry = BillingCalculator.computeWarrantyExpiryMillis(invoice.createdAtMillis, item.warrantyMonths)
                    val statusText = if (status == WarrantyStatus.IN_WARRANTY) "IN WARRANTY" else "EXPIRED"
                    wParts.add("Warranty: ${item.warrantyMonths}m until ${dateFmt.format(Date(expiry))} ($statusText)")
                }
                val warrantyPaint = Paint(subPaint).apply { color = maroonColor }
                canvas.drawText(wParts.joinToString(" • ").take(72), MARGIN + 26f, textY + 19f, warrantyPaint)
            }

            val qtyStr = BillingCalculator.formatQuantity(item.quantity, item.unit, settings.weightPrecision)
            canvas.drawText(qtyStr, MARGIN + 275f, textY, rightPaint)
            canvas.drawText(BillingCalculator.formatInr(item.ratePaise), MARGIN + 350f, textY, rightPaint)

            if (invoice.gstInvoice) {
                val gstAmtPaise = item.cgstAmountPaise + item.sgstAmountPaise + item.igstAmountPaise
                val gstLabel = if (item.gstRate % 1.0 == 0.0) "${item.gstRate.toInt()}%" else "${item.gstRate}%"
                canvas.drawText("$gstLabel (${BillingCalculator.formatInr(gstAmtPaise)})", MARGIN + 445f, textY, rightPaint)
            }
            canvas.drawText(BillingCalculator.formatInr(item.lineTotalPaise), PAGE_WIDTH - MARGIN - 6f, textY, rightPaint)

            y += rowHeight
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, borderPaint)
        }

        if (y > PAGE_HEIGHT - 195f) {
            doc.finishPage(page)
            pageNum++
            pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            page = doc.startPage(pageInfo)
            canvas = page.canvas
            y = MARGIN + 20f
        }

        y += 14f
        drawSummaryAndFooter(canvas, y, invoice, settings)

        doc.finishPage(page)
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
        return file
    }

    private fun drawInvoiceHeader(
        canvas: Canvas,
        invoice: Invoice,
        settings: ShopSettings,
        logoBmp: Bitmap?
    ): Float {
        // Maroon & Gold header ribbon
        val barPaint = Paint().apply { color = maroonColor }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 14f, barPaint)
        val goldLine = Paint().apply { color = goldColor; strokeWidth = 3f }
        canvas.drawLine(0f, 15.5f, PAGE_WIDTH.toFloat(), 15.5f, goldLine)

        var y = 30f
        if (logoBmp != null) {
            val dst = Rect(MARGIN.toInt(), y.toInt(), (MARGIN + 64f).toInt(), (y + 64f).toInt())
            canvas.drawBitmap(logoBmp, null, dst, null)
        }

        val textStartX = if (logoBmp != null) MARGIN + 76f else MARGIN
        val titlePaint = Paint().apply {
            color = maroonColor
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        canvas.drawText(settings.shopNameEn, textStartX, y + 18f, titlePaint)

        var lineY = y + 34f
        if (settings.includeKannadaOnInvoice && settings.shopNameKn.isNotBlank()) {
            val knPaint = TextPaint().apply {
                color = darkInk
                textSize = 12.5f
                isAntiAlias = true
            }
            val layout = StaticLayout.Builder.obtain(
                settings.shopNameKn, 0, settings.shopNameKn.length, knPaint, 300
            ).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            canvas.save()
            canvas.translate(textStartX, lineY - 11f)
            layout.draw(canvas)
            canvas.restore()
            lineY += 18f
        }

        val infoPaint = Paint().apply { color = mutedInk; textSize = 9.5f; isAntiAlias = true }
        canvas.drawText(settings.address, textStartX, lineY, infoPaint)
        lineY += 13f
        canvas.drawText("Ph: ${settings.contacts}", textStartX, lineY, infoPaint)
        if (settings.gstin.isNotBlank()) {
            lineY += 13f
            canvas.drawText("GSTIN: ${settings.gstin}", textStartX, lineY, infoPaint)
        }

        // Badge on right
        val badgePaint = Paint().apply { color = maroonColor }
        val badgeLeft = PAGE_WIDTH - MARGIN - 138f
        canvas.drawRoundRect(badgeLeft, y + 2f, PAGE_WIDTH - MARGIN, y + 28f, 6f, 6f, badgePaint)
        val badgeText = Paint().apply {
            color = Color.WHITE
            textSize = 10.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            isAntiAlias = true
        }
        val billLabel = if (invoice.gstInvoice) "TAX INVOICE (GST)" else "NORMAL SALE BILL"
        canvas.drawText(billLabel, badgeLeft + 69f, y + 19f, badgeText)

        y = maxOf(y + 78f, lineY + 14f)
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, Paint().apply { color = goldColor; strokeWidth = 1.6f })
        y += 12f

        val metaBg = Paint().apply { color = softCream }
        canvas.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 52f, 8f, 8f, metaBg)

        val boldInk = Paint().apply {
            color = darkInk; textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(invoice.createdAtMillis))
        canvas.drawText("Invoice No: ${invoice.invoiceNumber}", MARGIN + 10f, y + 18f, boldInk)
        canvas.drawText("Date: $dateStr", MARGIN + 10f, y + 34f, infoPaint)
        canvas.drawText("Terminal: ${invoice.deviceCode} • By: ${invoice.createdByRole}", MARGIN + 10f, y + 46f, infoPaint)

        val rightColX = PAGE_WIDTH / 2f + 10f
        canvas.drawText("Bill To: ${invoice.customerName}", rightColX, y + 18f, boldInk)
        val mob = if (invoice.customerMobile.isNotBlank()) "Mobile: ${invoice.customerMobile}" else "Walk-in Customer"
        canvas.drawText(mob, rightColX, y + 34f, infoPaint)
        canvas.drawText("Tier: ${invoice.priceTier} • Status: ${invoice.paymentStatus}", rightColX, y + 46f, infoPaint)

        return y + 64f
    }

    private fun drawTableHeader(canvas: Canvas, startY: Float, gstInvoice: Boolean): Float {
        val headerBg = Paint().apply { color = maroonColor }
        canvas.drawRect(MARGIN, startY, PAGE_WIDTH - MARGIN, startY + 24f, headerBg)
        val hPaint = Paint().apply {
            color = Color.WHITE; textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        val hRight = Paint(hPaint).apply { textAlign = Paint.Align.RIGHT }
        val ty = startY + 15.5f
        canvas.drawText("#", MARGIN + 6f, ty, hPaint)
        canvas.drawText("Particulars", MARGIN + 26f, ty, hPaint)
        canvas.drawText("Qty / Wt", MARGIN + 275f, ty, hRight)
        canvas.drawText("Rate", MARGIN + 350f, ty, hRight)
        if (gstInvoice) {
            canvas.drawText("GST", MARGIN + 445f, ty, hRight)
        }
        canvas.drawText("Amount", PAGE_WIDTH - MARGIN - 6f, ty, hRight)
        return startY + 24f
    }

    private fun drawSummaryAndFooter(canvas: Canvas, startY: Float, invoice: Invoice, settings: ShopSettings) {
        val y = startY
        val labelPaint = Paint().apply { color = mutedInk; textSize = 10f; isAntiAlias = true }
        val valPaint = Paint().apply { color = darkInk; textSize = 10f; textAlign = Paint.Align.RIGHT; isAntiAlias = true }
        val boldVal = Paint(valPaint).apply {
            color = maroonColor; textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val leftX = MARGIN
        val sumLabelX = PAGE_WIDTH - MARGIN - 190f
        val sumValX = PAGE_WIDTH - MARGIN - 6f

        val boxPaint = Paint().apply { color = softGoldBg }
        canvas.drawRoundRect(leftX, y, sumLabelX - 18f, y + 95f, 8f, 8f, boxPaint)
        val boxTitle = Paint().apply {
            color = maroonColor; textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        canvas.drawText("PAYMENT SUMMARY", leftX + 10f, y + 18f, boxTitle)
        canvas.drawText("Method: ${invoice.paymentMethod}", leftX + 10f, y + 36f, labelPaint)
        canvas.drawText("Cash Paid: ${BillingCalculator.formatInr(invoice.cashPaidPaise)}", leftX + 10f, y + 51f, labelPaint)
        canvas.drawText("UPI Paid: ${BillingCalculator.formatInr(invoice.upiPaidPaise)}", leftX + 10f, y + 66f, labelPaint)
        canvas.drawText("Balance / Udari: ${BillingCalculator.formatInr(invoice.balanceAmountPaise)}", leftX + 10f, y + 81f, boxTitle)

        canvas.drawText("Subtotal", sumLabelX, y + 14f, labelPaint)
        canvas.drawText(BillingCalculator.formatInr(invoice.subtotalPaise), sumValX, y + 14f, valPaint)
        var ry = y + 30f

        val totalDiscPaise = invoice.itemDiscountsTotalPaise + invoice.billDiscountPaise
        if (totalDiscPaise > 0L) {
            canvas.drawText("Discount", sumLabelX, ry, labelPaint)
            canvas.drawText("-${BillingCalculator.formatInr(totalDiscPaise)}", sumValX, ry, valPaint)
            ry += 16f
        }

        if (invoice.gstInvoice) {
            canvas.drawText("Taxable Value", sumLabelX, ry, labelPaint)
            canvas.drawText(BillingCalculator.formatInr(invoice.taxableValuePaise), sumValX, ry, valPaint)
            ry += 16f
            if (invoice.interstate) {
                canvas.drawText("IGST", sumLabelX, ry, labelPaint)
                canvas.drawText(BillingCalculator.formatInr(invoice.igstTotalPaise), sumValX, ry, valPaint)
                ry += 16f
            } else {
                canvas.drawText("CGST", sumLabelX, ry, labelPaint)
                canvas.drawText(BillingCalculator.formatInr(invoice.cgstTotalPaise), sumValX, ry, valPaint)
                ry += 16f
                canvas.drawText("SGST", sumLabelX, ry, labelPaint)
                canvas.drawText(BillingCalculator.formatInr(invoice.sgstTotalPaise), sumValX, ry, valPaint)
                ry += 16f
            }
        }

        canvas.drawLine(sumLabelX, ry, sumValX, ry, Paint().apply { color = goldColor; strokeWidth = 1.4f })
        ry += 18f
        canvas.drawText("GRAND TOTAL", sumLabelX, ry, boxTitle)
        canvas.drawText(BillingCalculator.formatInr(invoice.grandTotalPaise), sumValX, ry, boldVal)
        ry += 16f
        canvas.drawText("Amount Paid", sumLabelX, ry, labelPaint)
        canvas.drawText(BillingCalculator.formatInr(invoice.paidAmountPaise), sumValX, ry, valPaint)

        val footerY = PAGE_HEIGHT - 44f
        canvas.drawLine(MARGIN, footerY - 12f, PAGE_WIDTH - MARGIN, footerY - 12f, Paint().apply { color = goldColor; strokeWidth = 1.0f })
        val footPaint = Paint().apply {
            color = maroonColor; textSize = 10.5f; textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        canvas.drawText("Thank you for shopping at ${settings.shopNameEn}!", PAGE_WIDTH / 2f, footerY + 4f, footPaint)
        val subFoot = Paint().apply { color = mutedInk; textSize = 8.5f; textAlign = Paint.Align.CENTER; isAntiAlias = true }
        canvas.drawText("Computer generated bill • ${settings.address}", PAGE_WIDTH / 2f, footerY + 18f, subFoot)
    }

    fun generateCustomerStatementPdf(
        context: Context,
        customer: Customer,
        entries: List<UdariEntry>,
        settings: ShopSettings
    ): File {
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val file = File(dir, "Statement_${customer.name.replace(Regex("[^a-zA-Z0-9]"), "_")}.pdf")
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = maroonColor; textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        val bodyPaint = Paint().apply { color = darkInk; textSize = 10f; isAntiAlias = true }
        val mutedPaint = Paint().apply { color = mutedInk; textSize = 9f; isAntiAlias = true }

        var y = 40f
        canvas.drawText("${settings.shopNameEn} — Customer Udari Statement", MARGIN, y, titlePaint)
        y += 18f
        canvas.drawText("${settings.address} • Ph: ${settings.contacts}", MARGIN, y, mutedPaint)
        y += 22f
        canvas.drawText("Customer: ${customer.name} (${customer.mobile.ifBlank { "No mobile" }})", MARGIN, y, bodyPaint)
        y += 16f
        canvas.drawText(
            "Total Purchases: ${BillingCalculator.formatInr(customer.totalPurchasesPaise)} | Paid: ${BillingCalculator.formatInr(customer.totalPaidPaise)} | Outstanding: ${BillingCalculator.formatInr(customer.outstandingUdariPaise)}",
            MARGIN, y, titlePaint.apply { textSize = 11f }
        )
        y += 22f

        val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
        entries.take(30).forEach { e ->
            if (y < PAGE_HEIGHT - 50f) {
                val line = "${sdf.format(Date(e.createdAtMillis))} | ${e.entryType} | ${e.invoiceNumber.ifBlank { "-" }} | ${BillingCalculator.formatInr(e.amountPaise)} | ${e.note}"
                canvas.drawText(line.take(92), MARGIN, y, bodyPaint)
                y += 16f
            }
        }
        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateSalesReportPdf(
        context: Context,
        title: String,
        summaryLines: List<String>,
        settings: ShopSettings
    ): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "SalesReport_${System.currentTimeMillis()}.pdf")
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create())
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = maroonColor; textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); isAntiAlias = true
        }
        val bodyPaint = Paint().apply { color = darkInk; textSize = 10.5f; isAntiAlias = true }
        val mutedPaint = Paint().apply { color = mutedInk; textSize = 9f; isAntiAlias = true }

        var y = 42f
        canvas.drawText("${settings.shopNameEn} — $title", MARGIN, y, titlePaint)
        y += 16f
        canvas.drawText("${settings.address} • Generated: ${SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.getDefault()).format(Date())}", MARGIN, y, mutedPaint)
        y += 24f

        summaryLines.forEach { line ->
            if (y < PAGE_HEIGHT - 40f) {
                canvas.drawText(line.take(92), MARGIN, y, bodyPaint)
                y += 18f
            }
        }

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }
}
