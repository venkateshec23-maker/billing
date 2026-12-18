package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val roomJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Entity(tableName = "shop_settings")
data class LocalShopSettingsEntity(
    @PrimaryKey val shopId: String,
    val shopNameEn: String,
    val shopNameKn: String,
    val address: String,
    val contacts: String,
    val gstin: String,
    val defaultGstEnabled: Boolean,
    val includeKannadaOnInvoice: Boolean,
    val weightPrecision: Int,
    val roundingMode: String,
    val ownerUpiId: String,
    val ownerUpiName: String,
    val shopQrLabel: String,
    val ownerPinHash: String,
    val ownerPinSalt: String,
    val staffPinHash: String,
    val staffPinSalt: String,
    val maxStaffDiscountPercent: Int,
    val autoLockMinutes: Int,
    val uiLanguage: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "categories")
data class LocalCategoryEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val name: String,
    val sortOrder: Int,
    val updatedAtMillis: Long
)

@Entity(tableName = "subcategories")
data class LocalSubcategoryEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val categoryId: String,
    val name: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "products")
data class LocalProductEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val name: String,
    val kannadaName: String,
    val categoryId: String,
    val categoryName: String,
    val subcategoryId: String,
    val subcategoryName: String,
    val unit: String,
    val retailRatePaise: Long,
    val wholesaleRatePaise: Long,
    val regularRatePaise: Long,
    val specialRatePaise: Long,
    val purchaseCostPaise: Long,
    val hsnCode: String,
    val gstRate: Double,
    val barcode: String,
    val warrantyMonths: Int,
    val trackStock: Boolean,
    val currentStock: Double,
    val purchasedStock: Double,
    val soldStock: Double,
    val lowStockThreshold: Double,
    val active: Boolean,
    val updatedAtMillis: Long,
    val variantsJson: String = "[]"
)

@Entity(tableName = "customers")
data class LocalCustomerEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val name: String,
    val mobile: String,
    val address: String,
    val priceTier: String,
    val totalPurchasesPaise: Long,
    val totalPaidPaise: Long,
    val outstandingUdariPaise: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "invoices")
data class LocalInvoiceEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val invoiceNumber: String,
    val idempotencyKey: String,
    val deviceCode: String,
    val createdByRole: String,
    val customerId: String,
    val customerName: String,
    val customerMobile: String,
    val priceTier: String,
    val gstInvoice: Boolean,
    val interstate: Boolean,
    val taxInclusive: Boolean,
    val draft: Boolean,
    val subtotalPaise: Long,
    val itemDiscountsTotalPaise: Long,
    val billDiscountPaise: Long,
    val taxableValuePaise: Long,
    val cgstTotalPaise: Long,
    val sgstTotalPaise: Long,
    val igstTotalPaise: Long,
    val grandTotalPaise: Long,
    val cashPaidPaise: Long,
    val upiPaidPaise: Long,
    val paidAmountPaise: Long,
    val balanceAmountPaise: Long,
    val paymentMethod: String,
    val paymentStatus: String,
    val upiConfirmed: Boolean,
    val itemsJson: String,
    val cancelReason: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "payments")
data class LocalPaymentEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val invoiceId: String,
    val invoiceNumber: String,
    val customerId: String,
    val customerName: String,
    val method: String,
    val amountPaise: Long,
    val upiConfirmed: Boolean,
    val collectedByRole: String,
    val note: String,
    val isReversal: Boolean,
    val createdAtMillis: Long
)

@Entity(tableName = "udari_ledger")
data class LocalUdariEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val customerId: String,
    val customerName: String,
    val invoiceId: String,
    val invoiceNumber: String,
    val entryType: String,
    val amountPaise: Long,
    val method: String,
    val note: String,
    val recordedByRole: String,
    val createdAtMillis: Long
)

@Entity(tableName = "stock_adjustments")
data class LocalStockAdjustmentEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val productId: String,
    val productName: String,
    val adjustmentType: String,
    val delta: Double,
    val reason: String,
    val recordedByRole: String,
    val createdAtMillis: Long
)

