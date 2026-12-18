package com.example.data

import android.content.Context
import com.example.data.local.*
import com.example.domain.BillingCalculator
import com.example.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class ShopRepository(context: Context) {

    private val db = AppDatabase.getInstance(context)
    private val dao = db.shopDao()
    private val prefs = LocalPreferences(context)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    val shopId: String = ShopSettings.DEFAULT_SHOP_ID

    val deviceCodeFlow: Flow<String> = prefs.deviceCode
    val lastBackupMillisFlow: Flow<Long> = prefs.lastBackupMillis
    val shopQrUriFlow: Flow<String> = prefs.shopQrUri
    val scannedUpiInfoFlow: Flow<Pair<String, String>> = prefs.scannedUpiInfo
    val productImagesFlow: Flow<Map<String, String>> = prefs.productImagesMap
    val uiLanguageFlow: Flow<String> = prefs.uiLanguage

    fun observeSettings(): Flow<ShopSettings> =
        dao.observeSettings(shopId).map { it?.toDomain() ?: ShopSettings(shopId = shopId) }

    fun observeCategories(): Flow<List<Category>> =
        dao.observeCategories(shopId).map { list -> list.map { it.toDomain() } }

    fun observeSubcategories(): Flow<List<Subcategory>> =
        dao.observeSubcategories(shopId).map { list -> list.map { it.toDomain() } }

    fun observeProducts(): Flow<List<Product>> =
        dao.observeProducts(shopId).map { list -> list.map { it.toDomain() } }

    fun observeCustomers(): Flow<List<Customer>> =
        dao.observeCustomers(shopId).map { list -> list.map { it.toDomain() } }

    fun observeInvoices(): Flow<List<Invoice>> =
        dao.observeInvoices(shopId).map { list -> list.map { it.toDomain() } }

    fun observePayments(): Flow<List<PaymentRecord>> =
        dao.observePayments(shopId).map { list -> list.map { it.toDomain() } }

    fun observeUdariLedger(): Flow<List<UdariEntry>> =
        dao.observeUdariLedger(shopId).map { list -> list.map { it.toDomain() } }

    fun observeStockAdjustments(): Flow<List<StockAdjustment>> =
        dao.observeStockAdjustments(shopId).map { list -> list.map { it.toDomain() } }

    fun observeAuditLogs(): Flow<List<AuditLogEntry>> =
        dao.observeAuditLogs(shopId).map { list -> list.map { it.toDomain() } }

    suspend fun ensureLocalShopBootstrapped(): ShopSettings {
        val existing = dao.getSettingsSync(shopId)
        val settings = existing?.toDomain() ?: ShopSettings(shopId = shopId).also {
            dao.upsertSettings(it.toEntity())
        }
        if (dao.getCategoriesSync(shopId).isEmpty()) {
            val defaultCats = listOf("STEEL", "ALUMINIUM", "BRASS", "COPPER", "APPLIANCES", "GIFTS & OTHER")
            val entities = defaultCats.mapIndexed { idx, name ->
                Category(
                    id = "cat_${idx}_${name.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")}",
                    shopId = shopId,
                    name = name,
                    sortOrder = idx,
                    updatedAtMillis = System.currentTimeMillis()
                ).toEntity()
            }
            dao.upsertCategories(entities)
        }
        return settings
    }

    suspend fun generateNextInvoiceNumber(deviceCode: String): String {
        val seq = prefs.nextInvoiceSeq()
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        return "SSSG-$deviceCode-$datePart-${seq.toString().padStart(3, '0')}"
    }

    suspend fun saveSettings(updated: ShopSettings): Result<ShopSettings> = runCatching {
        val clean = updated.copy(shopId = shopId, updatedAtMillis = System.currentTimeMillis())
        dao.upsertSettings(clean.toEntity())
        prefs.setUiLanguage(clean.uiLanguage)
        clean
    }

    suspend fun setDeviceCode(code: DeviceCode) {
        prefs.setDeviceCode(code.name)
    }

    suspend fun setShopQrImageUri(uri: String) {
        prefs.setShopQrUri(uri)
    }

    suspend fun setScannedUpiInfo(upiId: String, payeeName: String) {
        prefs.setScannedUpiInfo(upiId, payeeName)
    }

    suspend fun setProductImageUri(productId: String, uri: String) {
        prefs.setProductImageUri(productId, uri)
    }

    suspend fun setUiLanguage(lang: AppLanguage) {
        prefs.setUiLanguage(lang.name)
        val current = dao.getSettingsSync(shopId)?.toDomain() ?: ShopSettings(shopId = shopId)
        dao.upsertSettings(current.copy(uiLanguage = lang.name, updatedAtMillis = System.currentTimeMillis()).toEntity())
    }

    suspend fun saveCategory(existing: Category?, name: String): Result<Category> = runCatching {
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Category name cannot be empty" }
        val item = (existing ?: Category(
            id = "cat_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            shopId = shopId,
            sortOrder = dao.getCategoriesSync(shopId).size
        )).copy(
            shopId = shopId,
            name = cleanName.uppercase(Locale.US),
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertCategory(item.toEntity())
        item
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> = runCatching {
        dao.deleteCategoryById(categoryId)
    }

    suspend fun saveSubcategory(categoryId: String, existing: Subcategory?, name: String): Result<Subcategory> = runCatching {
        val cleanName = name.trim()
        require(cleanName.isNotBlank()) { "Subcategory name cannot be empty" }
        val item = (existing ?: Subcategory(
            id = "sub_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            shopId = shopId,
            categoryId = categoryId
        )).copy(
            shopId = shopId,
            categoryId = categoryId,
            name = cleanName,
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertSubcategory(item.toEntity())
        item
    }

    suspend fun saveProduct(
        product: Product,
        isNew: Boolean,
        actorRole: UserRole
    ): Result<Product> = runCatching {
        require(product.name.isNotBlank()) { "Product name is required" }
        require(product.retailRatePaise > 0L) { "Retail rate must be greater than ₹0" }
        val existing = if (!isNew && product.id.isNotBlank()) dao.getProductById(product.id)?.toDomain() else null
        if (existing != null && actorRole != UserRole.OWNER) {
            val baseRateChanged = existing.retailRatePaise != product.retailRatePaise ||
                existing.wholesaleRatePaise != product.wholesaleRatePaise ||
                existing.regularRatePaise != product.regularRatePaise ||
                existing.specialRatePaise != product.specialRatePaise
            val variantRateChanged = existing.varieties.any { oldV ->
                val newV = product.varieties.firstOrNull { it.id == oldV.id }
                newV != null && (
                    oldV.retailRatePaise != newV.retailRatePaise ||
                        oldV.wholesaleRatePaise != newV.wholesaleRatePaise ||
                        oldV.regularRatePaise != newV.regularRatePaise ||
                        oldV.specialRatePaise != newV.specialRatePaise
                    )
            }
            require(!baseRateChanged && !variantRateChanged) {
                "Only the Owner can change product rates"
            }
        }

        val id = product.id.ifBlank { "prod_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
        val now = System.currentTimeMillis()
        val saved = product.copy(id = id, shopId = shopId, updatedAtMillis = now)
        dao.upsertProduct(saved.toEntity())

        if (isNew) {
            dao.upsertAuditLog(
                AuditLogEntry(
                    id = "aud_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                    shopId = shopId,
                    action = "PRODUCT_CREATED",
                    details = "${saved.name} @ ${BillingCalculator.formatInr(saved.retailRatePaise)}/${saved.unit} (GST ${saved.gstRate}%)",
                    actorRole = actorRole.name,
                    createdAtMillis = now
                ).toEntity()
            )
        } else if (existing != null) {
            val changes = mutableListOf<String>()
            if (existing.retailRatePaise != saved.retailRatePaise) {
                changes.add("Retail ${BillingCalculator.formatInr(existing.retailRatePaise)} -> ${BillingCalculator.formatInr(saved.retailRatePaise)}")
            }
            if (existing.wholesaleRatePaise != saved.wholesaleRatePaise) {
                changes.add("Wholesale ${BillingCalculator.formatInr(existing.wholesaleRatePaise)} -> ${BillingCalculator.formatInr(saved.wholesaleRatePaise)}")
            }
            if (existing.gstRate != saved.gstRate) {
                changes.add("GST ${existing.gstRate}% -> ${saved.gstRate}%")
            }
            existing.varieties.forEach { oldV ->
                val newV = saved.varieties.firstOrNull { it.id == oldV.id }
                if (newV != null && oldV.retailRatePaise != newV.retailRatePaise) {
                    changes.add("${oldV.name} ${BillingCalculator.formatInr(oldV.retailRatePaise)} -> ${BillingCalculator.formatInr(newV.retailRatePaise)}")
                }
            }
            if (changes.isNotEmpty()) {
                dao.upsertAuditLog(
                    AuditLogEntry(
                        id = "aud_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                        shopId = shopId,
                        action = "RATE_CHANGED",
                        details = "${saved.name}: ${changes.joinToString(", ")}",
                        actorRole = actorRole.name,
                        createdAtMillis = now
                    ).toEntity()
                )
            }
        }
        saved
    }

    suspend fun adjustStock(
        product: Product,
        type: AdjustmentType,
        delta: Double,
        reason: String,
        actorRole: UserRole
    ): Result<Unit> = runCatching {
        require(actorRole == UserRole.OWNER) { "Only the Owner can adjust stock" }
        require(delta != 0.0) { "Stock change cannot be zero" }
        val cleanReason = reason.trim()
        require(cleanReason.isNotBlank()) { "Please enter a reason for the stock adjustment" }

        val current = dao.getProductById(product.id)?.toDomain() ?: product
        val now = System.currentTimeMillis()
        val newCurrent = BillingCalculator.roundQty((current.currentStock + delta).coerceAtLeast(0.0), 3)
        val newPurchased = if (type == AdjustmentType.PURCHASE || type == AdjustmentType.OPENING) {
            BillingCalculator.roundQty((current.purchasedStock + delta.coerceAtLeast(0.0)), 3)
        } else {
            current.purchasedStock
        }
        dao.upsertProduct(
            current.copy(
                currentStock = newCurrent,
                purchasedStock = newPurchased,
                updatedAtMillis = now
            ).toEntity()
        )
        dao.upsertStockAdjustment(
            StockAdjustment(
                id = "stk_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                shopId = shopId,
                productId = current.id,
                productName = current.name,
                adjustmentType = type.name,
                delta = delta,
                reason = cleanReason,
                recordedByRole = actorRole.name,
                createdAtMillis = now
            ).toEntity()
        )
    }

    suspend fun findCustomerByMobile(mobile: String): Customer? {
        val clean = mobile.filter { it.isDigit() }
        if (clean.length < 7) return null
        return dao.getCustomerByMobile(shopId, clean)?.toDomain()
            ?: dao.getCustomersSync(shopId).firstOrNull {
                it.mobile.filter(Char::isDigit).endsWith(clean.takeLast(10))
            }?.toDomain()
    }

    suspend fun saveCustomer(customer: Customer, isNew: Boolean): Result<Customer> = runCatching {
        require(customer.name.isNotBlank()) { "Customer name is required" }
        val id = customer.id.ifBlank { "cust_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
        val saved = customer.copy(
            id = id,
            shopId = shopId,
            mobile = customer.mobile.trim(),
            updatedAtMillis = System.currentTimeMillis()
        )
        dao.upsertCustomer(saved.toEntity())
        saved
    }

    suspend fun finalizeOrSaveInvoice(invoice: Invoice, idempotencyKey: String): Result<Invoice> = runCatching {
        val existingByKey = dao.getInvoiceByIdempotencyKey(idempotencyKey)
        if (existingByKey != null) return@runCatching existingByKey.toDomain()

        val id = invoice.id.ifBlank { "inv_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
        val now = if (invoice.createdAtMillis > 0L) invoice.createdAtMillis else System.currentTimeMillis()
        val finalInv = invoice.copy(id = id, shopId = shopId, idempotencyKey = idempotencyKey, createdAtMillis = now, updatedAtMillis = now)

        if (finalInv.draft) {
            dao.upsertInvoice(finalInv.toEntity())
            return@runCatching finalInv
        }

        // Compute stock deductions
        val productUpdates = mutableMapOf<String, LocalProductEntity>()
        finalInv.items.forEach { line ->
            val current = productUpdates[line.productId]?.toDomain()
                ?: dao.getProductById(line.productId)?.toDomain()
            if (current != null && current.trackStock) {
                val updated = current.copy(
                    currentStock = BillingCalculator.roundQty((current.currentStock - line.quantity).coerceAtLeast(0.0), 3),
                    soldStock = BillingCalculator.roundQty(current.soldStock + line.quantity, 3),
                    updatedAtMillis = now
                )
                productUpdates[line.productId] = updated.toEntity()
            }
        }

        // Compute customer ledger updates
        val updatedCustomer = if (finalInv.customerId.isNotBlank()) {
            dao.getCustomerById(finalInv.customerId)?.toDomain()?.let { c ->
                c.copy(
                    totalPurchasesPaise = c.totalPurchasesPaise + finalInv.grandTotalPaise,
                    totalPaidPaise = c.totalPaidPaise + finalInv.paidAmountPaise,
                    outstandingUdariPaise = (c.outstandingUdariPaise + finalInv.balanceAmountPaise).coerceAtLeast(0L),
                    updatedAtMillis = now
                ).toEntity()
            }
        } else null

        // Record separate Cash & UPI payment rows (never deleted later!)
        val payments = mutableListOf<LocalPaymentEntity>()
        if (finalInv.cashPaidPaise > 0L) {
            payments.add(
                PaymentRecord(
                    id = "pay_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    shopId = shopId,
                    invoiceId = finalInv.id,
                    invoiceNumber = finalInv.invoiceNumber,
                    customerId = finalInv.customerId,
                    customerName = finalInv.customerName,
                    method = "CASH",
                    amountPaise = finalInv.cashPaidPaise,
                    upiConfirmed = false,
                    collectedByRole = finalInv.createdByRole,
                    note = "Bill payment (Cash)",
                    isReversal = false,
                    createdAtMillis = now
                ).toEntity()
            )
        }
        if (finalInv.upiPaidPaise > 0L && finalInv.upiConfirmed) {
            payments.add(
                PaymentRecord(
                    id = "pay_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    shopId = shopId,
                    invoiceId = finalInv.id,
                    invoiceNumber = finalInv.invoiceNumber,
                    customerId = finalInv.customerId,
                    customerName = finalInv.customerName,
                    method = "UPI",
                    amountPaise = finalInv.upiPaidPaise,
                    upiConfirmed = true,
                    collectedByRole = finalInv.createdByRole,
                    note = "Bill payment (UPI confirmed)",
                    isReversal = false,
                    createdAtMillis = now
                ).toEntity()
            )
        }

        val udariEntry = if (finalInv.balanceAmountPaise > 0L && finalInv.customerId.isNotBlank()) {
            UdariEntry(
                id = "udr_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                shopId = shopId,
                customerId = finalInv.customerId,
                customerName = finalInv.customerName,
                invoiceId = finalInv.id,
                invoiceNumber = finalInv.invoiceNumber,
                entryType = UdariEntryType.CREDIT_DEBIT.name,
                amountPaise = finalInv.balanceAmountPaise,
                method = finalInv.paymentMethod,
                note = "Balance due on bill ${finalInv.invoiceNumber}",
                recordedByRole = finalInv.createdByRole,
                createdAtMillis = now
            ).toEntity()
        } else null

        dao.saveFinalizedBillAtomic(
            invoice = finalInv.toEntity(),
            updatedProducts = productUpdates.values.toList(),
            updatedCustomer = updatedCustomer,
            payments = payments,
            udariEntry = udariEntry
        )
        finalInv
    }

    suspend fun recordUdariRepayment(
        customer: Customer,
        invoice: Invoice?,
        amountPaise: Long,
        method: String,
        upiConfirmed: Boolean,
        note: String,
        actorRole: UserRole
    ): Result<Unit> = runCatching {
        require(amountPaise > 0L) { "Payment amount must be greater than ₹0" }
        if (method.equals("UPI", ignoreCase = true)) {
            require(upiConfirmed) { "Please confirm that UPI payment has been received" }
        }
        val now = System.currentTimeMillis()
        val liveCustomer = dao.getCustomerById(customer.id)?.toDomain() ?: customer
        val appliedPaise = amountPaise.coerceAtMost(liveCustomer.outstandingUdariPaise.coerceAtLeast(amountPaise))

        val updatedInvoice = if (invoice != null) {
            val liveInv = dao.getInvoiceById(invoice.id)?.toDomain() ?: invoice
            val payForInv = appliedPaise.coerceAtMost(liveInv.balanceAmountPaise.coerceAtLeast(0L))
            val newPaid = liveInv.paidAmountPaise + payForInv
            val newBal = (liveInv.balanceAmountPaise - payForInv).coerceAtLeast(0L)
            val newStatus = if (newBal == 0L) PaymentStatus.PAID.name else PaymentStatus.PARTIALLY_PAID.name
            liveInv.copy(
                paidAmountPaise = newPaid,
                balanceAmountPaise = newBal,
                paymentStatus = newStatus,
                updatedAtMillis = now
            ).toEntity()
        } else null

        val updatedCustomer = liveCustomer.copy(
            totalPaidPaise = liveCustomer.totalPaidPaise + appliedPaise,
            outstandingUdariPaise = (liveCustomer.outstandingUdariPaise - appliedPaise).coerceAtLeast(0L),
            updatedAtMillis = now
        ).toEntity()

        val paymentRecord = PaymentRecord(
            id = "pay_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            shopId = shopId,
            invoiceId = invoice?.id.orEmpty(),
            invoiceNumber = invoice?.invoiceNumber.orEmpty(),
            customerId = liveCustomer.id,
            customerName = liveCustomer.name,
            method = method.uppercase(Locale.US),
            amountPaise = appliedPaise,
            upiConfirmed = method.equals("UPI", ignoreCase = true) && upiConfirmed,
            collectedByRole = actorRole.name,
            note = note.ifBlank { "Udari repayment (${method.uppercase(Locale.US)})" },
            isReversal = false,
            createdAtMillis = now
        ).toEntity()

        val udariEntry = UdariEntry(
            id = "udr_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            shopId = shopId,
            customerId = liveCustomer.id,
            customerName = liveCustomer.name,
            invoiceId = invoice?.id.orEmpty(),
            invoiceNumber = invoice?.invoiceNumber.orEmpty(),
            entryType = UdariEntryType.REPAYMENT.name,
            amountPaise = appliedPaise,
            method = method.uppercase(Locale.US),
            note = note.ifBlank { "Repayment received via $method" },
            recordedByRole = actorRole.name,
            createdAtMillis = now
        ).toEntity()

        dao.recordRepaymentAtomic(updatedInvoice, updatedCustomer, paymentRecord, udariEntry)
    }

    suspend fun cancelInvoiceAsOwner(
        invoice: Invoice,
        reason: String,
        actorRole: UserRole
    ): Result<Unit> = runCatching {
        require(actorRole == UserRole.OWNER) { "Only the Owner can cancel bills" }
        val liveInv = dao.getInvoiceById(invoice.id)?.toDomain() ?: invoice
        require(liveInv.paymentStatus != PaymentStatus.CANCELLED.name) { "Bill is already cancelled" }

        val cleanReason = reason.trim().ifBlank { "Cancelled by Owner" }
        val now = System.currentTimeMillis()

        val cancelledInv = liveInv.copy(
            paymentStatus = PaymentStatus.CANCELLED.name,
            cancelReason = cleanReason,
            balanceAmountPaise = 0L,
            updatedAtMillis = now
        ).toEntity()

        // Restore stock
        val restoredProducts = mutableMapOf<String, LocalProductEntity>()
        liveInv.items.forEach { line ->
            val current = restoredProducts[line.productId]?.toDomain()
                ?: dao.getProductById(line.productId)?.toDomain()
            if (current != null && current.trackStock) {
                restoredProducts[line.productId] = current.copy(
                    currentStock = BillingCalculator.roundQty(current.currentStock + line.quantity, 3),
                    soldStock = BillingCalculator.roundQty((current.soldStock - line.quantity).coerceAtLeast(0.0), 3),
                    updatedAtMillis = now
                ).toEntity()
            }
        }

        // Create negative reversal payment records instead of deleting payments
        val originalPayments = dao.getPaymentsForInvoice(liveInv.id).filter { !it.isReversal }
        val reversalPayments = originalPayments.map { pay ->
            LocalPaymentEntity(
                id = "rev_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                shopId = shopId,
                invoiceId = pay.invoiceId,
                invoiceNumber = pay.invoiceNumber,
                customerId = pay.customerId,
                customerName = pay.customerName,
                method = pay.method,
                amountPaise = -pay.amountPaise,
                upiConfirmed = pay.upiConfirmed,
                collectedByRole = actorRole.name,
                note = "Reversal for cancelled ${liveInv.invoiceNumber}: $cleanReason",
                isReversal = true,
                createdAtMillis = now
            )
        }
        val totalReversedPaymentsPaise = originalPayments.sumOf { it.amountPaise }

        val updatedCustomer = if (liveInv.customerId.isNotBlank()) {
            dao.getCustomerById(liveInv.customerId)?.toDomain()?.let { c ->
                c.copy(
                    totalPurchasesPaise = (c.totalPurchasesPaise - liveInv.grandTotalPaise).coerceAtLeast(0L),
                    totalPaidPaise = (c.totalPaidPaise - totalReversedPaymentsPaise).coerceAtLeast(0L),
                    outstandingUdariPaise = (c.outstandingUdariPaise - liveInv.balanceAmountPaise).coerceAtLeast(0L),
                    updatedAtMillis = now
                ).toEntity()
            }
        } else null

        val reversalUdari = if (liveInv.customerId.isNotBlank() && liveInv.balanceAmountPaise > 0L) {
            UdariEntry(
                id = "udr_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                shopId = shopId,
                customerId = liveInv.customerId,
                customerName = liveInv.customerName,
                invoiceId = liveInv.id,
                invoiceNumber = liveInv.invoiceNumber,
                entryType = UdariEntryType.REVERSAL.name,
                amountPaise = liveInv.balanceAmountPaise,
                method = liveInv.paymentMethod,
                note = "Reversed cancelled bill ${liveInv.invoiceNumber}: $cleanReason",
                recordedByRole = actorRole.name,
                createdAtMillis = now
            ).toEntity()
        } else null

        val auditLog = AuditLogEntry(
            id = "aud_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            shopId = shopId,
            action = "INVOICE_CANCELLED",
            details = "${liveInv.invoiceNumber} (${BillingCalculator.formatInr(liveInv.grandTotalPaise)}) cancelled. Reason: $cleanReason",
            actorRole = actorRole.name,
            createdAtMillis = now
        ).toEntity()

        dao.cancelInvoiceAtomic(
            cancelledInvoice = cancelledInv,
            restoredProducts = restoredProducts.values.toList(),
            updatedCustomer = updatedCustomer,
            reversalPayments = reversalPayments,
            reversalUdariEntry = reversalUdari,
            auditLog = auditLog
        )
    }

    suspend fun exportFullBackupJson(): Result<String> = runCatching {
        val now = System.currentTimeMillis()
        val s = dao.getSettingsSync(shopId)?.toDomain() ?: ShopSettings(shopId = shopId)
        val payload = ShopBackupPayload(
            version = 2,
            exportedAtMillis = now,
            shopId = shopId,
            settings = BackupSettings(
                shopNameEn = s.shopNameEn,
                shopNameKn = s.shopNameKn,
                address = s.address,
                contacts = s.contacts,
                gstin = s.gstin,
                defaultGstEnabled = s.defaultGstEnabled,
                includeKannadaOnInvoice = s.includeKannadaOnInvoice,
                weightPrecision = s.weightPrecision,
                roundingMode = s.roundingMode,
                ownerUpiId = s.ownerUpiId,
                ownerUpiName = s.ownerUpiName,
                shopQrLabel = s.shopQrLabel,
                maxStaffDiscountPercent = s.maxStaffDiscountPercent,
                autoLockMinutes = s.autoLockMinutes,
                uiLanguage = s.uiLanguage
            ),
            categories = dao.getCategoriesSync(shopId).map { BackupCategory(it.id, it.name, it.sortOrder) },
            subcategories = dao.getSubcategoriesSync(shopId).map { BackupSubcategory(it.id, it.categoryId, it.name) },
            products = dao.getProductsSync(shopId).map { e ->
                val p = e.toDomain()
                BackupProduct(
                    id = p.id, name = p.name, kannadaName = p.kannadaName,
                    categoryId = p.categoryId, categoryName = p.categoryName,
                    subcategoryId = p.subcategoryId, subcategoryName = p.subcategoryName,
                    unit = p.unit,
                    retailRatePaise = p.retailRatePaise, wholesaleRatePaise = p.wholesaleRatePaise,
                    regularRatePaise = p.regularRatePaise, specialRatePaise = p.specialRatePaise,
                    purchaseCostPaise = p.purchaseCostPaise, hsnCode = p.hsnCode, gstRate = p.gstRate,
                    barcode = p.barcode, warrantyMonths = p.warrantyMonths,
                    trackStock = p.trackStock, currentStock = p.currentStock,
                    purchasedStock = p.purchasedStock, soldStock = p.soldStock,
                    lowStockThreshold = p.lowStockThreshold, active = p.active, varieties = p.varieties
                )
            },
            customers = dao.getCustomersSync(shopId).map {
                BackupCustomer(it.id, it.name, it.mobile, it.address, it.priceTier, it.totalPurchasesPaise, it.totalPaidPaise, it.outstandingUdariPaise)
            },
            invoices = dao.getInvoicesSync(shopId).map { e ->
                val i = e.toDomain()
                BackupInvoice(
                    id = i.id, invoiceNumber = i.invoiceNumber, idempotencyKey = i.idempotencyKey,
                    deviceCode = i.deviceCode, createdByRole = i.createdByRole,
                    customerId = i.customerId, customerName = i.customerName, customerMobile = i.customerMobile,
                    priceTier = i.priceTier, gstInvoice = i.gstInvoice, interstate = i.interstate,
                    taxInclusive = i.taxInclusive, draft = i.draft,
                    subtotalPaise = i.subtotalPaise, itemDiscountsTotalPaise = i.itemDiscountsTotalPaise,
                    billDiscountPaise = i.billDiscountPaise, taxableValuePaise = i.taxableValuePaise,
                    cgstTotalPaise = i.cgstTotalPaise, sgstTotalPaise = i.sgstTotalPaise,
                    igstTotalPaise = i.igstTotalPaise, grandTotalPaise = i.grandTotalPaise,
                    cashPaidPaise = i.cashPaidPaise, upiPaidPaise = i.upiPaidPaise,
                    paidAmountPaise = i.paidAmountPaise, balanceAmountPaise = i.balanceAmountPaise,
                    paymentMethod = i.paymentMethod, paymentStatus = i.paymentStatus,
                    upiConfirmed = i.upiConfirmed, items = i.items,
                    cancelReason = i.cancelReason, createdAtMillis = i.createdAtMillis
                )
            },
            payments = dao.getPaymentsSync(shopId).map {
                BackupPayment(it.id, it.invoiceId, it.invoiceNumber, it.customerId, it.customerName, it.method, it.amountPaise, it.upiConfirmed, it.collectedByRole, it.note, it.isReversal, it.createdAtMillis)
            },
            udariLedger = dao.getUdariSync(shopId).map {
                BackupUdari(it.id, it.customerId, it.customerName, it.invoiceId, it.invoiceNumber, it.entryType, it.amountPaise, it.method, it.note, it.recordedByRole, it.createdAtMillis)
            },
            stockAdjustments = dao.getStockAdjustmentsSync(shopId).map {
                BackupStockAdjustment(it.id, it.productId, it.productName, it.adjustmentType, it.delta, it.reason, it.recordedByRole, it.createdAtMillis)
            },
            auditLogs = dao.getAuditLogsSync(shopId).map {
                BackupAuditLog(it.id, it.action, it.details, it.actorRole, it.createdAtMillis)
            }
        )
        prefs.setLastBackupMillis(now)
        json.encodeToString(payload)
    }

    suspend fun restoreFullBackupJson(rawJson: String): Result<Int> = runCatching {
        val payload = json.decodeFromString<ShopBackupPayload>(rawJson)
        val now = System.currentTimeMillis()
        // Preserve existing PIN hashes so restoring a backup never wipes out Owner lock security
        val currentSettings = dao.getSettingsSync(shopId)?.toDomain() ?: ShopSettings(shopId = shopId)
        val mergedSettings = currentSettings.copy(
            shopNameEn = payload.settings.shopNameEn,
            shopNameKn = payload.settings.shopNameKn,
            address = payload.settings.address,
            contacts = payload.settings.contacts,
            gstin = payload.settings.gstin,
            defaultGstEnabled = payload.settings.defaultGstEnabled,
            includeKannadaOnInvoice = payload.settings.includeKannadaOnInvoice,
            weightPrecision = payload.settings.weightPrecision,
            roundingMode = payload.settings.roundingMode,
            ownerUpiId = payload.settings.ownerUpiId,
            ownerUpiName = payload.settings.ownerUpiName,
            shopQrLabel = payload.settings.shopQrLabel,
            maxStaffDiscountPercent = payload.settings.maxStaffDiscountPercent,
            autoLockMinutes = payload.settings.autoLockMinutes,
            uiLanguage = payload.settings.uiLanguage,
            updatedAtMillis = now
        ).toEntity()

        val catEntities = payload.categories.map { LocalCategoryEntity(it.id, shopId, it.name, it.sortOrder, now) }
        val subEntities = payload.subcategories.map { LocalSubcategoryEntity(it.id, shopId, it.categoryId, it.name, now) }
        val prodEntities = payload.products.map { p ->
            Product(
                id = p.id, shopId = shopId, name = p.name, kannadaName = p.kannadaName,
                categoryId = p.categoryId, categoryName = p.categoryName,
                subcategoryId = p.subcategoryId, subcategoryName = p.subcategoryName,
                unit = p.unit, retailRatePaise = p.retailRatePaise,
                wholesaleRatePaise = p.wholesaleRatePaise, regularRatePaise = p.regularRatePaise,
                specialRatePaise = p.specialRatePaise, purchaseCostPaise = p.purchaseCostPaise,
                hsnCode = p.hsnCode, gstRate = p.gstRate, barcode = p.barcode,
                warrantyMonths = p.warrantyMonths, trackStock = p.trackStock,
                currentStock = p.currentStock, purchasedStock = p.purchasedStock,
                soldStock = p.soldStock, lowStockThreshold = p.lowStockThreshold,
                active = p.active, varieties = p.varieties, updatedAtMillis = now
            ).toEntity()
        }
        val custEntities = payload.customers.map {
            LocalCustomerEntity(it.id, shopId, it.name, it.mobile, it.address, it.priceTier, it.totalPurchasesPaise, it.totalPaidPaise, it.outstandingUdariPaise, now)
        }
        val invEntities = payload.invoices.map { i ->
            Invoice(
                id = i.id, shopId = shopId, invoiceNumber = i.invoiceNumber, idempotencyKey = i.idempotencyKey,
                deviceCode = i.deviceCode, createdByRole = i.createdByRole,
                customerId = i.customerId, customerName = i.customerName, customerMobile = i.customerMobile,
                priceTier = i.priceTier, gstInvoice = i.gstInvoice, interstate = i.interstate,
                taxInclusive = i.taxInclusive, draft = i.draft,
                subtotalPaise = i.subtotalPaise, itemDiscountsTotalPaise = i.itemDiscountsTotalPaise,
                billDiscountPaise = i.billDiscountPaise, taxableValuePaise = i.taxableValuePaise,
                cgstTotalPaise = i.cgstTotalPaise, sgstTotalPaise = i.sgstTotalPaise,
                igstTotalPaise = i.igstTotalPaise, grandTotalPaise = i.grandTotalPaise,
                cashPaidPaise = i.cashPaidPaise, upiPaidPaise = i.upiPaidPaise,
                paidAmountPaise = i.paidAmountPaise, balanceAmountPaise = i.balanceAmountPaise,
                paymentMethod = i.paymentMethod, paymentStatus = i.paymentStatus,
                upiConfirmed = i.upiConfirmed, items = i.items, cancelReason = i.cancelReason,
                createdAtMillis = i.createdAtMillis, updatedAtMillis = now
            ).toEntity()
        }
        val payEntities = payload.payments.map {
            LocalPaymentEntity(it.id, shopId, it.invoiceId, it.invoiceNumber, it.customerId, it.customerName, it.method, it.amountPaise, it.upiConfirmed, it.collectedByRole, it.note, it.isReversal, it.createdAtMillis)
        }
        val udrEntities = payload.udariLedger.map {
            LocalUdariEntity(it.id, shopId, it.customerId, it.customerName, it.invoiceId, it.invoiceNumber, it.entryType, it.amountPaise, it.method, it.note, it.recordedByRole, it.createdAtMillis)
        }
        val stkEntities = payload.stockAdjustments.map {
            LocalStockAdjustmentEntity(it.id, shopId, it.productId, it.productName, it.adjustmentType, it.delta, it.reason, it.recordedByRole, it.createdAtMillis)
        }
        val audEntities = payload.auditLogs.map {
            LocalAuditLogEntity(it.id, shopId, it.action, it.details, it.actorRole, it.createdAtMillis)
        } + LocalAuditLogEntity(
            id = "aud_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            shopId = shopId,
            action = "BACKUP_RESTORED",
            details = "Restored ${prodEntities.size} products, ${invEntities.size} invoices, ${custEntities.size} customers",
            actorRole = UserRole.OWNER.name,
            createdAtMillis = now
        )

        dao.restoreBackupAtomic(
            shopId = shopId,
            settings = mergedSettings,
            categories = catEntities,
            subcategories = subEntities,
            products = prodEntities,
            customers = custEntities,
            invoices = invEntities,
            payments = payEntities,
            udariEntries = udrEntities,
            stockAdjustments = stkEntities,
            auditLogs = audEntities
        )
        catEntities.size + subEntities.size + prodEntities.size + custEntities.size + invEntities.size
    }

    suspend fun exportProductsCsv(): String {
        val prods = dao.getProductsSync(shopId).map { it.toDomain() }
        val sb = StringBuilder("name,kannadaName,categoryName,unit,retailRateRs,wholesaleRateRs,regularRateRs,specialRateRs,purchaseCostRs,hsnCode,gstRate,barcode,warrantyMonths,currentStock,lowStockThreshold\n")
        prods.forEach { p ->
            sb.append(
                "\"${p.name.replace("\"", "'")}\",\"${p.kannadaName.replace("\"", "'")}\",\"${p.categoryName}\",${p.unit}," +
                    "${BillingCalculator.paiseToRupeesDecimal(p.retailRatePaise)}," +
                    "${BillingCalculator.paiseToRupeesDecimal(p.wholesaleRatePaise)}," +
                    "${BillingCalculator.paiseToRupeesDecimal(p.regularRatePaise)}," +
                    "${BillingCalculator.paiseToRupeesDecimal(p.specialRatePaise)}," +
                    "${BillingCalculator.paiseToRupeesDecimal(p.purchaseCostPaise)}," +
                    "${p.hsnCode},${p.gstRate},${p.barcode},${p.warrantyMonths},${p.currentStock},${p.lowStockThreshold}\n"
            )
        }
        return sb.toString()
    }

    suspend fun importProductsCsv(csvText: String, actorRole: UserRole): Result<Int> = runCatching {
        require(actorRole == UserRole.OWNER) { "Only the Owner can import products CSV" }
        val lines = csvText.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size <= 1) return@runCatching 0
        val cats = dao.getCategoriesSync(shopId)
        var imported = 0
        lines.drop(1).forEach { line ->
            val cols = parseCsvRow(line)
            if (cols.size >= 5) {
                val name = cols[0].trim()
                val retailPaise = BillingCalculator.rupeesTextToPaise(cols[4])
                if (name.isNotBlank() && retailPaise > 0L) {
                    val catName = cols.getOrNull(2).orEmpty().ifBlank { "STEEL" }.uppercase(Locale.US)
                    val matchedCat = cats.firstOrNull { it.name.equals(catName, ignoreCase = true) }
                    val prod = Product(
                        id = "prod_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                        shopId = shopId,
                        name = name,
                        kannadaName = cols.getOrNull(1).orEmpty(),
                        categoryId = matchedCat?.id ?: cats.firstOrNull()?.id.orEmpty(),
                        categoryName = matchedCat?.name ?: catName,
                        unit = cols.getOrNull(3).orEmpty().ifBlank { "kg" },
                        retailRatePaise = retailPaise,
                        wholesaleRatePaise = BillingCalculator.rupeesTextToPaise(cols.getOrNull(5).orEmpty()),
                        regularRatePaise = BillingCalculator.rupeesTextToPaise(cols.getOrNull(6).orEmpty()),
                        specialRatePaise = BillingCalculator.rupeesTextToPaise(cols.getOrNull(7).orEmpty()),
                        purchaseCostPaise = BillingCalculator.rupeesTextToPaise(cols.getOrNull(8).orEmpty()),
                        hsnCode = cols.getOrNull(9).orEmpty(),
                        gstRate = cols.getOrNull(10)?.toDoubleOrNull() ?: 0.0,
                        barcode = cols.getOrNull(11).orEmpty(),
                        warrantyMonths = cols.getOrNull(12)?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                        currentStock = cols.getOrNull(13)?.toDoubleOrNull() ?: 0.0,
                        lowStockThreshold = cols.getOrNull(14)?.toDoubleOrNull() ?: 5.0,
                        trackStock = true,
                        active = true,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    dao.upsertProduct(prod.toEntity())
                    imported++
                }
            }
        }
        imported
    }

    private fun parseCsvRow(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(cur.toString().trim())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        result.add(cur.toString().trim())
        return result
    }
}
