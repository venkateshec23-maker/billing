package com.example.domain

import com.example.model.CartItem
import com.example.model.InvoiceLineItem
import com.example.model.PaymentMethod
import com.example.model.PaymentStatus
import com.example.model.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.round

data class BillCalculationSummary(
    val lineItems: List<InvoiceLineItem>,
    val subtotal: Double,
    val itemDiscountsTotal: Double,
    val billDiscount: Double,
    val taxableValue: Double,
    val cgstTotal: Double,
    val sgstTotal: Double,
    val igstTotal: Double,
    val grandTotal: Double
)

data class PaymentSplitSummary(
    val cashPaid: Double,
    val upiPaid: Double,
    val paidAmount: Double,
    val balanceAmount: Double,
    val paymentMethod: PaymentMethod,
    val paymentStatus: PaymentStatus
)

object BillingCalculator {

    fun gramsToKilograms(grams: Double, precision: Int = 3): Double {
        val raw = grams.coerceAtLeast(0.0) / 1000.0
        return roundToDecimals(raw, precision)
    }

    fun combineKgGrams(kg: Double, grams: Double, precision: Int = 3): Double {
        val total = kg.coerceAtLeast(0.0) + (grams.coerceAtLeast(0.0) / 1000.0)
        return roundToDecimals(total, precision)
    }

    fun netWeightAfterTare(grossKg: Double, tareKg: Double, precision: Int = 3): Double {
        val net = (grossKg.coerceAtLeast(0.0) - tareKg.coerceAtLeast(0.0)).coerceAtLeast(0.0)
        return roundToDecimals(net, precision)
    }

    fun sumWeightsKg(entriesKg: List<Double>, precision: Int = 3): Double {
        return roundToDecimals(entriesKg.sumOf { it.coerceAtLeast(0.0) }, precision)
    }

    fun formatWeightBreakdown(
        entriesKg: List<Double>,
        tareKg: Double,
        precision: Int = 3
    ): String {
        val validEntries = entriesKg.filter { it > 0.0001 }
        val p = precision.coerceIn(1, 3)
        if (validEntries.isEmpty() && tareKg <= 0.0001) return ""
        val parts = mutableListOf<String>()
        if (validEntries.size > 1) {
            parts.add(validEntries.joinToString(" + ") { String.format(Locale.US, "%.${p}f", it) } + " kg")
        } else if (validEntries.size == 1 && tareKg > 0.0001) {
            parts.add("Gross ${String.format(Locale.US, "%.${p}f", validEntries.first())} kg")
        }
        if (tareKg > 0.0001) {
            parts.add("Tare ${String.format(Locale.US, "%.${p}f", tareKg)} kg")
        }
        return parts.joinToString(" • ")
    }

    fun roundToDecimals(value: Double, decimals: Int): Double {
        val clamped = decimals.coerceIn(0, 4)
        val factor = 10.0.pow(clamped)
        return round(value * factor) / factor
    }

    fun applyRounding(amount: Double, mode: RoundingMode): Double {
        val safe = amount.coerceAtLeast(0.0)
        return when (mode) {
            RoundingMode.NEAREST_RUPEE -> round(safe)
            RoundingMode.TWO_DECIMALS -> roundToDecimals(safe, 2)
            RoundingMode.ROUND_UP -> ceil(safe)
        }
    }