@Entity(tableName = "audit_logs")
data class LocalAuditLogEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val action: String,
    val details: String,
    val actorRole: String,
    val createdAtMillis: Long
)

fun LocalShopSettingsEntity.toDomain() = ShopSettings(
    shopId = shopId,
    shopNameEn = shopNameEn,
    shopNameKn = shopNameKn,
    address = address,
    contacts = contacts,
    gstin = gstin,
    defaultGstEnabled = defaultGstEnabled,
    includeKannadaOnInvoice = includeKannadaOnInvoice,
    weightPrecision = weightPrecision,
    roundingMode = roundingMode,
    ownerUpiId = ownerUpiId,
    ownerUpiName = ownerUpiName,
    shopQrLabel = shopQrLabel,
    ownerPinHash = ownerPinHash,
    ownerPinSalt = ownerPinSalt,
    staffPinHash = staffPinHash,
    staffPinSalt = staffPinSalt,
    maxStaffDiscountPercent = maxStaffDiscountPercent,
    autoLockMinutes = autoLockMinutes,
    uiLanguage = uiLanguage,
    updatedAtMillis = updatedAtMillis
)

fun ShopSettings.toEntity() = LocalShopSettingsEntity(
    shopId = shopId,
    shopNameEn = shopNameEn,
    shopNameKn = shopNameKn,
    address = address,
    contacts = contacts,
    gstin = gstin,
    defaultGstEnabled = defaultGstEnabled,
    includeKannadaOnInvoice = includeKannadaOnInvoice,
    weightPrecision = weightPrecision,
    roundingMode = roundingMode,
    ownerUpiId = ownerUpiId,
    ownerUpiName = ownerUpiName,
    shopQrLabel = shopQrLabel,
    ownerPinHash = ownerPinHash,
    ownerPinSalt = ownerPinSalt,
    staffPinHash = staffPinHash,
    staffPinSalt = staffPinSalt,
    maxStaffDiscountPercent = maxStaffDiscountPercent,
    autoLockMinutes = autoLockMinutes,
    uiLanguage = uiLanguage,
    updatedAtMillis = if (updatedAtMillis > 0L) updatedAtMillis else System.currentTimeMillis()
)

fun LocalCategoryEntity.toDomain() = Category(
    id = id,
    shopId = shopId,
    name = name,
    sortOrder = sortOrder,
    updatedAtMillis = updatedAtMillis
)

fun Category.toEntity() = LocalCategoryEntity(
    id = id,
    shopId = shopId,
    name = name,
    sortOrder = sortOrder,
    updatedAtMillis = if (updatedAtMillis > 0L) updatedAtMillis else System.currentTimeMillis()
)

fun LocalSubcategoryEntity.toDomain() = Subcategory(
    id = id,
    shopId = shopId,
    categoryId = categoryId,
    name = name,
    updatedAtMillis = updatedAtMillis
)

fun Subcategory.toEntity() = LocalSubcategoryEntity(
    id = id,
    shopId = shopId,
    categoryId = categoryId,
    name = name,
    updatedAtMillis = if (updatedAtMillis > 0L) updatedAtMillis else System.currentTimeMillis()
)

fun LocalProductEntity.toDomain() = Product(
    id = id,
    shopId = shopId,
    name = name,
    kannadaName = kannadaName,
    categoryId = categoryId,
    categoryName = categoryName,
    subcategoryId = subcategoryId,
    subcategoryName = subcategoryName,
    unit = unit,
    retailRatePaise = retailRatePaise,
    wholesaleRatePaise = wholesaleRatePaise,
    regularRatePaise = regularRatePaise,
    specialRatePaise = specialRatePaise,
    purchaseCostPaise = purchaseCostPaise,
    hsnCode = hsnCode,
    gstRate = gstRate,
    barcode = barcode,
    warrantyMonths = warrantyMonths,
    trackStock = trackStock,
    currentStock = currentStock,
    purchasedStock = purchasedStock,
    soldStock = soldStock,
    lowStockThreshold = lowStockThreshold,
    active = active,
    varieties = runCatching { roomJson.decodeFromString<List<ProductVariant>>(variantsJson) }.getOrDefault(emptyList()),
    updatedAtMillis = updatedAtMillis
)

