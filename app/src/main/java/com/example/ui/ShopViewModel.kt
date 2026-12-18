package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ShopRepository
import com.example.domain.BillCalculationSummary
import com.example.domain.BillingCalculator
import com.example.domain.PaymentSplitSummary
import com.example.domain.PinSecurity
import com.example.model.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID

enum class NavTab { HOME, BILL, PRODUCTS, UDARI, MORE }
enum class MoreSubScreen { HUB, BILL_HISTORY, INVENTORY, REPORTS, SETTINGS, AUDIT_LOG }

data class BillingCartState(
    val items: List<CartItem> = emptyList(),
    val priceTier: PriceTier = PriceTier.RETAIL,
    val selectedCustomerId: String = "",
    val customerName: String = "",
    val customerMobile: String = "",
    val customerGstin: String = "",
    val autoFilledCustomer: Boolean = false,
    val billDiscountPaise: Long = 0L,
    val gstEnabled: Boolean = false,
    val interstate: Boolean = false,
    val taxInclusive: Boolean = false,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val cashInputPaise: Long = 0L,
    val upiInputPaise: Long = 0L,
    val upiConfirmed: Boolean = false
)

data class DashboardMetrics(
    val todaySalesPaise: Long = 0L,
    val cashCollectedPaise: Long = 0L,
    val upiCollectedPaise: Long = 0L,
    val creditGivenPaise: Long = 0L,
    val gstCollectedPaise: Long = 0L,
    val pendingUdariPaise: Long = 0L,
    val lowStockProducts: List<Product> = emptyList(),
    val todayInvoiceCount: Int = 0
)

data class ShopUiMessage(
    val id: Long = System.nanoTime(),
    val text: String,
    val isError: Boolean = false
)

