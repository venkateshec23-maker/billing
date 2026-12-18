package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.*
import com.google.firebase.Timestamp
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val roomJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Entity(tableName = "shop_settings")
data class LocalShopSettingsEntity(
    @PrimaryKey val shopId: String,
    val ownerUid: String,
    val memberUidsJson: String,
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
    val pinHash: String,
    val pinSalt: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "categories")
data class LocalCategoryEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val ownerUid: String,
    val memberUidsJson: String,
    val name: String,
    val sortOrder: Int,
    val updatedAtMillis: Long
)

@Entity(tableName = "subcategories")
data class LocalSubcategoryEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val ownerUid: String,
    val memberUidsJson: String,
    val categoryId: String,
    val name: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "products")
data class LocalProductEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val ownerUid: String,
    val memberUidsJson: String,
    val name: String,
    val kannadaName: String,
    val categoryId: String,
    val categoryName: String,
    val subcategoryId: String,
    val subcategoryName: String,
    val unit: String,
    val retailRate: Double,
    val wholesaleRate: Double,
    val regularRate: Double,
    val specialRate: Double,
    val purchaseCost: Double,
    val hsnCode: String,
    val gstRate: Double,
    val barcode: String,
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
    val ownerUid: String,
    val memberUidsJson: String,
    val name: String,
    val mobile: String,
    val address: String,
    val priceTier: String,
    val totalPurchases: Double,
    val totalPaid: Double,
    val outstandingUdari: Double,
    val updatedAtMillis: Long
)

@Entity(tableName = "invoices")
data class LocalInvoiceEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val ownerUid: String,
    val memberUidsJson: String,
    val invoiceNumber: String,
    val idempotencyKey: String,
    val deviceCode: String,
    val createdByUid: String,
    val createdByName: String,
    val customerId: String,
    val customerName: String,
    val customerMobile: String,
    val priceTier: String,
    val gstInvoice: Boolean,
    val interstate: Boolean,
    val taxInclusive: Boolean,
    val draft: Boolean,
    val subtotal: Double,
    val itemDiscountsTotal: Double,
    val billDiscount: Double,
    val taxableValue: Double,
    val cgstTotal: Double,
    val sgstTotal: Double,
    val igstTotal: Double,
    val grandTotal: Double,
    val cashPaid: Double,
    val upiPaid: Double,
    val paidAmount: Double,
    val balanceAmount: Double,
    val paymentMethod: String,
    val paymentStatus: String,
    val upiConfirmed: Boolean,
    val itemsJson: String,
    val cancelReason: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val syncState: String = SyncState.SYNCED.name
)

@Entity(tableName = "payments")
data class LocalPaymentEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val ownerUid: String,
    val memberUidsJson: String,
    val invoiceId: String,
    val invoiceNumber: String,
    val customerId: String,
    val customerName: String,
    val method: String,
    val amount: Double,
    val upiConfirmed: Boolean,
    val collectedByUid: String,
    val note: String,
    val createdAtMillis: Long
)

@Entity(tableName = "udari_ledger")
data class LocalUdariEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val ownerUid: String,
    val memberUidsJson: String,
    val customerId: String,
    val customerName: String,
    val invoiceId: String,
    val invoiceNumber: String,
    val entryType: String,
    val amount: Double,
    val method: String,
    val note: String,
    val recordedByUid: String,
    val createdAtMillis: Long
)

@Entity(tableName = "stock_adjustments")
data class LocalStockAdjustmentEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val ownerUid: String,
    val memberUidsJson: String,
    val productId: String,
    val productName: String,
    val adjustmentType: String,
    val delta: Double,
    val reason: String,
    val recordedByUid: String,
    val createdAtMillis: Long
)

@Entity(tableName = "audit_logs")
data class LocalAuditLogEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val ownerUid: String,
    val memberUidsJson: String,
    val action: String,
    val details: String,
    val actorUid: String,
    val createdAtMillis: Long
)

