package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.*
import com.example.domain.BillingCalculator
import com.example.domain.InvoicePdfGenerator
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BillingAndShopTests {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var dao: ShopDao

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.shopDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `weight based billing 2_500 kg at 250 equals 625`() {
        val vessel = Product(id = "p1", name = "Steel Vessel", unit = "kg", retailRate = 250.0)
        val summary = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(vessel, 2.500, 250.0)),
            billDiscount = 0.0,
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.NEAREST_RUPEE
        )
        assertEquals(625.0, summary.grandTotal, 0.001)
    }

    @Test
    fun `gram to kg conversion 750g at 1200 per kg equals 900`() {
        val qtyKg = BillingCalculator.gramsToKilograms(750.0, precision = 3)
        assertEquals(0.750, qtyKg, 0.0001)
        val brassLamp = Product(id = "p2", name = "Brass Lamp", unit = "kg", retailRate = 1200.0)
        val summary = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(brassLamp, qtyKg, 1200.0)),
            billDiscount = 0.0,
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.NEAREST_RUPEE
        )
        assertEquals(900.0, summary.grandTotal, 0.001)
    }

    @Test
    fun `piece based billing 2 pcs induction stove at 2250 equals 4500`() {
        val stove = Product(id = "p3", name = "Induction Stove", unit = "pcs", retailRate = 2250.0)
        val summary = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(stove, 2.0, 2250.0)),
            billDiscount = 0.0,
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.NEAREST_RUPEE
        )
        assertEquals(4500.0, summary.grandTotal, 0.001)
    }

    @Test
    fun `mixed weight and piece bill with discounts and rounding`() {
        val steelPlate = Product(id = "p1", name = "Steel Plate", unit = "kg", retailRate = 320.0)
        val mixer = Product(id = "p2", name = "Mixer Grinder", unit = "pcs", retailRate = 1678.0)
        val summary = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(
                CartItem(steelPlate, 1.250, 320.0, itemDiscount = 20.0), // 400 - 20 = 380
                CartItem(mixer, 1.0, 1678.0, itemDiscount = 0.0) // 1678
            ),
            billDiscount = 58.0,
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.NEAREST_RUPEE
        )
        assertEquals(2078.0, summary.subtotal, 0.01)
        assertEquals(20.0, summary.itemDiscountsTotal, 0.01)
        assertEquals(58.0, summary.billDiscount, 0.01)
        assertEquals(2000.0, summary.grandTotal, 0.01)
    }

    @Test
    fun `price tier rate selection falls back cleanly`() {
        val p = Product(
            id = "p1",
            name = "Copper Bottle",
            retailRate = 800.0,
            wholesaleRate = 680.0,
            regularRate = 750.0,
            specialRate = 0.0
        )
        assertEquals(800.0, p.rateForTier(PriceTier.RETAIL), 0.001)
        assertEquals(680.0, p.rateForTier(PriceTier.WHOLESALE), 0.001)
        assertEquals(750.0, p.rateForTier(PriceTier.REGULAR), 0.001)
        assertEquals(800.0, p.rateForTier(PriceTier.SPECIAL), 0.001)
    }

    @Test
    fun `payment split cash plus upi plus udari and manual upi confirmation gate`() {
        val unconfirmedUpi = BillingCalculator.calculatePayments(
            grandTotal = 1000.0,
            selectedMethod = PaymentMethod.UPI,
            cashInput = 0.0,
            upiInput = 1000.0,
            upiConfirmed = false
        )
        assertEquals(0.0, unconfirmedUpi.paidAmount, 0.01)
        assertEquals(1000.0, unconfirmedUpi.balanceAmount, 0.01)

        val splitConfirmed = BillingCalculator.calculatePayments(
            grandTotal = 1500.0,
            selectedMethod = PaymentMethod.SPLIT,
            cashInput = 500.0,
            upiInput = 400.0,
            upiConfirmed = true
        )
        assertEquals(500.0, splitConfirmed.cashPaid, 0.01)
        assertEquals(400.0, splitConfirmed.upiPaid, 0.01)
        assertEquals(900.0, splitConfirmed.paidAmount, 0.01)
        assertEquals(600.0, splitConfirmed.balanceAmount, 0.01)
        assertEquals(PaymentStatus.PARTIALLY_PAID, splitConfirmed.paymentStatus)
    }

    @Test
    fun `gst exclusive intra state and interstate calculations`() {
        val item = Product(id = "p1", name = "Mixer", unit = "pcs", retailRate = 1000.0, gstRate = 18.0)
        val intra = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(item, 1.0, 1000.0)),
            billDiscount = 0.0,
            gstEnabled = true,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.TWO_DECIMALS
        )
        assertEquals(1000.0, intra.taxableValue, 0.01)
        assertEquals(90.0, intra.cgstTotal, 0.01)
        assertEquals(90.0, intra.sgstTotal, 0.01)
        assertEquals(0.0, intra.igstTotal, 0.01)
        assertEquals(1180.0, intra.grandTotal, 0.01)

        val inter = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(item, 1.0, 1000.0)),
            billDiscount = 0.0,
            gstEnabled = true,
            interstate = true,
            taxInclusive = false,
            roundingMode = RoundingMode.TWO_DECIMALS
        )
        assertEquals(180.0, inter.igstTotal, 0.01)
        assertEquals(0.0, inter.cgstTotal, 0.01)
        assertEquals(1180.0, inter.grandTotal, 0.01)
    }

    @Test
    fun `pin security salted hash verification`() {
        val salt = PinSecurity.generateSalt()
        val hash = PinSecurity.hashPin("4826", salt)
        assertTrue(PinSecurity.verifyPin("4826", salt, hash))
        assertFalse(PinSecurity.verifyPin("1234", salt, hash))
    }

    @Test
    fun `upi qr uri and bitmap generation`() {
        val uri = UpiQrGenerator.buildUpiUri("shreesai@okaxis", "Shree Sai Steels", 625.0, "Bill 101")
        assertTrue(uri.startsWith("upi://pay?"))
        assertTrue(uri.contains("pa=shreesai%40okaxis") || uri.contains("pa=shreesai@okaxis"))
        assertTrue(uri.contains("am=625.00"))
        val bmp = UpiQrGenerator.generateQrBitmap(uri, 200)
        assertNotNull(bmp)
        assertEquals(200, bmp!!.width)
    }

    @Test
    fun `whatsapp invoice summary and inclusive gst calculation`() {
        val item = Product(id = "p1", name = "Mixer", unit = "pcs", retailRate = 1180.0, gstRate = 18.0)
        val inclusive = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(CartItem(item, 1.0, 1180.0)),
            billDiscount = 0.0,
            gstEnabled = true,
            interstate = false,
            taxInclusive = true,
            roundingMode = RoundingMode.TWO_DECIMALS
        )
        assertEquals(1000.0, inclusive.taxableValue, 0.01)
        assertEquals(90.0, inclusive.cgstTotal, 0.01)
        assertEquals(90.0, inclusive.sgstTotal, 0.01)
        assertEquals(1180.0, inclusive.grandTotal, 0.01)

        val invoice = Invoice(
            id = "inv_1",
            invoiceNumber = "SSSG-D1-20261217-001",
            customerName = "Ramesh Traders",
            grandTotal = 625.0,
            cashPaid = 625.0,
            paidAmount = 625.0,
            balanceAmount = 0.0,
            paymentMethod = PaymentMethod.CASH.name,
            paymentStatus = PaymentStatus.PAID.name,
            items = listOf(
                InvoiceLineItem(
                    productId = "p1",
                    productName = "Steel Vessel",
                    categoryName = "STEEL",
                    unit = "kg",
                    quantity = 2.500,
                    rate = 250.0,
                    lineTotal = 625.0
                )
            ),
            createdAtMillis = System.currentTimeMillis()
        )
        val msg = com.example.domain.WhatsAppShareHelper.buildInvoiceMessage(invoice, ShopSettings())
        assertTrue(msg.contains("Shree Sai Steels and Gifts"))
        assertTrue(msg.contains("SSSG-D1-20261217-001"))
        assertTrue(msg.contains("625"))
        assertTrue(msg.contains("9980018763"))
    }

    @Test
    fun `json backup payload serialization round trip`() {
        val payload = ShopBackupPayload(
            exportedAtMillis = 1700000000000L,
            shopId = "shop_1",
            settings = BackupSettings(
                shopNameEn = "Shree Sai Steels and Gifts",
                shopNameKn = "ಶ್ರೀ ಸಾಯಿ ಸ್ಟೀಲ್ಸ್ ಅಂಡ್ ಗಿಫ್ಟ್ಸ್",
                address = "C.P. Bazar, Barkur Chowk, Sirsi",
                contacts = "9980018763, 9591983924",
                gstin = "29BHRPG6281N1ZF",
                defaultGstEnabled = false,
                includeKannadaOnInvoice = true,
                weightPrecision = 3,
                roundingMode = RoundingMode.NEAREST_RUPEE.name
            ),
            categories = listOf(BackupCategory("cat_0", "STEEL", 0)),
            subcategories = emptyList(),
            products = listOf(
                BackupProduct(
                    "p1", "Steel Vessel", "", "cat_0", "STEEL", "", "", "kg", 250.0, 230.0, 240.0, 220.0,
                    varieties = listOf(
                        ProductVariant(id = "v202", name = "202 Light", retailRate = 250.0, wholesaleRate = 230.0),
                        ProductVariant(id = "v304", name = "304 Heavy", retailRate = 340.0, wholesaleRate = 310.0)
                    )
                )
            ),
            customers = listOf(BackupCustomer("c1", "Manjunath", "9876543210", "Sirsi")),
            invoices = emptyList(),
            payments = emptyList(),
            udariLedger = emptyList(),
            stockAdjustments = emptyList()
        )
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val encoded = json.encodeToString(payload)
        val decoded = json.decodeFromString<ShopBackupPayload>(encoded)
        assertEquals("shop_1", decoded.shopId)
        assertEquals("29BHRPG6281N1ZF", decoded.settings.gstin)
        assertEquals(1, decoded.products.size)
        assertEquals(250.0, decoded.products.first().retailRate, 0.001)
        assertEquals(2, decoded.products.first().varieties.size)
        assertEquals("304 Heavy", decoded.products.first().varieties[1].name)
        assertEquals(340.0, decoded.products.first().varieties[1].retailRate, 0.001)
    }

    @Test
    fun `room atomic bill finalize, repayment, and owner cancellation reversal`() = runTest {
        val shopId = "shop_test"
        val prod = Product(
            id = "p1", shopId = shopId, ownerUid = "u1", memberUids = listOf("u1"),
            name = "Steel Bucket", categoryId = "c1", categoryName = "STEEL",
            unit = "kg", retailRate = 250.0, trackStock = true, currentStock = 10.0, soldStock = 0.0
        )
        val cust = Customer(
            id = "cust1", shopId = shopId, ownerUid = "u1", memberUids = listOf("u1"),
            name = "Suresh", totalPurchases = 0.0, totalPaid = 0.0, outstandingUdari = 0.0
        )
        dao.upsertProduct(prod.toEntity())
        dao.upsertCustomer(cust.toEntity())

        val inv = Invoice(
            id = "inv1", shopId = shopId, ownerUid = "u1", memberUids = listOf("u1"),
            invoiceNumber = "SSSG-D1-1", idempotencyKey = "k1",
            customerId = "cust1", customerName = "Suresh",
            grandTotal = 500.0, paidAmount = 200.0, cashPaid = 200.0, balanceAmount = 300.0,
            paymentMethod = PaymentMethod.SPLIT.name, paymentStatus = PaymentStatus.PARTIALLY_PAID.name,
            items = listOf(InvoiceLineItem(productId = "p1", productName = "Steel Bucket", unit = "kg", quantity = 2.0, rate = 250.0, lineTotal = 500.0)),
            createdAtMillis = 1000L
        )
        val updatedProd = prod.copy(currentStock = 8.0, soldStock = 2.0).toEntity()
        val updatedCust = cust.copy(totalPurchases = 500.0, totalPaid = 200.0, outstandingUdari = 300.0).toEntity()
        val udari = UdariEntry(
            id = "u_1", shopId = shopId, ownerUid = "u1", memberUids = listOf("u1"),
            customerId = "cust1", customerName = "Suresh", invoiceId = "inv1",
            entryType = UdariEntryType.CREDIT_DEBIT.name, amount = 300.0, createdAtMillis = 1000L
        ).toEntity()
        val outbox = PendingSyncEntity("out1", shopId, "FINALIZE_INVOICE", "inv1", "{}", 1000L)

        dao.saveFinalizedBillAtomic(inv.toEntity(SyncState.PENDING), listOf(updatedProd), updatedCust, emptyList(), udari, outbox)

        assertEquals(8.0, dao.getProductById("p1")!!.currentStock, 0.001)
        assertEquals(300.0, dao.getCustomerById("cust1")!!.outstandingUdari, 0.001)
        assertEquals(1, dao.getPendingOutboxSync(shopId).size)

        // Cancel invoice atomic
        val restoredProd = prod.copy(currentStock = 10.0, soldStock = 0.0).toEntity()
        val revertedCust = cust.copy(totalPurchases = 0.0, totalPaid = 200.0, outstandingUdari = 0.0).toEntity()
        val audit = AuditLogEntry("a1", shopId, "u1", listOf("u1"), "INVOICE_CANCELLED", "Cancelled", "u1", 2000L).toEntity()
        dao.cancelInvoiceAtomic(
            cancelledInvoice = inv.copy(paymentStatus = PaymentStatus.CANCELLED.name).toEntity(SyncState.PENDING),
            restoredProducts = listOf(restoredProd),
            updatedCustomer = revertedCust,
            reversalEntry = null,
            auditLog = audit,
            outboxEntry = PendingSyncEntity("out2", shopId, "CANCEL_INVOICE", "inv1", "{}", 2000L)
        )
        assertEquals(10.0, dao.getProductById("p1")!!.currentStock, 0.001)
        assertEquals(0.0, dao.getCustomerById("cust1")!!.outstandingUdari, 0.001)
        assertEquals(PaymentStatus.CANCELLED.name, dao.getInvoiceById("inv1")!!.paymentStatus)
    }

    @Test
    fun `unlimited varieties rate tier lookup, barcode match, and room round-trip`() = runTest {
        val v202 = ProductVariant(
            id = "v202", name = "202 Grade", retailRate = 240.0, wholesaleRate = 220.0,
            regularRate = 230.0, specialRate = 215.0, purchaseCost = 180.0, barcode = "SS202", active = true
        )
        val v304 = ProductVariant(
            id = "v304", name = "304 Heavy", retailRate = 360.0, wholesaleRate = 335.0,
            regularRate = 345.0, specialRate = 0.0, purchaseCost = 270.0, barcode = "SS304", active = true
        )
        val vOld = ProductVariant(id = "vold", name = "Old Discontinued", retailRate = 190.0, active = false)
        val kadai = Product(
            id = "prod_kadai", shopId = "shop_test", ownerUid = "u1", memberUids = listOf("u1"),
            name = "Steel Kadai", categoryId = "c1", categoryName = "STEEL", unit = "kg",
            retailRate = 240.0, varieties = listOf(v202, v304, vOld)
        )

        assertEquals(2, kadai.effectiveVarieties().size)
        assertTrue(kadai.hasMultipleRates())
        assertEquals(240.0, kadai.minActiveRate(PriceTier.RETAIL), 0.001)
        assertEquals(360.0, kadai.maxActiveRate(PriceTier.RETAIL), 0.001)
        assertEquals(335.0, kadai.rateForTier(PriceTier.WHOLESALE, "v304"), 0.001)
        assertEquals(360.0, kadai.rateForTier(PriceTier.SPECIAL, "v304"), 0.001)
        assertEquals("v304", kadai.findVariantByBarcode("ss304")?.id)

        dao.upsertProduct(kadai.toEntity())
        val restored = dao.getProductById("prod_kadai")!!.toDomain()
        assertEquals(3, restored.varieties.size)
        assertEquals("304 Heavy", restored.findVariant("v304")?.name)
        assertEquals(360.0, restored.rateForTier(PriceTier.RETAIL, "v304"), 0.001)
    }

    @Test
    fun `scale kg plus grams, multi-piece accumulation, tare subtraction, and nearest rupee rounding`() {
        val piece1 = BillingCalculator.combineKgGrams(kg = 0.0, grams = 350.0, precision = 3)
        val piece2 = BillingCalculator.combineKgGrams(kg = 1.0, grams = 150.0, precision = 3)
        val gross = BillingCalculator.sumWeightsKg(listOf(piece1, piece2), precision = 3)
        assertEquals(1.500, gross, 0.0001)

        val tare = BillingCalculator.combineKgGrams(kg = 0.0, grams = 250.0, precision = 3)
        val net = BillingCalculator.netWeightAfterTare(grossKg = gross, tareKg = tare, precision = 3)
        assertEquals(1.250, net, 0.0001)

        val breakdown = BillingCalculator.formatWeightBreakdown(listOf(piece1, piece2), tare, precision = 3)
        assertTrue(breakdown.contains("0.350 + 1.150 kg"))
        assertTrue(breakdown.contains("Tare 0.250 kg"))

        // 0.398 kg @ 200 = 79.60 -> rounds to nearest rupee ₹80
        val brass = Product(
            id = "p_brass", name = "Brass Pooja Bell", unit = "kg", retailRate = 200.0,
            varieties = listOf(ProductVariant(id = "v_std", name = "Standard", retailRate = 200.0, purchaseCost = 140.0))
        )
        val summary = BillingCalculator.calculateLineAndBill(
            cartItems = listOf(
                CartItem(
                    product = brass,
                    quantity = 0.398,
                    unitRate = 200.0,
                    variantId = "v_std",
                    variantName = "Standard",
                    weightEntriesKg = listOf(0.500),
                    tareWeightKg = 0.102
                )
            ),
            billDiscount = 0.0,
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = RoundingMode.NEAREST_RUPEE
        )
        assertEquals(80.0, summary.grandTotal, 0.001)
        assertEquals("Brass Pooja Bell — Standard", summary.lineItems.first().displayName())
        assertEquals(140.0, summary.lineItems.first().purchaseCostSnapshot, 0.001)
        assertEquals(0.102, summary.lineItems.first().tareWeightKg, 0.0001)
    }

    @Test
    fun `upi standee extractor and fixed amount qr uri prefill`() {
        val parsed = UpiQrGenerator.extractUpiFromUriText(
            "upi://pay?pa=9980018763@ybl&pn=Shree%20Sai%20Steels&mc=5200&mode=02"
        )
        assertNotNull(parsed)
        assertEquals("9980018763@ybl", parsed!!.upiId)
        assertEquals("Shree Sai Steels", parsed.payeeName)

        val bareVpa = UpiQrGenerator.extractUpiFromUriText("shreesai@okicici")
        assertNotNull(bareVpa)
        assertEquals("shreesai@okicici", bareVpa!!.upiId)

        val fixedAmountQr = UpiQrGenerator.buildUpiUri(
            upiId = parsed.upiId,
            payeeName = parsed.payeeName,
            amount = 80.0,
            transactionNote = "Bill SSSG-D1-001"
        )
        assertTrue(fixedAmountQr.contains("am=80.00"))
        assertTrue(fixedAmountQr.contains("cu=INR"))
        assertTrue(fixedAmountQr.contains("pa=9980018763"))
    }
}