class ShopViewModel(
    private val repo: ShopRepository
) : ViewModel() {

    private val _sessionState = MutableStateFlow<PosSessionState>(PosSessionState.Loading)
    val sessionState: StateFlow<PosSessionState> = _sessionState.asStateFlow()

    private val _selectedTab = MutableStateFlow(NavTab.HOME)
    val selectedTab: StateFlow<NavTab> = _selectedTab.asStateFlow()

    private val _moreSubScreen = MutableStateFlow(MoreSubScreen.HUB)
    val moreSubScreen: StateFlow<MoreSubScreen> = _moreSubScreen.asStateFlow()

    private val _message = MutableStateFlow<ShopUiMessage?>(null)
    val message: StateFlow<ShopUiMessage?> = _message.asStateFlow()

    private val _lastCreatedInvoice = MutableStateFlow<Invoice?>(null)
    val lastCreatedInvoice: StateFlow<Invoice?> = _lastCreatedInvoice.asStateFlow()

    private val _cart = MutableStateFlow(BillingCartState())
    val cart: StateFlow<BillingCartState> = _cart.asStateFlow()

    private val _isSavingBill = MutableStateFlow(false)
    val isSavingBill: StateFlow<Boolean> = _isSavingBill.asStateFlow()

    private val _lastInteractionMillis = MutableStateFlow(System.currentTimeMillis())

    private val _scannedBarcodeEvent = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val scannedBarcodeEvent: SharedFlow<String> = _scannedBarcodeEvent.asSharedFlow()

    private var pendingBillIdempotencyKey: String = UUID.randomUUID().toString()
    private var initialBootstrapDone = false

    val settings: StateFlow<ShopSettings> = repo.observeSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ShopSettings())

    val uiLanguage: StateFlow<AppLanguage> = combine(repo.uiLanguageFlow, settings) { prefLang, s ->
        safeEnum(prefLang.ifBlank { s.uiLanguage }, AppLanguage.ENGLISH)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppLanguage.ENGLISH)

    val deviceCode: StateFlow<String> = repo.deviceCodeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DeviceCode.D1.name)

    val lastBackupMillis: StateFlow<Long> = repo.lastBackupMillisFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val shopQrUri: StateFlow<String> = repo.shopQrUriFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val scannedUpiInfo: StateFlow<Pair<String, String>> = repo.scannedUpiInfoFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "" to "")

    val productImages: StateFlow<Map<String, String>> = repo.productImagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val categories: StateFlow<List<Category>> = repo.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subcategories: StateFlow<List<Subcategory>> = repo.observeSubcategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val products: StateFlow<List<Product>> = repo.observeProducts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customers: StateFlow<List<Customer>> = repo.observeCustomers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val invoices: StateFlow<List<Invoice>> = repo.observeInvoices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val payments: StateFlow<List<PaymentRecord>> = repo.observePayments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val udariLedger: StateFlow<List<UdariEntry>> = repo.observeUdariLedger()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stockAdjustments: StateFlow<List<StockAdjustment>> = repo.observeStockAdjustments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntry>> = repo.observeAuditLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentRole: StateFlow<UserRole> = sessionState.map { st ->
        if (st is PosSessionState.Unlocked) st.role else UserRole.STAFF
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserRole.STAFF)

    val isOwner: Boolean
        get() = (_sessionState.value as? PosSessionState.Unlocked)?.role == UserRole.OWNER

    val billSummary: StateFlow<BillCalculationSummary> = combine(_cart, settings) { c, s ->
        val rounding = safeEnum(s.roundingMode, RoundingMode.NEAREST_RUPEE)
        BillingCalculator.calculateLineAndBill(
            cartItems = c.items,
            billDiscountPaise = c.billDiscountPaise,
            gstEnabled = c.gstEnabled,
            interstate = c.interstate,
            taxInclusive = c.taxInclusive,
            roundingMode = rounding
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        BillCalculationSummary(emptyList(), 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L)
    )

    val paymentSummary: StateFlow<PaymentSplitSummary> = combine(_cart, billSummary) { c, sum ->
        BillingCalculator.calculatePayments(
            grandTotalPaise = sum.grandTotalPaise,
            selectedMethod = c.paymentMethod,
            cashInputPaise = c.cashInputPaise,
            upiInputPaise = c.upiInputPaise,
            upiConfirmed = c.upiConfirmed
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PaymentSplitSummary(0L, 0L, 0L, 0L, PaymentMethod.CASH, PaymentStatus.PAID)
    )

    val dashboardMetrics: StateFlow<DashboardMetrics> = combine(invoices, payments, customers, products) { invs, pays, custs, prods ->
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayInvs = invs.filter {
            !it.draft && it.paymentStatus != PaymentStatus.CANCELLED.name && it.createdAtMillis >= startOfDay
        }
        val todayPays = pays.filter { it.createdAtMillis >= startOfDay }
        val cashCollected = todayPays.filter { it.method.equals("CASH", true) }.sumOf { it.amountPaise }.coerceAtLeast(0L)
        val upiCollected = todayPays.filter { it.method.equals("UPI", true) && it.upiConfirmed }.sumOf { it.amountPaise }.coerceAtLeast(0L)
        val creditGiven = todayInvs.sumOf { it.balanceAmountPaise }
        val gstTotal = todayInvs.sumOf { it.cgstTotalPaise + it.sgstTotalPaise + it.igstTotalPaise }
        val pendingUdari = custs.sumOf { it.outstandingUdariPaise }
        val lowStock = prods.filter { it.active && it.trackStock && it.currentStock <= it.lowStockThreshold }
            .sortedBy { it.currentStock }

        DashboardMetrics(
            todaySalesPaise = todayInvs.sumOf { it.grandTotalPaise },
            cashCollectedPaise = cashCollected,
            upiCollectedPaise = upiCollected,
            creditGivenPaise = creditGiven,
            gstCollectedPaise = gstTotal,
            pendingUdariPaise = pendingUdari,
            lowStockProducts = lowStock,
            todayInvoiceCount = todayInvs.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardMetrics())

    init {
        viewModelScope.launch {
            val s = repo.ensureLocalShopBootstrapped()
            initialBootstrapDone = true
            _cart.update { it.copy(gstEnabled = s.defaultGstEnabled) }
            val hasOwnerPin = s.ownerPinHash.isNotBlank() && s.ownerPinSalt.isNotBlank()
            val hasStaffPin = s.staffPinHash.isNotBlank() && s.staffPinSalt.isNotBlank()
            _sessionState.value = if (!hasOwnerPin) {
                PosSessionState.OwnerPinSetup
            } else {
                PosSessionState.Locked(hasStaffPin = hasStaffPin)
            }
        }
    }

    // --- Session & PIN Security ---

    fun recordUserInteraction() {
        _lastInteractionMillis.value = System.currentTimeMillis()
    }

    fun checkInactivityLock() {
        if (!initialBootstrapDone) return
        val current = _sessionState.value
        if (current !is PosSessionState.Unlocked) return
        val timeoutMinutes = settings.value.autoLockMinutes
        if (timeoutMinutes <= 0) return
        val elapsedMs = System.currentTimeMillis() - _lastInteractionMillis.value
        if (elapsedMs >= timeoutMinutes * 60_000L) {
            lockSession("Locked after $timeoutMinutes min inactivity")
        }
    }

    fun setupOwnerPin(ownerPin: String, confirmPin: String, staffPin: String) {
        val cleanOwner = ownerPin.trim()
        val cleanConfirm = confirmPin.trim()
        val cleanStaff = staffPin.trim()

        if (cleanOwner.length !in 4..6 || !cleanOwner.all(Char::isDigit)) {
            postMessage("Owner PIN must be 4 to 6 digits", isError = true)
            return
        }
        if (cleanOwner != cleanConfirm) {
            postMessage("Owner PINs do not match", isError = true)
            return
        }
        if (cleanStaff.isNotEmpty()) {
            if (cleanStaff.length !in 4..6 || !cleanStaff.all(Char::isDigit)) {
                postMessage("Staff PIN must be 4 to 6 digits", isError = true)
                return
            }
            if (cleanStaff == cleanOwner) {
                postMessage("Staff PIN must be different from Owner PIN", isError = true)
                return
            }
        }

        viewModelScope.launch {
            val ownerSalt = PinSecurity.generateSalt()
            val ownerHash = PinSecurity.hashPin(cleanOwner, ownerSalt)
            val staffSalt = if (cleanStaff.isNotEmpty()) PinSecurity.generateSalt() else ""
            val staffHash = if (cleanStaff.isNotEmpty()) PinSecurity.hashPin(cleanStaff, staffSalt) else ""
            val updated = settings.value.copy(
                ownerPinHash = ownerHash,
                ownerPinSalt = ownerSalt,
                staffPinHash = staffHash,
                staffPinSalt = staffSalt
            )
            repo.saveSettings(updated).onSuccess {
                _lastInteractionMillis.value = System.currentTimeMillis()
                _sessionState.value = PosSessionState.Unlocked(UserRole.OWNER)
                postMessage("Owner PIN saved. POS unlocked.")
            }.onFailure {
                postMessage(it.message ?: "Failed to save PIN", isError = true)
            }
        }
    }

    fun unlockWithPin(pin: String) {
        val clean = pin.trim()
        val s = settings.value
        val ownerOk = PinSecurity.verifyPin(clean, s.ownerPinSalt, s.ownerPinHash)
        if (ownerOk) {
            _lastInteractionMillis.value = System.currentTimeMillis()
            _sessionState.value = PosSessionState.Unlocked(UserRole.OWNER)
            postMessage("Unlocked as Owner")
            return
        }
        val hasStaffPin = s.staffPinHash.isNotBlank() && s.staffPinSalt.isNotBlank()
        if (hasStaffPin && PinSecurity.verifyPin(clean, s.staffPinSalt, s.staffPinHash)) {
            _lastInteractionMillis.value = System.currentTimeMillis()
            _sessionState.value = PosSessionState.Unlocked(UserRole.STAFF)
            if (_moreSubScreen.value == MoreSubScreen.REPORTS || _moreSubScreen.value == MoreSubScreen.SETTINGS) {
                _moreSubScreen.value = MoreSubScreen.HUB
            }
            postMessage("Unlocked as Staff")
            return
        }
        postMessage("Incorrect PIN. Please try again.", isError = true)
    }

    fun lockSession(notice: String? = null) {
        val s = settings.value
        val hasOwnerPin = s.ownerPinHash.isNotBlank() && s.ownerPinSalt.isNotBlank()
        if (!hasOwnerPin) {
            _sessionState.value = PosSessionState.OwnerPinSetup
            return
        }
        val hasStaffPin = s.staffPinHash.isNotBlank() && s.staffPinSalt.isNotBlank()
        _sessionState.value = PosSessionState.Locked(hasStaffPin = hasStaffPin)
        if (!notice.isNullOrBlank()) postMessage(notice)
    }

    fun updateOwnerPin(currentPin: String, newPin: String, confirmPin: String) {
        if (!requireOwner("change Owner PIN")) return
        val s = settings.value
        if (!PinSecurity.verifyPin(currentPin.trim(), s.ownerPinSalt, s.ownerPinHash)) {
            postMessage("Current Owner PIN is incorrect", isError = true)
            return
        }
        val clean = newPin.trim()
        if (clean.length !in 4..6 || !clean.all(Char::isDigit)) {
            postMessage("New PIN must be 4 to 6 digits", isError = true)
            return
        }
        if (clean != confirmPin.trim()) {
            postMessage("New PINs do not match", isError = true)
            return
        }
        if (s.staffPinHash.isNotBlank() && PinSecurity.verifyPin(clean, s.staffPinSalt, s.staffPinHash)) {
            postMessage("Owner PIN cannot match Staff PIN", isError = true)
            return
        }
        viewModelScope.launch {
            val salt = PinSecurity.generateSalt()
            val hash = PinSecurity.hashPin(clean, salt)
            repo.saveSettings(s.copy(ownerPinHash = hash, ownerPinSalt = salt)).onSuccess {
                postMessage("Owner PIN updated")
            }
        }
    }

    fun updateStaffPin(newStaffPin: String) {
        if (!requireOwner("manage Staff PIN")) return
        val s = settings.value
        val clean = newStaffPin.trim()
        if (clean.isEmpty()) {
            viewModelScope.launch {
                repo.saveSettings(s.copy(staffPinHash = "", staffPinSalt = "")).onSuccess {
                    postMessage("Staff PIN cleared (Owner PIN only)")
                }
            }
            return
        }
        if (clean.length !in 4..6 || !clean.all(Char::isDigit)) {
            postMessage("Staff PIN must be 4 to 6 digits", isError = true)
            return
        }
        if (PinSecurity.verifyPin(clean, s.ownerPinSalt, s.ownerPinHash)) {
            postMessage("Staff PIN must differ from Owner PIN", isError = true)
            return
        }
        viewModelScope.launch {
            val salt = PinSecurity.generateSalt()
            val hash = PinSecurity.hashPin(clean, salt)
            repo.saveSettings(s.copy(staffPinHash = hash, staffPinSalt = salt)).onSuccess {
                postMessage("Staff PIN updated")
            }
        }
    }

    fun setUiLanguage(lang: AppLanguage) {
        recordUserInteraction()
        viewModelScope.launch {
            repo.setUiLanguage(lang)
        }
    }

    fun toggleUiLanguage() {
        val next = if (uiLanguage.value == AppLanguage.ENGLISH) AppLanguage.KANNADA else AppLanguage.ENGLISH
        setUiLanguage(next)
    }

    fun postMessage(text: String, isError: Boolean = false) {
        _message.value = ShopUiMessage(text = text, isError = isError)
    }

    fun clearMessage() {
        _message.value = null
    }

    fun dismissInvoiceDialog() {
        _lastCreatedInvoice.value = null
    }

    fun selectTab(tab: NavTab) {
        recordUserInteraction()
        _selectedTab.value = tab
        if (tab == NavTab.MORE) _moreSubScreen.value = MoreSubScreen.HUB
    }

    fun openMoreSubScreen(sub: MoreSubScreen) {
        recordUserInteraction()
        if ((sub == MoreSubScreen.REPORTS || sub == MoreSubScreen.SETTINGS || sub == MoreSubScreen.AUDIT_LOG) && !isOwner) {
            postMessage("Owner PIN required for this section", isError = true)
            return
        }
        _selectedTab.value = NavTab.MORE
        _moreSubScreen.value = sub
    }

    fun forwardHardwareBarcode(rawBarcode: String) {
        val code = rawBarcode.trim()
        if (code.length < 3) return
        recordUserInteraction()
        if (_selectedTab.value != NavTab.BILL) {
            _selectedTab.value = NavTab.BILL
        }
        _scannedBarcodeEvent.tryEmit(code)
    }

    // --- Cart & Billing ---

    fun setPriceTier(tier: PriceTier) {
        recordUserInteraction()
        _cart.update { state ->
            val repriced = state.items.map { ci ->
                ci.copy(unitRatePaise = ci.product.rateForTierPaise(tier, ci.variantId))
            }
            state.copy(priceTier = tier, items = repriced)
        }
    }

    fun addOrUpdateCartItem(
        product: Product,
        quantity: Double,
        customRatePaise: Long? = null,
        discountPaise: Long = 0L,
        variant: ProductVariant? = null,
        weightEntriesKg: List<Double> = emptyList(),
        tareWeightKg: Double = 0.0,
        serialNumber: String = ""
    ) {
        recordUserInteraction()
        val safeQty = BillingCalculator.roundQty(quantity, 3)
        if (safeQty <= 0.0) {
            postMessage("Quantity / weight must be greater than 0", isError = true)
            return
        }
        val activeRole = currentRole.value
        val vId = variant?.id.orEmpty()
        val vName = variant?.name.orEmpty()
        val defaultRate = variant?.rateForTierPaise(_cart.value.priceTier)
            ?: product.rateForTierPaise(_cart.value.priceTier)
        // Staff cannot override the product rate during billing
        val ratePaise = if (activeRole == UserRole.OWNER && customRatePaise != null && customRatePaise > 0L) {
            customRatePaise
        } else {
            defaultRate
        }
        if (ratePaise <= 0L) {
            postMessage("Set a valid rate for ${product.name} first", isError = true)
            return
        }

        // Check staff max item discount %
        val lineGrossPaise = BillingCalculator.lineGrossPaise(safeQty, ratePaise)
        val safeDiscPaise = discountPaise.coerceIn(0L, lineGrossPaise)
        if (activeRole != UserRole.OWNER && safeDiscPaise > 0L) {
            val maxAllowed = BillingCalculator.maxDiscountAllowedPaise(lineGrossPaise, settings.value.maxStaffDiscountPercent)
            if (safeDiscPaise > maxAllowed) {
                postMessage(
                    "Staff discount cannot exceed ${settings.value.maxStaffDiscountPercent}% (${BillingCalculator.formatInr(maxAllowed)})",
                    isError = true
                )
                return
            }
        }

        val cleanSerial = serialNumber.trim()
        val cleanEntries = weightEntriesKg.filter { it > 0.0001 }.map { BillingCalculator.roundQty(it, 3) }
        val cleanTare = BillingCalculator.roundQty(tareWeightKg.coerceAtLeast(0.0), 3)
        val lineKey = "${product.id}::$vId::$cleanSerial"

        _cart.update { state ->
            val idx = state.items.indexOfFirst { it.lineKey == lineKey }
            val newItems = state.items.toMutableList()
            val item = CartItem(
                product = product,
                quantity = safeQty,
                unitRatePaise = ratePaise,
                itemDiscountPaise = safeDiscPaise,
                variantId = vId,
                variantName = vName,
                weightEntriesKg = cleanEntries,
                tareWeightKg = cleanTare,
                serialNumber = cleanSerial
            )
            if (idx >= 0) newItems[idx] = item else newItems.add(item)
            state.copy(items = newItems)
        }
    }

    fun removeCartItem(lineKey: String) {
        recordUserInteraction()
        _cart.update { state -> state.copy(items = state.items.filterNot { it.lineKey == lineKey }) }
    }

    fun clearCart() {
        recordUserInteraction()
        pendingBillIdempotencyKey = UUID.randomUUID().toString()
        _cart.value = BillingCartState(gstEnabled = settings.value.defaultGstEnabled)
    }

    fun updateCartCustomer(customer: Customer?) {
        recordUserInteraction()
        if (customer == null) {
            _cart.update {
                it.copy(selectedCustomerId = "", customerName = "", customerMobile = "", autoFilledCustomer = false)
            }
        } else {
            val tier = safeEnum(customer.priceTier, PriceTier.RETAIL)
            _cart.update { state ->
                val repriced = state.items.map { ci ->
                    ci.copy(unitRatePaise = ci.product.rateForTierPaise(tier, ci.variantId))
                }
                state.copy(
                    selectedCustomerId = customer.id,
                    customerName = customer.name,
                    customerMobile = customer.mobile,
                    priceTier = tier,
                    items = repriced,
                    autoFilledCustomer = true
                )
            }
        }
    }

    fun updateCustomerNameInput(name: String) {
        recordUserInteraction()
        _cart.update { it.copy(customerName = name, autoFilledCustomer = false) }
    }

    fun updateCustomerMobileInput(mobile: String) {
        recordUserInteraction()
        _cart.update { it.copy(customerMobile = mobile) }
        val digits = mobile.filter(Char::isDigit)
        if (digits.length >= 10) {
            viewModelScope.launch {
                val found = repo.findCustomerByMobile(digits)
                if (found != null) {
                    _cart.update { cur ->
                        if (cur.customerMobile.filter(Char::isDigit) == digits) {
                            cur.copy(
                                selectedCustomerId = found.id,
                                customerName = found.name,
                                autoFilledCustomer = true
                            )
                        } else cur
                    }
                }
            }
        }
    }

    fun updateCustomerGstin(gstin: String) {
        recordUserInteraction()
        _cart.update { it.copy(customerGstin = gstin.uppercase()) }
    }

    fun updateBillDiscountPaise(discountPaise: Long) {
        recordUserInteraction()
        _cart.update { it.copy(billDiscountPaise = discountPaise.coerceAtLeast(0L)) }
    }

    fun updateTaxOptions(gstEnabled: Boolean, interstate: Boolean, taxInclusive: Boolean) {
        recordUserInteraction()
        _cart.update {
            it.copy(gstEnabled = gstEnabled, interstate = interstate, taxInclusive = taxInclusive)
        }
    }

    fun updatePaymentInputs(
        method: PaymentMethod,
        cashPaise: Long,
        upiPaise: Long,
        upiConfirmed: Boolean
    ) {
        recordUserInteraction()
        _cart.update {
            it.copy(
                paymentMethod = method,
                cashInputPaise = cashPaise.coerceAtLeast(0L),
                upiInputPaise = upiPaise.coerceAtLeast(0L),
                upiConfirmed = upiConfirmed
            )
        }
    }

    /**
     * Save bill explicitly as Normal Bill (`gstInvoice = false`) or GST Bill (`gstInvoice = true`),
     * matching the two required save buttons on every bill.
     */
    fun finalizeBill(gstInvoice: Boolean, asDraft: Boolean = false) {
        recordUserInteraction()
        if (_isSavingBill.value) return
        val currentCart = _cart.value
        if (currentCart.items.isEmpty()) {
            postMessage("Add at least one item to the bill", isError = true)
            return
        }

        val rounding = safeEnum(settings.value.roundingMode, RoundingMode.NEAREST_RUPEE)
        val summary = BillingCalculator.calculateLineAndBill(
            cartItems = currentCart.items,
            billDiscountPaise = currentCart.billDiscountPaise,
            gstEnabled = gstInvoice,
            interstate = currentCart.interstate,
            taxInclusive = currentCart.taxInclusive,
            roundingMode = rounding
        )

        val role = currentRole.value
        val totalDiscountPaise = summary.itemDiscountsTotalPaise + summary.billDiscountPaise
        if (role != UserRole.OWNER && !asDraft) {
            val maxAllowed = BillingCalculator.maxDiscountAllowedPaise(
                summary.subtotalPaise,
                settings.value.maxStaffDiscountPercent
            )
            if (totalDiscountPaise > maxAllowed) {
                postMessage(
                    "Staff discount limit exceeded (max ${settings.value.maxStaffDiscountPercent}% = ${BillingCalculator.formatInr(maxAllowed)})",
                    isError = true
                )
                return
            }
        }

        val method = if (asDraft) PaymentMethod.DRAFT else currentCart.paymentMethod
        val pay = BillingCalculator.calculatePayments(
            grandTotalPaise = summary.grandTotalPaise,
            selectedMethod = method,
            cashInputPaise = currentCart.cashInputPaise,
            upiInputPaise = currentCart.upiInputPaise,
            upiConfirmed = currentCart.upiConfirmed
        )

        if (!asDraft && method == PaymentMethod.UPI && !currentCart.upiConfirmed) {
            postMessage("Confirm UPI payment received, or choose Udari/Cash", isError = true)
            return
        }
        if (!asDraft && method == PaymentMethod.SPLIT && currentCart.upiInputPaise > 0L && !currentCart.upiConfirmed) {
            postMessage("Please confirm UPI portion is received before saving", isError = true)
            return
        }

        val cleanMobile = currentCart.customerMobile.filter(Char::isDigit)
        val cleanName = currentCart.customerName.trim()

        if (!asDraft && pay.balanceAmountPaise > 0L && currentCart.selectedCustomerId.isBlank() && cleanName.isBlank()) {
            postMessage("Enter customer name & mobile for Udari / balance bill", isError = true)
            return
        }

        viewModelScope.launch {
            _isSavingBill.value = true
            try {
                // Auto-save customer by mobile number for next-time lookup
                var customerId = currentCart.selectedCustomerId
                val finalCustomerName = cleanName.ifBlank { "Walk-in Customer" }
                if (customerId.isBlank() && (cleanMobile.length >= 7 || (pay.balanceAmountPaise > 0L && cleanName.isNotBlank()))) {
                    val existing = if (cleanMobile.length >= 7) repo.findCustomerByMobile(cleanMobile) else null
                    if (existing != null) {
                        customerId = existing.id
                    } else {
                        val savedCust = repo.saveCustomer(
                            Customer(
                                name = finalCustomerName,
                                mobile = cleanMobile,
                                priceTier = currentCart.priceTier.name
                            ),
                            isNew = true
                        ).getOrNull()
                        if (savedCust != null) customerId = savedCust.id
                    }
                }

                val dev = deviceCode.value
                val invNumber = repo.generateNextInvoiceNumber(dev)
                val now = System.currentTimeMillis()
                val invoice = Invoice(
                    invoiceNumber = invNumber,
                    idempotencyKey = pendingBillIdempotencyKey,
                    deviceCode = dev,
                    createdByRole = role.name,
                    customerId = customerId,
                    customerName = finalCustomerName,
                    customerMobile = cleanMobile,
                    priceTier = currentCart.priceTier.name,
                    gstInvoice = gstInvoice,
                    interstate = currentCart.interstate,
                    taxInclusive = currentCart.taxInclusive,
                    draft = asDraft,
                    subtotalPaise = summary.subtotalPaise,
                    itemDiscountsTotalPaise = summary.itemDiscountsTotalPaise,
                    billDiscountPaise = summary.billDiscountPaise,
                    taxableValuePaise = summary.taxableValuePaise,
                    cgstTotalPaise = summary.cgstTotalPaise,
                    sgstTotalPaise = summary.sgstTotalPaise,
                    igstTotalPaise = summary.igstTotalPaise,
                    grandTotalPaise = summary.grandTotalPaise,
                    cashPaidPaise = pay.cashPaidPaise,
                    upiPaidPaise = pay.upiPaidPaise,
                    paidAmountPaise = pay.paidAmountPaise,
                    balanceAmountPaise = pay.balanceAmountPaise,
                    paymentMethod = pay.paymentMethod.name,
                    paymentStatus = pay.paymentStatus.name,
                    upiConfirmed = currentCart.upiConfirmed,
                    items = summary.lineItems,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
                repo.finalizeOrSaveInvoice(invoice, pendingBillIdempotencyKey).onSuccess { saved ->
                    _lastCreatedInvoice.value = saved
                    clearCart()
                    val label = if (asDraft) "Draft" else if (gstInvoice) "GST Bill" else "Normal Bill"
                    postMessage("$label ${saved.invoiceNumber} saved!")
                }.onFailure { err ->
                    postMessage(err.message ?: "Failed to save bill", isError = true)
                }
            } finally {
                _isSavingBill.value = false
            }
        }
    }

    fun resumeDraft(invoice: Invoice) {
        recordUserInteraction()
        val prodMap = products.value.associateBy { it.id }
        val restored = invoice.items.mapNotNull { line ->
            val p = prodMap[line.productId] ?: return@mapNotNull null
            CartItem(
                product = p,
                quantity = line.quantity,
                unitRatePaise = line.ratePaise,
                itemDiscountPaise = line.itemDiscountPaise,
                variantId = line.variantId,
                variantName = line.variantName,
                tareWeightKg = line.tareWeightKg,
                serialNumber = line.serialNumber
            )
        }
        _cart.value = BillingCartState(
            items = restored,
            priceTier = safeEnum(invoice.priceTier, PriceTier.RETAIL),
            selectedCustomerId = invoice.customerId,
            customerName = invoice.customerName,
            customerMobile = invoice.customerMobile,
            billDiscountPaise = invoice.billDiscountPaise,
            gstEnabled = invoice.gstInvoice,
            interstate = invoice.interstate,
            taxInclusive = invoice.taxInclusive
        )
        _selectedTab.value = NavTab.BILL
        postMessage("Loaded draft ${invoice.invoiceNumber}")
    }

    // --- Products, Varieties & Categories ---

    fun saveCategory(existing: Category?, name: String) {
        recordUserInteraction()
        viewModelScope.launch {
            repo.saveCategory(existing, name).onSuccess {
                postMessage("Category ${it.name} saved")
            }.onFailure {
                postMessage(it.message ?: "Failed to save category", isError = true)
            }
        }
    }

    fun deleteCategory(categoryId: String) {
        if (!requireOwner("delete categories")) return
        viewModelScope.launch {
            repo.deleteCategory(categoryId).onSuccess {
                postMessage("Category deleted")
            }.onFailure {
                postMessage(it.message ?: "Failed to delete category", isError = true)
            }
        }
    }

    fun saveSubcategory(categoryId: String, existing: Subcategory?, name: String) {
        recordUserInteraction()
        viewModelScope.launch {
            repo.saveSubcategory(categoryId, existing, name).onSuccess {
                postMessage("Subcategory saved")
            }.onFailure {
                postMessage(it.message ?: "Failed to save subcategory", isError = true)
            }
        }
    }

    fun saveProduct(
        product: Product,
        isNew: Boolean,
        imageUri: String? = null,
        onSaved: ((Product) -> Unit)? = null
    ) {
        recordUserInteraction()
        val role = currentRole.value
        viewModelScope.launch {
            repo.saveProduct(product, isNew, role).onSuccess { saved ->
                if (!imageUri.isNullOrBlank()) repo.setProductImageUri(saved.id, imageUri)
                postMessage("${saved.name} saved")
                onSaved?.invoke(saved)
            }.onFailure {
                postMessage(it.message ?: "Failed to save product", isError = true)
            }
        }
    }

    fun saveQuickVariety(
        product: Product,
        varietyName: String,
        retailRatePaise: Long,
        wholesaleRatePaise: Long,
        barcode: String = "",
        onSaved: (Product, ProductVariant) -> Unit
    ) {
        if (!requireOwner("add new rate varieties")) return
        val cleanName = varietyName.trim()
        if (cleanName.isBlank() || retailRatePaise <= 0L) {
            postMessage("Enter variety name and rate > ₹0", isError = true)
            return
        }
        val newVar = ProductVariant(
            id = "var_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            name = cleanName,
            retailRatePaise = retailRatePaise,
            wholesaleRatePaise = wholesaleRatePaise,
            regularRatePaise = 0L,
            specialRatePaise = 0L,
            barcode = barcode.trim(),
            active = true
        )
        val updated = product.copy(varieties = product.varieties + newVar)
        viewModelScope.launch {
            repo.saveProduct(updated, isNew = false, actorRole = UserRole.OWNER).onSuccess { saved ->
                postMessage("Saved variety $cleanName @ ${BillingCalculator.formatInr(retailRatePaise)}/${product.unit}")
                onSaved(saved, newVar)
            }.onFailure {
                postMessage(it.message ?: "Failed to save variety", isError = true)
            }
        }
    }

    fun saveInlineRateUpdate(
        product: Product,
        variant: ProductVariant?,
        newRetailRatePaise: Long,
        onSaved: (Product, ProductVariant?) -> Unit
    ) {
        if (!requireOwner("change product rates")) return
        if (newRetailRatePaise <= 0L) {
            postMessage("Rate must be greater than ₹0", isError = true)
            return
        }
        val updated = if (variant != null) {
            val newVars = product.varieties.map { v ->
                if (v.id == variant.id) v.copy(retailRatePaise = newRetailRatePaise) else v
            }
            product.copy(varieties = newVars)
        } else {
            product.copy(retailRatePaise = newRetailRatePaise)
        }
        viewModelScope.launch {
            repo.saveProduct(updated, isNew = false, actorRole = UserRole.OWNER).onSuccess { saved ->
                val updatedVar = variant?.let { saved.findVariant(it.id) }
                postMessage("Rate updated & logged in audit log")
                onSaved(saved, updatedVar)
            }.onFailure {
                postMessage(it.message ?: "Failed to update rate", isError = true)
            }
        }
    }

    fun adjustStock(product: Product, type: AdjustmentType, delta: Double, reason: String) {
        if (!requireOwner("adjust stock")) return
        viewModelScope.launch {
            repo.adjustStock(product, type, delta, reason, UserRole.OWNER).onSuccess {
                postMessage("Stock updated for ${product.name}")
            }.onFailure {
                postMessage(it.message ?: "Stock update failed", isError = true)
            }
        }
    }

    // --- Customers & Udari ---

    fun saveCustomer(customer: Customer, isNew: Boolean) {
        recordUserInteraction()
        viewModelScope.launch {
            repo.saveCustomer(customer, isNew).onSuccess {
                postMessage("Customer ${it.name} saved")
            }.onFailure {
                postMessage(it.message ?: "Failed to save customer", isError = true)
            }
        }
    }

    fun recordUdariRepayment(
        customer: Customer,
        invoice: Invoice?,
        amountPaise: Long,
        method: String,
        upiConfirmed: Boolean,
        note: String
    ) {
        recordUserInteraction()
        viewModelScope.launch {
            repo.recordUdariRepayment(
                customer = customer,
                invoice = invoice,
                amountPaise = amountPaise,
                method = method,
                upiConfirmed = upiConfirmed,
                note = note,
                actorRole = currentRole.value
            ).onSuccess {
                postMessage("Repayment of ${BillingCalculator.formatInr(amountPaise)} recorded")
            }.onFailure {
                postMessage(it.message ?: "Repayment failed", isError = true)
            }
        }
    }

    fun cancelInvoice(invoice: Invoice, reason: String) {
        if (!requireOwner("cancel bills")) return
        viewModelScope.launch {
            repo.cancelInvoiceAsOwner(invoice, reason, UserRole.OWNER).onSuccess {
                postMessage("Bill ${invoice.invoiceNumber} cancelled. Reversal entries created.")
                if (_lastCreatedInvoice.value?.id == invoice.id) {
                    _lastCreatedInvoice.value = null
                }
            }.onFailure {
                postMessage(it.message ?: "Cancel failed", isError = true)
            }
        }
    }

    // --- Settings, UPI QR & Backup ---

    fun saveSettings(updated: ShopSettings) {
        if (!requireOwner("edit shop settings")) return
        viewModelScope.launch {
            // Preserve existing PIN hashes when saving shop details
            val cur = settings.value
            val merged = updated.copy(
                ownerPinHash = updated.ownerPinHash.ifBlank { cur.ownerPinHash },
                ownerPinSalt = updated.ownerPinSalt.ifBlank { cur.ownerPinSalt },
                staffPinHash = updated.staffPinHash.ifBlank { cur.staffPinHash },
                staffPinSalt = updated.staffPinSalt.ifBlank { cur.staffPinSalt }
            )
            repo.saveSettings(merged).onSuccess {
                postMessage("Settings saved")
            }.onFailure {
                postMessage(it.message ?: "Failed to save settings", isError = true)
            }
        }
    }

    fun setDeviceCode(code: DeviceCode) {
        if (!requireOwner("change terminal ID")) return
        viewModelScope.launch {
            repo.setDeviceCode(code)
            postMessage("Terminal set to ${code.name}")
        }
    }

    fun saveShopQrUri(uri: String) {
        if (!requireOwner("update shop UPI QR")) return
        viewModelScope.launch {
            repo.setShopQrImageUri(uri)
            postMessage("Shop UPI QR photo updated")
        }
    }

    fun saveExtractedUpiInfo(upiId: String, payeeName: String) {
        if (!requireOwner("update shop UPI ID")) return
        viewModelScope.launch {
            repo.setScannedUpiInfo(upiId, payeeName)
            val cur = settings.value
            val updated = cur.copy(
                ownerUpiId = upiId,
                ownerUpiName = payeeName.ifBlank { cur.ownerUpiName }
            )
            repo.saveSettings(updated)
            postMessage("UPI ID saved: $upiId")
        }
    }

    suspend fun exportBackupJson(): Result<String> = repo.exportFullBackupJson()

    fun restoreBackupJson(rawJson: String) {
        if (!requireOwner("restore backup")) return
        viewModelScope.launch {
            repo.restoreFullBackupJson(rawJson).onSuccess { count ->
                postMessage("Backup restored ($count records). PINs preserved.")
            }.onFailure {
                postMessage("Restore failed: ${it.message}", isError = true)
            }
        }
    }

    suspend fun exportProductsCsv(): String = repo.exportProductsCsv()

    fun importProductsCsv(csvText: String) {
        if (!requireOwner("import CSV")) return
        viewModelScope.launch {
            repo.importProductsCsv(csvText, UserRole.OWNER).onSuccess { count ->
                postMessage("Imported $count items from CSV")
            }.onFailure {
                postMessage(it.message ?: "CSV import failed", isError = true)
            }
        }
    }

    private fun requireOwner(action: String): Boolean {
        if (isOwner) return true
        postMessage("Only the Owner can $action", isError = true)
        return false
    }

    class Factory(private val repo: ShopRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ShopViewModel(repo) as T
        }
    }
}