@Entity(tableName = "pending_sync_outbox")
data class PendingSyncEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val operationType: String, // UPSERT_SETTINGS, UPSERT_CATEGORY, DELETE_CATEGORY, UPSERT_SUBCATEGORY, DELETE_SUBCATEGORY, UPSERT_PRODUCT, DELETE_PRODUCT, UPSERT_CUSTOMER, FINALIZE_INVOICE, RECORD_REPAYMENT, CANCEL_INVOICE, STOCK_ADJUSTMENT, AUDIT_LOG
    val entityId: String,
    val payloadJson: String,
    val createdAtMillis: Long,
    val retryCount: Int = 0,
    val lastError: String = ""
)

@Entity(tableName = "sync_conflicts")
data class SyncConflictEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val entityType: String,
    val entityId: String,
    val title: String,
    val message: String,
    val outboxId: String,
    val createdAtMillis: Long,
    val resolved: Boolean = false
)

fun encodeMembers(list: List<String>): String = roomJson.encodeToString(list)
fun decodeMembers(jsonStr: String): List<String> =
    runCatching { roomJson.decodeFromString<List<String>>(jsonStr) }.getOrDefault(emptyList())

fun LocalShopSettingsEntity.toDomain() = ShopSettings(
    id = "config",
    shopId = shopId,
    ownerUid = ownerUid,
    memberUids = decodeMembers(memberUidsJson),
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
    pinHash = pinHash,
    pinSalt = pinSalt,
    updatedAt = Timestamp(updatedAtMillis / 1000, 0)
)

fun ShopSettings.toEntity() = LocalShopSettingsEntity(
    shopId = shopId,
    ownerUid = ownerUid,
    memberUidsJson = encodeMembers(memberUids),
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
    pinHash = pinHash,
    pinSalt = pinSalt,
    updatedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
)

fun LocalCategoryEntity.toDomain() = Category(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUids = decodeMembers(memberUidsJson),
    name = name,
    sortOrder = sortOrder,
    updatedAt = Timestamp(updatedAtMillis / 1000, 0)
)

fun Category.toEntity() = LocalCategoryEntity(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUidsJson = encodeMembers(memberUids),
    name = name,
    sortOrder = sortOrder,
    updatedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
)

fun LocalSubcategoryEntity.toDomain() = Subcategory(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUids = decodeMembers(memberUidsJson),
    categoryId = categoryId,
    name = name,
    updatedAt = Timestamp(updatedAtMillis / 1000, 0)
)

fun Subcategory.toEntity() = LocalSubcategoryEntity(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUidsJson = encodeMembers(memberUids),
    categoryId = categoryId,
    name = name,
    updatedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
)

fun LocalProductEntity.toDomain() = Product(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUids = decodeMembers(memberUidsJson),
    name = name,
    kannadaName = kannadaName,
    categoryId = categoryId,
    categoryName = categoryName,
    subcategoryId = subcategoryId,
    subcategoryName = subcategoryName,
    unit = unit,
    retailRate = retailRate,
    wholesaleRate = wholesaleRate,
    regularRate = regularRate,
    specialRate = specialRate,
    purchaseCost = purchaseCost,
    hsnCode = hsnCode,
    gstRate = gstRate,
    barcode = barcode,
    trackStock = trackStock,
    currentStock = currentStock,
    purchasedStock = purchasedStock,
    soldStock = soldStock,
    lowStockThreshold = lowStockThreshold,
    active = active,
    varieties = runCatching { roomJson.decodeFromString<List<ProductVariant>>(variantsJson) }.getOrDefault(emptyList()),
    updatedAt = Timestamp(updatedAtMillis / 1000, 0)
)

