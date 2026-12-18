package com.example.domain

import com.example.model.CartItem
import com.example.model.InvoiceLineItem
import com.example.model.PaymentMethod
import com.example.model.PaymentStatus
import com.example.model.RoundingMode
import com.example.model.WarrantyStatus
import java.math.BigDecimal
import java.math.RoundingMode as JavaRoundingMode
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

data class BillCalculationSummary(
    val lineItems: List<InvoiceLineItem>,
    val subtotalPaise: Long,
    val itemDiscountsTotalPaise: Long,
    val billDiscountPaise: Long,
    val taxableValuePaise: Long,
    val cgstTotalPaise: Long,
    val sgstTotalPaise: Long,
    val igstTotalPaise: Long,
    val grandTotalPaise: Long
) {
    val totalTaxPaise: Long get() = cgstTotalPaise + sgstTotalPaise + igstTotalPaise
}

data class PaymentSplitSummary(
    val cashPaidPaise: Long,
    val upiPaidPaise: Long,
    val paidAmountPaise: Long,
    val balanceAmountPaise: Long,
    val paymentMethod: PaymentMethod,
    val paymentStatus: PaymentStatus
)

object BillingCalculator {

    private val HUNDRED = BigDecimal("100")
    private val THOUSAND = BigDecimal("1000")
    private val TWO = BigDecimal("2")

    fun rupeesTextToPaise(input: String): Long {
        val clean = input.trim().replace(",", "")
        if (clean.isBlank()) return 0L
        return runCatching {
            BigDecimal(clean)
                .coerceAtLeast(BigDecimal.ZERO)
                .multiply(HUNDRED)
                .setScale(0, JavaRoundingMode.HALF_UP)
                .longValueExact()
        }.getOrDefault(0L)
    }

    fun paiseToRupeesDecimal(paise: Long): BigDecimal =
        BigDecimal.valueOf(paise).divide(HUNDRED, 2, JavaRoundingMode.HALF_UP)

    fun paiseToInputString(paise: Long): String {
        if (paise <= 0L) return ""
        val rupees = paise / 100L
        val rem = abs(paise % 100L)
        return if (rem == 0L) rupees.toString() else String.format(Locale.US, "%d.%02d", rupees, rem)
    }

    fun gramsToKilograms(grams: Double, precision: Int = 3): Double {
        if (grams <= 0.0) return 0.0
        val scale = precision.coerceIn(1, 3)
        return BigDecimal.valueOf(grams)
            .divide(THOUSAND, scale, JavaRoundingMode.HALF_UP)
            .toDouble()
    }

    fun combineKgGrams(kg: Double, grams: Double, precision: Int = 3): Double {
        val scale = precision.coerceIn(1, 3)
        val kgBd = if (kg > 0.0) BigDecimal.valueOf(kg) else BigDecimal.ZERO
        val gBd = if (grams > 0.0) BigDecimal.valueOf(grams).divide(THOUSAND, 6, JavaRoundingMode.HALF_UP) else BigDecimal.ZERO
        return kgBd.add(gBd).setScale(scale, JavaRoundingMode.HALF_UP).toDouble()
    }

    fun netWeightAfterTare(grossKg: Double, tareKg: Double, precision: Int = 3): Double {
        val scale = precision.coerceIn(1, 3)
        val g = if (grossKg > 0.0) BigDecimal.valueOf(grossKg) else BigDecimal.ZERO
        val t = if (tareKg > 0.0) BigDecimal.valueOf(tareKg) else BigDecimal.ZERO
        return g.subtract(t).max(BigDecimal.ZERO).setScale(scale, JavaRoundingMode.HALF_UP).toDouble()
    }

    fun sumWeightsKg(entriesKg: List<Double>, precision: Int = 3): Double {
        val scale = precision.coerceIn(1, 3)
        var total = BigDecimal.ZERO
        entriesKg.forEach { entry ->
            if (entry > 0.0) total = total.add(BigDecimal.valueOf(entry))
        }
        return total.setScale(scale, JavaRoundingMode.HALF_UP).toDouble()
    }