    fun calculateLineAndBill(
        cartItems: List<CartItem>,
        billDiscount: Double,
        gstEnabled: Boolean,
        interstate: Boolean,
        taxInclusive: Boolean,
        roundingMode: RoundingMode
    ): BillCalculationSummary {
        var subtotal = 0.0
        var itemDiscountsTotal = 0.0
        var taxableTotal = 0.0
        var cgstTotal = 0.0
        var sgstTotal = 0.0
        var igstTotal = 0.0

        val rawLines = cartItems.map { item ->
            val gross = roundToDecimals(item.quantity.coerceAtLeast(0.0) * item.unitRate.coerceAtLeast(0.0), 2)
            val discount = item.itemDiscount.coerceIn(0.0, gross)
            val netAfterItemDiscount = roundToDecimals(gross - discount, 2)
            subtotal += gross
            itemDiscountsTotal += discount
            Triple(item, netAfterItemDiscount, gross)
        }

        val totalAfterItemDiscounts = rawLines.sumOf { it.second }.coerceAtLeast(0.0)
        val safeBillDiscount = billDiscount.coerceIn(0.0, totalAfterItemDiscounts)

        val computedItems = rawLines.map { (item, netAfterItemDiscount, _) ->
            val billDiscountShare = if (totalAfterItemDiscounts > 0.0 && safeBillDiscount > 0.0) {
                roundToDecimals((netAfterItemDiscount / totalAfterItemDiscounts) * safeBillDiscount, 2)
            } else {
                0.0
            }
            val effectiveLineNet = (netAfterItemDiscount - billDiscountShare).coerceAtLeast(0.0)

            val ratePct = if (gstEnabled) item.product.gstRate.coerceAtLeast(0.0) else 0.0
            val lineTaxable: Double
            val totalTaxForLine: Double

            if (!gstEnabled || ratePct <= 0.0) {
                lineTaxable = roundToDecimals(effectiveLineNet, 2)
                totalTaxForLine = 0.0
            } else if (taxInclusive) {
                lineTaxable = roundToDecimals(effectiveLineNet / (1.0 + ratePct / 100.0), 2)
                totalTaxForLine = roundToDecimals(effectiveLineNet - lineTaxable, 2)
            } else {
                lineTaxable = roundToDecimals(effectiveLineNet, 2)
                totalTaxForLine = roundToDecimals(lineTaxable * (ratePct / 100.0), 2)
            }

            val cgst: Double
            val sgst: Double
            val igst: Double
            if (interstate) {
                cgst = 0.0
                sgst = 0.0
                igst = totalTaxForLine
            } else {
                cgst = roundToDecimals(totalTaxForLine / 2.0, 2)
                sgst = roundToDecimals(totalTaxForLine - cgst, 2)
                igst = 0.0
            }

            val lineTotal = roundToDecimals(lineTaxable + cgst + sgst + igst, 2)
            taxableTotal += lineTaxable
            cgstTotal += cgst
            sgstTotal += sgst
            igstTotal += igst

            val matchedVariant = item.product.findVariant(item.variantId)
            val costSnapshot = if (matchedVariant != null && matchedVariant.purchaseCost > 0.0) {
                matchedVariant.purchaseCost
            } else {
                item.product.purchaseCost
            }
            val breakdown = formatWeightBreakdown(item.weightEntriesKg, item.tareWeightKg)

            InvoiceLineItem(
                productId = item.product.id,
                productName = item.product.name,
                kannadaName = item.product.kannadaName,
                categoryName = item.product.categoryName,
                unit = item.product.unit,
                quantity = item.quantity,
                rate = item.unitRate,
                itemDiscount = item.itemDiscount.coerceAtLeast(0.0),
                hsnCode = item.product.hsnCode,
                gstRate = ratePct,
                taxableValue = lineTaxable,
                cgstAmount = cgst,
                sgstAmount = sgst,
                igstAmount = igst,
                lineTotal = lineTotal,
                purchaseCostSnapshot = costSnapshot,
                variantId = item.variantId,
                variantName = item.variantName,
                weightBreakdown = breakdown,
                tareWeightKg = item.tareWeightKg.coerceAtLeast(0.0)
            )
        }

        val rawGrandTotal = taxableTotal + cgstTotal + sgstTotal + igstTotal
        val finalGrandTotal = applyRounding(rawGrandTotal, roundingMode)

        return BillCalculationSummary(
            lineItems = computedItems,
            subtotal = roundToDecimals(subtotal, 2),
            itemDiscountsTotal = roundToDecimals(itemDiscountsTotal, 2),
            billDiscount = roundToDecimals(safeBillDiscount, 2),
            taxableValue = roundToDecimals(taxableTotal, 2),
            cgstTotal = roundToDecimals(cgstTotal, 2),
            sgstTotal = roundToDecimals(sgstTotal, 2),
            igstTotal = roundToDecimals(igstTotal, 2),
            grandTotal = finalGrandTotal
        )
    }