fun Product.toEntity() = LocalProductEntity(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUidsJson = encodeMembers(memberUids),
    name = name,
    kannadaName = kannadaName,
    categoryId = categoryId,
    categoryName = categoryName,
    subcategoryId = subcategoryId,
    subcategoryName = subcategoryName,
    unit = unit,
    retailRate = retailRate,
    wholesaleRate = wholesaleRate,
    regularRate = regularRate,
    specialRate = specialRate,
    purchaseCost = purchaseCost,
    hsnCode = hsnCode,
    gstRate = gstRate,
    barcode = barcode,
    trackStock = trackStock,
    currentStock = currentStock,
    purchasedStock = purchasedStock,
    soldStock = soldStock,
    lowStockThreshold = lowStockThreshold,
    active = active,
    updatedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
    variantsJson = roomJson.encodeToString(varieties)
)

fun LocalCustomerEntity.toDomain() = Customer(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUids = decodeMembers(memberUidsJson),
    name = name,
    mobile = mobile,
    address = address,
    priceTier = priceTier,
    totalPurchases = totalPurchases,
    totalPaid = totalPaid,
    outstandingUdari = outstandingUdari,
    updatedAt = Timestamp(updatedAtMillis / 1000, 0)
)

fun Customer.toEntity() = LocalCustomerEntity(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUidsJson = encodeMembers(memberUids),
    name = name,
    mobile = mobile,
    address = address,
    priceTier = priceTier,
    totalPurchases = totalPurchases,
    totalPaid = totalPaid,
    outstandingUdari = outstandingUdari,
    updatedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
)

fun LocalInvoiceEntity.toDomain() = Invoice(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUids = decodeMembers(memberUidsJson),
    invoiceNumber = invoiceNumber,
    idempotencyKey = idempotencyKey,
    deviceCode = deviceCode,
    createdByUid = createdByUid,
    createdByName = createdByName,
    customerId = customerId,
    customerName = customerName,
    customerMobile = customerMobile,
    priceTier = priceTier,
    gstInvoice = gstInvoice,
    interstate = interstate,
    taxInclusive = taxInclusive,
    draft = draft,
    subtotal = subtotal,
    itemDiscountsTotal = itemDiscountsTotal,
    billDiscount = billDiscount,
    taxableValue = taxableValue,
    cgstTotal = cgstTotal,
    sgstTotal = sgstTotal,
    igstTotal = igstTotal,
    grandTotal = grandTotal,
    cashPaid = cashPaid,
    upiPaid = upiPaid,
    paidAmount = paidAmount,
    balanceAmount = balanceAmount,
    paymentMethod = paymentMethod,
    paymentStatus = paymentStatus,
    upiConfirmed = upiConfirmed,
    items = runCatching { roomJson.decodeFromString<List<InvoiceLineItem>>(itemsJson) }.getOrDefault(emptyList()),
    cancelReason = cancelReason,
    createdAtMillis = createdAtMillis,
    createdAt = Timestamp(createdAtMillis / 1000, 0),
    updatedAt = Timestamp(updatedAtMillis / 1000, 0)
)

fun Invoice.toEntity(syncState: SyncState = SyncState.SYNCED) = LocalInvoiceEntity(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUidsJson = encodeMembers(memberUids),
    invoiceNumber = invoiceNumber,
    idempotencyKey = idempotencyKey,
    deviceCode = deviceCode,
    createdByUid = createdByUid,
    createdByName = createdByName,
    customerId = customerId,
    customerName = customerName,
    customerMobile = customerMobile,
    priceTier = priceTier,
    gstInvoice = gstInvoice,
    interstate = interstate,
    taxInclusive = taxInclusive,
    draft = draft,
    subtotal = subtotal,
    itemDiscountsTotal = itemDiscountsTotal,
    billDiscount = billDiscount,
    taxableValue = taxableValue,
    cgstTotal = cgstTotal,
    sgstTotal = sgstTotal,
    igstTotal = igstTotal,
    grandTotal = grandTotal,
    cashPaid = cashPaid,
    upiPaid = upiPaid,
    paidAmount = paidAmount,
    balanceAmount = balanceAmount,
    paymentMethod = paymentMethod,
    paymentStatus = paymentStatus,
    upiConfirmed = upiConfirmed,
    itemsJson = roomJson.encodeToString(items),
    cancelReason = cancelReason,
    createdAtMillis = if (createdAtMillis > 0L) createdAtMillis else (createdAt?.toDate()?.time ?: System.currentTimeMillis()),
    updatedAtMillis = updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
    syncState = syncState.name
)

