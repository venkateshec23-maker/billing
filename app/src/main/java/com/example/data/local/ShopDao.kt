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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLogs(items: List<LocalAuditLogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLog(item: LocalAuditLogEntity)

    @Query("SELECT * FROM pending_sync_outbox WHERE shopId = :shopId ORDER BY createdAtMillis ASC")
    fun observeOutbox(shopId: String): Flow<List<PendingSyncEntity>>

    @Query("SELECT * FROM pending_sync_outbox WHERE shopId = :shopId ORDER BY createdAtMillis ASC")
    suspend fun getPendingOutboxSync(shopId: String): List<PendingSyncEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueOutbox(entry: PendingSyncEntity)

    @Query("DELETE FROM pending_sync_outbox WHERE id = :id")
    suspend fun deleteOutboxById(id: String)

    @Query("SELECT * FROM sync_conflicts WHERE shopId = :shopId AND resolved = 0 ORDER BY createdAtMillis DESC")
    fun observeConflicts(shopId: String): Flow<List<SyncConflictEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConflict(conflict: SyncConflictEntity)

    @Query("UPDATE sync_conflicts SET resolved = 1 WHERE id = :id")
    suspend fun markConflictResolved(id: String)

    @Transaction
    suspend fun saveFinalizedBillAtomic(
        invoice: LocalInvoiceEntity,
        updatedProducts: List<LocalProductEntity>,
        updatedCustomer: LocalCustomerEntity?,
        payments: List<LocalPaymentEntity>,
        udariEntry: LocalUdariEntity?,
        outboxEntry: PendingSyncEntity
    ) {
        upsertInvoice(invoice)
        if (updatedProducts.isNotEmpty()) upsertProducts(updatedProducts)
        if (updatedCustomer != null) upsertCustomer(updatedCustomer)
        if (payments.isNotEmpty()) upsertPayments(payments)
        if (udariEntry != null) upsertUdariEntry(udariEntry)
        enqueueOutbox(outboxEntry)
    }

    @Transaction
    suspend fun recordRepaymentAtomic(
        updatedInvoice: LocalInvoiceEntity?,
        updatedCustomer: LocalCustomerEntity,
        payment: LocalPaymentEntity?,
        udariEntry: LocalUdariEntity,
        outboxEntry: PendingSyncEntity
    ) {
        if (updatedInvoice != null) upsertInvoice(updatedInvoice)
        upsertCustomer(updatedCustomer)
        if (payment != null) upsertPayment(payment)
        upsertUdariEntry(udariEntry)
        enqueueOutbox(outboxEntry)
    }

    @Transaction
    suspend fun cancelInvoiceAtomic(
        cancelledInvoice: LocalInvoiceEntity,
        restoredProducts: List<LocalProductEntity>,
        updatedCustomer: LocalCustomerEntity?,
        reversalEntry: LocalUdariEntity?,
        auditLog: LocalAuditLogEntity,
        outboxEntry: PendingSyncEntity
    ) {
        upsertInvoice(cancelledInvoice)
        if (restoredProducts.isNotEmpty()) upsertProducts(restoredProducts)
        if (updatedCustomer != null) upsertCustomer(updatedCustomer)
        if (reversalEntry != null) upsertUdariEntry(reversalEntry)
        upsertAuditLog(auditLog)
        enqueueOutbox(outboxEntry)
    }
}