fun Product.toEntity() = LocalProductEntity(
    id = id,
    shopId = shopId,
    name = name,
    kannadaName = kannadaName,
    categoryId = categoryId,
    categoryName = categoryName,
    subcategoryId = subcategoryId,
    subcategoryName = subcategoryName,
    unit = unit,
    retailRatePaise = retailRatePaise,
    wholesaleRatePaise = wholesaleRatePaise,
    regularRatePaise = regularRatePaise,
    specialRatePaise = specialRatePaise,
    purchaseCostPaise = purchaseCostPaise,
    hsnCode = hsnCode,
    gstRate = gstRate,
    barcode = barcode,
    warrantyMonths = warrantyMonths,
    trackStock = trackStock,
    currentStock = currentStock,
    purchasedStock = purchasedStock,
    soldStock = soldStock,
    lowStockThreshold = lowStockThreshold,
    active = active,
    updatedAtMillis = if (updatedAtMillis > 0L) updatedAtMillis else System.currentTimeMillis(),
    variantsJson = roomJson.encodeToString(varieties)
)

fun LocalCustomerEntity.toDomain() = Customer(
    id = id,
    shopId = shopId,
    name = name,
    mobile = mobile,
    address = address,
    priceTier = priceTier,
    totalPurchasesPaise = totalPurchasesPaise,
    totalPaidPaise = totalPaidPaise,
    outstandingUdariPaise = outstandingUdariPaise,
    updatedAtMillis = updatedAtMillis
)

fun Customer.toEntity() = LocalCustomerEntity(
    id = id,
    shopId = shopId,
    name = name,
    mobile = mobile,
    address = address,
    priceTier = priceTier,
    totalPurchasesPaise = totalPurchasesPaise,
    totalPaidPaise = totalPaidPaise,
    outstandingUdariPaise = outstandingUdariPaise,
    updatedAtMillis = if (updatedAtMillis > 0L) updatedAtMillis else System.currentTimeMillis()
)

