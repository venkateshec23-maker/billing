package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.remote.ShopRepository
import com.example.model.UiState
import com.example.ui.ShopViewModel
import com.example.ui.components.InvoiceDetailDialog
import com.example.ui.screens.*
import com.example.ui.theme.ShreeSaiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class PosTab(val label: String) {
    HOME("Home"),
    BILLING("New Bill"),
    PRODUCTS("Products"),
    CUSTOMERS("Customers"),
    MORE("More")
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShreeSaiTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
        return
    }

    key(user.uid) {
        val factory = remember(user.uid) {
            viewModelFactory {
                initializer {
                    val app = context.applicationContext as Application
                    ShopViewModel(ShopRepository(app), user.uid)
                }
            }
        }
        val vm: ShopViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
            key = user.uid,
            factory = factory
        )

        val userProfileState by vm.userProfile.collectAsStateWithLifecycle()
        val pinUnlocked by vm.pinUnlocked.collectAsStateWithLifecycle()
        val settings by vm.settings.collectAsStateWithLifecycle()
        val workspace by vm.workspace.collectAsStateWithLifecycle()

        val performSignOut: () -> Unit = {
            signOutUser(
                credentialManager = credentialManager,
                scope = scope,
                onBeforeFirebaseSignOut = { vm.stopSyncOnSignOut() }
            )
        }

        when (val state = userProfileState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text("Loading Shree Sai POS...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            is UiState.Error -> {
                Box(
                    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                        Button(onClick = { vm.loadSession() }) { Text("Retry") }
                        TextButton(onClick = performSignOut) { Text("Sign Out") }
                    }
                }
            }

            is UiState.Success -> {
                val profile = state.data
                if (profile == null || profile.activeShopId.isBlank()) {
                    ShopOnboardingScreen(
                        userEmail = user.email.orEmpty(),
                        onCreateShop = { code, pin -> vm.createShopWorkspace(code, pin) },
                        onJoinShop = { code, devCode -> vm.joinShopByCode(code, devCode) },
                        onSignOut = performSignOut
                    )
                } else if (!pinUnlocked && settings.pinHash.isNotBlank()) {
                    ShopPinLockScreen(
                        shopName = settings.shopNameEn,
                        onUnlock = { enteredPin -> vm.unlockWithPin(enteredPin) },
                        onSignOut = performSignOut
                    )
                } else {
                    MainPosScaffold(
                        vm = vm,
                        workspace = workspace,
                        onSignOut = performSignOut
                    )
                }
            }
        }
    }
}