    fun roundQty(qty: Double, decimals: Int = 3): Double {
        val scale = decimals.coerceIn(0, 4)
        return BigDecimal.valueOf(qty.coerceAtLeast(0.0))
            .setScale(scale, JavaRoundingMode.HALF_UP)
            .toDouble()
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

    /** Exact BigDecimal multiplication returning integer paise. */
    fun lineGrossPaise(quantity: Double, unitRatePaise: Long): Long {
        if (quantity <= 0.0 || unitRatePaise <= 0L) return 0L
        val qtyBd = BigDecimal.valueOf(quantity).setScale(3, JavaRoundingMode.HALF_UP)
        val rateBd = BigDecimal.valueOf(unitRatePaise)
        return qtyBd.multiply(rateBd)
            .setScale(0, JavaRoundingMode.HALF_UP)
            .longValueExact()
    }

    /** Applies rupee/paise rounding directly in integer paise. */
    fun applyRoundingPaise(amountPaise: Long, mode: RoundingMode): Long {
        val safe = amountPaise.coerceAtLeast(0L)
        return when (mode) {
            RoundingMode.TWO_DECIMALS -> safe
            RoundingMode.NEAREST_RUPEE -> {
                val remainder = safe % 100L
                if (remainder >= 50L) safe + (100L - remainder) else safe - remainder
            }
            RoundingMode.ROUND_UP -> {
                val remainder = safe % 100L
                if (remainder > 0L) safe + (100L - remainder) else safe
            }
        }
    }

    fun maxDiscountAllowedPaise(subtotalPaise: Long, maxPercent: Int): Long {
        if (subtotalPaise <= 0L || maxPercent <= 0) return 0L
        val pct = maxPercent.coerceIn(0, 100)
        return BigDecimal.valueOf(subtotalPaise)
            .multiply(BigDecimal.valueOf(pct.toLong()))
            .divide(HUNDRED, 0, JavaRoundingMode.HALF_UP)
            .longValueExact()
    }

    fun isDiscountWithinStaffLimit(
        subtotalPaise: Long,
        totalDiscountPaise: Long,
        maxStaffDiscountPercent: Int
    ): Boolean {
        if (totalDiscountPaise <= 0L) return true
        return totalDiscountPaise <= maxDiscountAllowedPaise(subtotalPaise, maxStaffDiscountPercent)
    }

    fun calculateLineAndBill(
        cartItems: List<CartItem>,
        billDiscountPaise: Long,
        gstEnabled: Boolean,
        interstate: Boolean,
        taxInclusive: Boolean,
        roundingMode: RoundingMode
    ): BillCalculationSummary {
        var subtotalPaise = 0L
        var itemDiscountsTotalPaise = 0L
        var taxableTotalPaise = 0L
        var cgstTotalPaise = 0L
        var sgstTotalPaise = 0L
        var igstTotalPaise = 0L

        val rawLines = cartItems.map { item ->
            val grossPaise = lineGrossPaise(item.quantity, item.unitRatePaise)
            val discountPaise = item.itemDiscountPaise.coerceIn(0L, grossPaise)
            val netAfterItemDiscountPaise = (grossPaise - discountPaise).coerceAtLeast(0L)
            subtotalPaise += grossPaise
            itemDiscountsTotalPaise += discountPaise
            Triple(item, netAfterItemDiscountPaise, grossPaise)
        }

        val totalAfterItemDiscountsPaise = rawLines.sumOf { it.second }.coerceAtLeast(0L)
        val safeBillDiscountPaise = billDiscountPaise.coerceIn(0L, totalAfterItemDiscountsPaise)

        // Distribute bill discount proportionally with remainder going to the last line so sum is exact
        var allocatedDiscountPaise = 0L
        val computedItems = rawLines.mapIndexed { idx, (item, netAfterItemDiscountPaise, _) ->
            val billDiscountSharePaise = when {
                totalAfterItemDiscountsPaise <= 0L || safeBillDiscountPaise <= 0L -> 0L
                idx == rawLines.lastIndex -> (safeBillDiscountPaise - allocatedDiscountPaise).coerceIn(0L, netAfterItemDiscountPaise)
                else -> {
                    BigDecimal.valueOf(netAfterItemDiscountPaise)
                        .multiply(BigDecimal.valueOf(safeBillDiscountPaise))
                        .divide(BigDecimal.valueOf(totalAfterItemDiscountsPaise), 0, JavaRoundingMode.HALF_UP)
                        .longValueExact()
                        .coerceIn(0L, netAfterItemDiscountPaise)
                }
            }
            allocatedDiscountPaise += billDiscountSharePaise

            val effectiveLineNetPaise = (netAfterItemDiscountPaise - billDiscountSharePaise).coerceAtLeast(0L)
            val ratePct = if (gstEnabled) item.product.gstRate.coerceAtLeast(0.0) else 0.0
            val ratePctBd = BigDecimal.valueOf(ratePct)

            val lineTaxablePaise: Long
            val totalTaxPaise: Long

            if (!gstEnabled || ratePct <= 0.0) {
                lineTaxablePaise = effectiveLineNetPaise
                totalTaxPaise = 0L
            } else if (taxInclusive) {
                val divisor = BigDecimal.ONE.add(ratePctBd.divide(HUNDRED, 8, JavaRoundingMode.HALF_UP))
                lineTaxablePaise = BigDecimal.valueOf(effectiveLineNetPaise)
                    .divide(divisor, 0, JavaRoundingMode.HALF_UP)
                    .longValueExact()
                totalTaxPaise = (effectiveLineNetPaise - lineTaxablePaise).coerceAtLeast(0L)
            } else {
                lineTaxablePaise = effectiveLineNetPaise
                totalTaxPaise = BigDecimal.valueOf(lineTaxablePaise)
                    .multiply(ratePctBd)
                    .divide(HUNDRED, 0, JavaRoundingMode.HALF_UP)
                    .longValueExact()
            }

            val cgstPaise: Long
            val sgstPaise: Long
            val igstPaise: Long
            if (interstate) {
                cgstPaise = 0L
                sgstPaise = 0L
                igstPaise = totalTaxPaise
            } else {
                cgstPaise = BigDecimal.valueOf(totalTaxPaise)
                    .divide(TWO, 0, JavaRoundingMode.HALF_UP)
                    .longValueExact()
                sgstPaise = totalTaxPaise - cgstPaise
                igstPaise = 0L
            }

            val lineTotalPaise = lineTaxablePaise + cgstPaise + sgstPaise + igstPaise
            taxableTotalPaise += lineTaxablePaise
            cgstTotalPaise += cgstPaise
            sgstTotalPaise += sgstPaise
            igstTotalPaise += igstPaise

            val matchedVariant = item.product.findVariant(item.variantId)
            val costSnapshotPaise = if (matchedVariant != null && matchedVariant.purchaseCostPaise > 0L) {
                matchedVariant.purchaseCostPaise
            } else {
                item.product.purchaseCostPaise
            }
            val breakdown = formatWeightBreakdown(item.weightEntriesKg, item.tareWeightKg)

            InvoiceLineItem(
                productId = item.product.id,
                productName = item.product.name,
                kannadaName = item.product.kannadaName,
                categoryName = item.product.categoryName,
                unit = item.product.unit,
                quantity = roundQty(item.quantity, 3),
                ratePaise = item.unitRatePaise,
                itemDiscountPaise = item.itemDiscountPaise.coerceAtLeast(0L),
                hsnCode = item.product.hsnCode,
                gstRate = ratePct,
                taxableValuePaise = lineTaxablePaise,
                cgstAmountPaise = cgstPaise,
                sgstAmountPaise = sgstPaise,
                igstAmountPaise = igstPaise,
                lineTotalPaise = lineTotalPaise,
                purchaseCostSnapshotPaise = costSnapshotPaise,
                variantId = item.variantId,
                variantName = item.variantName,
                weightBreakdown = breakdown,
                tareWeightKg = roundQty(item.tareWeightKg, 3),
                serialNumber = item.serialNumber.trim(),
                warrantyMonths = item.product.warrantyMonths.coerceAtLeast(0)
            )
        }

        val rawGrandTotalPaise = taxableTotalPaise + cgstTotalPaise + sgstTotalPaise + igstTotalPaise
        val finalGrandTotalPaise = applyRoundingPaise(rawGrandTotalPaise, roundingMode)

        return BillCalculationSummary(
            lineItems = computedItems,
            subtotalPaise = subtotalPaise,
            itemDiscountsTotalPaise = itemDiscountsTotalPaise,
            billDiscountPaise = safeBillDiscountPaise,
            taxableValuePaise = taxableTotalPaise,
            cgstTotalPaise = cgstTotalPaise,
            sgstTotalPaise = sgstTotalPaise,
            igstTotalPaise = igstTotalPaise,
            grandTotalPaise = finalGrandTotalPaise
        )
    }

    fun calculatePayments(
        grandTotalPaise: Long,
        selectedMethod: PaymentMethod,
        cashInputPaise: Long,
        upiInputPaise: Long,
        upiConfirmed: Boolean
    ): PaymentSplitSummary {
        val total = grandTotalPaise.coerceAtLeast(0L)
        return when (selectedMethod) {
            PaymentMethod.DRAFT -> PaymentSplitSummary(
                cashPaidPaise = 0L,
                upiPaidPaise = 0L,
                paidAmountPaise = 0L,
                balanceAmountPaise = total,
                paymentMethod = PaymentMethod.DRAFT,
                paymentStatus = PaymentStatus.DRAFT
            )
            PaymentMethod.CASH -> PaymentSplitSummary(
                cashPaidPaise = total,
                upiPaidPaise = 0L,
                paidAmountPaise = total,
                balanceAmountPaise = 0L,
                paymentMethod = PaymentMethod.CASH,
                paymentStatus = PaymentStatus.PAID
            )
            PaymentMethod.UPI -> {
                val upi = if (upiConfirmed) total else 0L
                val bal = (total - upi).coerceAtLeast(0L)
                PaymentSplitSummary(
                    cashPaidPaise = 0L,
                    upiPaidPaise = upi,
                    paidAmountPaise = upi,
                    balanceAmountPaise = bal,
                    paymentMethod = PaymentMethod.UPI,
                    paymentStatus = if (bal == 0L) PaymentStatus.PAID else PaymentStatus.CREDIT_UDARI
                )
            }
            PaymentMethod.CREDIT_UDARI -> PaymentSplitSummary(
                cashPaidPaise = 0L,
                upiPaidPaise = 0L,
                paidAmountPaise = 0L,
                balanceAmountPaise = total,
                paymentMethod = PaymentMethod.CREDIT_UDARI,
                paymentStatus = PaymentStatus.CREDIT_UDARI
            )
            PaymentMethod.SPLIT -> {
                val safeCash = cashInputPaise.coerceIn(0L, total)
                val remainingAfterCash = (total - safeCash).coerceAtLeast(0L)
                val safeUpi = if (upiConfirmed) upiInputPaise.coerceIn(0L, remainingAfterCash) else 0L
                val paid = safeCash + safeUpi
                val balance = (total - paid).coerceAtLeast(0L)
                val status = when {
                    balance == 0L -> PaymentStatus.PAID
                    paid > 0L -> PaymentStatus.PARTIALLY_PAID
                    else -> PaymentStatus.CREDIT_UDARI
                }
                PaymentSplitSummary(
                    cashPaidPaise = safeCash,
                    upiPaidPaise = safeUpi,
                    paidAmountPaise = paid,
                    balanceAmountPaise = balance,
                    paymentMethod = PaymentMethod.SPLIT,
                    paymentStatus = status
                )
            }
        }
    }

    fun formatInr(paise: Long): String {
        val locale = Locale("en", "IN")
        val nf = NumberFormat.getCurrencyInstance(locale)
        val isWhole = paise % 100L == 0L
        nf.maximumFractionDigits = if (isWhole) 0 else 2
        nf.minimumFractionDigits = if (isWhole) 0 else 2
        return nf.format(paiseToRupeesDecimal(paise))
    }

    fun formatQuantity(qty: Double, unit: String, precision: Int = 3): String {
        val u = unit.trim().lowercase()
        return if (u == "kg" || u == "g" || u == "litre") {
            val formatted = String.format(Locale.US, "%.${precision.coerceIn(1, 3)}f", qty)
            "$formatted $unit"
        } else {
            val isWhole = abs(qty - round(qty)) < 0.001
            val numStr = if (isWhole) round(qty).toLong().toString() else String.format(Locale.US, "%.2f", qty)
            "$numStr $unit"
        }
    }

    fun computeWarrantyExpiryMillis(invoiceCreatedAtMillis: Long, warrantyMonths: Int): Long {
        if (invoiceCreatedAtMillis <= 0L || warrantyMonths <= 0) return 0L
        val cal = Calendar.getInstance().apply {
            timeInMillis = invoiceCreatedAtMillis
            add(Calendar.MONTH, warrantyMonths)
        }
        return cal.timeInMillis
    }

    fun computeWarrantyStatus(
        invoiceCreatedAtMillis: Long,
        warrantyMonths: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): WarrantyStatus {
        if (invoiceCreatedAtMillis <= 0L || warrantyMonths <= 0) return WarrantyStatus.NONE
        val expiry = computeWarrantyExpiryMillis(invoiceCreatedAtMillis, warrantyMonths)
        return if (nowMillis <= expiry) WarrantyStatus.IN_WARRANTY else WarrantyStatus.EXPIRED
    }
}
