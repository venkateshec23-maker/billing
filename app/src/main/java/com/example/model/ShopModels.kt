package com.example.model

import kotlinx.serialization.Serializable

enum class UserRole { OWNER, STAFF }
enum class AppLanguage(val label: String) {
    ENGLISH("English"),
    KANNADA("ಕನ್ನಡ")
}

enum class DeviceCode { D1, D2, D3 }
enum class PriceTier(val label: String) {
    RETAIL("Retail"),
    WHOLESALE("Wholesale"),
    REGULAR("Regular"),
    SPECIAL("Special")
}

enum class RoundingMode(val label: String) {
    NEAREST_RUPEE("Nearest Rupee (₹1)"),
    TWO_DECIMALS("Exact Paise (0.01)"),
    ROUND_UP("Round Up (₹1)")
}

enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    CREDIT_UDARI("Credit / Udari"),
    SPLIT("Split Payment"),
    DRAFT("Draft")
}

enum class PaymentStatus(val label: String) {
    PAID("PAID"),
    PARTIALLY_PAID("PARTIALLY PAID"),
    CREDIT_UDARI("CREDIT / UDARI"),
    DRAFT("DRAFT"),
    CANCELLED("CANCELLED")
}

enum class UdariEntryType { CREDIT_DEBIT, REPAYMENT, REVERSAL }
enum class AdjustmentType { OPENING, PURCHASE, CORRECTION }
enum class WarrantyStatus { NONE, IN_WARRANTY, EXPIRED }