@Composable
private fun MainPosScaffold(
    vm: ShopViewModel,
    workspace: com.example.model.ShopWorkspace?,
    onSignOut: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(PosTab.HOME) }
    var customersInitialTab by remember { mutableStateOf(0) }
    var moreSubScreen by remember { mutableStateOf(MoreSubScreen.MENU) }
    var viewingInvoice by remember { mutableStateOf<com.example.model.Invoice?>(null) }

    val settings by vm.settings.collectAsStateWithLifecycle()
    val deviceCode by vm.deviceCode.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    val productImages by vm.productImages.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val invoices by vm.invoices.collectAsStateWithLifecycle()
    val payments by vm.payments.collectAsStateWithLifecycle()
    val udariLedger by vm.udariLedger.collectAsStateWithLifecycle()
    val stockAdjustments by vm.stockAdjustments.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()
    val dashboardMetrics by vm.dashboardMetrics.collectAsStateWithLifecycle()
    val pendingOutboxCount by vm.pendingOutboxCount.collectAsStateWithLifecycle()
    val syncConflicts by vm.syncConflicts.collectAsStateWithLifecycle()
    val isSyncing by vm.isSyncing.collectAsStateWithLifecycle()
    val lastBackupMillis by vm.lastBackupMillis.collectAsStateWithLifecycle()
    val shopQrUri by vm.shopQrUri.collectAsStateWithLifecycle()
    val resolvedUpiInfo by vm.resolvedUpiInfo.collectAsStateWithLifecycle()
    val frequentProducts by vm.frequentProducts.collectAsStateWithLifecycle()
    val cart by vm.cart.collectAsStateWithLifecycle()
    val cartCalculation by vm.cartCalculation.collectAsStateWithLifecycle()
    val lastFinalizedInvoice by vm.lastFinalizedInvoice.collectAsStateWithLifecycle()
    val statusBanner by vm.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearBanner()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            NavigationBar {
                PosTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        PosTab.HOME -> Icons.Default.Home
                        PosTab.BILLING -> Icons.Default.AddShoppingCart
                        PosTab.PRODUCTS -> Icons.Default.Inventory2
                        PosTab.CUSTOMERS -> Icons.Default.People
                        PosTab.MORE -> Icons.Default.Menu
                    }
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = {
                            if (tab == PosTab.CUSTOMERS) customersInitialTab = 0
                            if (tab == PosTab.MORE && selectedTab != PosTab.MORE) moreSubScreen = MoreSubScreen.MENU
                            selectedTab = tab
                        },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                PosTab.HOME -> DashboardScreen(
                    settings = settings,
                    deviceCode = deviceCode,
                    isOwner = vm.isOwner,
                    metrics = dashboardMetrics,
                    recentInvoices = invoices,
                    pendingOutboxCount = pendingOutboxCount,
                    isSyncing = isSyncing,
                    lastBackupMillis = lastBackupMillis,
                    conflicts = syncConflicts,
                    onSyncNow = { vm.triggerManualSync() },
                    onLockSession = { vm.lockSession() },
                    onNewBillClick = { selectedTab = PosTab.BILLING },
                    onProductsClick = { selectedTab = PosTab.PRODUCTS },
                    onCustomersClick = { customersInitialTab = 0; selectedTab = PosTab.CUSTOMERS },
                    onUdariClick = { customersInitialTab = 1; selectedTab = PosTab.CUSTOMERS },
                    onReportsClick = { moreSubScreen = MoreSubScreen.REPORTS; selectedTab = PosTab.MORE },
                    onSettingsClick = { moreSubScreen = MoreSubScreen.SETTINGS; selectedTab = PosTab.MORE },
                    onBackupClick = { moreSubScreen = MoreSubScreen.BACKUP_AND_AUDIT; selectedTab = PosTab.MORE },
                    onInvoiceClick = { viewingInvoice = it },
                    onResolveConflict = { vm.resolveConflict(it) }
                )

                PosTab.BILLING -> BillingScreen(
                    categories = categories,
                    subcategories = subcategories,
                    products = products,
                    frequentProducts = frequentProducts,
                    customers = customers,
                    settings = settings,
                    shopQrUri = shopQrUri,
                    resolvedUpiInfo = resolvedUpiInfo,
                    cart = cart,
                    calculation = cartCalculation,
                    onAddOrUpdateItem = { p, q, d, vId, vName, weights, tare ->
                        vm.addOrUpdateCartItem(p, q, d, vId, vName, weights, tare)
                    },
                    onRemoveItem = { vm.removeCartItem(it) },
                    onSelectCustomer = { vm.selectCustomerForBill(it) },
                    onSetTier = { vm.setPriceTier(it) },
                    onSetWalkIn = { n, m -> vm.setWalkInDetails(n, m) },
                    onSetTaxConfig = { g, i, t -> vm.setBillTaxConfig(g, i, t) },
                    onSetBillDiscount = { vm.setBillDiscount(it) },
                    onSetPaymentInputs = { m, c, u, ok -> vm.setPaymentInputs(m, c, u, ok) },
                    onSaveCustomerQuick = { vm.saveCustomer(it, true) },
                    onSaveInlineRate = { prod, vId, newRate, onSaved ->
                        vm.saveInlineRateUpdate(prod, vId, newRate, onSaved = onSaved)
                    },
                    onQuickAddVariety = { prod, vName, rRate, wRate, bCode, onSaved ->
                        vm.quickAddVarietyToProduct(prod, vName, rRate, wRate, bCode, onSaved)
                    },
                    onQuickAddNewProduct = { prod, onSaved ->
                        vm.saveProduct(prod, isNew = true, onSaved = onSaved)
                    },
                    onExtractAndSaveUpi = { upiId, payee -> vm.saveExtractedUpiInfo(upiId, payee) },
                    onFinalize = { asDraft -> vm.finalizeOrSaveDraft(asDraft) },
                    onClearCart = { vm.resetCart() }
                )

                PosTab.PRODUCTS -> ProductsScreen(
                    isOwner = vm.isOwner,
                    categories = categories,
                    subcategories = subcategories,
                    products = products,
                    productImages = productImages,
                    settings = settings,
                    onSaveCategory = { ex, name -> vm.saveCategory(ex, name) },
                    onDeleteCategory = { vm.deleteCategory(it) },
                    onSaveSubcategory = { catId, ex, name -> vm.saveSubcategory(catId, ex, name) },
                    onSaveProduct = { p, isNew, img -> vm.saveProduct(p, isNew, img) },
                    onAdjustStock = { p, type, delta, reason -> vm.adjustStock(p, type, delta, reason) },
                    onExportProductsCsv = { vm.exportProductsCsv() },
                    onImportProductsCsv = { vm.importProductsCsv(it) }
                )

                PosTab.CUSTOMERS -> CustomersAndUdariScreen(
                    initialTab = customersInitialTab,
                    isOwner = vm.isOwner,
                    customers = customers,
                    invoices = invoices,
                    udariLedger = udariLedger,
                    settings = settings,
                    shopQrUri = shopQrUri,
                    resolvedUpiInfo = resolvedUpiInfo,
                    onSaveCustomer = { c, isNew -> vm.saveCustomer(c, isNew) },
                    onRecordRepayment = { cust, inv, amt, method, upiOk, note ->
                        vm.recordUdariRepayment(cust, inv, amt, method, upiOk, note)
                    }
                )

                PosTab.MORE -> MoreHubScreen(
                    activeSubScreen = moreSubScreen,
                    onSelectSubScreen = { moreSubScreen = it },
                    isOwner = vm.isOwner,
                    deviceCode = deviceCode,
                    workspace = workspace,
                    settings = settings,
                    shopQrUri = shopQrUri,
                    resolvedUpiInfo = resolvedUpiInfo,
                    products = products,
                    customers = customers,
                    invoices = invoices,
                    payments = payments,
                    stockAdjustments = stockAdjustments,
                    auditLogs = auditLogs,
                    pendingOutboxCount = pendingOutboxCount,
                    lastBackupMillis = lastBackupMillis,
                    onSyncNow = { vm.triggerManualSync() },
                    onOpenInvoiceDetail = { viewingInvoice = it },
                    onResumeDraft = { draft ->
                        vm.loadDraftIntoCart(draft)
                        selectedTab = PosTab.BILLING
                    },
                    onRecordRepayment = { cust, inv, amt, method, upiOk, note ->
                        vm.recordUdariRepayment(cust, inv, amt, method, upiOk, note)
                    },
                    onCancelInvoice = { inv, reason -> vm.cancelInvoice(inv, reason) },
                    onSaveSettings = { s, pin -> vm.saveSettings(s, pin) },
                    onSaveShopQrUri = { vm.saveShopQrUri(it) },
                    onSetDeviceCode = { vm.setDeviceCode(it) },
                    onExportBackupJson = { vm.exportBackupJson() },
                    onRestoreBackupJson = { vm.restoreBackupJson(it) },
                    onSignOut = onSignOut
                )
            }
        }
    }

    val activeDialogInvoice = viewingInvoice ?: lastFinalizedInvoice
    if (activeDialogInvoice != null) {
        InvoiceDetailDialog(
            invoice = activeDialogInvoice,
            settings = settings,
            onDismiss = {
                viewingInvoice = null
                vm.dismissLastInvoiceDialog()
            }
        )
    }
}
