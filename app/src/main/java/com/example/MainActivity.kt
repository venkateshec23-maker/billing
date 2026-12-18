package com.example

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ShopRepository
import com.example.model.PosSessionState
import com.example.model.UserRole
import com.example.ui.MoreSubScreen
import com.example.ui.NavTab
import com.example.ui.ShopViewModel
import com.example.ui.components.InvoiceDetailDialog
import com.example.ui.screens.*
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.ShreeSaiTheme
import com.example.ui.theme.stringsFor
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private var activeViewModel: ShopViewModel? = null
    private val hardwareScanBuffer = StringBuilder()
    private var lastKeyEventTime = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = ShopRepository(applicationContext)

        setContent {
            ShreeSaiTheme {
                val vm: ShopViewModel = viewModel(factory = ShopViewModel.Factory(repo))
                SideEffect { activeViewModel = vm }

                val session by vm.sessionState.collectAsStateWithLifecycle()
                val uiLanguage by vm.uiLanguage.collectAsStateWithLifecycle()
                val appStrings = remember(uiLanguage) { stringsFor(uiLanguage) }

                val snackbarHostState = remember { SnackbarHostState() }
                val message by vm.message.collectAsStateWithLifecycle()

                LaunchedEffect(message?.id) {
                    message?.let { msg ->
                        snackbarHostState.showSnackbar(msg.text)
                        vm.clearMessage()
                    }
                }

                // Periodic inactivity auto-lock check
                LaunchedEffect(session) {
                    while (session is PosSessionState.Unlocked) {
                        delay(15_000L)
                        vm.checkInactivityLock()
                    }
                }

                CompositionLocalProvider(LocalAppStrings provides appStrings) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures { vm.recordUserInteraction() }
                            }
                    ) {
                        when (val st = session) {
                            PosSessionState.Loading -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }

                            PosSessionState.OwnerPinSetup -> {
                                OwnerPinSetupScreen(
                                    onSetupPins = vm::setupOwnerPin,
                                    onToggleLanguage = vm::toggleUiLanguage
                                )
                            }

                            is PosSessionState.Locked -> {
                                ShopLockScreen(
                                    hasStaffPin = st.hasStaffPin,
                                    onUnlock = vm::unlockWithPin,
                                    onToggleLanguage = vm::toggleUiLanguage
                                )
                            }

                            is PosSessionState.Unlocked -> {
                                PosMainScaffold(
                                    vm = vm,
                                    role = st.role,
                                    snackbarHostState = snackbarHostState
                                )
                            }
                        }

                        if (session !is PosSessionState.Unlocked) {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        activeViewModel?.checkInactivityLock()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        activeViewModel?.recordUserInteraction()
    }

    // Bluetooth / USB HID barcode scanner wedge support
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val now = System.currentTimeMillis()
            if (now - lastKeyEventTime > 120L) {
                hardwareScanBuffer.clear()
            }
            lastKeyEventTime = now
            if (event.keyCode == KeyEvent.KEYCODE_ENTER && hardwareScanBuffer.length >= 4) {
                val scanned = hardwareScanBuffer.toString()
                hardwareScanBuffer.clear()
                activeViewModel?.forwardHardwareBarcode(scanned)
                return true
            }
            val unicode = event.unicodeChar
            if (unicode in 32..126) {
                hardwareScanBuffer.append(unicode.toChar())
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
private fun PosMainScaffold(
    vm: ShopViewModel,
    role: UserRole,
    snackbarHostState: SnackbarHostState
) {
    val s = LocalAppStrings.current
    val isOwner = role == UserRole.OWNER

    val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
    val moreSub by vm.moreSubScreen.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val deviceCode by vm.deviceCode.collectAsStateWithLifecycle()
    val lastBackupMillis by vm.lastBackupMillis.collectAsStateWithLifecycle()
    val shopQrUri by vm.shopQrUri.collectAsStateWithLifecycle()
    val scannedUpiInfo by vm.scannedUpiInfo.collectAsStateWithLifecycle()
    val productImages by vm.productImages.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val invoices by vm.invoices.collectAsStateWithLifecycle()
    val payments by vm.payments.collectAsStateWithLifecycle()
    val udariLedger by vm.udariLedger.collectAsStateWithLifecycle()
    val stockAdjustments by vm.stockAdjustments.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()
    val cart by vm.cart.collectAsStateWithLifecycle()
    val billSummary by vm.billSummary.collectAsStateWithLifecycle()
    val metrics by vm.dashboardMetrics.collectAsStateWithLifecycle()
    val lastInvoice by vm.lastCreatedInvoice.collectAsStateWithLifecycle()
    var viewingInvoice by remember { mutableStateOf<com.example.model.Invoice?>(null) }

    val resolvedUpiInfo = remember(settings.ownerUpiId, settings.ownerUpiName, scannedUpiInfo) {
        if (settings.ownerUpiId.isNotBlank()) settings.ownerUpiId to settings.ownerUpiName
        else scannedUpiInfo
    }

    val frequentProducts = remember(products, invoices) {
        val counts = mutableMapOf<String, Int>()
        invoices.take(60).forEach { inv ->
            inv.items.forEach { line ->
                counts[line.productId] = (counts[line.productId] ?: 0) + 1
            }
        }
        products.filter { it.active }
            .sortedByDescending { counts[it.id] ?: 0 }
            .take(6)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == NavTab.HOME,
                    onClick = { vm.selectTab(NavTab.HOME) },
                    icon = { Icon(Icons.Default.Home, contentDescription = s.navHome) },
                    label = { Text(s.navHome) },
                    modifier = Modifier.testTag("nav_home")
                )
                NavigationBarItem(
                    selected = selectedTab == NavTab.BILL,
                    onClick = { vm.selectTab(NavTab.BILL) },
                    icon = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = s.navBill) },
                    label = { Text(s.navBill) },
                    modifier = Modifier.testTag("nav_bill")
                )
                NavigationBarItem(
                    selected = selectedTab == NavTab.PRODUCTS,
                    onClick = { vm.selectTab(NavTab.PRODUCTS) },
                    icon = { Icon(Icons.Default.Inventory2, contentDescription = s.navProducts) },
                    label = { Text(s.navProducts) },
                    modifier = Modifier.testTag("nav_products")
                )
                NavigationBarItem(
                    selected = selectedTab == NavTab.UDARI,
                    onClick = { vm.selectTab(NavTab.UDARI) },
                    icon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = s.navUdari) },
                    label = { Text(s.navUdari) },
                    modifier = Modifier.testTag("nav_udari")
                )
                NavigationBarItem(
                    selected = selectedTab == NavTab.MORE,
                    onClick = { vm.selectTab(NavTab.MORE) },
                    icon = { Icon(Icons.Default.MoreHoriz, contentDescription = s.navMore) },
                    label = { Text(s.navMore) },
                    modifier = Modifier.testTag("nav_more")
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                NavTab.HOME -> DashboardScreen(
                    settings = settings,
                    deviceCode = deviceCode,
                    isOwner = isOwner,
                    metrics = metrics,
                    recentInvoices = invoices,
                    lastBackupMillis = lastBackupMillis,
                    onToggleLanguage = vm::toggleUiLanguage,
                    onLockSession = { vm.lockSession() },
                    onNewBillClick = { vm.selectTab(NavTab.BILL) },
                    onProductsClick = { vm.selectTab(NavTab.PRODUCTS) },
                    onInventoryClick = { vm.openMoreSubScreen(MoreSubScreen.INVENTORY) },
                    onUdariClick = { vm.selectTab(NavTab.UDARI) },
                    onReportsClick = { vm.openMoreSubScreen(MoreSubScreen.REPORTS) },
                    onSettingsClick = { vm.openMoreSubScreen(MoreSubScreen.SETTINGS) },
                    onBackupClick = { vm.openMoreSubScreen(MoreSubScreen.SETTINGS) },
                    onInvoiceClick = { inv -> viewingInvoice = inv }
                )

                NavTab.BILL -> BillingScreen(
                    categories = categories,
                    subcategories = subcategories,
                    products = products,
                    frequentProducts = frequentProducts,
                    customers = customers,
                    settings = settings,
                    isOwner = isOwner,
                    shopQrUri = shopQrUri,
                    resolvedUpiInfo = resolvedUpiInfo,
                    cart = cart,
                    calculation = billSummary,
                    scannedBarcodeEvent = vm.scannedBarcodeEvent,
                    onAddOrUpdateItem = { prod, qty, discPaise, variant, weights, tareKg, serial ->
                        vm.addOrUpdateCartItem(
                            product = prod,
                            quantity = qty,
                            customRatePaise = null,
                            discountPaise = discPaise,
                            variant = variant,
                            weightEntriesKg = weights,
                            tareWeightKg = tareKg,
                            serialNumber = serial
                        )
                    },
                    onRemoveItem = vm::removeCartItem,
                    onSelectCustomer = vm::updateCartCustomer,
                    onSetTier = vm::setPriceTier,
                    onCustomerNameChange = vm::updateCustomerNameInput,
                    onCustomerMobileChange = vm::updateCustomerMobileInput,
                    onCustomerGstinChange = vm::updateCustomerGstin,
                    onSetTaxConfig = vm::updateTaxOptions,
                    onSetBillDiscountPaise = vm::updateBillDiscountPaise,
                    onSetPaymentInputs = vm::updatePaymentInputs,
                    onSaveCustomerQuick = { cust -> vm.saveCustomer(cust, true) },
                    onSaveInlineRate = vm::saveInlineRateUpdate,
                    onQuickAddVariety = vm::saveQuickVariety,
                    onQuickAddNewProduct = { prod, onSaved ->
                        vm.saveProduct(prod, isNew = true, onSaved = onSaved)
                    },
                    onExtractAndSaveUpi = vm::saveExtractedUpiInfo,
                    onFinalize = vm::finalizeBill,
                    onClearCart = vm::clearCart
                )

                NavTab.PRODUCTS -> ProductsScreen(
                    isOwner = isOwner,
                    categories = categories,
                    subcategories = subcategories,
                    products = products,
                    productImages = productImages,
                    settings = settings,
                    onSaveCategory = vm::saveCategory,
                    onDeleteCategory = vm::deleteCategory,
                    onSaveSubcategory = vm::saveSubcategory,
                    onSaveProduct = { p, isNew, img -> vm.saveProduct(p, isNew, img) },
                    onAdjustStock = vm::adjustStock,
                    onExportProductsCsv = vm::exportProductsCsv,
                    onImportProductsCsv = vm::importProductsCsv
                )

                NavTab.UDARI -> CustomersAndUdariScreen(
                    initialTab = 1,
                    isOwner = isOwner,
                    customers = customers,
                    invoices = invoices,
                    udariLedger = udariLedger,
                    settings = settings,
                    shopQrUri = shopQrUri,
                    resolvedUpiInfo = resolvedUpiInfo,
                    onSaveCustomer = vm::saveCustomer,
                    onRecordRepayment = vm::recordUdariRepayment
                )

                NavTab.MORE -> MoreHubScreen(
                    activeSubScreen = moreSub,
                    onSelectSubScreen = vm::openMoreSubScreen,
                    isOwner = isOwner,
                    deviceCode = deviceCode,
                    settings = settings,
                    shopQrUri = shopQrUri,
                    resolvedUpiInfo = resolvedUpiInfo,
                    products = products,
                    customers = customers,
                    invoices = invoices,
                    payments = payments,
                    stockAdjustments = stockAdjustments,
                    auditLogs = auditLogs,
                    lastBackupMillis = lastBackupMillis,
                    onToggleLanguage = vm::toggleUiLanguage,
                    onLockSession = { vm.lockSession() },
                    onOpenInvoiceDetail = { inv -> viewingInvoice = inv },
                    onResumeDraft = vm::resumeDraft,
                    onRecordRepayment = vm::recordUdariRepayment,
                    onCancelInvoice = vm::cancelInvoice,
                    onSaveSettings = vm::saveSettings,
                    onUpdateOwnerPin = vm::updateOwnerPin,
                    onUpdateStaffPin = vm::updateStaffPin,
                    onSaveShopQrUri = vm::saveShopQrUri,
                    onSetDeviceCode = vm::setDeviceCode,
                    onExportBackupJson = vm::exportBackupJson,
                    onRestoreBackupJson = vm::restoreBackupJson
                )
            }
        }
    }

    val activeDialogInvoice = viewingInvoice ?: lastInvoice
    activeDialogInvoice?.let { inv ->
        InvoiceDetailDialog(
            invoice = inv,
            settings = settings,
            isOwner = isOwner,
            onCancelInvoice = vm::cancelInvoice,
            onDismiss = {
                if (viewingInvoice != null) viewingInvoice = null else vm.dismissInvoiceDialog()
            }
        )
    }
}