fun LocalPaymentEntity.toDomain() = PaymentRecord(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUids = decodeMembers(memberUidsJson),
    invoiceId = invoiceId,
    invoiceNumber = invoiceNumber,
    customerId = customerId,
    customerName = customerName,
    method = method,
    amount = amount,
    upiConfirmed = upiConfirmed,
    collectedByUid = collectedByUid,
    note = note,
    createdAtMillis = createdAtMillis,
    createdAt = Timestamp(createdAtMillis / 1000, 0)
)

fun PaymentRecord.toEntity() = LocalPaymentEntity(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUidsJson = encodeMembers(memberUids),
    invoiceId = invoiceId,
    invoiceNumber = invoiceNumber,
    customerId = customerId,
    customerName = customerName,
    method = method,
    amount = amount,
    upiConfirmed = upiConfirmed,
    collectedByUid = collectedByUid,
    note = note,
    createdAtMillis = if (createdAtMillis > 0L) createdAtMillis else (createdAt?.toDate()?.time ?: System.currentTimeMillis())
)

fun LocalUdariEntity.toDomain() = UdariEntry(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUids = decodeMembers(memberUidsJson),
    customerId = customerId,
    customerName = customerName,
    invoiceId = invoiceId,
    invoiceNumber = invoiceNumber,
    entryType = entryType,
    amount = amount,
    method = method,
    note = note,
    recordedByUid = recordedByUid,
    createdAtMillis = createdAtMillis,
    createdAt = Timestamp(createdAtMillis / 1000, 0)
)

fun UdariEntry.toEntity() = LocalUdariEntity(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUidsJson = encodeMembers(memberUids),
    customerId = customerId,
    customerName = customerName,
    invoiceId = invoiceId,
    invoiceNumber = invoiceNumber,
    entryType = entryType,
    amount = amount,
    method = method,
    note = note,
    recordedByUid = recordedByUid,
    createdAtMillis = if (createdAtMillis > 0L) createdAtMillis else (createdAt?.toDate()?.time ?: System.currentTimeMillis())
)

fun LocalStockAdjustmentEntity.toDomain() = StockAdjustment(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUids = decodeMembers(memberUidsJson),
    productId = productId,
    productName = productName,
    adjustmentType = adjustmentType,
    delta = delta,
    reason = reason,
    recordedByUid = recordedByUid,
    createdAtMillis = createdAtMillis,
    createdAt = Timestamp(createdAtMillis / 1000, 0)
)

fun StockAdjustment.toEntity() = LocalStockAdjustmentEntity(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUidsJson = encodeMembers(memberUids),
    productId = productId,
    productName = productName,
    adjustmentType = adjustmentType,
    delta = delta,
    reason = reason,
    recordedByUid = recordedByUid,
    createdAtMillis = if (createdAtMillis > 0L) createdAtMillis else (createdAt?.toDate()?.time ?: System.currentTimeMillis())
)

fun LocalAuditLogEntity.toDomain() = AuditLogEntry(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUids = decodeMembers(memberUidsJson),
    action = action,
    details = details,
    actorUid = actorUid,
    createdAtMillis = createdAtMillis,
    createdAt = Timestamp(createdAtMillis / 1000, 0)
)

fun AuditLogEntry.toEntity() = LocalAuditLogEntity(
    id = id,
    shopId = shopId,
    ownerUid = ownerUid,
    memberUidsJson = encodeMembers(memberUids),
    action = action,
    details = details,
    actorUid = actorUid,
    createdAtMillis = if (createdAtMillis > 0L) createdAtMillis else (createdAt?.toDate()?.time ?: System.currentTimeMillis())
)