    fun calculatePayments(
        grandTotal: Double,
        selectedMethod: PaymentMethod,
        cashInput: Double,
        upiInput: Double,
        upiConfirmed: Boolean
    ): PaymentSplitSummary {
        val total = grandTotal.coerceAtLeast(0.0)
        return when (selectedMethod) {
            PaymentMethod.DRAFT -> PaymentSplitSummary(
                cashPaid = 0.0,
                upiPaid = 0.0,
                paidAmount = 0.0,
                balanceAmount = total,
                paymentMethod = PaymentMethod.DRAFT,
                paymentStatus = PaymentStatus.DRAFT
            )
            PaymentMethod.CASH -> {
                val cash = roundToDecimals(total, 2)
                PaymentSplitSummary(
                    cashPaid = cash,
                    upiPaid = 0.0,
                    paidAmount = cash,
                    balanceAmount = 0.0,
                    paymentMethod = PaymentMethod.CASH,
                    paymentStatus = PaymentStatus.PAID
                )
            }
            PaymentMethod.UPI -> {
                val upi = if (upiConfirmed) roundToDecimals(total, 2) else 0.0
                val bal = roundToDecimals((total - upi).coerceAtLeast(0.0), 2)
                PaymentSplitSummary(
                    cashPaid = 0.0,
                    upiPaid = upi,
                    paidAmount = upi,
                    balanceAmount = bal,
                    paymentMethod = PaymentMethod.UPI,
                    paymentStatus = if (bal <= 0.01) PaymentStatus.PAID else PaymentStatus.CREDIT_UDARI
                )
            }
            PaymentMethod.CREDIT_UDARI -> PaymentSplitSummary(
                cashPaid = 0.0,
                upiPaid = 0.0,
                paidAmount = 0.0,
                balanceAmount = roundToDecimals(total, 2),
                paymentMethod = PaymentMethod.CREDIT_UDARI,
                paymentStatus = PaymentStatus.CREDIT_UDARI
            )
            PaymentMethod.SPLIT -> {
                val safeCash = cashInput.coerceIn(0.0, total)
                val remainingAfterCash = (total - safeCash).coerceAtLeast(0.0)
                val safeUpi = if (upiConfirmed) upiInput.coerceIn(0.0, remainingAfterCash) else 0.0
                val paid = roundToDecimals(safeCash + safeUpi, 2)
                val balance = roundToDecimals((total - paid).coerceAtLeast(0.0), 2)
                val status = when {
                    balance <= 0.01 -> PaymentStatus.PAID
                    paid > 0.0 -> PaymentStatus.PARTIALLY_PAID
                    else -> PaymentStatus.CREDIT_UDARI
                }
                PaymentSplitSummary(
                    cashPaid = roundToDecimals(safeCash, 2),
                    upiPaid = roundToDecimals(safeUpi, 2),
                    paidAmount = paid,
                    balanceAmount = balance,
                    paymentMethod = PaymentMethod.SPLIT,
                    paymentStatus = status
                )
            }
        }
    }

    fun formatInr(amount: Double): String {
        val locale = Locale("en", "IN")
        val nf = NumberFormat.getCurrencyInstance(locale)
        val isWhole = kotlin.math.abs(amount - round(amount)) < 0.005
        nf.maximumFractionDigits = if (isWhole) 0 else 2
        nf.minimumFractionDigits = if (isWhole) 0 else 2
        return nf.format(amount)
    }

    fun formatQuantity(qty: Double, unit: String, precision: Int = 3): String {
        val u = unit.trim().lowercase()
        return if (u == "kg" || u == "g" || u == "litre") {
            val formatted = String.format(Locale.US, "%.${precision.coerceIn(1, 3)}f", qty)
            "$formatted $unit"
        } else {
            val isWhole = kotlin.math.abs(qty - round(qty)) < 0.001
            val numStr = if (isWhole) round(qty).toLong().toString() else String.format(Locale.US, "%.2f", qty)
            "$numStr $unit"
        }
    }
}
