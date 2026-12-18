package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.serialization.Serializable

enum class UserRole { OWNER, STAFF }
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
enum class SyncState { SYNCED, PENDING, CONFLICT }

inline fun <reified T : Enum<T>> safeEnum(raw: String?, fallback: T): T {
    if (raw.isNullOrBlank()) return fallback
    return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: fallback
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val activeShopId: String = "",
    val role: String = UserRole.OWNER.name,
    val deviceCode: String = DeviceCode.D1.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShopWorkspace(
    @DocumentId val id: String = "",
    val name: String = "Shree Sai Steels and Gifts",
    val ownerUid: String = "",
    val joinCode: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShopSettings(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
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
    val pinHash: String = "",
    val pinSalt: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Category(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val sortOrder: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Subcategory(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val categoryId: String = "",
    val name: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
@Serializable
data class ProductVariant(
    val id: String = "",
    val name: String = "",
    val retailRate: Double = 0.0,
    val wholesaleRate: Double = 0.0,
    val regularRate: Double = 0.0,
    val specialRate: Double = 0.0,
    val purchaseCost: Double = 0.0,
    val barcode: String = "",
    val active: Boolean = true
) {
    fun rateForTier(tier: PriceTier): Double = when (tier) {
        PriceTier.RETAIL -> retailRate
        PriceTier.WHOLESALE -> if (wholesaleRate > 0.0) wholesaleRate else retailRate
        PriceTier.REGULAR -> if (regularRate > 0.0) regularRate else retailRate
        PriceTier.SPECIAL -> if (specialRate > 0.0) specialRate else retailRate
    }
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val kannadaName: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val subcategoryId: String = "",
    val subcategoryName: String = "",
    val unit: String = "kg",
    val retailRate: Double = 0.0,
    val wholesaleRate: Double = 0.0,
    val regularRate: Double = 0.0,
    val specialRate: Double = 0.0,
    val purchaseCost: Double = 0.0,
    val hsnCode: String = "",
    val gstRate: Double = 0.0,
    val barcode: String = "",
    val varieties: List<ProductVariant> = emptyList(),
    val trackStock: Boolean = true,
    val currentStock: Double = 0.0,
    val purchasedStock: Double = 0.0,
    val soldStock: Double = 0.0,
    val lowStockThreshold: Double = 5.0,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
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

    fun rateForTier(tier: PriceTier): Double = when (tier) {
        PriceTier.RETAIL -> retailRate
        PriceTier.WHOLESALE -> if (wholesaleRate > 0.0) wholesaleRate else retailRate
        PriceTier.REGULAR -> if (regularRate > 0.0) regularRate else retailRate
        PriceTier.SPECIAL -> if (specialRate > 0.0) specialRate else retailRate
    }

    fun rateForTier(tier: PriceTier, variantId: String?): Double {
        val v = findVariant(variantId)
        return if (v != null) v.rateForTier(tier) else rateForTier(tier)
    }

    fun hasMultipleRates(): Boolean = effectiveVarieties().size > 1

    fun minActiveRate(tier: PriceTier): Double {
        val activeVars = effectiveVarieties()
        if (activeVars.isEmpty()) return rateForTier(tier)
        return activeVars.minOf { it.rateForTier(tier) }
    }

    fun maxActiveRate(tier: PriceTier): Double {
        val activeVars = effectiveVarieties()
        if (activeVars.isEmpty()) return rateForTier(tier)
        return activeVars.maxOf { it.rateForTier(tier) }
    }

    fun isWeightUnit(): Boolean {
        val u = unit.trim().lowercase()
        return u == "kg" || u == "g" || u == "gram" || u == "grams"
    }
}

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val mobile: String = "",
    val address: String = "",
    val priceTier: String = PriceTier.RETAIL.name,
    val totalPurchases: Double = 0.0,
    val totalPaid: Double = 0.0,
    val outstandingUdari: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Serializable
data class InvoiceLineItem(
    val productId: String = "",
    val productName: String = "",
    val kannadaName: String = "",
    val categoryName: String = "",
    val unit: String = "kg",
    val quantity: Double = 0.0,
    val rate: Double = 0.0,
    val itemDiscount: Double = 0.0,
    val hsnCode: String = "",
    val gstRate: Double = 0.0,
    val taxableValue: Double = 0.0,
    val cgstAmount: Double = 0.0,
    val sgstAmount: Double = 0.0,
    val igstAmount: Double = 0.0,
    val lineTotal: Double = 0.0,
    val purchaseCostSnapshot: Double = 0.0,
    val variantId: String = "",
    val variantName: String = "",
    val weightBreakdown: String = "",
    val tareWeightKg: Double = 0.0
) {
    fun displayName(): String =
        if (variantName.isNotBlank()) "$productName — $variantName" else productName
}

@Keep
@IgnoreExtraProperties
data class Invoice(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val invoiceNumber: String = "",
    val idempotencyKey: String = "",
    val deviceCode: String = DeviceCode.D1.name,
    val createdByUid: String = "",
    val createdByName: String = "",
    val customerId: String = "",
    val customerName: String = "Walk-in Customer",
    val customerMobile: String = "",
    val priceTier: String = PriceTier.RETAIL.name,
    val gstInvoice: Boolean = false,
    val interstate: Boolean = false,
    val taxInclusive: Boolean = false,
    val draft: Boolean = false,
    val subtotal: Double = 0.0,
    val itemDiscountsTotal: Double = 0.0,
    val billDiscount: Double = 0.0,
    val taxableValue: Double = 0.0,
    val cgstTotal: Double = 0.0,
    val sgstTotal: Double = 0.0,
    val igstTotal: Double = 0.0,
    val grandTotal: Double = 0.0,
    val cashPaid: Double = 0.0,
    val upiPaid: Double = 0.0,
    val paidAmount: Double = 0.0,
    val balanceAmount: Double = 0.0,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val paymentStatus: String = PaymentStatus.PAID.name,
    val upiConfirmed: Boolean = false,
    val items: List<InvoiceLineItem> = emptyList(),
    val cancelReason: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val method: String = "CASH",
    val amount: Double = 0.0,
    val upiConfirmed: Boolean = false,
    val collectedByUid: String = "",
    val note: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UdariEntry(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val customerId: String = "",
    val customerName: String = "",
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val entryType: String = UdariEntryType.CREDIT_DEBIT.name,
    val amount: Double = 0.0,
    val method: String = "",
    val note: String = "",
    val recordedByUid: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StockAdjustment(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val productId: String = "",
    val productName: String = "",
    val adjustmentType: String = AdjustmentType.PURCHASE.name,
    val delta: Double = 0.0,
    val reason: String = "",
    val recordedByUid: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val action: String = "",
    val details: String = "",
    val actorUid: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class CartItem(
    val product: Product,
    val quantity: Double, // in product's billing unit (net kg if weight-based, else pcs/box/set/litre)
    val unitRate: Double,
    val itemDiscount: Double = 0.0,
    val variantId: String = "",
    val variantName: String = "",
    val weightEntriesKg: List<Double> = emptyList(),
    val tareWeightKg: Double = 0.0
) {
    val lineKey: String get() = "${product.id}::$variantId"
    fun displayName(): String =
        if (variantName.isNotBlank()) "${product.name} — $variantName" else product.name
}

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
    val retailRate: Double,
    val wholesaleRate: Double,
    val regularRate: Double,
    val specialRate: Double,
    val purchaseCost: Double = 0.0,
    val hsnCode: String = "",
    val gstRate: Double = 0.0,
    val barcode: String = "",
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
    val totalPurchases: Double = 0.0,
    val totalPaid: Double = 0.0,
    val outstandingUdari: Double = 0.0
)

@Serializable
data class BackupInvoice(
    val id: String,
    val invoiceNumber: String,
    val idempotencyKey: String,
    val deviceCode: String,
    val customerId: String = "",
    val customerName: String,
    val customerMobile: String = "",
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
    val amount: Double,
    val upiConfirmed: Boolean,
    val note: String = "",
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
    val amount: Double,
    val method: String = "",
    val note: String = "",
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
    val shopQrLabel: String = ""
)

@Serializable
data class ShopBackupPayload(
    val version: Int = 1,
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
    val stockAdjustments: List<BackupStockAdjustment>
)