inline fun <reified T : Enum<T>> safeEnum(raw: String?, fallback: T): T {
    if (raw.isNullOrBlank()) return fallback
    return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface PosSessionState {
    data object Loading : PosSessionState
    data object OwnerPinSetup : PosSessionState
    data class Locked(val hasStaffPin: Boolean) : PosSessionState
    data class Unlocked(val role: UserRole) : PosSessionState
}

data class ShopSettings(
    val shopId: String = DEFAULT_SHOP_ID,
    val shopNameEn: String = "Shree Sai Steels and Gifts",
    val shopNameKn: String = "ಶ್ರೀ ಸಾಯಿ ಸ್ಟೀಲ್ಸ್ ಅಂಡ್ ಗಿಫ್ಟ್ಸ್",
    val address: String = "C.P. Bazar, Barkur Chowk, Sirsi (U.K.), Karnataka - 581401",
    val contacts: String = "9980018763, 9591983924",
    val gstin: String = "29BHRPG6281N1ZF",
    val defaultGstEnabled: Boolean = false,
    val includeKannadaOnInvoice: Boolean = true,
    val weightPrecision: Int = 3,
    val roundingMode: String = RoundingMode.NEAREST_RUPEE.name,
    val ownerUpiId: String = "",
    val ownerUpiName: String = "Shree Sai Steels and Gifts",
    val shopQrLabel: String = "Shop Counter UPI QR",
    val ownerPinHash: String = "",
    val ownerPinSalt: String = "",
    val staffPinHash: String = "",
    val staffPinSalt: String = "",
    val maxStaffDiscountPercent: Int = 10,
    val autoLockMinutes: Int = 5,
    val uiLanguage: String = AppLanguage.ENGLISH.name,
    val updatedAtMillis: Long = 0L
) {
    companion object {
        const val DEFAULT_SHOP_ID = "shree_sai_local"
    }
}

data class Category(
    val id: String = "",
    val shopId: String = ShopSettings.DEFAULT_SHOP_ID,
    val name: String = "",
    val sortOrder: Int = 0,
    val updatedAtMillis: Long = 0L
)

data class Subcategory(
    val id: String = "",
    val shopId: String = ShopSettings.DEFAULT_SHOP_ID,
    val categoryId: String = "",
    val name: String = "",
    val updatedAtMillis: Long = 0L
)

@Serializable
data class ProductVariant(
    val id: String = "",
    val name: String = "",
    val retailRatePaise: Long = 0L,
    val wholesaleRatePaise: Long = 0L,
    val regularRatePaise: Long = 0L,
    val specialRatePaise: Long = 0L,
    val purchaseCostPaise: Long = 0L,
    val barcode: String = "",
    val active: Boolean = true
) {
    fun rateForTierPaise(tier: PriceTier): Long = when (tier) {
        PriceTier.RETAIL -> retailRatePaise
        PriceTier.WHOLESALE -> if (wholesaleRatePaise > 0L) wholesaleRatePaise else retailRatePaise
        PriceTier.REGULAR -> if (regularRatePaise > 0L) regularRatePaise else retailRatePaise
        PriceTier.SPECIAL -> if (specialRatePaise > 0L) specialRatePaise else retailRatePaise
    }
}

data class Product(
    val id: String = "",
    val shopId: String = ShopSettings.DEFAULT_SHOP_ID,
    val name: String = "",
    val kannadaName: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val subcategoryId: String = "",
    val subcategoryName: String = "",
    val unit: String = "kg",
    val retailRatePaise: Long = 0L,
    val wholesaleRatePaise: Long = 0L,
    val regularRatePaise: Long = 0L,
    val specialRatePaise: Long = 0L,
    val purchaseCostPaise: Long = 0L,
    val hsnCode: String = "",
    val gstRate: Double = 0.0,
    val barcode: String = "",
    val warrantyMonths: Int = 0,
    val varieties: List<ProductVariant> = emptyList(),
    val trackStock: Boolean = true,
    val currentStock: Double = 0.0,
    val purchasedStock: Double = 0.0,
    val soldStock: Double = 0.0,
    val lowStockThreshold: Double = 5.0,
    val active: Boolean = true,
    val updatedAtMillis: Long = 0L
) {
    fun effectiveVarieties(): List<ProductVariant> = varieties.filter { it.active && it.name.isNotBlank() }

    fun findVariant(variantId: String?): ProductVariant? {
        if (variantId.isNullOrBlank()) return null
        return varieties.firstOrNull { it.id == variantId }
    }

    fun findVariantByBarcode(code: String): ProductVariant? {
        val clean = code.trim()
        if (clean.isBlank()) return null
        return varieties.firstOrNull { it.active && it.barcode.equals(clean, ignoreCase = true) }
    }

    fun rateForTierPaise(tier: PriceTier): Long = when (tier) {
        PriceTier.RETAIL -> retailRatePaise
        PriceTier.WHOLESALE -> if (wholesaleRatePaise > 0L) wholesaleRatePaise else retailRatePaise
        PriceTier.REGULAR -> if (regularRatePaise > 0L) regularRatePaise else retailRatePaise
        PriceTier.SPECIAL -> if (specialRatePaise > 0L) specialRatePaise else retailRatePaise
    }

    fun rateForTierPaise(tier: PriceTier, variantId: String?): Long {
        val v = findVariant(variantId)
        return if (v != null) v.rateForTierPaise(tier) else rateForTierPaise(tier)
    }

    fun hasMultipleRates(): Boolean = effectiveVarieties().size > 1

    fun minActiveRatePaise(tier: PriceTier): Long {
        val activeVars = effectiveVarieties()
        if (activeVars.isEmpty()) return rateForTierPaise(tier)
        return activeVars.minOf { it.rateForTierPaise(tier) }
    }

    fun maxActiveRatePaise(tier: PriceTier): Long {
        val activeVars = effectiveVarieties()
        if (activeVars.isEmpty()) return rateForTierPaise(tier)
        return activeVars.maxOf { it.rateForTierPaise(tier) }
    }

    fun isWeightUnit(): Boolean {
        val u = unit.trim().lowercase()
        return u == "kg" || u == "g" || u == "gram" || u == "grams"
    }
}

data class Customer(
    val id: String = "",
    val shopId: String = ShopSettings.DEFAULT_SHOP_ID,
    val name: String = "",
    val mobile: String = "",
    val address: String = "",
    val priceTier: String = PriceTier.RETAIL.name,
    val totalPurchasesPaise: Long = 0L,
    val totalPaidPaise: Long = 0L,
    val outstandingUdariPaise: Long = 0L,
    val updatedAtMillis: Long = 0L
)

@Serializable
data class InvoiceLineItem(
    val productId: String = "",
    val productName: String = "",
    val kannadaName: String = "",
    val categoryName: String = "",
    val unit: String = "kg",
    val quantity: Double = 0.0,
    val ratePaise: Long = 0L,
    val itemDiscountPaise: Long = 0L,
    val hsnCode: String = "",
    val gstRate: Double = 0.0,
    val taxableValuePaise: Long = 0L,
    val cgstAmountPaise: Long = 0L,
    val sgstAmountPaise: Long = 0L,
    val igstAmountPaise: Long = 0L,
    val lineTotalPaise: Long = 0L,
    val purchaseCostSnapshotPaise: Long = 0L,
    val variantId: String = "",
    val variantName: String = "",
    val weightBreakdown: String = "",
    val tareWeightKg: Double = 0.0,
    val serialNumber: String = "",
    val warrantyMonths: Int = 0
) {
    fun displayName(): String =
        if (variantName.isNotBlank()) "$productName — $variantName" else productName
}

data class Invoice(
    val id: String = "",
    val shopId: String = ShopSettings.DEFAULT_SHOP_ID,
    val invoiceNumber: String = "",
    val idempotencyKey: String = "",
    val deviceCode: String = DeviceCode.D1.name,
    val createdByRole: String = UserRole.OWNER.name,
    val customerId: String = "",
    val customerName: String = "Walk-in Customer",
    val customerMobile: String = "",
    val priceTier: String = PriceTier.RETAIL.name,
    val gstInvoice: Boolean = false,
    val interstate: Boolean = false,
    val taxInclusive: Boolean = false,
    val draft: Boolean = false,
    val subtotalPaise: Long = 0L,
    val itemDiscountsTotalPaise: Long = 0L,
    val billDiscountPaise: Long = 0L,
    val taxableValuePaise: Long = 0L,
    val cgstTotalPaise: Long = 0L,
    val sgstTotalPaise: Long = 0L,
    val igstTotalPaise: Long = 0L,
    val grandTotalPaise: Long = 0L,
    val cashPaidPaise: Long = 0L,
    val upiPaidPaise: Long = 0L,
    val paidAmountPaise: Long = 0L,
    val balanceAmountPaise: Long = 0L,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val paymentStatus: String = PaymentStatus.PAID.name,
    val upiConfirmed: Boolean = false,
    val items: List<InvoiceLineItem> = emptyList(),
    val cancelReason: String = "",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L
)

data class PaymentRecord(
    val id: String = "",
    val shopId: String = ShopSettings.DEFAULT_SHOP_ID,
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val method: String = "CASH",
    val amountPaise: Long = 0L,
    val upiConfirmed: Boolean = false,
    val collectedByRole: String = UserRole.OWNER.name,
    val note: String = "",
    val isReversal: Boolean = false,
    val createdAtMillis: Long = 0L
)

data class UdariEntry(
    val id: String = "",
    val shopId: String = ShopSettings.DEFAULT_SHOP_ID,
    val customerId: String = "",
    val customerName: String = "",
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val entryType: String = UdariEntryType.CREDIT_DEBIT.name,
    val amountPaise: Long = 0L,
    val method: String = "",
    val note: String = "",
    val recordedByRole: String = UserRole.OWNER.name,
    val createdAtMillis: Long = 0L
)

data class StockAdjustment(
    val id: String = "",
    val shopId: String = ShopSettings.DEFAULT_SHOP_ID,
    val productId: String = "",
    val productName: String = "",
    val adjustmentType: String = AdjustmentType.PURCHASE.name,
    val delta: Double = 0.0,
    val reason: String = "",
    val recordedByRole: String = UserRole.OWNER.name,
    val createdAtMillis: Long = 0L
)

data class AuditLogEntry(
    val id: String = "",
    val shopId: String = ShopSettings.DEFAULT_SHOP_ID,
    val action: String = "",
    val details: String = "",
    val actorRole: String = UserRole.OWNER.name,
    val createdAtMillis: Long = 0L
)

data class CartItem(
    val product: Product,
    val quantity: Double, // net kg (3 decimals) for weight-based items, else pcs/set/box/litre
    val unitRatePaise: Long,
    val itemDiscountPaise: Long = 0L,
    val variantId: String = "",
    val variantName: String = "",
    val weightEntriesKg: List<Double> = emptyList(),
    val tareWeightKg: Double = 0.0,
    val serialNumber: String = ""
) {
    val lineKey: String get() = "${product.id}::$variantId::${serialNumber.trim()}"
    fun displayName(): String =
        if (variantName.isNotBlank()) "${product.name} — $variantName" else product.name
}

// --- JSON Backup DTOs (version 2: integer paise, warranty/serial, audit logs) ---

@Serializable
data class BackupCategory(
    val id: String,
    val name: String,
    val sortOrder: Int
)

@Serializable
data class BackupSubcategory(
    val id: String,
    val categoryId: String,
    val name: String
)

@Serializable
data class BackupProduct(
    val id: String,
    val name: String,
    val kannadaName: String = "",
    val categoryId: String,
    val categoryName: String,
    val subcategoryId: String = "",
    val subcategoryName: String = "",
    val unit: String,
    val retailRatePaise: Long,
    val wholesaleRatePaise: Long = 0L,
    val regularRatePaise: Long = 0L,
    val specialRatePaise: Long = 0L,
    val purchaseCostPaise: Long = 0L,
    val hsnCode: String = "",
    val gstRate: Double = 0.0,
    val barcode: String = "",
    val warrantyMonths: Int = 0,
    val trackStock: Boolean = true,
    val currentStock: Double = 0.0,
    val purchasedStock: Double = 0.0,
    val soldStock: Double = 0.0,
    val lowStockThreshold: Double = 5.0,
    val active: Boolean = true,
    val varieties: List<ProductVariant> = emptyList()
)

@Serializable
data class BackupCustomer(
    val id: String,
    val name: String,
    val mobile: String = "",
    val address: String = "",
    val priceTier: String = "RETAIL",
    val totalPurchasesPaise: Long = 0L,
    val totalPaidPaise: Long = 0L,
    val outstandingUdariPaise: Long = 0L
)

@Serializable
data class BackupInvoice(
    val id: String,
    val invoiceNumber: String,
    val idempotencyKey: String,
    val deviceCode: String,
    val createdByRole: String = UserRole.OWNER.name,
    val customerId: String = "",
    val customerName: String,
    val customerMobile: String = "",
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
    val items: List<InvoiceLineItem>,
    val cancelReason: String = "",
    val createdAtMillis: Long
)

@Serializable
data class BackupPayment(
    val id: String,
    val invoiceId: String,
    val invoiceNumber: String,
    val customerId: String = "",
    val customerName: String,
    val method: String,
    val amountPaise: Long,
    val upiConfirmed: Boolean,
    val collectedByRole: String = UserRole.OWNER.name,
    val note: String = "",
    val isReversal: Boolean = false,
    val createdAtMillis: Long
)

@Serializable
data class BackupUdari(
    val id: String,
    val customerId: String,
    val customerName: String,
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val entryType: String,
    val amountPaise: Long,
    val method: String = "",
    val note: String = "",
    val recordedByRole: String = UserRole.OWNER.name,
    val createdAtMillis: Long
)

@Serializable
data class BackupStockAdjustment(
    val id: String,
    val productId: String,
    val productName: String,
    val adjustmentType: String,
    val delta: Double,
    val reason: String,
    val recordedByRole: String = UserRole.OWNER.name,
    val createdAtMillis: Long
)

@Serializable
data class BackupAuditLog(
    val id: String,
    val action: String,
    val details: String,
    val actorRole: String = UserRole.OWNER.name,
    val createdAtMillis: Long
)

@Serializable
data class BackupSettings(
    val shopNameEn: String,
    val shopNameKn: String,
    val address: String,
    val contacts: String,
    val gstin: String,
    val defaultGstEnabled: Boolean,
    val includeKannadaOnInvoice: Boolean,
    val weightPrecision: Int,
    val roundingMode: String,
    val ownerUpiId: String = "",
    val ownerUpiName: String = "",
    val shopQrLabel: String = "",
    val maxStaffDiscountPercent: Int = 10,
    val autoLockMinutes: Int = 5,
    val uiLanguage: String = AppLanguage.ENGLISH.name
)

@Serializable
data class ShopBackupPayload(
    val version: Int = 2,
    val exportedAtMillis: Long,
    val shopId: String,
    val settings: BackupSettings,
    val categories: List<BackupCategory>,
    val subcategories: List<BackupSubcategory>,
    val products: List<BackupProduct>,
    val customers: List<BackupCustomer>,
    val invoices: List<BackupInvoice>,
    val payments: List<BackupPayment>,
    val udariLedger: List<BackupUdari>,
    val stockAdjustments: List<BackupStockAdjustment>,
    val auditLogs: List<BackupAuditLog> = emptyList()
)
