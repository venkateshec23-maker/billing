package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.*
import com.example.domain.BillingCalculator
import com.example.domain.PinSecurity
import com.example.model.*
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Serializable
private data class OutboxFinalizeInvoicePayload(
    val invoiceId: String,
    val memberUids: List<String>,
    val ownerUid: String,
    val productDeductions: Map<String, Double>,
    val customerId: String,
    val grandTotal: Double,
    val paidAmount: Double,
    val balanceAmount: Double,
    val paymentIds: List<String>,
    val udariEntryId: String?
)

@Serializable
private data class OutboxRepaymentPayload(
    val invoiceId: String?,
    val customerId: String,
    val paymentId: String?,
    val udariEntryId: String,
    val amount: Double,
    val method: String
)

@Serializable
private data class OutboxCancelInvoicePayload(
    val invoiceId: String,
    val cancelReason: String,
    val productRestorations: Map<String, Double>,
    val customerId: String,
    val grandTotal: Double,
    val balanceReversed: Double,
    val reversalEntryId: String?,
    val auditLogId: String
)

@Serializable
private data class OutboxStockAdjustPayload(
    val adjustmentId: String,
    val productId: String,
    val newCurrentStock: Double,
    val newPurchasedStock: Double
)

class ShopRepository(
    private val db: FirebaseFirestore,
    private val dao: ShopDao,
    private val prefs: LocalPreferences,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        dao = AppDatabase.getInstance(context).shopDao(),
        prefs = LocalPreferences(context.applicationContext)
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private var syncJob: Job? = null

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing shop data.")
    }

    val activeShopIdFlow: Flow<String> = prefs.activeShopId
    val deviceCodeFlow: Flow<String> = prefs.deviceCode
    val lastBackupMillisFlow: Flow<Long> = prefs.lastBackupMillis
    val shopQrUriFlow: Flow<String> = prefs.shopQrUri
    val productImagesFlow: Flow<Map<String, String>> = prefs.productImagesMap
    val pinLockEnabledFlow: Flow<Boolean> = prefs.pinLockEnabled
    val scannedUpiInfoFlow: Flow<Pair<String, String>> = prefs.scannedUpiInfo

    fun observeSettings(shopId: String): Flow<ShopSettings> =
        dao.observeSettings(shopId).map { it?.toDomain() ?: ShopSettings(shopId = shopId) }

    fun observeCategories(shopId: String): Flow<List<Category>> =
        dao.observeCategories(shopId).map { list -> list.map { it.toDomain() } }

    fun observeSubcategories(shopId: String): Flow<List<Subcategory>> =
        dao.observeSubcategories(shopId).map { list -> list.map { it.toDomain() } }

    fun observeProducts(shopId: String): Flow<List<Product>> =
        dao.observeProducts(shopId).map { list -> list.map { it.toDomain() } }

    fun observeCustomers(shopId: String): Flow<List<Customer>> =
        dao.observeCustomers(shopId).map { list -> list.map { it.toDomain() } }

    fun observeInvoices(shopId: String): Flow<List<Invoice>> =
        dao.observeInvoices(shopId).map { list -> list.map { it.toDomain() } }

    fun observePayments(shopId: String): Flow<List<PaymentRecord>> =
        dao.observePayments(shopId).map { list -> list.map { it.toDomain() } }

    fun observeUdariLedger(shopId: String): Flow<List<UdariEntry>> =
        dao.observeUdariLedger(shopId).map { list -> list.map { it.toDomain() } }

    fun observeStockAdjustments(shopId: String): Flow<List<StockAdjustment>> =
        dao.observeStockAdjustments(shopId).map { list -> list.map { it.toDomain() } }

    fun observeAuditLogs(shopId: String): Flow<List<AuditLogEntry>> =
        dao.observeAuditLogs(shopId).map { list -> list.map { it.toDomain() } }

    fun observeOutboxCount(shopId: String): Flow<Int> =
        dao.observeOutbox(shopId).map { it.size }

    fun observeConflicts(shopId: String): Flow<List<SyncConflictEntity>> =
        dao.observeConflicts(shopId)

    suspend fun loadOrBootstrapUserProfile(): Result<UserProfile?> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val snap = db.collection("users").document(uid).get().await()
            val profile = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (profile != null && profile.activeShopId.isNotBlank()) {
                prefs.setActiveShopId(profile.activeShopId)
                prefs.setDeviceCode(profile.deviceCode.ifBlank { "D1" })
            }
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            // Fallback to cached activeShopId if offline
            val cachedShop = prefs.activeShopId.first()
            if (cachedShop.isNotBlank()) {
                val cachedCode = prefs.deviceCode.first()
                Result.success(
                    UserProfile(
                        id = uid,
                        userId = uid,
                        email = auth.currentUser?.email.orEmpty(),
                        displayName = auth.currentUser?.displayName ?: "Shop Member",
                        activeShopId = cachedShop,
                        role = UserRole.OWNER.name,
                        deviceCode = cachedCode
                    )
                )
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun observeWorkspaceInfo(shopId: String): Result<ShopWorkspace?> {
        val path = "shops/$shopId"
        return try {
            requireUserId()
            val snap = db.collection("shops").document(shopId).get().await()
            Result.success(snap.toObject(ShopWorkspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createShopWorkspace(
        deviceCode: DeviceCode,
        initialPin: String
    ): Result<UserProfile> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val shopId = "shop_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val joinCode = "SAI" + UUID.randomUUID().toString().replace("-", "").uppercase().take(4)
        return try {
            val workspaceData = mapOf(
                "name" to "Shree Sai Steels and Gifts",
                "ownerUid" to uid,
                "joinCode" to joinCode,
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("shops").document(shopId).set(workspaceData).await()

            val inviteData = mapOf(
                "joinCode" to joinCode,
                "shopId" to shopId,
                "ownerUid" to uid,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("shop_invites").document(joinCode).set(inviteData).await()

            val salt = if (initialPin.isNotBlank()) PinSecurity.generateSalt() else ""
            val hash = if (initialPin.isNotBlank()) PinSecurity.hashPin(initialPin, salt) else ""
            val settings = ShopSettings(
                id = "config",
                shopId = shopId,
                ownerUid = uid,
                memberUids = listOf(uid),
                pinHash = hash,
                pinSalt = salt
            )
            saveSettingsRemoteAndLocal(settings, isCreate = true)
            seedDefaultCategoriesAndSubcategories(shopId, uid, listOf(uid))

            val profile = UserProfile(
                id = uid,
                userId = uid,
                email = user.email.orEmpty(),
                displayName = user.displayName ?: "Owner",
                activeShopId = shopId,
                role = UserRole.OWNER.name,
                deviceCode = deviceCode.name
            )
            upsertUserProfile(profile)
            prefs.setActiveShopId(shopId)
            prefs.setDeviceCode(deviceCode.name)
            prefs.setPinLockEnabled(initialPin.isNotBlank())
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "shops/$shopId")
            Result.failure(e)
        }
    }

    suspend fun joinShopByCode(
        joinCodeInput: String,
        deviceCode: DeviceCode
    ): Result<UserProfile> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val code = joinCodeInput.trim().uppercase()
        if (code.length < 4) return Result.failure(IllegalArgumentException("Enter valid Shop Join Code"))
        return try {
            val inviteSnap = db.collection("shop_invites").document(code).get().await()
            if (!inviteSnap.exists()) {
                return Result.failure(IllegalArgumentException("Shop Join Code not found"))
            }
            val shopId = inviteSnap.getString("shopId").orEmpty()
            val ownerUid = inviteSnap.getString("ownerUid").orEmpty()
            if (shopId.isBlank()) return Result.failure(IllegalStateException("Invalid invite record"))

            db.collection("shops").document(shopId).update(
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val role = if (uid == ownerUid) UserRole.OWNER.name else UserRole.STAFF.name
            val profile = UserProfile(
                id = uid,
                userId = uid,
                email = user.email.orEmpty(),
                displayName = user.displayName ?: "Staff Member",
                activeShopId = shopId,
                role = role,
                deviceCode = deviceCode.name
            )
            upsertUserProfile(profile)
            prefs.setActiveShopId(shopId)
            prefs.setDeviceCode(deviceCode.name)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "shop_invites/$code")
            Result.failure(e)
        }
    }

    suspend fun updateDeviceCode(profile: UserProfile, deviceCode: DeviceCode): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).update(
                mapOf("deviceCode" to deviceCode.name, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            prefs.setDeviceCode(deviceCode.name)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${profile.userId}")
            prefs.setDeviceCode(deviceCode.name)
            Result.failure(e)
        }
    }

    private suspend fun upsertUserProfile(profile: UserProfile) {
        val uid = requireUserId()
        val ref = db.collection("users").document(uid)
        val existing = ref.get().await()
        if (existing.exists()) {
            ref.update(
                mapOf(
                    "email" to profile.email,
                    "displayName" to profile.displayName,
                    "activeShopId" to profile.activeShopId,
                    "role" to profile.role,
                    "deviceCode" to profile.deviceCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            ref.set(
                mapOf(
                    "userId" to uid,
                    "email" to profile.email,
                    "displayName" to profile.displayName,
                    "activeShopId" to profile.activeShopId,
                    "role" to profile.role,
                    "deviceCode" to profile.deviceCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun seedDefaultCategoriesAndSubcategories(
        shopId: String,
        ownerUid: String,
        memberUids: List<String>
    ) {
        val defaults: List<Pair<String, List<String>>> = listOf(
            "STEEL" to listOf("Steel plates", "Steel glasses", "Steel vessels", "Steel containers", "Steel cookware", "Steel buckets"),
            "ALUMINIUM" to listOf("Aluminium vessels", "Aluminium kadai", "Aluminium plates", "Aluminium containers"),
            "BRASS" to listOf("Brass lamps", "Brass pooja items", "Brass vessels"),
            "COPPER" to listOf("Copper bottles", "Copper vessels", "Copper pooja items"),
            "HOME APPLIANCES" to listOf("Mixer grinders", "Induction stoves", "Electric kettles", "Rice cookers", "Other appliances"),
            "MIXER GRINDERS" to listOf("550W Mixers", "750W Mixers", "Jars & Spares"),
            "GIFT ARTICLES" to listOf("Wedding Gifts", "Dinner Sets", "Decorative Items"),
            "OTHER ITEMS" to listOf("Kitchen Tools", "Plastic & Storage", "Miscellaneous")
        )
        defaults.forEachIndexed { idx, (catName, subs) ->
            val catId = "cat_${idx}_${catName.lowercase().replace(" ", "_")}"
            val cat = Category(
                id = catId,
                shopId = shopId,
                ownerUid = ownerUid,
                memberUids = memberUids,
                name = catName,
                sortOrder = idx
            )
            dao.upsertCategory(cat.toEntity())
            db.collection("shops").document(shopId).collection("categories").document(catId)
                .set(
                    mapOf(
                        "shopId" to shopId,
                        "ownerUid" to ownerUid,
                        "memberUids" to memberUids,
                        "name" to catName,
                        "sortOrder" to idx,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            subs.forEachIndexed { sIdx, subName ->
                val subId = "sub_${idx}_${sIdx}"
                val sub = Subcategory(
                    id = subId,
                    shopId = shopId,
                    ownerUid = ownerUid,
                    memberUids = memberUids,
                    categoryId = catId,
                    name = subName
                )
                dao.upsertSubcategory(sub.toEntity())
                db.collection("shops").document(shopId).collection("subcategories").document(subId)
                    .set(
                        mapOf(
                            "shopId" to shopId,
                            "ownerUid" to ownerUid,
                            "memberUids" to memberUids,
                            "categoryId" to catId,
                            "name" to subName,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
        }
    }

    fun startRealtimeSync(scope: CoroutineScope, shopId: String, isOwner: Boolean) {
        syncJob?.cancel()
        val uid = auth.currentUser?.uid ?: return
        if (shopId.isBlank()) return

        syncJob = scope.launch(Dispatchers.IO) {
            val shopRef = db.collection("shops").document(shopId)

            // Sync shop workspace memberUids changes (if owner adds staff UIDs, backfill memberUids)
            launch {
                shopRef.snapshots()
                    .catch { err -> logFlowError(err, OperationType.GET, shopRef.path, uid) }
                    .collect { snap ->
                        val ws = snap.toObject(ShopWorkspace::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        if (ws != null && isOwner && ws.memberUids.size > 1) {
                            syncMemberUidsToSubcollections(shopId, ws.memberUids)
                        }
                    }
            }

            launch {
                shopRef.collection("settings").whereArrayContains("memberUids", uid).snapshots()
                    .catch { err -> logFlowError(err, OperationType.LIST, "${shopRef.path}/settings", uid) }
                    .collect { snap ->
                        snap.toObjects(ShopSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .firstOrNull()?.let {
                                dao.upsertSettings(it.toEntity())
                                prefs.setPinLockEnabled(it.pinHash.isNotBlank())
                            }
                    }
            }

            launch {
                shopRef.collection("categories").whereArrayContains("memberUids", uid).snapshots()
                    .catch { err -> logFlowError(err, OperationType.LIST, "${shopRef.path}/categories", uid) }
                    .collect { snap ->
                        val list = snap.toObjects(Category::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        dao.upsertCategories(list.map { it.toEntity() })
                    }
            }

            launch {
                shopRef.collection("subcategories").whereArrayContains("memberUids", uid).snapshots()
                    .catch { err -> logFlowError(err, OperationType.LIST, "${shopRef.path}/subcategories", uid) }
                    .collect { snap ->
                        val list = snap.toObjects(Subcategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        dao.upsertSubcategories(list.map { it.toEntity() })
                    }
            }

            launch {
                shopRef.collection("products").whereArrayContains("memberUids", uid).snapshots()
                    .catch { err -> logFlowError(err, OperationType.LIST, "${shopRef.path}/products", uid) }
                    .collect { snap ->
                        val pendingIds = dao.getPendingOutboxSync(shopId).map { it.entityId }.toSet()
                        val list = snap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .filter { it.id !in pendingIds }
                        dao.upsertProducts(list.map { it.toEntity() })
                    }
            }

            launch {
                shopRef.collection("customers").whereArrayContains("memberUids", uid).snapshots()
                    .catch { err -> logFlowError(err, OperationType.LIST, "${shopRef.path}/customers", uid) }
                    .collect { snap ->
                        val list = snap.toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        dao.upsertCustomers(list.map { it.toEntity() })
                    }
            }

            launch {
                shopRef.collection("invoices").whereArrayContains("memberUids", uid).snapshots()
                    .catch { err -> logFlowError(err, OperationType.LIST, "${shopRef.path}/invoices", uid) }
                    .collect { snap ->
                        val pendingIds = dao.getPendingOutboxSync(shopId).map { it.entityId }.toSet()
                        val list = snap.toObjects(Invoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .filter { it.id !in pendingIds }
                        dao.upsertInvoices(list.map { it.toEntity(SyncState.SYNCED) })
                    }
            }

            launch {
                shopRef.collection("payments").whereArrayContains("memberUids", uid).snapshots()
                    .catch { err -> logFlowError(err, OperationType.LIST, "${shopRef.path}/payments", uid) }
                    .collect { snap ->
                        val list = snap.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        dao.upsertPayments(list.map { it.toEntity() })
                    }
            }

            launch {
                shopRef.collection("udari_ledger").whereArrayContains("memberUids", uid).snapshots()
                    .catch { err -> logFlowError(err, OperationType.LIST, "${shopRef.path}/udari_ledger", uid) }
                    .collect { snap ->
                        val list = snap.toObjects(UdariEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        dao.upsertUdariEntries(list.map { it.toEntity() })
                    }
            }

            launch {
                shopRef.collection("stock_adjustments").whereArrayContains("memberUids", uid).snapshots()
                    .catch { err -> logFlowError(err, OperationType.LIST, "${shopRef.path}/stock_adjustments", uid) }
                    .collect { snap ->
                        val list = snap.toObjects(StockAdjustment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        dao.upsertStockAdjustments(list.map { it.toEntity() })
                    }
            }

            if (isOwner) {
                launch {
                    shopRef.collection("audit_logs").whereEqualTo("ownerUid", uid).snapshots()
                        .catch { err -> logFlowError(err, OperationType.LIST, "${shopRef.path}/audit_logs", uid) }
                        .collect { snap ->
                            val list = snap.toObjects(AuditLogEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            dao.upsertAuditLogs(list.map { it.toEntity() })
                        }
                }
            }

            // Initial flush of any pending offline outbox
            flushOutbox(shopId)
        }
    }

    fun stopRealtimeSync() {
        syncJob?.cancel()
        syncJob = null
    }

    private suspend fun syncMemberUidsToSubcollections(shopId: String, memberUids: List<String>) {
        val uid = auth.currentUser?.uid ?: return
        val shopRef = db.collection("shops").document(shopId)
        val collections = listOf("settings", "categories", "subcategories", "products", "customers", "invoices", "payments", "udari_ledger", "stock_adjustments")
        for (col in collections) {
            runCatching {
                val snaps = shopRef.collection(col).whereArrayContains("memberUids", uid).get().await()
                val batch = db.batch()
                var count = 0
                for (doc in snaps.documents) {
                    val cur = (doc.get("memberUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    if (!cur.containsAll(memberUids)) {
                        batch.update(doc.reference, "memberUids", memberUids)
                        count++
                    }
                }
                if (count > 0) batch.commit().await()
            }
        }
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreErr == null && error is CancellationException) throw error
        val ex = firestoreErr ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(ex, op, path)
        }
    }

    // --- SETTINGS & SECURITY ---

    suspend fun saveSettings(settings: ShopSettings): Result<Unit> {
        return try {
            val uid = requireUserId()
            val curMembers = dao.getSettingsSync(settings.shopId)?.let { decodeMembers(it.memberUidsJson) }
                ?.takeIf { it.isNotEmpty() } ?: listOf(uid)
            val resolved = settings.copy(
                id = "config",
                ownerUid = settings.ownerUid.ifBlank { uid },
                memberUids = curMembers
            )
            dao.upsertSettings(resolved.toEntity())
            prefs.setPinLockEnabled(resolved.pinHash.isNotBlank())
            enqueueAndTryFlush(
                shopId = resolved.shopId,
                op = "UPSERT_SETTINGS",
                entityId = "config",
                payloadJson = ""
            )
            saveSettingsRemoteAndLocal(resolved, isCreate = false)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "shops/${settings.shopId}/settings/config")
            Result.failure(e)
        }
    }

    private suspend fun saveSettingsRemoteAndLocal(settings: ShopSettings, isCreate: Boolean) {
        dao.upsertSettings(settings.toEntity())
        val ref = db.collection("shops").document(settings.shopId).collection("settings").document("config")
        val data = mutableMapOf<String, Any>(
            "shopId" to settings.shopId,
            "ownerUid" to settings.ownerUid,
            "memberUids" to settings.memberUids,
            "shopNameEn" to settings.shopNameEn.take(120),
            "shopNameKn" to settings.shopNameKn.take(120),
            "address" to settings.address.take(250),
            "contacts" to settings.contacts.take(100),
            "gstin" to settings.gstin.take(30),
            "defaultGstEnabled" to settings.defaultGstEnabled,
            "includeKannadaOnInvoice" to settings.includeKannadaOnInvoice,
            "weightPrecision" to settings.weightPrecision.coerceIn(0, 4),
            "roundingMode" to settings.roundingMode,
            "ownerUpiId" to settings.ownerUpiId.take(120),
            "ownerUpiName" to settings.ownerUpiName.take(120),
            "shopQrLabel" to settings.shopQrLabel.take(120),
            "pinHash" to settings.pinHash,
            "pinSalt" to settings.pinSalt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isCreate) {
            data["createdAt"] = FieldValue.serverTimestamp()
            ref.set(data).await()
        } else {
            val snap = ref.get().await()
            if (snap.exists()) ref.update(data).await()
            else {
                data["createdAt"] = FieldValue.serverTimestamp()
                ref.set(data).await()
            }
        }
    }

    suspend fun setShopQrImageUri(uri: String) = prefs.setShopQrUri(uri)
    suspend fun setScannedUpiInfo(upiId: String, payeeName: String) = prefs.setScannedUpiInfo(upiId, payeeName)
    suspend fun setProductImageUri(productId: String, uri: String) = prefs.setProductImageUri(productId, uri)

    // --- CATEGORIES & SUBCATEGORIES ---

    suspend fun saveCategory(shopId: String, existing: Category?, name: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotBlank()) { "Category name required" }
            val members = currentMembers(shopId, uid)
            val id = existing?.id?.takeIf { it.isNotBlank() } ?: "cat_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val sortOrder = existing?.sortOrder ?: (dao.getCategoriesSync(shopId).size + 1)
            val cat = Category(
                id = id,
                shopId = shopId,
                ownerUid = existing?.ownerUid?.ifBlank { uid } ?: uid,
                memberUids = members,
                name = cleanName,
                sortOrder = sortOrder
            )
            dao.upsertCategory(cat.toEntity())
            val ref = db.collection("shops").document(shopId).collection("categories").document(id)
            if (existing == null) {
                ref.set(
                    mapOf(
                        "shopId" to shopId,
                        "ownerUid" to cat.ownerUid,
                        "memberUids" to members,
                        "name" to cleanName,
                        "sortOrder" to sortOrder,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "name" to cleanName,
                        "sortOrder" to sortOrder,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "shops/$shopId/categories")
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(shopId: String, categoryId: String): Result<Unit> {
        return try {
            requireUserId()
            dao.deleteCategoryById(categoryId)
            db.collection("shops").document(shopId).collection("categories").document(categoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "shops/$shopId/categories/$categoryId")
            Result.failure(e)
        }
    }

    suspend fun saveSubcategory(shopId: String, categoryId: String, existing: Subcategory?, name: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotBlank()) { "Subcategory name required" }
            val members = currentMembers(shopId, uid)
            val id = existing?.id?.takeIf { it.isNotBlank() } ?: "sub_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val sub = Subcategory(
                id = id,
                shopId = shopId,
                ownerUid = existing?.ownerUid?.ifBlank { uid } ?: uid,
                memberUids = members,
                categoryId = categoryId,
                name = cleanName
            )
            dao.upsertSubcategory(sub.toEntity())
            val ref = db.collection("shops").document(shopId).collection("subcategories").document(id)
            if (existing == null) {
                ref.set(
                    mapOf(
                        "shopId" to shopId,
                        "ownerUid" to sub.ownerUid,
                        "memberUids" to members,
                        "categoryId" to categoryId,
                        "name" to cleanName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(mapOf("name" to cleanName, "updatedAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "shops/$shopId/subcategories")
            Result.failure(e)
        }
    }

    // --- PRODUCTS & INVENTORY ---

    suspend fun saveProduct(shopId: String, product: Product, isNew: Boolean, actorUid: String): Result<Product> {
        return try {
            val uid = requireUserId()
            val members = currentMembers(shopId, uid)
            val shopOwnerUid = dao.getSettingsSync(shopId)?.ownerUid?.ifBlank { uid } ?: uid
            val id = if (isNew || product.id.isBlank()) "prod_${UUID.randomUUID().toString().replace("-", "").take(12)}" else product.id
            val existingLocal = if (!isNew) dao.getProductById(id)?.toDomain() else null
            val normalizedVarieties = product.varieties
                .filter { it.name.isNotBlank() }
                .map { v ->
                    v.copy(
                        id = v.id.ifBlank { "var_${UUID.randomUUID().toString().replace("-", "").take(8)}" },
                        name = v.name.trim().take(80),
                        retailRate = v.retailRate.coerceAtLeast(0.0),
                        wholesaleRate = v.wholesaleRate.coerceAtLeast(0.0),
                        regularRate = v.regularRate.coerceAtLeast(0.0),
                        specialRate = v.specialRate.coerceAtLeast(0.0),
                        purchaseCost = v.purchaseCost.coerceAtLeast(0.0),
                        barcode = v.barcode.trim().take(64)
                    )
                }
            val resolved = product.copy(
                id = id,
                shopId = shopId,
                ownerUid = product.ownerUid.ifBlank { shopOwnerUid },
                memberUids = members,
                varieties = normalizedVarieties
            )
            dao.upsertProduct(resolved.toEntity())

            // Audit price/variety change if rate or varieties changed
            if (existingLocal != null && (
                    existingLocal.retailRate != resolved.retailRate ||
                    existingLocal.wholesaleRate != resolved.wholesaleRate ||
                    existingLocal.regularRate != resolved.regularRate ||
                    existingLocal.specialRate != resolved.specialRate ||
                    existingLocal.varieties != resolved.varieties
                )
            ) {
                val varSummary = if (resolved.varieties.isNotEmpty()) {
                    " | Varieties(${resolved.varieties.size}): " + resolved.varieties.take(4).joinToString(", ") { "${it.name}=₹${it.retailRate}" }
                } else ""
                recordAuditLog(
                    shopId = shopId,
                    ownerUid = resolved.ownerUid,
                    members = members,
                    action = "RATE_CHANGE",
                    details = "${resolved.name}: Retail ${existingLocal.retailRate} -> ${resolved.retailRate}, Wholesale ${existingLocal.wholesaleRate} -> ${resolved.wholesaleRate}$varSummary",
                    actorUid = actorUid
                )
            }

            enqueueAndTryFlush(shopId, "UPSERT_PRODUCT", id, "")
            Result.success(resolved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "shops/$shopId/products")
            Result.failure(e)
        }
    }

    suspend fun adjustStock(
        shopId: String,
        product: Product,
        adjustmentType: AdjustmentType,
        delta: Double,
        reason: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().ifBlank { adjustmentType.name }
            val newStock = (product.currentStock + delta).coerceAtLeast(0.0)
            val newPurchased = if (adjustmentType == AdjustmentType.PURCHASE || adjustmentType == AdjustmentType.OPENING) {
                (product.purchasedStock + delta.coerceAtLeast(0.0))
            } else {
                product.purchasedStock
            }
            val updatedProduct = product.copy(
                currentStock = BillingCalculator.roundToDecimals(newStock, 3),
                purchasedStock = BillingCalculator.roundToDecimals(newPurchased, 3)
            )
            val members = currentMembers(shopId, uid)
            val adjId = "adj_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val adj = StockAdjustment(
                id = adjId,
                shopId = shopId,
                ownerUid = product.ownerUid.ifBlank { uid },
                memberUids = members,
                productId = product.id,
                productName = product.name,
                adjustmentType = adjustmentType.name,
                delta = delta,
                reason = cleanReason,
                recordedByUid = uid,
                createdAtMillis = System.currentTimeMillis()
            )
            dao.upsertProduct(updatedProduct.toEntity())
            dao.upsertStockAdjustment(adj.toEntity())
            val payload = json.encodeToString(
                OutboxStockAdjustPayload(
                    adjustmentId = adjId,
                    productId = product.id,
                    newCurrentStock = updatedProduct.currentStock,
                    newPurchasedStock = updatedProduct.purchasedStock
                )
            )
            enqueueAndTryFlush(shopId, "STOCK_ADJUSTMENT", adjId, payload)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "shops/$shopId/stock_adjustments")
            Result.failure(e)
        }
    }

    // --- CUSTOMERS ---

    suspend fun saveCustomer(shopId: String, customer: Customer, isNew: Boolean): Result<Customer> {
        return try {
            val uid = requireUserId()
            val members = currentMembers(shopId, uid)
            val id = if (isNew || customer.id.isBlank()) "cust_${UUID.randomUUID().toString().replace("-", "").take(12)}" else customer.id
            val resolved = customer.copy(
                id = id,
                shopId = shopId,
                ownerUid = customer.ownerUid.ifBlank { uid },
                memberUids = members,
                name = customer.name.trim().take(120),
                mobile = customer.mobile.trim().take(20),
                address = customer.address.trim().take(250)
            )
            dao.upsertCustomer(resolved.toEntity())
            enqueueAndTryFlush(shopId, "UPSERT_CUSTOMER", id, "")
            Result.success(resolved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "shops/$shopId/customers")
            Result.failure(e)
        }
    }

    // --- BILLING, PAYMENTS & UDARI ---

    suspend fun generateNextInvoiceNumber(shopId: String, deviceCode: String): String {
        val seq = prefs.nextInvoiceSeq()
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        return "SSSG-$deviceCode-$datePart-${seq.toString().padStart(3, '0')}"
    }

    suspend fun finalizeOrSaveInvoice(
        shopId: String,
        invoiceDraft: Invoice,
        idempotencyKey: String
    ): Result<Invoice> {
        return try {
            val uid = requireUserId()
            // Prevent duplicate submission
            val existingByKey = dao.getInvoiceByIdempotencyKey(idempotencyKey)
            if (existingByKey != null && !existingByKey.draft) {
                return Result.success(existingByKey.toDomain())
            }

            val members = currentMembers(shopId, uid)
            val settings = dao.getSettingsSync(shopId)
            val ownerUid = settings?.ownerUid?.ifBlank { uid } ?: uid
            val nowMs = System.currentTimeMillis()
            val invId = invoiceDraft.id.ifBlank { "inv_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
            val finalInvoice = invoiceDraft.copy(
                id = invId,
                shopId = shopId,
                ownerUid = ownerUid,
                memberUids = members,
                idempotencyKey = idempotencyKey,
                createdByUid = uid,
                createdAtMillis = if (invoiceDraft.createdAtMillis > 0L) invoiceDraft.createdAtMillis else nowMs
            )

            val updatedProducts = mutableListOf<LocalProductEntity>()
            val productDeductions = mutableMapOf<String, Double>()
            if (!finalInvoice.draft) {
                for (line in finalInvoice.items) {
                    val prod = dao.getProductById(line.productId)?.toDomain() ?: continue
                    if (prod.trackStock) {
                        val nextStock = BillingCalculator.roundToDecimals(prod.currentStock - line.quantity, 3)
                        val nextSold = BillingCalculator.roundToDecimals(prod.soldStock + line.quantity, 3)
                        updatedProducts.add(prod.copy(currentStock = nextStock, soldStock = nextSold).toEntity())
                        productDeductions[prod.id] = line.quantity
                    }
                }
            }

            val payments = mutableListOf<LocalPaymentEntity>()
            if (!finalInvoice.draft) {
                if (finalInvoice.cashPaid > 0.0) {
                    payments.add(
                        PaymentRecord(
                            id = "pay_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            shopId = shopId,
                            ownerUid = ownerUid,
                            memberUids = members,
                            invoiceId = invId,
                            invoiceNumber = finalInvoice.invoiceNumber,
                            customerId = finalInvoice.customerId,
                            customerName = finalInvoice.customerName,
                            method = "CASH",
                            amount = finalInvoice.cashPaid,
                            upiConfirmed = true,
                            collectedByUid = uid,
                            note = "Bill Cash Payment",
                            createdAtMillis = nowMs
                        ).toEntity()
                    )
                }
                if (finalInvoice.upiPaid > 0.0) {
                    payments.add(
                        PaymentRecord(
                            id = "pay_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            shopId = shopId,
                            ownerUid = ownerUid,
                            memberUids = members,
                            invoiceId = invId,
                            invoiceNumber = finalInvoice.invoiceNumber,
                            customerId = finalInvoice.customerId,
                            customerName = finalInvoice.customerName,
                            method = "UPI",
                            amount = finalInvoice.upiPaid,
                            upiConfirmed = finalInvoice.upiConfirmed,
                            collectedByUid = uid,
                            note = "Bill UPI Payment",
                            createdAtMillis = nowMs
                        ).toEntity()
                    )
                }
            }

            var updatedCustomer: LocalCustomerEntity? = null
            var udariEntry: LocalUdariEntity? = null
            if (!finalInvoice.draft && finalInvoice.customerId.isNotBlank()) {
                val cust = dao.getCustomerById(finalInvoice.customerId)?.toDomain()
                if (cust != null) {
                    updatedCustomer = cust.copy(
                        totalPurchases = BillingCalculator.roundToDecimals(cust.totalPurchases + finalInvoice.grandTotal, 2),
                        totalPaid = BillingCalculator.roundToDecimals(cust.totalPaid + finalInvoice.paidAmount, 2),
                        outstandingUdari = BillingCalculator.roundToDecimals(cust.outstandingUdari + finalInvoice.balanceAmount, 2)
                    ).toEntity()
                    if (finalInvoice.balanceAmount > 0.0) {
                        udariEntry = UdariEntry(
                            id = "uda_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            shopId = shopId,
                            ownerUid = ownerUid,
                            memberUids = members,
                            customerId = cust.id,
                            customerName = cust.name,
                            invoiceId = invId,
                            invoiceNumber = finalInvoice.invoiceNumber,
                            entryType = UdariEntryType.CREDIT_DEBIT.name,
                            amount = finalInvoice.balanceAmount,
                            method = finalInvoice.paymentMethod,
                            note = "Udari balance on ${finalInvoice.invoiceNumber}",
                            recordedByUid = uid,
                            createdAtMillis = nowMs
                        ).toEntity()
                    }
                }
            }

            val outboxPayload = json.encodeToString(
                OutboxFinalizeInvoicePayload(
                    invoiceId = invId,
                    memberUids = members,
                    ownerUid = ownerUid,
                    productDeductions = productDeductions,
                    customerId = finalInvoice.customerId,
                    grandTotal = finalInvoice.grandTotal,
                    paidAmount = finalInvoice.paidAmount,
                    balanceAmount = finalInvoice.balanceAmount,
                    paymentIds = payments.map { it.id },
                    udariEntryId = udariEntry?.id
                )
            )
            val outboxId = "out_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val outboxEntry = PendingSyncEntity(
                id = outboxId,
                shopId = shopId,
                operationType = "FINALIZE_INVOICE",
                entityId = invId,
                payloadJson = outboxPayload,
                createdAtMillis = nowMs
            )

            dao.saveFinalizedBillAtomic(
                invoice = finalInvoice.toEntity(SyncState.PENDING),
                updatedProducts = updatedProducts,
                updatedCustomer = updatedCustomer,
                payments = payments,
                udariEntry = udariEntry,
                outboxEntry = outboxEntry
            )

            flushOutbox(shopId)
            Result.success(finalInvoice)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "shops/$shopId/invoices")
            Result.failure(e)
        }
    }

    suspend fun recordUdariRepayment(
        shopId: String,
        customer: Customer,
        invoice: Invoice?,
        amount: Double,
        method: String,
        upiConfirmed: Boolean,
        note: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amount > 0.0) { "Amount must be greater than 0" }
            if (method == "UPI" && !upiConfirmed) {
                return Result.failure(IllegalStateException("Confirm UPI receipt before recording payment"))
            }
            val nowMs = System.currentTimeMillis()
            val members = currentMembers(shopId, uid)
            val ownerUid = customer.ownerUid.ifBlank { uid }
            val safeAmount = BillingCalculator.roundToDecimals(amount, 2)

            val updatedInvoice = invoice?.let { inv ->
                val newPaid = BillingCalculator.roundToDecimals(inv.paidAmount + safeAmount, 2)
                val newBal = BillingCalculator.roundToDecimals((inv.grandTotal - newPaid).coerceAtLeast(0.0), 2)
                val newCash = if (method == "CASH") BillingCalculator.roundToDecimals(inv.cashPaid + safeAmount, 2) else inv.cashPaid
                val newUpi = if (method == "UPI") BillingCalculator.roundToDecimals(inv.upiPaid + safeAmount, 2) else inv.upiPaid
                val newStatus = if (newBal <= 0.01) PaymentStatus.PAID.name else PaymentStatus.PARTIALLY_PAID.name
                inv.copy(
                    cashPaid = newCash,
                    upiPaid = newUpi,
                    paidAmount = newPaid,
                    balanceAmount = newBal,
                    paymentStatus = newStatus,
                    upiConfirmed = inv.upiConfirmed || (method == "UPI" && upiConfirmed)
                ).toEntity(SyncState.PENDING)
            }

            val updatedCustomer = customer.copy(
                totalPaid = BillingCalculator.roundToDecimals(customer.totalPaid + safeAmount, 2),
                outstandingUdari = BillingCalculator.roundToDecimals((customer.outstandingUdari - safeAmount).coerceAtLeast(0.0), 2)
            ).toEntity()

            val payId = "pay_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val payment = PaymentRecord(
                id = payId,
                shopId = shopId,
                ownerUid = ownerUid,
                memberUids = members,
                invoiceId = invoice?.id ?: "udari_account",
                invoiceNumber = invoice?.invoiceNumber ?: "UDARI-REPAYMENT",
                customerId = customer.id,
                customerName = customer.name,
                method = method,
                amount = safeAmount,
                upiConfirmed = if (method == "UPI") upiConfirmed else true,
                collectedByUid = uid,
                note = note.ifBlank { "Udari Repayment" },
                createdAtMillis = nowMs
            ).toEntity()

            val udariId = "uda_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val udariEntry = UdariEntry(
                id = udariId,
                shopId = shopId,
                ownerUid = ownerUid,
                memberUids = members,
                customerId = customer.id,
                customerName = customer.name,
                invoiceId = invoice?.id.orEmpty(),
                invoiceNumber = invoice?.invoiceNumber.orEmpty(),
                entryType = UdariEntryType.REPAYMENT.name,
                amount = safeAmount,
                method = method,
                note = note.ifBlank { "Repayment received ($method)" },
                recordedByUid = uid,
                createdAtMillis = nowMs
            ).toEntity()

            val outbox = PendingSyncEntity(
                id = "out_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                shopId = shopId,
                operationType = "RECORD_REPAYMENT",
                entityId = udariId,
                payloadJson = json.encodeToString(
                    OutboxRepaymentPayload(
                        invoiceId = invoice?.id,
                        customerId = customer.id,
                        paymentId = payId,
                        udariEntryId = udariId,
                        amount = safeAmount,
                        method = method
                    )
                ),
                createdAtMillis = nowMs
            )

            dao.recordRepaymentAtomic(updatedInvoice, updatedCustomer, payment, udariEntry, outbox)
            flushOutbox(shopId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "shops/$shopId/udari_ledger")
            Result.failure(e)
        }
    }

    suspend fun cancelInvoiceAsOwner(
        shopId: String,
        invoice: Invoice,
        reason: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().ifBlank { "Cancelled by Owner" }
            val nowMs = System.currentTimeMillis()
            val members = currentMembers(shopId, uid)
            val ownerUid = invoice.ownerUid.ifBlank { uid }

            val restoredProducts = mutableListOf<LocalProductEntity>()
            val restorations = mutableMapOf<String, Double>()
            for (line in invoice.items) {
                val prod = dao.getProductById(line.productId)?.toDomain() ?: continue
                if (prod.trackStock) {
                    val nextStock = BillingCalculator.roundToDecimals(prod.currentStock + line.quantity, 3)
                    val nextSold = BillingCalculator.roundToDecimals((prod.soldStock - line.quantity).coerceAtLeast(0.0), 3)
                    restoredProducts.add(prod.copy(currentStock = nextStock, soldStock = nextSold).toEntity())
                    restorations[prod.id] = line.quantity
                }
            }

            var updatedCustomer: LocalCustomerEntity? = null
            var reversalEntry: LocalUdariEntity? = null
            if (invoice.customerId.isNotBlank()) {
                val cust = dao.getCustomerById(invoice.customerId)?.toDomain()
                if (cust != null) {
                    updatedCustomer = cust.copy(
                        totalPurchases = BillingCalculator.roundToDecimals((cust.totalPurchases - invoice.grandTotal).coerceAtLeast(0.0), 2),
                        outstandingUdari = BillingCalculator.roundToDecimals((cust.outstandingUdari - invoice.balanceAmount).coerceAtLeast(0.0), 2)
                    ).toEntity()
                    if (invoice.balanceAmount > 0.0) {
                        reversalEntry = UdariEntry(
                            id = "uda_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            shopId = shopId,
                            ownerUid = ownerUid,
                            memberUids = members,
                            customerId = cust.id,
                            customerName = cust.name,
                            invoiceId = invoice.id,
                            invoiceNumber = invoice.invoiceNumber,
                            entryType = UdariEntryType.REVERSAL.name,
                            amount = invoice.balanceAmount,
                            method = "CANCELLED",
                            note = "Reversal on cancellation: $cleanReason",
                            recordedByUid = uid,
                            createdAtMillis = nowMs
                        ).toEntity()
                    }
                }
            }

            val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val auditLog = AuditLogEntry(
                id = auditId,
                shopId = shopId,
                ownerUid = ownerUid,
                memberUids = members,
                action = "INVOICE_CANCELLED",
                details = "${invoice.invoiceNumber} (₹${invoice.grandTotal}) cancelled: $cleanReason",
                actorUid = uid,
                createdAtMillis = nowMs
            ).toEntity()

            val cancelledInvoice = invoice.copy(
                paymentStatus = PaymentStatus.CANCELLED.name,
                cancelReason = cleanReason
            ).toEntity(SyncState.PENDING)

            val outbox = PendingSyncEntity(
                id = "out_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                shopId = shopId,
                operationType = "CANCEL_INVOICE",
                entityId = invoice.id,
                payloadJson = json.encodeToString(
                    OutboxCancelInvoicePayload(
                        invoiceId = invoice.id,
                        cancelReason = cleanReason,
                        productRestorations = restorations,
                        customerId = invoice.customerId,
                        grandTotal = invoice.grandTotal,
                        balanceReversed = invoice.balanceAmount,
                        reversalEntryId = reversalEntry?.id,
                        auditLogId = auditId
                    )
                ),
                createdAtMillis = nowMs
            )

            dao.cancelInvoiceAtomic(
                cancelledInvoice = cancelledInvoice,
                restoredProducts = restoredProducts,
                updatedCustomer = updatedCustomer,
                reversalEntry = reversalEntry,
                auditLog = auditLog,
                outboxEntry = outbox
            )

            flushOutbox(shopId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "shops/$shopId/invoices/${invoice.id}")
            Result.failure(e)
        }
    }

    suspend fun resolveConflict(conflictId: String) {
        dao.markConflictResolved(conflictId)
    }

    // --- OUTBOX FLUSH & CLOUD TRANSACTION SYNC ---

    suspend fun flushOutbox(shopId: String): Result<Int> {
        val uid = auth.currentUser?.uid ?: return Result.success(0)
        val entries = dao.getPendingOutboxSync(shopId)
        if (entries.isEmpty()) return Result.success(0)
        val shopRef = db.collection("shops").document(shopId)
        var syncedCount = 0

        for (entry in entries) {
            try {
                when (entry.operationType) {
                    "UPSERT_PRODUCT" -> {
                        val prod = dao.getProductById(entry.entityId)?.toDomain()
                        if (prod != null) {
                            val ref = shopRef.collection("products").document(prod.id)
                            val exists = ref.get().await().exists()
                            val map = mutableMapOf<String, Any>(
                                "shopId" to shopId,
                                "ownerUid" to prod.ownerUid.ifBlank { uid },
                                "memberUids" to prod.memberUids.ifEmpty { listOf(uid) },
                                "name" to prod.name.take(120),
                                "kannadaName" to prod.kannadaName.take(120),
                                "categoryId" to prod.categoryId,
                                "categoryName" to prod.categoryName.take(80),
                                "subcategoryId" to prod.subcategoryId,
                                "subcategoryName" to prod.subcategoryName.take(80),
                                "unit" to prod.unit.take(24),
                                "retailRate" to prod.retailRate.coerceAtLeast(0.0),
                                "wholesaleRate" to prod.wholesaleRate.coerceAtLeast(0.0),
                                "regularRate" to prod.regularRate.coerceAtLeast(0.0),
                                "specialRate" to prod.specialRate.coerceAtLeast(0.0),
                                "purchaseCost" to prod.purchaseCost.coerceAtLeast(0.0),
                                "hsnCode" to prod.hsnCode.take(24),
                                "gstRate" to prod.gstRate.coerceIn(0.0, 100.0),
                                "barcode" to prod.barcode.take(64),
                                "varieties" to prod.varieties.map { v ->
                                    mapOf(
                                        "id" to v.id.take(64),
                                        "name" to v.name.take(80),
                                        "retailRate" to v.retailRate.coerceAtLeast(0.0),
                                        "wholesaleRate" to v.wholesaleRate.coerceAtLeast(0.0),
                                        "regularRate" to v.regularRate.coerceAtLeast(0.0),
                                        "specialRate" to v.specialRate.coerceAtLeast(0.0),
                                        "purchaseCost" to v.purchaseCost.coerceAtLeast(0.0),
                                        "barcode" to v.barcode.take(64),
                                        "active" to v.active
                                    )
                                },
                                "trackStock" to prod.trackStock,
                                "currentStock" to prod.currentStock,
                                "purchasedStock" to prod.purchasedStock.coerceAtLeast(0.0),
                                "soldStock" to prod.soldStock.coerceAtLeast(0.0),
                                "lowStockThreshold" to prod.lowStockThreshold.coerceAtLeast(0.0),
                                "active" to prod.active,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            if (!exists) {
                                map["createdAt"] = FieldValue.serverTimestamp()
                                ref.set(map).await()
                            } else {
                                ref.update(map).await()
                            }
                        }
                    }

                    "UPSERT_CUSTOMER" -> {
                        val cust = dao.getCustomerById(entry.entityId)?.toDomain()
                        if (cust != null) {
                            val ref = shopRef.collection("customers").document(cust.id)
                            val exists = ref.get().await().exists()
                            val map = mutableMapOf<String, Any>(
                                "shopId" to shopId,
                                "ownerUid" to cust.ownerUid.ifBlank { uid },
                                "memberUids" to cust.memberUids.ifEmpty { listOf(uid) },
                                "name" to cust.name.take(120),
                                "mobile" to cust.mobile.take(20),
                                "address" to cust.address.take(250),
                                "priceTier" to cust.priceTier,
                                "totalPurchases" to cust.totalPurchases.coerceAtLeast(0.0),
                                "totalPaid" to cust.totalPaid.coerceAtLeast(0.0),
                                "outstandingUdari" to cust.outstandingUdari.coerceAtLeast(0.0),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            if (!exists) {
                                map["createdAt"] = FieldValue.serverTimestamp()
                                ref.set(map).await()
                            } else {
                                ref.update(map).await()
                            }
                        }
                    }

                    "FINALIZE_INVOICE" -> {
                        val payload = json.decodeFromString<OutboxFinalizeInvoicePayload>(entry.payloadJson)
                        val inv = dao.getInvoiceById(payload.invoiceId)?.toDomain()
                        if (inv != null) {
                            val payments = dao.getPaymentsSync(shopId).filter { it.id in payload.paymentIds }.map { it.toDomain() }
                            val udari = payload.udariEntryId?.let { uId ->
                                dao.getUdariSync(shopId).firstOrNull { it.id == uId }?.toDomain()
                            }
                            val invRef = shopRef.collection("invoices").document(inv.id)
                            var stockConflictMsg: String? = null

                            db.runTransaction { tx ->
                                val invSnap = tx.get(invRef)
                                val alreadyExists = invSnap.exists()
                                if (alreadyExists && invSnap.getBoolean("draft") != true) return@runTransaction // Idempotent skip for finalized bills

                                // Read products & customer first (Firestore transactions require all reads before writes)
                                val prodSnaps = payload.productDeductions.keys.associateWith { pId ->
                                    tx.get(shopRef.collection("products").document(pId))
                                }
                                val custRef = payload.customerId.takeIf { it.isNotBlank() }?.let {
                                    shopRef.collection("customers").document(it)
                                }
                                val custSnap = custRef?.let { tx.get(it) }

                                // Apply product stock deductions with conflict detection
                                payload.productDeductions.forEach { (pId, qty) ->
                                    val snap = prodSnaps[pId]
                                    if (snap != null && snap.exists()) {
                                        val serverStock = (snap.get("currentStock") as? Number)?.toDouble() ?: 0.0
                                        val serverSold = (snap.get("soldStock") as? Number)?.toDouble() ?: 0.0
                                        val nextStock = BillingCalculator.roundToDecimals(serverStock - qty, 3)
                                        if (nextStock < 0.0) {
                                            val name = snap.getString("name") ?: pId
                                            stockConflictMsg = "$name oversold during offline sync (stock dropped to $nextStock)."
                                        }
                                        tx.update(
                                            snap.reference,
                                            mapOf(
                                                "currentStock" to nextStock,
                                                "soldStock" to BillingCalculator.roundToDecimals(serverSold + qty, 3),
                                                "updatedAt" to FieldValue.serverTimestamp()
                                            )
                                        )
                                    }
                                }

                                if (custRef != null && custSnap != null && custSnap.exists()) {
                                    val curPurch = (custSnap.get("totalPurchases") as? Number)?.toDouble() ?: 0.0
                                    val curPaid = (custSnap.get("totalPaid") as? Number)?.toDouble() ?: 0.0
                                    val curUdari = (custSnap.get("outstandingUdari") as? Number)?.toDouble() ?: 0.0
                                    tx.update(
                                        custRef,
                                        mapOf(
                                            "totalPurchases" to BillingCalculator.roundToDecimals(curPurch + payload.grandTotal, 2),
                                            "totalPaid" to BillingCalculator.roundToDecimals(curPaid + payload.paidAmount, 2),
                                            "outstandingUdari" to BillingCalculator.roundToDecimals(curUdari + payload.balanceAmount, 2),
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        )
                                    )
                                }

                                if (alreadyExists) {
                                    tx.update(invRef, invoiceToMap(inv, isCreate = false))
                                } else {
                                    tx.set(invRef, invoiceToMap(inv, isCreate = true))
                                }

                                payments.forEach { pay ->
                                    tx.set(shopRef.collection("payments").document(pay.id), paymentToMap(pay))
                                }
                                if (udari != null) {
                                    tx.set(shopRef.collection("udari_ledger").document(udari.id), udariToMap(udari))
                                }
                            }.await()

                            dao.upsertInvoice(inv.toEntity(SyncState.SYNCED))
                            val conflictMsg = stockConflictMsg
                            if (conflictMsg != null) {
                                dao.upsertConflict(
                                    SyncConflictEntity(
                                        id = "conf_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                                        shopId = shopId,
                                        entityType = "STOCK",
                                        entityId = inv.id,
                                        title = "Offline Stock Conflict (${inv.invoiceNumber})",
                                        message = conflictMsg,
                                        outboxId = entry.id,
                                        createdAtMillis = System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    }

                    "RECORD_REPAYMENT" -> {
                        val payload = json.decodeFromString<OutboxRepaymentPayload>(entry.payloadJson)
                        val udari = dao.getUdariSync(shopId).firstOrNull { it.id == payload.udariEntryId }?.toDomain()
                        val pay = payload.paymentId?.let { pId ->
                            dao.getPaymentsSync(shopId).firstOrNull { it.id == pId }?.toDomain()
                        }
                        val custRef = shopRef.collection("customers").document(payload.customerId)
                        val invRef = payload.invoiceId?.takeIf { it.isNotBlank() }?.let {
                            shopRef.collection("invoices").document(it)
                        }
                        db.runTransaction { tx ->
                            val custSnap = tx.get(custRef)
                            val invSnap = invRef?.let { tx.get(it) }
                            if (custSnap.exists()) {
                                val curPaid = (custSnap.get("totalPaid") as? Number)?.toDouble() ?: 0.0
                                val curUdari = (custSnap.get("outstandingUdari") as? Number)?.toDouble() ?: 0.0
                                tx.update(
                                    custRef,
                                    mapOf(
                                        "totalPaid" to BillingCalculator.roundToDecimals(curPaid + payload.amount, 2),
                                        "outstandingUdari" to BillingCalculator.roundToDecimals((curUdari - payload.amount).coerceAtLeast(0.0), 2),
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                            if (invSnap != null && invSnap.exists()) {
                                val grand = (invSnap.get("grandTotal") as? Number)?.toDouble() ?: 0.0
                                val oldPaid = (invSnap.get("paidAmount") as? Number)?.toDouble() ?: 0.0
                                val oldCash = (invSnap.get("cashPaid") as? Number)?.toDouble() ?: 0.0
                                val oldUpi = (invSnap.get("upiPaid") as? Number)?.toDouble() ?: 0.0
                                val newPaid = BillingCalculator.roundToDecimals(oldPaid + payload.amount, 2)
                                val newBal = BillingCalculator.roundToDecimals((grand - newPaid).coerceAtLeast(0.0), 2)
                                val status = if (newBal <= 0.01) PaymentStatus.PAID.name else PaymentStatus.PARTIALLY_PAID.name
                                tx.update(
                                    invSnap.reference,
                                    mapOf(
                                        "cashPaid" to if (payload.method == "CASH") BillingCalculator.roundToDecimals(oldCash + payload.amount, 2) else oldCash,
                                        "upiPaid" to if (payload.method == "UPI") BillingCalculator.roundToDecimals(oldUpi + payload.amount, 2) else oldUpi,
                                        "paidAmount" to newPaid,
                                        "balanceAmount" to newBal,
                                        "paymentStatus" to status,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                            if (pay != null) {
                                tx.set(shopRef.collection("payments").document(pay.id), paymentToMap(pay))
                            }
                            if (udari != null) {
                                tx.set(shopRef.collection("udari_ledger").document(udari.id), udariToMap(udari))
                            }
                        }.await()
                    }

                    "CANCEL_INVOICE" -> {
                        val payload = json.decodeFromString<OutboxCancelInvoicePayload>(entry.payloadJson)
                        val invRef = shopRef.collection("invoices").document(payload.invoiceId)
                        val reversal = payload.reversalEntryId?.let { rId ->
                            dao.getUdariSync(shopId).firstOrNull { it.id == rId }?.toDomain()
                        }
                        db.runTransaction { tx ->
                            val invSnap = tx.get(invRef)
                            val prodSnaps = payload.productRestorations.keys.associateWith { pId ->
                                tx.get(shopRef.collection("products").document(pId))
                            }
                            val custRef = payload.customerId.takeIf { it.isNotBlank() }?.let {
                                shopRef.collection("customers").document(it)
                            }
                            val custSnap = custRef?.let { tx.get(it) }

                            if (invSnap.exists()) {
                                tx.update(
                                    invRef,
                                    mapOf(
                                        "paymentStatus" to PaymentStatus.CANCELLED.name,
                                        "cancelReason" to payload.cancelReason,
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                            payload.productRestorations.forEach { (pId, qty) ->
                                val snap = prodSnaps[pId]
                                if (snap != null && snap.exists()) {
                                    val curStock = (snap.get("currentStock") as? Number)?.toDouble() ?: 0.0
                                    val curSold = (snap.get("soldStock") as? Number)?.toDouble() ?: 0.0
                                    tx.update(
                                        snap.reference,
                                        mapOf(
                                            "currentStock" to BillingCalculator.roundToDecimals(curStock + qty, 3),
                                            "soldStock" to BillingCalculator.roundToDecimals((curSold - qty).coerceAtLeast(0.0), 3),
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        )
                                    )
                                }
                            }
                            if (custRef != null && custSnap != null && custSnap.exists()) {
                                val curPurch = (custSnap.get("totalPurchases") as? Number)?.toDouble() ?: 0.0
                                val curUdari = (custSnap.get("outstandingUdari") as? Number)?.toDouble() ?: 0.0
                                tx.update(
                                    custRef,
                                    mapOf(
                                        "totalPurchases" to BillingCalculator.roundToDecimals((curPurch - payload.grandTotal).coerceAtLeast(0.0), 2),
                                        "outstandingUdari" to BillingCalculator.roundToDecimals((curUdari - payload.balanceReversed).coerceAtLeast(0.0), 2),
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                            if (reversal != null) {
                                tx.set(shopRef.collection("udari_ledger").document(reversal.id), udariToMap(reversal))
                            }
                        }.await()
                    }

                    "STOCK_ADJUSTMENT" -> {
                        val payload = json.decodeFromString<OutboxStockAdjustPayload>(entry.payloadJson)
                        val adj = dao.getStockAdjustmentsSync(shopId).firstOrNull { it.id == payload.adjustmentId }?.toDomain()
                        val prodRef = shopRef.collection("products").document(payload.productId)
                        prodRef.update(
                            mapOf(
                                "currentStock" to payload.newCurrentStock,
                                "purchasedStock" to payload.newPurchasedStock,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        if (adj != null) {
                            shopRef.collection("stock_adjustments").document(adj.id).set(
                                mapOf(
                                    "shopId" to shopId,
                                    "ownerUid" to adj.ownerUid,
                                    "memberUids" to adj.memberUids,
                                    "productId" to adj.productId,
                                    "productName" to adj.productName,
                                    "adjustmentType" to adj.adjustmentType,
                                    "delta" to adj.delta,
                                    "reason" to adj.reason,
                                    "recordedByUid" to adj.recordedByUid,
                                    "createdAtMillis" to adj.createdAtMillis,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                }
                dao.deleteOutboxById(entry.id)
                syncedCount++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "shops/$shopId/outbox/${entry.operationType}")
                // Leave in outbox for retry; if permission denied, log conflict so user sees it
                if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    dao.upsertConflict(
                        SyncConflictEntity(
                            id = "conf_${entry.id}",
                            shopId = shopId,
                            entityType = entry.operationType,
                            entityId = entry.entityId,
                            title = "Permission Sync Blocked",
                            message = e.localizedMessage ?: "Only Owner can sync ${entry.operationType}",
                            outboxId = entry.id,
                            createdAtMillis = System.currentTimeMillis()
                        )
                    )
                    dao.deleteOutboxById(entry.id)
                }
            }
        }
        return Result.success(syncedCount)
    }

    private suspend fun enqueueAndTryFlush(shopId: String, op: String, entityId: String, payloadJson: String) {
        dao.enqueueOutbox(
            PendingSyncEntity(
                id = "out_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                shopId = shopId,
                operationType = op,
                entityId = entityId,
                payloadJson = payloadJson,
                createdAtMillis = System.currentTimeMillis()
            )
        )
        flushOutbox(shopId)
    }

    private suspend fun recordAuditLog(
        shopId: String,
        ownerUid: String,
        members: List<String>,
        action: String,
        details: String,
        actorUid: String
    ) {
        val id = "aud_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val nowMs = System.currentTimeMillis()
        val log = AuditLogEntry(
            id = id,
            shopId = shopId,
            ownerUid = ownerUid,
            memberUids = members,
            action = action,
            details = details.take(500),
            actorUid = actorUid,
            createdAtMillis = nowMs
        )
        dao.upsertAuditLog(log.toEntity())
        runCatching {
            db.collection("shops").document(shopId).collection("audit_logs").document(id).set(
                mapOf(
                    "shopId" to shopId,
                    "ownerUid" to ownerUid,
                    "memberUids" to members,
                    "action" to action.take(80),
                    "details" to details.take(500),
                    "actorUid" to actorUid,
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun currentMembers(shopId: String, fallbackUid: String): List<String> {
        val fromSettings = dao.getSettingsSync(shopId)?.let { decodeMembers(it.memberUidsJson) }.orEmpty()
        return if (fromSettings.isNotEmpty()) fromSettings else listOf(fallbackUid)
    }

    private fun invoiceToMap(inv: Invoice, isCreate: Boolean): Map<String, Any> {
        val itemMaps = inv.items.map { item ->
            mapOf(
                "productId" to item.productId,
                "productName" to item.productName,
                "kannadaName" to item.kannadaName,
                "categoryName" to item.categoryName,
                "unit" to item.unit,
                "quantity" to item.quantity,
                "rate" to item.rate,
                "itemDiscount" to item.itemDiscount,
                "hsnCode" to item.hsnCode,
                "gstRate" to item.gstRate,
                "taxableValue" to item.taxableValue,
                "cgstAmount" to item.cgstAmount,
                "sgstAmount" to item.sgstAmount,
                "igstAmount" to item.igstAmount,
                "lineTotal" to item.lineTotal,
                "purchaseCostSnapshot" to item.purchaseCostSnapshot,
                "variantId" to item.variantId,
                "variantName" to item.variantName,
                "weightBreakdown" to item.weightBreakdown,
                "tareWeightKg" to item.tareWeightKg
            )
        }
        val m = mutableMapOf<String, Any>(
            "shopId" to inv.shopId,
            "ownerUid" to inv.ownerUid,
            "memberUids" to inv.memberUids,
            "invoiceNumber" to inv.invoiceNumber,
            "idempotencyKey" to inv.idempotencyKey,
            "deviceCode" to inv.deviceCode,
            "createdByUid" to inv.createdByUid,
            "createdByName" to inv.createdByName,
            "customerId" to inv.customerId,
            "customerName" to inv.customerName,
            "customerMobile" to inv.customerMobile,
            "priceTier" to inv.priceTier,
            "gstInvoice" to inv.gstInvoice,
            "interstate" to inv.interstate,
            "taxInclusive" to inv.taxInclusive,
            "draft" to inv.draft,
            "subtotal" to inv.subtotal,
            "itemDiscountsTotal" to inv.itemDiscountsTotal,
            "billDiscount" to inv.billDiscount,
            "taxableValue" to inv.taxableValue,
            "cgstTotal" to inv.cgstTotal,
            "sgstTotal" to inv.sgstTotal,
            "igstTotal" to inv.igstTotal,
            "grandTotal" to inv.grandTotal,
            "cashPaid" to inv.cashPaid,
            "upiPaid" to inv.upiPaid,
            "paidAmount" to inv.paidAmount,
            "balanceAmount" to inv.balanceAmount,
            "paymentMethod" to inv.paymentMethod,
            "paymentStatus" to inv.paymentStatus,
            "upiConfirmed" to inv.upiConfirmed,
            "items" to itemMaps,
            "cancelReason" to inv.cancelReason,
            "createdAtMillis" to inv.createdAtMillis,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isCreate) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    private fun paymentToMap(pay: PaymentRecord): Map<String, Any> = mapOf(
        "shopId" to pay.shopId,
        "ownerUid" to pay.ownerUid,
        "memberUids" to pay.memberUids,
        "invoiceId" to pay.invoiceId,
        "invoiceNumber" to pay.invoiceNumber,
        "customerId" to pay.customerId,
        "customerName" to pay.customerName,
        "method" to pay.method,
        "amount" to pay.amount,
        "upiConfirmed" to pay.upiConfirmed,
        "collectedByUid" to pay.collectedByUid,
        "note" to pay.note,
        "createdAtMillis" to pay.createdAtMillis,
        "createdAt" to FieldValue.serverTimestamp()
    )

    private fun udariToMap(entry: UdariEntry): Map<String, Any> = mapOf(
        "shopId" to entry.shopId,
        "ownerUid" to entry.ownerUid,
        "memberUids" to entry.memberUids,
        "customerId" to entry.customerId,
        "customerName" to entry.customerName,
        "invoiceId" to entry.invoiceId,
        "invoiceNumber" to entry.invoiceNumber,
        "entryType" to entry.entryType,
        "amount" to entry.amount,
        "method" to entry.method,
        "note" to entry.note,
        "recordedByUid" to entry.recordedByUid,
        "createdAtMillis" to entry.createdAtMillis,
        "createdAt" to FieldValue.serverTimestamp()
    )

    // --- MANUAL BACKUP EXPORT & RESTORE (Separate from automatic sync) ---

    suspend fun exportFullBackupJson(shopId: String): Result<String> {
        return try {
            val settings = dao.getSettingsSync(shopId)?.toDomain() ?: ShopSettings(shopId = shopId)
            val categories = dao.getCategoriesSync(shopId).map {
                BackupCategory(it.id, it.name, it.sortOrder)
            }
            val subcategories = dao.getSubcategoriesSync(shopId).map {
                BackupSubcategory(it.id, it.categoryId, it.name)
            }
            val products = dao.getProductsSync(shopId).map { entity ->
                val dom = entity.toDomain()
                BackupProduct(
                    id = dom.id, name = dom.name, kannadaName = dom.kannadaName,
                    categoryId = dom.categoryId, categoryName = dom.categoryName,
                    subcategoryId = dom.subcategoryId, subcategoryName = dom.subcategoryName,
                    unit = dom.unit, retailRate = dom.retailRate, wholesaleRate = dom.wholesaleRate,
                    regularRate = dom.regularRate, specialRate = dom.specialRate,
                    purchaseCost = dom.purchaseCost, hsnCode = dom.hsnCode, gstRate = dom.gstRate,
                    barcode = dom.barcode, trackStock = dom.trackStock, currentStock = dom.currentStock,
                    purchasedStock = dom.purchasedStock, soldStock = dom.soldStock,
                    lowStockThreshold = dom.lowStockThreshold, active = dom.active,
                    varieties = dom.varieties
                )
            }
            val customers = dao.getCustomersSync(shopId).map {
                BackupCustomer(
                    id = it.id, name = it.name, mobile = it.mobile, address = it.address,
                    priceTier = it.priceTier, totalPurchases = it.totalPurchases,
                    totalPaid = it.totalPaid, outstandingUdari = it.outstandingUdari
                )
            }
            val invoices = dao.getInvoicesSync(shopId).map {
                val dom = it.toDomain()
                BackupInvoice(
                    id = dom.id, invoiceNumber = dom.invoiceNumber, idempotencyKey = dom.idempotencyKey,
                    deviceCode = dom.deviceCode, customerId = dom.customerId, customerName = dom.customerName,
                    customerMobile = dom.customerMobile, priceTier = dom.priceTier, gstInvoice = dom.gstInvoice,
                    interstate = dom.interstate, taxInclusive = dom.taxInclusive, draft = dom.draft,
                    subtotal = dom.subtotal, itemDiscountsTotal = dom.itemDiscountsTotal,
                    billDiscount = dom.billDiscount, taxableValue = dom.taxableValue,
                    cgstTotal = dom.cgstTotal, sgstTotal = dom.sgstTotal, igstTotal = dom.igstTotal,
                    grandTotal = dom.grandTotal, cashPaid = dom.cashPaid, upiPaid = dom.upiPaid,
                    paidAmount = dom.paidAmount, balanceAmount = dom.balanceAmount,
                    paymentMethod = dom.paymentMethod, paymentStatus = dom.paymentStatus,
                    upiConfirmed = dom.upiConfirmed, items = dom.items,
                    cancelReason = dom.cancelReason, createdAtMillis = dom.createdAtMillis
                )
            }
            val payments = dao.getPaymentsSync(shopId).map {
                BackupPayment(
                    id = it.id, invoiceId = it.invoiceId, invoiceNumber = it.invoiceNumber,
                    customerId = it.customerId, customerName = it.customerName, method = it.method,
                    amount = it.amount, upiConfirmed = it.upiConfirmed, note = it.note,
                    createdAtMillis = it.createdAtMillis
                )
            }
            val udari = dao.getUdariSync(shopId).map {
                BackupUdari(
                    id = it.id, customerId = it.customerId, customerName = it.customerName,
                    invoiceId = it.invoiceId, invoiceNumber = it.invoiceNumber,
                    entryType = it.entryType, amount = it.amount, method = it.method,
                    note = it.note, createdAtMillis = it.createdAtMillis
                )
            }
            val adjustments = dao.getStockAdjustmentsSync(shopId).map {
                BackupStockAdjustment(
                    id = it.id, productId = it.productId, productName = it.productName,
                    adjustmentType = it.adjustmentType, delta = it.delta, reason = it.reason,
                    createdAtMillis = it.createdAtMillis
                )
            }
            val payload = ShopBackupPayload(
                exportedAtMillis = System.currentTimeMillis(),
                shopId = shopId,
                settings = BackupSettings(
                    shopNameEn = settings.shopNameEn,
                    shopNameKn = settings.shopNameKn,
                    address = settings.address,
                    contacts = settings.contacts,
                    gstin = settings.gstin,
                    defaultGstEnabled = settings.defaultGstEnabled,
                    includeKannadaOnInvoice = settings.includeKannadaOnInvoice,
                    weightPrecision = settings.weightPrecision,
                    roundingMode = settings.roundingMode,
                    ownerUpiId = settings.ownerUpiId,
                    ownerUpiName = settings.ownerUpiName,
                    shopQrLabel = settings.shopQrLabel
                ),
                categories = categories,
                subcategories = subcategories,
                products = products,
                customers = customers,
                invoices = invoices,
                payments = payments,
                udariLedger = udari,
                stockAdjustments = adjustments
            )
            prefs.setLastBackupMillis(System.currentTimeMillis())
            Result.success(json.encodeToString(payload))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreFullBackupJson(shopId: String, rawJson: String): Result<Int> {
        return try {
            val uid = requireUserId()
            val payload = json.decodeFromString<ShopBackupPayload>(rawJson)
            val members = currentMembers(shopId, uid)
            val existingSettings = dao.getSettingsSync(shopId)?.toDomain() ?: ShopSettings(shopId = shopId, ownerUid = uid, memberUids = members)
            val ownerUid = existingSettings.ownerUid.ifBlank { uid }

            val restoredSettings = existingSettings.copy(
                shopId = shopId,
                ownerUid = ownerUid,
                memberUids = members,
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
                shopQrLabel = payload.settings.shopQrLabel
            )
            dao.upsertSettings(restoredSettings.toEntity())

            dao.upsertCategories(payload.categories.map {
                Category(it.id, shopId, ownerUid, members, it.name, it.sortOrder).toEntity()
            })
            dao.upsertSubcategories(payload.subcategories.map {
                Subcategory(it.id, shopId, ownerUid, members, it.categoryId, it.name).toEntity()
            })
            dao.upsertProducts(payload.products.map {
                Product(
                    id = it.id, shopId = shopId, ownerUid = ownerUid, memberUids = members,
                    name = it.name, kannadaName = it.kannadaName,
                    categoryId = it.categoryId, categoryName = it.categoryName,
                    subcategoryId = it.subcategoryId, subcategoryName = it.subcategoryName,
                    unit = it.unit, retailRate = it.retailRate, wholesaleRate = it.wholesaleRate,
                    regularRate = it.regularRate, specialRate = it.specialRate,
                    purchaseCost = it.purchaseCost, hsnCode = it.hsnCode, gstRate = it.gstRate,
                    barcode = it.barcode, trackStock = it.trackStock, currentStock = it.currentStock,
                    purchasedStock = it.purchasedStock, soldStock = it.soldStock,
                    lowStockThreshold = it.lowStockThreshold, active = it.active,
                    varieties = it.varieties
                ).toEntity()
            })
            dao.upsertCustomers(payload.customers.map {
                Customer(
                    id = it.id, shopId = shopId, ownerUid = ownerUid, memberUids = members,
                    name = it.name, mobile = it.mobile, address = it.address,
                    priceTier = it.priceTier, totalPurchases = it.totalPurchases,
                    totalPaid = it.totalPaid, outstandingUdari = it.outstandingUdari
                ).toEntity()
            })
            dao.upsertInvoices(payload.invoices.map {
                Invoice(
                    id = it.id, shopId = shopId, ownerUid = ownerUid, memberUids = members,
                    invoiceNumber = it.invoiceNumber, idempotencyKey = it.idempotencyKey,
                    deviceCode = it.deviceCode, createdByUid = uid, customerId = it.customerId,
                    customerName = it.customerName, customerMobile = it.customerMobile,
                    priceTier = it.priceTier, gstInvoice = it.gstInvoice, interstate = it.interstate,
                    taxInclusive = it.taxInclusive, draft = it.draft, subtotal = it.subtotal,
                    itemDiscountsTotal = it.itemDiscountsTotal, billDiscount = it.billDiscount,
                    taxableValue = it.taxableValue, cgstTotal = it.cgstTotal, sgstTotal = it.sgstTotal,
                    igstTotal = it.igstTotal, grandTotal = it.grandTotal, cashPaid = it.cashPaid,
                    upiPaid = it.upiPaid, paidAmount = it.paidAmount, balanceAmount = it.balanceAmount,
                    paymentMethod = it.paymentMethod, paymentStatus = it.paymentStatus,
                    upiConfirmed = it.upiConfirmed, items = it.items,
                    cancelReason = it.cancelReason, createdAtMillis = it.createdAtMillis
                ).toEntity(SyncState.SYNCED)
            })
            dao.upsertPayments(payload.payments.map {
                PaymentRecord(
                    id = it.id, shopId = shopId, ownerUid = ownerUid, memberUids = members,
                    invoiceId = it.invoiceId, invoiceNumber = it.invoiceNumber,
                    customerId = it.customerId, customerName = it.customerName,
                    method = it.method, amount = it.amount, upiConfirmed = it.upiConfirmed,
                    collectedByUid = uid, note = it.note, createdAtMillis = it.createdAtMillis
                ).toEntity()
            })
            dao.upsertUdariEntries(payload.udariLedger.map {
                UdariEntry(
                    id = it.id, shopId = shopId, ownerUid = ownerUid, memberUids = members,
                    customerId = it.customerId, customerName = it.customerName,
                    invoiceId = it.invoiceId, invoiceNumber = it.invoiceNumber,
                    entryType = it.entryType, amount = it.amount, method = it.method,
                    note = it.note, recordedByUid = uid, createdAtMillis = it.createdAtMillis
                ).toEntity()
            })
            dao.upsertStockAdjustments(payload.stockAdjustments.map {
                StockAdjustment(
                    id = it.id, shopId = shopId, ownerUid = ownerUid, memberUids = members,
                    productId = it.productId, productName = it.productName,
                    adjustmentType = it.adjustmentType, delta = it.delta, reason = it.reason,
                    recordedByUid = uid, createdAtMillis = it.createdAtMillis
                ).toEntity()
            })

            recordAuditLog(
                shopId = shopId,
                ownerUid = ownerUid,
                members = members,
                action = "BACKUP_RESTORED",
                details = "Restored ${payload.products.size} products, ${payload.customers.size} customers, ${payload.invoices.size} invoices",
                actorUid = uid
            )

            // Sync restored products & customers to Firestore
            runCatching { saveSettingsRemoteAndLocal(restoredSettings, isCreate = false) }
            payload.products.forEach { p ->
                enqueueAndTryFlush(shopId, "UPSERT_PRODUCT", p.id, "")
            }
            payload.customers.forEach { c ->
                enqueueAndTryFlush(shopId, "UPSERT_CUSTOMER", c.id, "")
            }
            Result.success(payload.products.size + payload.customers.size + payload.invoices.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportProductsCsv(shopId: String): String {
        val products = dao.getProductsSync(shopId)
        val sb = StringBuilder("name,kannadaName,categoryName,subcategoryName,unit,retailRate,wholesaleRate,regularRate,specialRate,purchaseCost,hsnCode,gstRate,barcode,currentStock,lowStockThreshold,active\n")
        products.forEach { p ->
            sb.append(
                listOf(
                    csvEsc(p.name), csvEsc(p.kannadaName), csvEsc(p.categoryName), csvEsc(p.subcategoryName),
                    csvEsc(p.unit), p.retailRate, p.wholesaleRate, p.regularRate, p.specialRate,
                    p.purchaseCost, csvEsc(p.hsnCode), p.gstRate, csvEsc(p.barcode),
                    p.currentStock, p.lowStockThreshold, p.active
                ).joinToString(",")
            ).append('\n')
        }
        return sb.toString()
    }

    suspend fun importProductsCsv(shopId: String, csvText: String): Result<Int> {
        return try {
            val uid = requireUserId()
            val members = currentMembers(shopId, uid)
            val categories = dao.getCategoriesSync(shopId)
            val lines = csvText.lines().filter { it.isNotBlank() }
            if (lines.size <= 1) return Result.success(0)
            var count = 0
            for (line in lines.drop(1)) {
                val cols = line.split(",").map { it.trim().removeSurrounding("\"") }
                if (cols.size < 6) continue
                val name = cols[0]
                if (name.isBlank()) continue
                val catName = cols.getOrElse(2) { "OTHER ITEMS" }.ifBlank { "OTHER ITEMS" }
                val matchedCat = categories.firstOrNull { it.name.equals(catName, ignoreCase = true) }
                val catId = matchedCat?.id ?: "cat_7_other_items"
                val prodId = "prod_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val p = Product(
                    id = prodId,
                    shopId = shopId,
                    ownerUid = matchedCat?.ownerUid ?: uid,
                    memberUids = members,
                    name = name,
                    kannadaName = cols.getOrElse(1) { "" },
                    categoryId = catId,
                    categoryName = matchedCat?.name ?: catName,
                    subcategoryName = cols.getOrElse(3) { "" },
                    unit = cols.getOrElse(4) { "kg" }.ifBlank { "kg" },
                    retailRate = cols.getOrElse(5) { "0" }.toDoubleOrNull() ?: 0.0,
                    wholesaleRate = cols.getOrElse(6) { "0" }.toDoubleOrNull() ?: 0.0,
                    regularRate = cols.getOrElse(7) { "0" }.toDoubleOrNull() ?: 0.0,
                    specialRate = cols.getOrElse(8) { "0" }.toDoubleOrNull() ?: 0.0,
                    purchaseCost = cols.getOrElse(9) { "0" }.toDoubleOrNull() ?: 0.0,
                    hsnCode = cols.getOrElse(10) { "" },
                    gstRate = cols.getOrElse(11) { "0" }.toDoubleOrNull() ?: 0.0,
                    barcode = cols.getOrElse(12) { "" },
                    trackStock = true,
                    currentStock = cols.getOrElse(13) { "0" }.toDoubleOrNull() ?: 0.0,
                    purchasedStock = cols.getOrElse(13) { "0" }.toDoubleOrNull() ?: 0.0,
                    lowStockThreshold = cols.getOrElse(14) { "5" }.toDoubleOrNull() ?: 5.0,
                    active = cols.getOrElse(15) { "true" }.toBooleanStrictOrNull() ?: true
                )
                dao.upsertProduct(p.toEntity())
                enqueueAndTryFlush(shopId, "UPSERT_PRODUCT", prodId, "")
                count++
            }
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun csvEsc(s: String): String = "\"${s.replace("\"", "\"\"")}\""
}
