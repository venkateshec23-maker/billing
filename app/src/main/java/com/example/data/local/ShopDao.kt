package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ShopDao {

    @Query("SELECT * FROM shop_settings WHERE shopId = :shopId LIMIT 1")
    fun observeSettings(shopId: String): Flow<LocalShopSettingsEntity?>

    @Query("SELECT * FROM shop_settings WHERE shopId = :shopId LIMIT 1")
    suspend fun getSettingsSync(shopId: String): LocalShopSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: LocalShopSettingsEntity)

    @Query("SELECT * FROM categories WHERE shopId = :shopId ORDER BY sortOrder ASC, name ASC")
    fun observeCategories(shopId: String): Flow<List<LocalCategoryEntity>>

    @Query("SELECT * FROM categories WHERE shopId = :shopId")
    suspend fun getCategoriesSync(shopId: String): List<LocalCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(items: List<LocalCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(item: LocalCategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategoryById(id: String)

    @Query("SELECT * FROM subcategories WHERE shopId = :shopId ORDER BY name ASC")
    fun observeSubcategories(shopId: String): Flow<List<LocalSubcategoryEntity>>

    @Query("SELECT * FROM subcategories WHERE shopId = :shopId")
    suspend fun getSubcategoriesSync(shopId: String): List<LocalSubcategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubcategories(items: List<LocalSubcategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubcategory(item: LocalSubcategoryEntity)

    @Query("DELETE FROM subcategories WHERE id = :id")
    suspend fun deleteSubcategoryById(id: String)

    @Query("SELECT * FROM products WHERE shopId = :shopId ORDER BY name ASC")
    fun observeProducts(shopId: String): Flow<List<LocalProductEntity>>

    @Query("SELECT * FROM products WHERE shopId = :shopId")
    suspend fun getProductsSync(shopId: String): List<LocalProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: String): LocalProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(items: List<LocalProductEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(item: LocalProductEntity)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProductById(id: String)

    @Query("SELECT * FROM customers WHERE shopId = :shopId ORDER BY name ASC")
    fun observeCustomers(shopId: String): Flow<List<LocalCustomerEntity>>

    @Query("SELECT * FROM customers WHERE shopId = :shopId")
    suspend fun getCustomersSync(shopId: String): List<LocalCustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: String): LocalCustomerEntity?

    @Query("SELECT * FROM customers WHERE shopId = :shopId AND mobile = :mobile LIMIT 1")
    suspend fun getCustomerByMobile(shopId: String, mobile: String): LocalCustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomers(items: List<LocalCustomerEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomer(item: LocalCustomerEntity)

    @Query("SELECT * FROM invoices WHERE shopId = :shopId ORDER BY createdAtMillis DESC")
    fun observeInvoices(shopId: String): Flow<List<LocalInvoiceEntity>>

    @Query("SELECT * FROM invoices WHERE shopId = :shopId")
    suspend fun getInvoicesSync(shopId: String): List<LocalInvoiceEntity>

    @Query("SELECT * FROM invoices WHERE id = :id LIMIT 1")
    suspend fun getInvoiceById(id: String): LocalInvoiceEntity?

    @Query("SELECT * FROM invoices WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getInvoiceByIdempotencyKey(key: String): LocalInvoiceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvoices(items: List<LocalInvoiceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvoice(item: LocalInvoiceEntity)

    @Query("SELECT * FROM payments WHERE shopId = :shopId ORDER BY createdAtMillis DESC")
    fun observePayments(shopId: String): Flow<List<LocalPaymentEntity>>

    @Query("SELECT * FROM payments WHERE shopId = :shopId")
    suspend fun getPaymentsSync(shopId: String): List<LocalPaymentEntity>

    @Query("SELECT * FROM payments WHERE invoiceId = :invoiceId")
    suspend fun getPaymentsForInvoice(invoiceId: String): List<LocalPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayments(items: List<LocalPaymentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayment(item: LocalPaymentEntity)

    @Query("SELECT * FROM udari_ledger WHERE shopId = :shopId ORDER BY createdAtMillis DESC")
    fun observeUdariLedger(shopId: String): Flow<List<LocalUdariEntity>>

    @Query("SELECT * FROM udari_ledger WHERE shopId = :shopId")
    suspend fun getUdariSync(shopId: String): List<LocalUdariEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUdariEntries(items: List<LocalUdariEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUdariEntry(item: LocalUdariEntity)

    @Query("SELECT * FROM stock_adjustments WHERE shopId = :shopId ORDER BY createdAtMillis DESC")
    fun observeStockAdjustments(shopId: String): Flow<List<LocalStockAdjustmentEntity>>

    @Query("SELECT * FROM stock_adjustments WHERE shopId = :shopId")
    suspend fun getStockAdjustmentsSync(shopId: String): List<LocalStockAdjustmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStockAdjustments(items: List<LocalStockAdjustmentEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStockAdjustment(item: LocalStockAdjustmentEntity)

    @Query("SELECT * FROM audit_logs WHERE shopId = :shopId ORDER BY createdAtMillis DESC")
    fun observeAuditLogs(shopId: String): Flow<List<LocalAuditLogEntity>>

    @Query("SELECT * FROM audit_logs WHERE shopId = :shopId ORDER BY createdAtMillis DESC")
    suspend fun getAuditLogsSync(shopId: String): List<LocalAuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLogs(items: List<LocalAuditLogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLog(item: LocalAuditLogEntity)

    @Query("DELETE FROM categories WHERE shopId = :shopId")
    suspend fun deleteAllCategoriesForShop(shopId: String)

    @Query("DELETE FROM subcategories WHERE shopId = :shopId")
    suspend fun deleteAllSubcategoriesForShop(shopId: String)

    @Query("DELETE FROM products WHERE shopId = :shopId")
    suspend fun deleteAllProductsForShop(shopId: String)

    @Query("DELETE FROM customers WHERE shopId = :shopId")
    suspend fun deleteAllCustomersForShop(shopId: String)

    @Query("DELETE FROM invoices WHERE shopId = :shopId")
    suspend fun deleteAllInvoicesForShop(shopId: String)

    @Query("DELETE FROM payments WHERE shopId = :shopId")
    suspend fun deleteAllPaymentsForShop(shopId: String)

    @Query("DELETE FROM udari_ledger WHERE shopId = :shopId")
    suspend fun deleteAllUdariForShop(shopId: String)

    @Query("DELETE FROM stock_adjustments WHERE shopId = :shopId")
    suspend fun deleteAllStockAdjustmentsForShop(shopId: String)

    @Query("DELETE FROM audit_logs WHERE shopId = :shopId")
    suspend fun deleteAllAuditLogsForShop(shopId: String)

    @Transaction
    suspend fun saveFinalizedBillAtomic(
        invoice: LocalInvoiceEntity,
        updatedProducts: List<LocalProductEntity>,
        updatedCustomer: LocalCustomerEntity?,
        payments: List<LocalPaymentEntity>,
        udariEntry: LocalUdariEntity?
    ) {
        upsertInvoice(invoice)
        if (updatedProducts.isNotEmpty()) upsertProducts(updatedProducts)
        if (updatedCustomer != null) upsertCustomer(updatedCustomer)
        if (payments.isNotEmpty()) upsertPayments(payments)
        if (udariEntry != null) upsertUdariEntry(udariEntry)
    }

    @Transaction
    suspend fun recordRepaymentAtomic(
        updatedInvoice: LocalInvoiceEntity?,
        updatedCustomer: LocalCustomerEntity,
        payment: LocalPaymentEntity?,
        udariEntry: LocalUdariEntity
    ) {
        if (updatedInvoice != null) upsertInvoice(updatedInvoice)
        upsertCustomer(updatedCustomer)
        if (payment != null) upsertPayment(payment)
        upsertUdariEntry(udariEntry)
    }

    @Transaction
    suspend fun cancelInvoiceAtomic(
        cancelledInvoice: LocalInvoiceEntity,
        restoredProducts: List<LocalProductEntity>,
        updatedCustomer: LocalCustomerEntity?,
        reversalPayments: List<LocalPaymentEntity>,
        reversalUdariEntry: LocalUdariEntity?,
        auditLog: LocalAuditLogEntity
    ) {
        upsertInvoice(cancelledInvoice)
        if (restoredProducts.isNotEmpty()) upsertProducts(restoredProducts)
        if (updatedCustomer != null) upsertCustomer(updatedCustomer)
        // Reversals are appended as separate records; original payments are never deleted
        if (reversalPayments.isNotEmpty()) upsertPayments(reversalPayments)
        if (reversalUdariEntry != null) upsertUdariEntry(reversalUdariEntry)
        upsertAuditLog(auditLog)
    }

    @Transaction
    suspend fun restoreBackupAtomic(
        shopId: String,
        settings: LocalShopSettingsEntity,
        categories: List<LocalCategoryEntity>,
        subcategories: List<LocalSubcategoryEntity>,
        products: List<LocalProductEntity>,
        customers: List<LocalCustomerEntity>,
        invoices: List<LocalInvoiceEntity>,
        payments: List<LocalPaymentEntity>,
        udariEntries: List<LocalUdariEntity>,
        stockAdjustments: List<LocalStockAdjustmentEntity>,
        auditLogs: List<LocalAuditLogEntity>
    ) {
        deleteAllCategoriesForShop(shopId)
        deleteAllSubcategoriesForShop(shopId)
        deleteAllProductsForShop(shopId)
        deleteAllCustomersForShop(shopId)
        deleteAllInvoicesForShop(shopId)
        deleteAllPaymentsForShop(shopId)
        deleteAllUdariForShop(shopId)
        deleteAllStockAdjustmentsForShop(shopId)
        deleteAllAuditLogsForShop(shopId)

        upsertSettings(settings)
        if (categories.isNotEmpty()) upsertCategories(categories)
        if (subcategories.isNotEmpty()) upsertSubcategories(subcategories)
        if (products.isNotEmpty()) upsertProducts(products)
        if (customers.isNotEmpty()) upsertCustomers(customers)
        if (invoices.isNotEmpty()) upsertInvoices(invoices)
        if (payments.isNotEmpty()) upsertPayments(payments)
        if (udariEntries.isNotEmpty()) upsertUdariEntries(udariEntries)
        if (stockAdjustments.isNotEmpty()) upsertStockAdjustments(stockAdjustments)
        if (auditLogs.isNotEmpty()) upsertAuditLogs(auditLogs)
    }
}
