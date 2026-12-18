package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.*
import com.example.domain.BillingCalculator
import com.example.domain.PinSecurity
import com.example.domain.UpiQrGenerator
import com.example.model.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BillingAndShopTests {

    private lateinit var db: AppDatabase
    private lateinit var dao: ShopDao
    private val shopId = ShopSettings.DEFAULT_SHOP_ID

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.shopDao()
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun sampleProduct(
        id: String,
        name: String,
        unit: String,
        retailRatePaise: Long,
        gstRate: Double = 0.0,
        warrantyMonths: Int = 0,
        stock: Double = 100.0
    ) = Product(
        id = id,
        shopId = shopId,
        name = name,
        categoryId = "cat_0_steel",
        categoryName = "STEEL",
        unit = unit,
        retailRatePaise = retailRatePaise,
        gstRate = gstRate,
        warrantyMonths = warrantyMonths,
        trackStock = true,
        currentStock = stock,
        purchasedStock = stock,
        soldStock = 0.0,
        lowStockThreshold = 5.0
    )

    // 1. 2.500 kg x 250 = 625.00 exact (62500 paise)
    @Test
    fun exactWeightBilling_2_5kg_x_250_equals_625_00() {
        val steel = sampleProduct("p1", "Steel Vessel", "kg", 25_000L) // Rs 250.00
        val res = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(steel, 2.500, 25_000L)),
            billDiscountPaise = 0L,
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.TWO_DECIMALS
        )
        assertEquals(62_500L, res.subtotalPaise)
        assertEquals(62_500L, res.grandTotalPaise)
        assertEquals(62_500L, res.lineItems.single().lineTotalPaise)
    }

    // 2. 750 g x 1200 = 900.00 exact (90000 paise)
    @Test
    fun exactGramsBilling_750g_x_1200_equals_900_00() {
        val kg = BillingCalculator.gramsToKilograms(750.0, 3)
        assertEquals(0.750, kg, 0.0)
        val brass = sampleProduct("p2", "Brass Pooja Item", "kg", 120_000L) // Rs 1200.00
        val res = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(brass, kg, 120_000L)),
            billDiscountPaise = 0L,
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.TWO_DECIMALS
        )
        assertEquals(90_000L, res.subtotalPaise)
        assertEquals(90_000L, res.grandTotalPaise)
    }

    // 3. 2 pcs x 2250 = 4500.00 exact (450000 paise)
    @Test
    fun exactPieceBilling_2pcs_x_2250_equals_4500_00() {
        val cooker = sampleProduct("p3", "Pressure Cooker", "pcs", 225_000L, warrantyMonths = 60)
        val res = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(cooker, 2.0, 225_000L, serialNumber = "SN-COOK-99")),
            billDiscountPaise = 0L,
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.TWO_DECIMALS
        )
        assertEquals(450_000L, res.subtotalPaise)
        assertEquals(450_000L, res.grandTotalPaise)
        assertEquals("SN-COOK-99", res.lineItems.single().serialNumber)
        assertEquals(60, res.lineItems.single().warrantyMonths)
    }

    // 4. Mixed bill (kg + g + pcs)
    @Test
    fun mixedBill_weightAndPieces_exactSum() {
        val steel = sampleProduct("p1", "Steel", "kg", 25_000L)
        val brass = sampleProduct("p2", "Brass", "kg", 120_000L)
        val cooker = sampleProduct("p3", "Cooker", "pcs", 225_000L)
        val res = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(
                CartItem(steel, 2.500, 25_000L), // 625.00
                CartItem(brass, 0.750, 120_000L), // 900.00
                CartItem(cooker, 2.0, 225_000L) // 4500.00
            ),
            billDiscountPaise = 0L,
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.TWO_DECIMALS
        )
        assertEquals(602_500L, res.subtotalPaise) // 6025.00
        assertEquals(602_500L, res.grandTotalPaise)
    }

    // 5. Split payment: 500 cash + 1000 UPI + 1500 Udari = 3000 bill
    @Test
    fun splitPayment_500Cash_1000Upi_1500Udari_confirmedAndUnconfirmedGate() {
        val confirmed = BillingCalculator.calculatePayments(
            grandTotalPaise = 300_000L,
            selectedMethod = PaymentMethod.SPLIT,
            cashInputPaise = 50_000L,
            upiInputPaise = 100_000L,
            upiConfirmed = true
        )
        assertEquals(50_000L, confirmed.cashPaidPaise)
        assertEquals(100_000L, confirmed.upiPaidPaise)
        assertEquals(150_000L, confirmed.paidAmountPaise)
        assertEquals(150_000L, confirmed.balanceAmountPaise)
        assertEquals(PaymentStatus.PARTIALLY_PAID, confirmed.paymentStatus)

        // When UPI is NOT confirmed, UPI must NOT be counted as paid
        val unconfirmed = BillingCalculator.calculatePayments(
            grandTotalPaise = 300_000L,
            selectedMethod = PaymentMethod.SPLIT,
            cashInputPaise = 50_000L,
            upiInputPaise = 100_000L,
            upiConfirmed = false
        )
        assertEquals(50_000L, unconfirmed.cashPaidPaise)
        assertEquals(0L, unconfirmed.upiPaidPaise)
        assertEquals(50_000L, unconfirmed.paidAmountPaise)
        assertEquals(250_000L, unconfirmed.balanceAmountPaise)
    }

    // 6. GST inclusive & exclusive (intra-state CGST+SGST & inter-state IGST)
    @Test
    fun gstExclusiveAndInclusive_exactPaise() {
        val item = sampleProduct("p_gst", "Copper Pot", "pcs", 100_000L, gstRate = 18.0) // Rs 1000

        // Exclusive intra-state: taxable=1000, CGST=90, SGST=90, total=1180
        val exclIntra = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(item, 1.0, 100_000L)),
            billDiscountPaise = 0L,
            gstEnabled = true,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.TWO_DECIMALS
        )
        assertEquals(100_000L, exclIntra.taxableValuePaise)
        assertEquals(9_000L, exclIntra.cgstTotalPaise)
        assertEquals(9_000L, exclIntra.sgstTotalPaise)
        assertEquals(0L, exclIntra.igstTotalPaise)
        assertEquals(118_000L, exclIntra.grandTotalPaise)

        // Inclusive inter-state: 1180 includes 18% GST -> taxable=1000, IGST=180, total=1180
        val inclInter = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(item, 1.0, 118_000L)),
            billDiscountPaise = 0L,
            gstEnabled = true,
            interstate = true,
            taxInclusive = true,
            roundingMode = RoundingMode.TWO_DECIMALS
        )
        assertEquals(100_000L, inclInter.taxableValuePaise)
        assertEquals(0L, inclInter.cgstTotalPaise)
        assertEquals(0L, inclInter.sgstTotalPaise)
        assertEquals(18_000L, inclInter.igstTotalPaise)
        assertEquals(118_000L, inclInter.grandTotalPaise)
    }

    // 7. Discount & rounding (nearest rupee + round up + exact paise)
    @Test
    fun discountAllocationAndRounding_exactPaise() {
        val p1 = sampleProduct("p1", "Item A", "pcs", 10_000L) // Rs 100
        val p2 = sampleProduct("p2", "Item B", "pcs", 10_000L) // Rs 100
        val res = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(
                CartItem(p1, 1.0, 10_000L, itemDiscountPaise = 500L), // 95.00
                CartItem(p2, 1.0, 10_000L, itemDiscountPaise = 0L)    // 100.00
            ),
            billDiscountPaise = 1_055L, // Rs 10.55 bill discount -> net 184.45
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.NEAREST_RUPEE
        )
        assertEquals(20_000L, res.subtotalPaise)
        assertEquals(500L, res.itemDiscountsTotalPaise)
        assertEquals(1_055L, res.billDiscountPaise)
        assertEquals(18_445L, res.taxableValuePaise)
        assertEquals(18_400L, res.grandTotalPaise) // 184.45 rounds to 184.00
        assertEquals(18_500L, BillingCalculator.applyRoundingPaise(18_445L, RoundingMode.ROUND_UP))
        assertEquals(18_500L, BillingCalculator.applyRoundingPaise(18_450L, RoundingMode.NEAREST_RUPEE))

        // Staff discount cap check (10% of Rs 1000 = Rs 100 max)
        assertTrue(BillingCalculator.isDiscountWithinStaffLimit(100_000L, 10_000L, 10))
        assertFalse(BillingCalculator.isDiscountWithinStaffLimit(100_000L, 10_001L, 10))
    }

    // 8. Partial repayment creates a separate payment record (never overwrites original)
    @Test
    fun partialRepayment_createsSeparatePaymentRecord() = runTest {
        val prod = sampleProduct("p1", "Steel Drum", "kg", 25_000L, stock = 10.0)
        dao.upsertProduct(prod.toEntity())
        val cust = Customer(
            id = "c1", shopId = shopId, name = "Ramesh", mobile = "9876543210",
            totalPurchasesPaise = 0L, totalPaidPaise = 0L, outstandingUdariPaise = 0L
        )
        dao.upsertCustomer(cust.toEntity())

        val inv = Invoice(
            id = "inv1", shopId = shopId, invoiceNumber = "SSSG-D1-20261218-001",
            idempotencyKey = "k1", customerId = "c1", customerName = "Ramesh",
            grandTotalPaise = 300_000L, cashPaidPaise = 50_000L, upiPaidPaise = 100_000L,
            paidAmountPaise = 150_000L, balanceAmountPaise = 150_000L,
            paymentMethod = PaymentMethod.SPLIT.name, paymentStatus = PaymentStatus.PARTIALLY_PAID.name,
            upiConfirmed = true,
            items = listOf(InvoiceLineItem(productId = "p1", productName = "Steel Drum", quantity = 2.0, ratePaise = 150_000L, lineTotalPaise = 300_000L)),
            createdAtMillis = 1000L
        )
        dao.saveFinalizedBillAtomic(
            invoice = inv.toEntity(),
            updatedProducts = listOf(prod.copy(currentStock = 8.0, soldStock = 2.0).toEntity()),
            updatedCustomer = cust.copy(totalPurchasesPaise = 300_000L, totalPaidPaise = 150_000L, outstandingUdariPaise = 150_000L).toEntity(),
            payments = listOf(
                PaymentRecord("pay1", shopId, "inv1", inv.invoiceNumber, "c1", "Ramesh", "CASH", 50_000L, false, "OWNER", "Cash", false, 1000L).toEntity(),
                PaymentRecord("pay2", shopId, "inv1", inv.invoiceNumber, "c1", "Ramesh", "UPI", 100_000L, true, "OWNER", "UPI", false, 1000L).toEntity()
            ),
            udariEntry = UdariEntry("u1", shopId, "c1", "Ramesh", "inv1", inv.invoiceNumber, UdariEntryType.CREDIT_DEBIT.name, 150_000L, "SPLIT", "Due", "OWNER", 1000L).toEntity()
        )

        // Later partial repayment of Rs 600 (60000 paise)
        val afterPayInv = inv.copy(paidAmountPaise = 210_000L, balanceAmountPaise = 90_000L, paymentStatus = PaymentStatus.PARTIALLY_PAID.name)
        dao.recordRepaymentAtomic(
            updatedInvoice = afterPayInv.toEntity(),
            updatedCustomer = cust.copy(totalPurchasesPaise = 300_000L, totalPaidPaise = 210_000L, outstandingUdariPaise = 90_000L).toEntity(),
            payment = PaymentRecord("pay3", shopId, "inv1", inv.invoiceNumber, "c1", "Ramesh", "CASH", 60_000L, false, "STAFF", "Partial repay", false, 2000L).toEntity(),
            udariEntry = UdariEntry("u2", shopId, "c1", "Ramesh", "inv1", inv.invoiceNumber, UdariEntryType.REPAYMENT.name, 60_000L, "CASH", "Partial repay", "STAFF", 2000L).toEntity()
        )

        val payments = dao.getPaymentsForInvoice("inv1")
        assertEquals(3, payments.size) // Original 2 preserved + 1 new repayment row
        assertEquals(210_000L, payments.sumOf { it.amountPaise })
        assertEquals(90_000L, dao.getCustomerById("c1")!!.outstandingUdariPaise)
    }

    // 9. Bill cancellation creates reversal payment rows, never deletes original payments, restores stock & logs audit
    @Test
    fun billCancellation_createsReversals_preservesOriginalPayments() = runTest {
        val prod = sampleProduct("p1", "Steel Drum", "kg", 25_000L, stock = 8.0).copy(soldStock = 2.0)
        dao.upsertProduct(prod.toEntity())
        val cust = Customer("c1", shopId, "Suresh", "9999999999", "", "RETAIL", 300_000L, 150_000L, 150_000L, 1000L)
        dao.upsertCustomer(cust.toEntity())
        val inv = Invoice(
            id = "inv_c", shopId = shopId, invoiceNumber = "SSSG-D1-20261218-002",
            idempotencyKey = "k_c", customerId = "c1", customerName = "Suresh",
            grandTotalPaise = 300_000L, cashPaidPaise = 50_000L, upiPaidPaise = 100_000L,
            paidAmountPaise = 150_000L, balanceAmountPaise = 150_000L,
            paymentMethod = PaymentMethod.SPLIT.name, paymentStatus = PaymentStatus.PARTIALLY_PAID.name,
            upiConfirmed = true, createdAtMillis = 1000L
        )
        dao.saveFinalizedBillAtomic(
            invoice = inv.toEntity(),
            updatedProducts = emptyList(),
            updatedCustomer = null,
            payments = listOf(
                PaymentRecord("p_cash", shopId, "inv_c", inv.invoiceNumber, "c1", "Suresh", "CASH", 50_000L, false, "OWNER", "Cash", false, 1000L).toEntity(),
                PaymentRecord("p_upi", shopId, "inv_c", inv.invoiceNumber, "c1", "Suresh", "UPI", 100_000L, true, "OWNER", "UPI", false, 1000L).toEntity()
            ),
            udariEntry = null
        )

        dao.cancelInvoiceAtomic(
            cancelledInvoice = inv.copy(paymentStatus = PaymentStatus.CANCELLED.name, cancelReason = "Damaged", balanceAmountPaise = 0L).toEntity(),
            restoredProducts = listOf(prod.copy(currentStock = 10.0, soldStock = 0.0).toEntity()),
            updatedCustomer = cust.copy(totalPurchasesPaise = 0L, totalPaidPaise = 0L, outstandingUdariPaise = 0L).toEntity(),
            reversalPayments = listOf(
                PaymentRecord("r_cash", shopId, "inv_c", inv.invoiceNumber, "c1", "Suresh", "CASH", -50_000L, false, "OWNER", "Reversal", true, 3000L).toEntity(),
                PaymentRecord("r_upi", shopId, "inv_c", inv.invoiceNumber, "c1", "Suresh", "UPI", -100_000L, true, "OWNER", "Reversal", true, 3000L).toEntity()
            ),
            reversalUdariEntry = UdariEntry("ur", shopId, "c1", "Suresh", "inv_c", inv.invoiceNumber, UdariEntryType.REVERSAL.name, 150_000L, "SPLIT", "Reversed", "OWNER", 3000L).toEntity(),
            auditLog = AuditLogEntry("a1", shopId, "INVOICE_CANCELLED", "Cancelled inv_c", "OWNER", 3000L).toEntity()
        )

        val allPayments = dao.getPaymentsForInvoice("inv_c")
        assertEquals(4, allPayments.size) // 2 original + 2 negative reversals
        assertEquals(0L, allPayments.sumOf { it.amountPaise }) // Net zero!
        assertEquals(2, allPayments.count { it.isReversal })
        assertEquals(10.0, dao.getProductById("p1")!!.currentStock, 0.001)
        assertEquals(PaymentStatus.CANCELLED.name, dao.getInvoiceById("inv_c")!!.paymentStatus)
        assertEquals(1, dao.getAuditLogsSync(shopId).size)
    }

    // 10. PinSecurity PBKDF2 hash & blank-hash rejection
    @Test
    fun pinSecurity_rejectsBlankHash_andVerifiesValidPbkdf2() {
        assertFalse(PinSecurity.verifyPin("1234", "", ""))
        assertFalse(PinSecurity.verifyPin("", "abc", "def"))
        assertFalse(PinSecurity.verifyPin("1234", "salt123", ""))

        val salt = PinSecurity.generateSalt()
        val hash = PinSecurity.hashPin("4321", salt)
        assertTrue(hash.length == 64)
        assertTrue(PinSecurity.verifyPin("4321", salt, hash))
        assertFalse(PinSecurity.verifyPin("9999", salt, hash))
    }

    // 11. Warranty status IN_WARRANTY vs EXPIRED
    @Test
    fun warrantyStatus_inWarrantyAndExpired() {
        val now = System.currentTimeMillis()
        val twoMonthsAgo = Calendar.getInstance().apply { timeInMillis = now; add(Calendar.MONTH, -2) }.timeInMillis
        val fourteenMonthsAgo = Calendar.getInstance().apply { timeInMillis = now; add(Calendar.MONTH, -14) }.timeInMillis

        assertEquals(WarrantyStatus.IN_WARRANTY, BillingCalculator.computeWarrantyStatus(twoMonthsAgo, 12, now))
        assertEquals(WarrantyStatus.EXPIRED, BillingCalculator.computeWarrantyStatus(fourteenMonthsAgo, 12, now))
        assertEquals(WarrantyStatus.NONE, BillingCalculator.computeWarrantyStatus(twoMonthsAgo, 0, now))
    }

    // 12. Fixed-amount UPI QR URI formatting from paise
    @Test
    fun upiUri_formatsPaiseAmountAccurately() {
        val uri = UpiQrGenerator.buildUpiUri("shreesai@okaxis", "Shree Sai", 62_550L, "Bill 1")
        assertTrue(uri.contains("am=625.50"))
        assertTrue(uri.contains("pa=shreesai%40okaxis") || uri.contains("pa=shreesai@okaxis"))
    }

    // 13. Version-2 JSON backup payload round-trip serialization
    @Test
    fun backupPayload_v2_roundTripSerialization() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val payload = ShopBackupPayload(
            version = 2,
            exportedAtMillis = 123456L,
            shopId = shopId,
            settings = BackupSettings(
                shopNameEn = "Shree Sai Steels and Gifts",
                shopNameKn = "ಶ್ರೀ ಸಾಯಿ ಸ್ಟೀಲ್ಸ್",
                address = "Sirsi",
                contacts = "9980018763",
                gstin = "29BHRPG6281N1ZF",
                defaultGstEnabled = false,
                includeKannadaOnInvoice = true,
                weightPrecision = 3,
                roundingMode = RoundingMode.NEAREST_RUPEE.name
            ),
            categories = listOf(BackupCategory("c1", "STEEL", 0)),
            subcategories = emptyList(),
            products = listOf(BackupProduct("p1", "Cooker", "", "c1", "STEEL", "", "", "pcs", 225_000L, warrantyMonths = 60)),
            customers = emptyList(),
            invoices = emptyList(),
            payments = emptyList(),
            udariLedger = emptyList(),
            stockAdjustments = emptyList(),
            auditLogs = listOf(BackupAuditLog("a1", "RATE_CHANGED", "Updated rate", "OWNER", 123456L))
        )
        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<ShopBackupPayload>(encoded)
        assertEquals(2, decoded.version)
        assertEquals(225_000L, decoded.products.single().retailRatePaise)
        assertEquals(60, decoded.products.single().warrantyMonths)
        assertEquals(1, decoded.auditLogs.size)
    }
}