fun LocalInvoiceEntity.toDomain() = Invoice(
    id = id,
    shopId = shopId,
    invoiceNumber = invoiceNumber,
    idempotencyKey = idempotencyKey,
    deviceCode = deviceCode,
    createdByRole = createdByRole,
    customerId = customerId,
    customerName = customerName,
    customerMobile = customerMobile,
    priceTier = priceTier,
    gstInvoice = gstInvoice,
    interstate = interstate,
    taxInclusive = taxInclusive,
    draft = draft,
    subtotalPaise = subtotalPaise,
    itemDiscountsTotalPaise = itemDiscountsTotalPaise,
    billDiscountPaise = billDiscountPaise,
    taxableValuePaise = taxableValuePaise,
    cgstTotalPaise = cgstTotalPaise,
    sgstTotalPaise = sgstTotalPaise,
    igstTotalPaise = igstTotalPaise,
    grandTotalPaise = grandTotalPaise,
    cashPaidPaise = cashPaidPaise,
    upiPaidPaise = upiPaidPaise,
    paidAmountPaise = paidAmountPaise,
    balanceAmountPaise = balanceAmountPaise,
    paymentMethod = paymentMethod,
    paymentStatus = paymentStatus,
    upiConfirmed = upiConfirmed,
    items = runCatching { roomJson.decodeFromString<List<InvoiceLineItem>>(itemsJson) }.getOrDefault(emptyList()),
    cancelReason = cancelReason,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun Invoice.toEntity() = LocalInvoiceEntity(
    id = id,
    shopId = shopId,
    invoiceNumber = invoiceNumber,
    idempotencyKey = idempotencyKey,
    deviceCode = deviceCode,
    createdByRole = createdByRole,
    customerId = customerId,
    customerName = customerName,
    customerMobile = customerMobile,
    priceTier = priceTier,
    gstInvoice = gstInvoice,
    interstate = interstate,
    taxInclusive = taxInclusive,
    draft = draft,
    subtotalPaise = subtotalPaise,
    itemDiscountsTotalPaise = itemDiscountsTotalPaise,
    billDiscountPaise = billDiscountPaise,
    taxableValuePaise = taxableValuePaise,
    cgstTotalPaise = cgstTotalPaise,
    sgstTotalPaise = sgstTotalPaise,
    igstTotalPaise = igstTotalPaise,
    grandTotalPaise = grandTotalPaise,
    cashPaidPaise = cashPaidPaise,
    upiPaidPaise = upiPaidPaise,
    paidAmountPaise = paidAmountPaise,
    balanceAmountPaise = balanceAmountPaise,
    paymentMethod = paymentMethod,
    paymentStatus = paymentStatus,
    upiConfirmed = upiConfirmed,
    itemsJson = roomJson.encodeToString(items),
    cancelReason = cancelReason,
    createdAtMillis = if (createdAtMillis > 0L) createdAtMillis else System.currentTimeMillis(),
    updatedAtMillis = if (updatedAtMillis > 0L) updatedAtMillis else System.currentTimeMillis()
)

fun LocalPaymentEntity.toDomain() = PaymentRecord(
    id = id,
    shopId = shopId,
    invoiceId = invoiceId,
    invoiceNumber = invoiceNumber,
    customerId = customerId,
    customerName = customerName,
    method = method,
    amountPaise = amountPaise,
    upiConfirmed = upiConfirmed,
    collectedByRole = collectedByRole,
    note = note,
    isReversal = isReversal,
    createdAtMillis = createdAtMillis
)

fun PaymentRecord.toEntity() = LocalPaymentEntity(
    id = id,
    shopId = shopId,
    invoiceId = invoiceId,
    invoiceNumber = invoiceNumber,
    customerId = customerId,
    customerName = customerName,
    method = method,
    amountPaise = amountPaise,
    upiConfirmed = upiConfirmed,
    collectedByRole = collectedByRole,
    note = note,
    isReversal = isReversal,
    createdAtMillis = if (createdAtMillis > 0L) createdAtMillis else System.currentTimeMillis()
)

fun LocalUdariEntity.toDomain() = UdariEntry(
    id = id,
    shopId = shopId,
    customerId = customerId,
    customerName = customerName,
    invoiceId = invoiceId,
    invoiceNumber = invoiceNumber,
    entryType = entryType,
    amountPaise = amountPaise,
    method = method,
    note = note,
    recordedByRole = recordedByRole,
    createdAtMillis = createdAtMillis
)

fun UdariEntry.toEntity() = LocalUdariEntity(
    id = id,
    shopId = shopId,
    customerId = customerId,
    customerName = customerName,
    invoiceId = invoiceId,
    invoiceNumber = invoiceNumber,
    entryType = entryType,
    amountPaise = amountPaise,
    method = method,
    note = note,
    recordedByRole = recordedByRole,
    createdAtMillis = if (createdAtMillis > 0L) createdAtMillis else System.currentTimeMillis()
)

fun LocalStockAdjustmentEntity.toDomain() = StockAdjustment(
    id = id,
    shopId = shopId,
    productId = productId,
    productName = productName,
    adjustmentType = adjustmentType,
    delta = delta,
    reason = reason,
    recordedByRole = recordedByRole,
    createdAtMillis = createdAtMillis
)

fun StockAdjustment.toEntity() = LocalStockAdjustmentEntity(
    id = id,
    shopId = shopId,
    productId = productId,
    productName = productName,
    adjustmentType = adjustmentType,
    delta = delta,
    reason = reason,
    recordedByRole = recordedByRole,
    createdAtMillis = if (createdAtMillis > 0L) createdAtMillis else System.currentTimeMillis()
)

fun LocalAuditLogEntity.toDomain() = AuditLogEntry(
    id = id,
    shopId = shopId,
    action = action,
    details = details,
    actorRole = actorRole,
    createdAtMillis = createdAtMillis
)

fun AuditLogEntry.toEntity() = LocalAuditLogEntity(
    id = id,
    shopId = shopId,
    action = action,
    details = details,
    actorRole = actorRole,
    createdAtMillis = if (createdAtMillis > 0L) createdAtMillis else System.currentTimeMillis()
)
