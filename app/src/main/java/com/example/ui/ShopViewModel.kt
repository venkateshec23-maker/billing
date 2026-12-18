package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SyncConflictEntity
import com.example.data.remote.ShopRepository
import com.example.domain.BillCalculationSummary
import com.example.domain.BillingCalculator
import com.example.domain.PinSecurity
import com.example.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

data class BillingCartState(
    val items: List<CartItem> = emptyList(),
    val selectedCustomer: Customer? = null,
    val walkInName: String = "Walk-in Customer",
    val walkInMobile: String = "",
    val activeTier: PriceTier = PriceTier.RETAIL,
    val gstInvoice: Boolean = false,
    val interstate: Boolean = false,
    val taxInclusive: Boolean = false,
    val billDiscount: Double = 0.0,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val cashInput: Double = 0.0,
    val upiInput: Double = 0.0,
    val upiConfirmed: Boolean = false,
    val editingDraftId: String = "",
    val idempotencyKey: String = UUID.randomUUID().toString()
)

data class DashboardMetrics(
    val todaySales: Double = 0.0,
    val todayCash: Double = 0.0,
    val todayUpi: Double = 0.0,
    val todayCredit: Double = 0.0,
    val totalOutstandingUdari: Double = 0.0,
    val billsCountToday: Int = 0
)

class ShopViewModel(
    private val repository: ShopRepository,
    val currentUserId: String
) : ViewModel() {

    private val _userProfile = MutableStateFlow<UiState<UserProfile?>>(UiState.Loading)
    val userProfile: StateFlow<UiState<UserProfile?>> = _userProfile.asStateFlow()

    private val _pinUnlocked = MutableStateFlow(false)
    val pinUnlocked: StateFlow<Boolean> = _pinUnlocked.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _workspace = MutableStateFlow<ShopWorkspace?>(null)
    val workspace: StateFlow<ShopWorkspace?> = _workspace.asStateFlow()

    private val _cart = MutableStateFlow(BillingCartState())
    val cart: StateFlow<BillingCartState> = _cart.asStateFlow()

    private val _lastFinalizedInvoice = MutableStateFlow<Invoice?>(null)
    val lastFinalizedInvoice: StateFlow<Invoice?> = _lastFinalizedInvoice.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    val activeShopId: StateFlow<String> = repository.activeShopIdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    val deviceCode: StateFlow<String> = repository.deviceCodeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "D1")

    val lastBackupMillis: StateFlow<Long> = repository.lastBackupMillisFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L)

    val shopQrUri: StateFlow<String> = repository.shopQrUriFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    val scannedUpiInfo: StateFlow<Pair<String, String>> = repository.scannedUpiInfoFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "" to "")

    val productImages: StateFlow<Map<String, String>> = repository.productImagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    @OptIn(ExperimentalCoroutinesApi::class)
    val settings: StateFlow<ShopSettings> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(ShopSettings()) else repository.observeSettings(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ShopSettings())

    val resolvedUpiInfo: StateFlow<Pair<String, String>> = combine(settings, scannedUpiInfo) { s, localUpi ->
        val upiId = s.ownerUpiId.ifBlank { localUpi.first }
        val upiName = if (s.ownerUpiId.isNotBlank()) s.ownerUpiName.ifBlank { s.shopNameEn }
        else localUpi.second.ifBlank { s.ownerUpiName.ifBlank { s.shopNameEn } }
        upiId to upiName
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "" to "Shree Sai Steels and Gifts")

    @OptIn(ExperimentalCoroutinesApi::class)
    val categories: StateFlow<List<Category>> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(emptyList()) else repository.observeCategories(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val subcategories: StateFlow<List<Subcategory>> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(emptyList()) else repository.observeSubcategories(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val products: StateFlow<List<Product>> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(emptyList()) else repository.observeProducts(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val customers: StateFlow<List<Customer>> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(emptyList()) else repository.observeCustomers(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val invoices: StateFlow<List<Invoice>> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(emptyList()) else repository.observeInvoices(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val payments: StateFlow<List<PaymentRecord>> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(emptyList()) else repository.observePayments(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val udariLedger: StateFlow<List<UdariEntry>> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(emptyList()) else repository.observeUdariLedger(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val stockAdjustments: StateFlow<List<StockAdjustment>> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(emptyList()) else repository.observeStockAdjustments(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val auditLogs: StateFlow<List<AuditLogEntry>> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(emptyList()) else repository.observeAuditLogs(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val pendingOutboxCount: StateFlow<Int> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(0) else repository.observeOutboxCount(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val syncConflicts: StateFlow<List<SyncConflictEntity>> = activeShopId.flatMapLatest { shopId ->
        if (shopId.isBlank()) flowOf(emptyList()) else repository.observeConflicts(shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val dashboardMetrics: StateFlow<DashboardMetrics> = combine(invoices, customers, payments) { invList, custList, payList ->
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis
        val activeTodayInvoices = invList.filter {
            !it.draft &&
                it.paymentStatus != PaymentStatus.CANCELLED.name &&
                it.createdAtMillis >= todayStart
        }
        val todayPayments = payList.filter { it.createdAtMillis >= todayStart }
        val todayCash = todayPayments.filter { it.method == "CASH" }.sumOf { it.amount }
        val todayUpi = todayPayments.filter { it.method == "UPI" }.sumOf { it.amount }
        val todayCredit = activeTodayInvoices.sumOf { it.balanceAmount }
        val totalSales = activeTodayInvoices.sumOf { it.grandTotal }
        val totalUdari = custList.sumOf { it.outstandingUdari }

        DashboardMetrics(
            todaySales = totalSales,
            todayCash = todayCash,
            todayUpi = todayUpi,
            todayCredit = todayCredit,
            totalOutstandingUdari = totalUdari,
            billsCountToday = activeTodayInvoices.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DashboardMetrics())

    val frequentProducts: StateFlow<List<Product>> = combine(products, invoices) { prodList, invList ->
        val activeProds = prodList.filter { it.active }
        val freqMap = mutableMapOf<String, Int>()
        invList.asSequence()
            .filter { !it.draft && it.paymentStatus != PaymentStatus.CANCELLED.name }
            .take(150)
            .forEach { inv ->
                inv.items.forEach { line ->
                    freqMap[line.productId] = (freqMap[line.productId] ?: 0) + 1
                }
            }
        activeProds
            .sortedWith(compareByDescending<Product> { freqMap[it.id] ?: 0 }.thenBy { it.name })
            .take(8)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val cartCalculation: StateFlow<BillCalculationSummary> = combine(_cart, settings) { c, s ->
        val rounding = safeEnum(s.roundingMode, RoundingMode.NEAREST_RUPEE)
        BillingCalculator.calculateLineAndBill(
            cartItems = c.items,
            billDiscount = c.billDiscount,
            gstEnabled = c.gstInvoice,
            interstate = c.interstate,
            taxInclusive = c.taxInclusive,
            roundingMode = rounding
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        BillingCalculator.calculateLineAndBill(emptyList(), 0.0, false, false, false, RoundingMode.NEAREST_RUPEE)
    )

    val isOwner: Boolean
        get() {
            val profile = (_userProfile.value as? UiState.Success)?.data
            val wsOwner = _workspace.value?.ownerUid
            return if (wsOwner != null && wsOwner.isNotBlank()) {
                wsOwner == currentUserId
            } else {
                profile?.role != UserRole.STAFF.name
            }
        }

    init {
        loadSession()
    }

    fun loadSession() {
        viewModelScope.launch {
            _userProfile.value = UiState.Loading
            val res = repository.loadOrBootstrapUserProfile()
            res.onSuccess { profile ->
                _userProfile.value = UiState.Success(profile)
                if (profile != null && profile.activeShopId.isNotBlank()) {
                    startSyncForShop(profile.activeShopId, profile.role == UserRole.OWNER.name)
                }
            }.onFailure { err ->
                _userProfile.value = UiState.Error(err.localizedMessage ?: "Failed to load shop profile")
            }
        }
    }

    private fun startSyncForShop(shopId: String, ownerFlag: Boolean) {
        viewModelScope.launch {
            val ws = repository.observeWorkspaceInfo(shopId).getOrNull()
            _workspace.value = ws
            val resolvedIsOwner = if (ws != null && ws.ownerUid.isNotBlank()) ws.ownerUid == currentUserId else ownerFlag
            repository.startRealtimeSync(viewModelScope, shopId, resolvedIsOwner)
            val s = settings.first()
            if (s.pinHash.isBlank()) {
                _pinUnlocked.value = true
            }
        }
    }

    fun createShopWorkspace(deviceCode: DeviceCode, initialPin: String) {
        viewModelScope.launch {
            _userProfile.value = UiState.Loading
            repository.createShopWorkspace(deviceCode, initialPin)
                .onSuccess { profile ->
                    _userProfile.value = UiState.Success(profile)
                    _pinUnlocked.value = true
                    _cart.update { it.copy(gstInvoice = false) }
                    startSyncForShop(profile.activeShopId, true)
                    _statusBanner.value = "Shop workspace ready!"
                }
                .onFailure { err ->
                    _userProfile.value = UiState.Error(err.localizedMessage ?: "Could not create shop")
                }
        }
    }

    fun joinShopByCode(code: String, deviceCode: DeviceCode) {
        viewModelScope.launch {
            _userProfile.value = UiState.Loading
            repository.joinShopByCode(code, deviceCode)
                .onSuccess { profile ->
                    _userProfile.value = UiState.Success(profile)
                    _pinUnlocked.value = true
                    startSyncForShop(profile.activeShopId, profile.role == UserRole.OWNER.name)
                    _statusBanner.value = "Connected to shop workspace!"
                }
                .onFailure { err ->
                    _userProfile.value = UiState.Error(err.localizedMessage ?: "Invalid join code")
                }
        }
    }

    fun unlockWithPin(pinInput: String): Boolean {
        val s = settings.value
        if (s.pinHash.isBlank()) {
            _pinUnlocked.value = true
            return true
        }
        val ok = PinSecurity.verifyPin(pinInput, s.pinSalt, s.pinHash)
        if (ok) _pinUnlocked.value = true
        return ok
    }

    fun lockSession() {
        if (settings.value.pinHash.isNotBlank()) {
            _pinUnlocked.value = false
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun triggerManualSync() {
        val shopId = activeShopId.value
        if (shopId.isBlank()) return
        viewModelScope.launch {
            _isSyncing.value = true
            repository.flushOutbox(shopId)
                .onSuccess { count ->
                    _statusBanner.value = if (count > 0) "Synced $count pending changes" else "All data up to date"
                }
                .onFailure { err ->
                    _statusBanner.value = "Offline — queued for sync (${err.localizedMessage ?: "retry later"})"
                }
            _isSyncing.value = false
        }
    }

    // --- BILLING CART OPERATIONS ---

    fun addOrUpdateCartItem(
        product: Product,
        quantity: Double,
        itemDiscount: Double = 0.0,
        variantId: String = "",
        variantName: String = "",
        weightEntriesKg: List<Double> = emptyList(),
        tareWeightKg: Double = 0.0
    ) {
        if (quantity <= 0.0) return
        _cart.update { cur ->
            val cleanVariantId = variantId.trim()
            val matchedVar = product.findVariant(cleanVariantId)
            val resolvedVariantName = variantName.ifBlank { matchedVar?.name.orEmpty() }
            val rate = product.rateForTier(cur.activeTier, cleanVariantId)
            val targetKey = "${product.id}::$cleanVariantId"
            val existingIdx = cur.items.indexOfFirst { it.lineKey == targetKey }
            val updated = cur.items.toMutableList()
            val newItem = CartItem(
                product = product,
                quantity = quantity,
                unitRate = rate,
                itemDiscount = itemDiscount,
                variantId = cleanVariantId,
                variantName = resolvedVariantName,
                weightEntriesKg = weightEntriesKg,
                tareWeightKg = tareWeightKg.coerceAtLeast(0.0)
            )
            if (existingIdx >= 0) {
                updated[existingIdx] = newItem
            } else {
                updated.add(newItem)
            }
            cur.copy(items = updated)
        }
    }

    fun removeCartItem(lineKey: String) {
        _cart.update { cur ->
            cur.copy(items = cur.items.filterNot { it.lineKey == lineKey || it.product.id == lineKey })
        }
    }

    fun selectCustomerForBill(customer: Customer?) {
        _cart.update { cur ->
            val newTier = if (customer != null) safeEnum(customer.priceTier, PriceTier.RETAIL) else cur.activeTier
            val repriced = cur.items.map { item ->
                item.copy(unitRate = item.product.rateForTier(newTier, item.variantId))
            }
            cur.copy(
                selectedCustomer = customer,
                walkInName = customer?.name ?: "Walk-in Customer",
                walkInMobile = customer?.mobile ?: "",
                activeTier = newTier,
                items = repriced
            )
        }
    }

    fun setPriceTier(tier: PriceTier) {
        _cart.update { cur ->
            val repriced = cur.items.map { item ->
                item.copy(unitRate = item.product.rateForTier(tier, item.variantId))
            }
            cur.copy(activeTier = tier, items = repriced)
        }
    }

    fun setWalkInDetails(name: String, mobile: String) {
        _cart.update { it.copy(walkInName = name, walkInMobile = mobile) }
    }

    fun setBillTaxConfig(gstInvoice: Boolean, interstate: Boolean, taxInclusive: Boolean) {
        _cart.update { it.copy(gstInvoice = gstInvoice, interstate = interstate, taxInclusive = taxInclusive) }
    }

    fun setBillDiscount(discount: Double) {
        _cart.update { it.copy(billDiscount = discount.coerceAtLeast(0.0)) }
    }

    fun setPaymentInputs(
        method: PaymentMethod,
        cashInput: Double? = null,
        upiInput: Double? = null,
        upiConfirmed: Boolean? = null
    ) {
        _cart.update { cur ->
            cur.copy(
                paymentMethod = method,
                cashInput = cashInput ?: cur.cashInput,
                upiInput = upiInput ?: cur.upiInput,
                upiConfirmed = upiConfirmed ?: cur.upiConfirmed
            )
        }
    }

    fun loadDraftIntoCart(draft: Invoice) {
        val currentProds = products.value
        val restoredItems = draft.items.mapNotNull { line ->
            val prod = currentProds.firstOrNull { it.id == line.productId } ?: Product(
                id = line.productId,
                name = line.productName,
                kannadaName = line.kannadaName,
                categoryName = line.categoryName,
                unit = line.unit,
                retailRate = line.rate,
                hsnCode = line.hsnCode,
                gstRate = line.gstRate
            )
            CartItem(
                product = prod,
                quantity = line.quantity,
                unitRate = line.rate,
                itemDiscount = line.itemDiscount,
                variantId = line.variantId,
                variantName = line.variantName,
                weightEntriesKg = if (line.quantity > 0.0 && prod.isWeightUnit()) listOf(line.quantity + line.tareWeightKg) else emptyList(),
                tareWeightKg = line.tareWeightKg
            )
        }
        val matchedCust = customers.value.firstOrNull { it.id == draft.customerId }
        _cart.value = BillingCartState(
            items = restoredItems,
            selectedCustomer = matchedCust,
            walkInName = draft.customerName,
            walkInMobile = draft.customerMobile,
            activeTier = safeEnum(draft.priceTier, PriceTier.RETAIL),
            gstInvoice = draft.gstInvoice,
            interstate = draft.interstate,
            taxInclusive = draft.taxInclusive,
            billDiscount = draft.billDiscount,
            editingDraftId = draft.id,
            idempotencyKey = UUID.randomUUID().toString()
        )
    }

    fun resetCart() {
        _cart.value = BillingCartState(gstInvoice = settings.value.defaultGstEnabled)
    }

    fun finalizeOrSaveDraft(asDraft: Boolean) {
        val shopId = activeShopId.value
        if (shopId.isBlank()) return
        val c = _cart.value
        if (c.items.isEmpty()) {
            _statusBanner.value = "Add at least one product to the cart"
            return
        }
        val summary = cartCalculation.value
        if (!asDraft && c.paymentMethod == PaymentMethod.UPI && !c.upiConfirmed) {
            _statusBanner.value = "Please confirm that UPI payment has been received"
            return
        }

        val paySummary = if (asDraft) {
            BillingCalculator.calculatePayments(summary.grandTotal, PaymentMethod.DRAFT, 0.0, 0.0, false)
        } else {
            BillingCalculator.calculatePayments(
                summary.grandTotal,
                c.paymentMethod,
                c.cashInput,
                c.upiInput,
                c.upiConfirmed
            )
        }

        viewModelScope.launch {
            var customerId = c.selectedCustomer?.id.orEmpty()
            var customerName = c.selectedCustomer?.name ?: c.walkInName.ifBlank { "Walk-in Customer" }
            var customerMobile = c.selectedCustomer?.mobile ?: c.walkInMobile.trim()

            // If customer provided a mobile number or took Udari credit, auto-create customer record if needed
            if (!asDraft && customerId.isBlank() && (customerMobile.isNotBlank() || paySummary.balanceAmount > 0.0)) {
                val createdCust = repository.saveCustomer(
                    shopId = shopId,
                    customer = Customer(
                        name = if (customerName == "Walk-in Customer" && customerMobile.isNotBlank()) "Customer $customerMobile" else customerName,
                        mobile = customerMobile,
                        priceTier = c.activeTier.name
                    ),
                    isNew = true
                ).getOrNull()
                if (createdCust != null) {
                    customerId = createdCust.id
                    customerName = createdCust.name
                    customerMobile = createdCust.mobile
                }
            }

            val devCode = deviceCode.value
            val invNum = repository.generateNextInvoiceNumber(shopId, devCode)
            val profileName = (_userProfile.value as? UiState.Success)?.data?.displayName.orEmpty()

            val invoice = Invoice(
                id = c.editingDraftId,
                shopId = shopId,
                invoiceNumber = invNum,
                idempotencyKey = c.idempotencyKey,
                deviceCode = devCode,
                createdByUid = currentUserId,
                createdByName = profileName,
                customerId = customerId,
                customerName = customerName,
                customerMobile = customerMobile,
                priceTier = c.activeTier.name,
                gstInvoice = c.gstInvoice,
                interstate = c.interstate,
                taxInclusive = c.taxInclusive,
                draft = asDraft,
                subtotal = summary.subtotal,
                itemDiscountsTotal = summary.itemDiscountsTotal,
                billDiscount = summary.billDiscount,
                taxableValue = summary.taxableValue,
                cgstTotal = summary.cgstTotal,
                sgstTotal = summary.sgstTotal,
                igstTotal = summary.igstTotal,
                grandTotal = summary.grandTotal,
                cashPaid = paySummary.cashPaid,
                upiPaid = paySummary.upiPaid,
                paidAmount = paySummary.paidAmount,
                balanceAmount = paySummary.balanceAmount,
                paymentMethod = paySummary.paymentMethod.name,
                paymentStatus = paySummary.paymentStatus.name,
                upiConfirmed = c.upiConfirmed,
                items = summary.lineItems,
                createdAtMillis = System.currentTimeMillis()
            )

            repository.finalizeOrSaveInvoice(shopId, invoice, c.idempotencyKey)
                .onSuccess { saved ->
                    if (!asDraft) {
                        _lastFinalizedInvoice.value = saved
                    } else {
                        _statusBanner.value = "Draft saved: ${saved.invoiceNumber}"
                    }
                    resetCart()
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to save bill"
                }
        }
    }

    fun dismissLastInvoiceDialog() {
        _lastFinalizedInvoice.value = null
    }

    // --- OWNER & CATALOGUE MUTATIONS ---

    fun saveCategory(existing: Category?, name: String) {
        if (!isOwner) {
            _statusBanner.value = "Only Owner can manage categories"
            return
        }
        val shopId = activeShopId.value
        viewModelScope.launch {
            repository.saveCategory(shopId, existing, name)
                .onSuccess { _statusBanner.value = "Category saved" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save category" }
        }
    }

    fun deleteCategory(categoryId: String) {
        if (!isOwner) {
            _statusBanner.value = "Only Owner can delete categories"
            return
        }
        val shopId = activeShopId.value
        viewModelScope.launch {
            repository.deleteCategory(shopId, categoryId)
                .onSuccess { _statusBanner.value = "Category deleted" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    fun saveSubcategory(categoryId: String, existing: Subcategory?, name: String) {
        if (!isOwner) {
            _statusBanner.value = "Only Owner can manage subcategories"
            return
        }
        val shopId = activeShopId.value
        viewModelScope.launch {
            repository.saveSubcategory(shopId, categoryId, existing, name)
                .onSuccess { _statusBanner.value = "Subcategory saved" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save subcategory" }
        }
    }

    fun saveProduct(product: Product, isNew: Boolean, localImageUri: String? = null, onSaved: ((Product) -> Unit)? = null) {
        val shopId = activeShopId.value
        if (shopId.isBlank()) return
        viewModelScope.launch {
            repository.saveProduct(shopId, product, isNew, currentUserId)
                .onSuccess { saved ->
                    if (!localImageUri.isNullOrBlank()) {
                        repository.setProductImageUri(saved.id, localImageUri)
                    }
                    // Keep matching cart lines in sync with updated product & fixed rate
                    _cart.update { cur ->
                        val updatedLines = cur.items.map { line ->
                            if (line.product.id == saved.id) {
                                val updatedVariant = saved.findVariant(line.variantId)
                                line.copy(
                                    product = saved,
                                    unitRate = saved.rateForTier(cur.activeTier, line.variantId),
                                    variantName = updatedVariant?.name ?: line.variantName
                                )
                            } else line
                        }
                        cur.copy(items = updatedLines)
                    }
                    _statusBanner.value = "Saved ${saved.name}"
                    onSaved?.invoke(saved)
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save product" }
        }
    }

    fun saveInlineRateUpdate(
        product: Product,
        variantId: String?,
        newRetailRate: Double,
        newWholesaleRate: Double? = null,
        newRegularRate: Double? = null,
        newSpecialRate: Double? = null,
        onSaved: ((Product) -> Unit)? = null
    ) {
        if (newRetailRate <= 0.0) {
            _statusBanner.value = "Enter a valid rate above ₹0"
            return
        }
        val cleanVarId = variantId?.trim().orEmpty()
        val updatedProduct = if (cleanVarId.isNotBlank()) {
            val updatedVarieties = product.varieties.map { v ->
                if (v.id == cleanVarId) {
                    v.copy(
                        retailRate = newRetailRate,
                        wholesaleRate = newWholesaleRate ?: v.wholesaleRate,
                        regularRate = newRegularRate ?: v.regularRate,
                        specialRate = newSpecialRate ?: v.specialRate
                    )
                } else v
            }
            product.copy(varieties = updatedVarieties)
        } else {
            product.copy(
                retailRate = newRetailRate,
                wholesaleRate = newWholesaleRate ?: product.wholesaleRate,
                regularRate = newRegularRate ?: product.regularRate,
                specialRate = newSpecialRate ?: product.specialRate
            )
        }
        saveProduct(updatedProduct, isNew = false, onSaved = onSaved)
    }

    fun quickAddVarietyToProduct(
        product: Product,
        varietyName: String,
        retailRate: Double,
        wholesaleRate: Double = 0.0,
        barcode: String = "",
        onSaved: ((Product, ProductVariant) -> Unit)? = null
    ) {
        val cleanName = varietyName.trim()
        if (cleanName.isBlank() || retailRate <= 0.0) {
            _statusBanner.value = "Enter variety name and rate"
            return
        }
        val newVar = ProductVariant(
            id = "var_${UUID.randomUUID().toString().replace("-", "").take(8)}",
            name = cleanName.take(80),
            retailRate = retailRate,
            wholesaleRate = wholesaleRate,
            barcode = barcode.trim().take(64),
            active = true
        )
        val updated = product.copy(
            varieties = product.varieties + newVar,
            retailRate = if (product.retailRate > 0.0) product.retailRate else retailRate
        )
        saveProduct(updated, isNew = false) { saved ->
            val created = saved.varieties.lastOrNull { it.name == cleanName } ?: newVar
            onSaved?.invoke(saved, created)
        }
    }

    fun adjustStock(product: Product, type: AdjustmentType, delta: Double, reason: String) {
        if (!isOwner) {
            _statusBanner.value = "Only Owner can adjust inventory"
            return
        }
        val shopId = activeShopId.value
        viewModelScope.launch {
            repository.adjustStock(shopId, product, type, delta, reason)
                .onSuccess { _statusBanner.value = "Stock updated for ${product.name}" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Stock update failed" }
        }
    }

    fun saveCustomer(customer: Customer, isNew: Boolean) {
        val shopId = activeShopId.value
        if (!isOwner && isNew && customer.priceTier != PriceTier.RETAIL.name) {
            _statusBanner.value = "Staff can create Retail customers; Owner assigns special tiers"
            return
        }
        viewModelScope.launch {
            repository.saveCustomer(shopId, customer, isNew)
                .onSuccess { _statusBanner.value = "Saved customer ${it.name}" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save customer" }
        }
    }

    fun recordUdariRepayment(
        customer: Customer,
        invoice: Invoice?,
        amount: Double,
        method: String,
        upiConfirmed: Boolean,
        note: String
    ) {
        val shopId = activeShopId.value
        viewModelScope.launch {
            repository.recordUdariRepayment(shopId, customer, invoice, amount, method, upiConfirmed, note)
                .onSuccess { _statusBanner.value = "Recorded payment of ${BillingCalculator.formatInr(amount)}" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Repayment failed" }
        }
    }

    fun cancelInvoice(invoice: Invoice, reason: String) {
        if (!isOwner) {
            _statusBanner.value = "Only Owner can cancel finalized invoices"
            return
        }
        val shopId = activeShopId.value
        viewModelScope.launch {
            repository.cancelInvoiceAsOwner(shopId, invoice, reason)
                .onSuccess { _statusBanner.value = "Cancelled ${invoice.invoiceNumber} & reversed ledger" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Cancellation failed" }
        }
    }

    fun saveSettings(updated: ShopSettings, newPin: String?) {
        if (!isOwner) {
            _statusBanner.value = "Only Owner can change shop settings"
            return
        }
        viewModelScope.launch {
            val finalSettings = if (!newPin.isNullOrBlank()) {
                val salt = PinSecurity.generateSalt()
                val hash = PinSecurity.hashPin(newPin, salt)
                updated.copy(pinSalt = salt, pinHash = hash)
            } else {
                updated
            }
            repository.saveSettings(finalSettings)
                .onSuccess { _statusBanner.value = "Shop settings updated" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save settings" }
        }
    }

    fun saveShopQrUri(uri: String) {
        viewModelScope.launch {
            repository.setShopQrImageUri(uri)
            _statusBanner.value = "Shop payment QR updated"
        }
    }

    fun saveExtractedUpiInfo(upiId: String, payeeName: String) {
        val cleanId = upiId.trim()
        if (cleanId.isBlank() || !cleanId.contains("@")) return
        viewModelScope.launch {
            repository.setScannedUpiInfo(cleanId, payeeName)
            if (isOwner) {
                val cur = settings.value
                if (cur.shopId.isNotBlank()) {
                    val updated = cur.copy(
                        ownerUpiId = cleanId,
                        ownerUpiName = payeeName.ifBlank { cur.ownerUpiName }
                    )
                    repository.saveSettings(updated)
                }
            }
            _statusBanner.value = "UPI ID detected & saved: $cleanId (Fixed-amount QR ready)"
        }
    }

    fun setDeviceCode(code: DeviceCode) {
        val profile = (_userProfile.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.updateDeviceCode(profile, code)
                .onSuccess { _statusBanner.value = "Terminal set to ${code.name}" }
        }
    }

    fun resolveConflict(conflictId: String) {
        viewModelScope.launch { repository.resolveConflict(conflictId) }
    }

    suspend fun exportBackupJson(): Result<String> {
        val shopId = activeShopId.value
        return repository.exportFullBackupJson(shopId)
    }

    fun restoreBackupJson(rawJson: String) {
        if (!isOwner) {
            _statusBanner.value = "Only Owner can restore backups"
            return
        }
        val shopId = activeShopId.value
        viewModelScope.launch {
            repository.restoreFullBackupJson(shopId, rawJson)
                .onSuccess { count -> _statusBanner.value = "Restored $count records from backup" }
                .onFailure { _statusBanner.value = "Restore failed: ${it.localizedMessage}" }
        }
    }

    suspend fun exportProductsCsv(): String = repository.exportProductsCsv(activeShopId.value)

    fun importProductsCsv(csvText: String) {
        if (!isOwner) {
            _statusBanner.value = "Only Owner can import products"
            return
        }
        viewModelScope.launch {
            repository.importProductsCsv(activeShopId.value, csvText)
                .onSuccess { count -> _statusBanner.value = "Imported $count products" }
                .onFailure { _statusBanner.value = "CSV import error: ${it.localizedMessage}" }
        }
    }

    fun stopSyncOnSignOut() {
        repository.stopRealtimeSync()
    }
}
