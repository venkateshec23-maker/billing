package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.BillCalculationSummary
import com.example.domain.BillingCalculator
import com.example.model.*
import com.example.ui.BillingCartState
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.theme.*

@Composable
fun BillingScreen(
    categories: List<Category>,
    subcategories: List<Subcategory>,
    products: List<Product>,
    frequentProducts: List<Product>,
    customers: List<Customer>,
    settings: ShopSettings,
    shopQrUri: String,
    resolvedUpiInfo: Pair<String, String>,
    cart: BillingCartState,
    calculation: BillCalculationSummary,
    onAddOrUpdateItem: (Product, Double, Double, String, String, List<Double>, Double) -> Unit,
    onRemoveItem: (String) -> Unit,
    onSelectCustomer: (Customer?) -> Unit,
    onSetTier: (PriceTier) -> Unit,
    onSetWalkIn: (String, String) -> Unit,
    onSetTaxConfig: (Boolean, Boolean, Boolean) -> Unit,
    onSetBillDiscount: (Double) -> Unit,
    onSetPaymentInputs: (PaymentMethod, Double?, Double?, Boolean?) -> Unit,
    onSaveCustomerQuick: (Customer) -> Unit,
    onSaveInlineRate: (Product, String?, Double, (Product) -> Unit) -> Unit,
    onQuickAddVariety: (Product, String, Double, Double, String, (Product, ProductVariant) -> Unit) -> Unit,
    onQuickAddNewProduct: (Product, (Product) -> Unit) -> Unit,
    onExtractAndSaveUpi: (String, String) -> Unit,
    onFinalize: (Boolean) -> Unit,
    onClearCart: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var selectedSubcategoryId by remember { mutableStateOf<String?>(null) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var activeEntryProduct by remember { mutableStateOf<Product?>(null) }
    var preselectedVariantId by remember { mutableStateOf("") }
    var showQuickAddDialog by remember { mutableStateOf(false) }
    var showCheckoutSheet by remember { mutableStateOf(false) }
    var showCancelConfirm by remember { mutableStateOf(false) }
    var barcodeNotice by remember { mutableStateOf<String?>(null) }

    val activeProducts = remember(products, searchQuery, selectedCategoryId, selectedSubcategoryId) {
        products.filter { p ->
            p.active &&
                (selectedCategoryId == null || p.categoryId == selectedCategoryId) &&
                (selectedSubcategoryId == null || p.subcategoryId == selectedSubcategoryId) &&
                (searchQuery.isBlank() ||
                    p.name.contains(searchQuery, ignoreCase = true) ||
                    p.kannadaName.contains(searchQuery, ignoreCase = true) ||
                    p.barcode.equals(searchQuery.trim(), ignoreCase = true) ||
                    p.effectiveVarieties().any {
                        it.name.contains(searchQuery, ignoreCase = true) ||
                            it.barcode.equals(searchQuery.trim(), ignoreCase = true)
                    })
        }
    }

    val visibleSubcategories = remember(subcategories, selectedCategoryId) {
        if (selectedCategoryId == null) emptyList()
        else subcategories.filter { it.categoryId == selectedCategoryId }
    }

    fun handleBarcodeMatch(code: String) {
        val clean = code.trim()
        for (p in products) {
            if (!p.active) continue
            val matchedVar = p.findVariantByBarcode(clean)
            if (matchedVar != null) {
                barcodeNotice = null
                preselectedVariantId = matchedVar.id
                activeEntryProduct = p
                return
            }
            if (p.barcode.equals(clean, ignoreCase = true)) {
                barcodeNotice = null
                preselectedVariantId = ""
                activeEntryProduct = p
                return
            }
        }
        barcodeNotice = "No active product or variety found for barcode: $clean"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Search, Scanner, Tier & Quick-Add Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search item, grade, or scan barcode") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (searchQuery.isNotBlank()) {
                                val clean = searchQuery.trim()
                                val matchPair = products.firstNotNullOfOrNull { p ->
                                    if (!p.active) null
                                    else p.findVariantByBarcode(clean)?.let { p to it.id }
                                        ?: if (p.barcode.equals(clean, true)) p to "" else null
                                }
                                if (matchPair != null) {
                                    preselectedVariantId = matchPair.second
                                    activeEntryProduct = matchPair.first
                                    searchQuery = ""
                                }
                            }
                        }),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("billing_search_input")
                    )
                    FilledTonalIconButton(
                        onClick = { showBarcodeScanner = true },
                        modifier = Modifier.size(48.dp).testTag("billing_scan_button")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan barcode")
                    }
                }

                // Tier, Tax & Quick-Add Variety Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        AssistChip(
                            onClick = {
                                val next = PriceTier.entries[(cart.activeTier.ordinal + 1) % PriceTier.entries.size]
                                onSetTier(next)
                            },
                            label = { Text("Tier: ${cart.activeTier.label}") }
                        )
                        FilterChip(
                            selected = cart.gstInvoice,
                            onClick = { onSetTaxConfig(!cart.gstInvoice, cart.interstate, cart.taxInclusive) },
                            label = { Text(if (cart.gstInvoice) "GST ON" else "Non-GST") }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = { showQuickAddDialog = true },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(48.dp).testTag("quick_add_variety_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Quick Add")
                        }
                        if (cart.items.isNotEmpty()) {
                            IconButton(onClick = { showCancelConfirm = true }) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = "Clear bill", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                if (!barcodeNotice.isNullOrBlank()) {
                    Text(barcodeNotice!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                // Categories Row
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategoryId == null,
                            onClick = { selectedCategoryId = null; selectedSubcategoryId = null },
                            label = { Text("All") }
                        )
                    }
                    items(categories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = {
                                selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id
                                selectedSubcategoryId = null
                            },
                            label = { Text(cat.name) }
                        )
                    }
                }

                if (visibleSubcategories.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleSubcategories, key = { it.id }) { sub ->
                            FilterChip(
                                selected = selectedSubcategoryId == sub.id,
                                onClick = {
                                    selectedSubcategoryId = if (selectedSubcategoryId == sub.id) null else sub.id
                                },
                                label = { Text(sub.name) }
                            )
                        }
                    }
                }

                // Frequent Items Quick-Pick Strip
                if (searchQuery.isBlank() && selectedCategoryId == null && frequentProducts.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Text(
                                "Frequent:",
                                style = MaterialTheme.typography.labelMedium,
                                color = SaffronDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(frequentProducts, key = { "freq_${it.id}" }) { freq ->
                            AssistChip(
                                onClick = {
                                    preselectedVariantId = ""
                                    activeEntryProduct = freq
                                },
                                label = { Text(freq.name) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = SoftGoldContainer,
                                    labelColor = EspressoInk
                                )
                            )
                        }
                    }
                }
            }
        }

        // Product List
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (activeProducts.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Inventory, contentDescription = null, modifier = Modifier.size(40.dp), tint = SaffronPrimary)
                            Text("No matching items found", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Quick-add a new item or grade variety directly at the counter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { showQuickAddDialog = true },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Quick Add Item / Variety")
                            }
                        }
                    }
                }
            } else {
                items(activeProducts, key = { it.id }) { product ->
                    val activeVars = product.effectiveVarieties()
                    val minRate = product.minActiveRate(cart.activeTier)
                    val maxRate = product.maxActiveRate(cart.activeTier)
                    val rateLabel = if (activeVars.isNotEmpty() && minRate != maxRate) {
                        "${BillingCalculator.formatInr(minRate)}–${BillingCalculator.formatInr(maxRate)}/${product.unit}"
                    } else {
                        "${BillingCalculator.formatInr(minRate)}/${product.unit}"
                    }
                    val matchingCartLines = cart.items.filter { it.product.id == product.id }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                preselectedVariantId = ""
                                activeEntryProduct = product
                            },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(product.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (activeVars.isNotEmpty()) {
                                        Surface(
                                            color = SaffronContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                "${activeVars.size} ${if (activeVars.size == 1) "variety" else "varieties"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SaffronDeep,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (product.kannadaName.isNotBlank()) {
                                    Text(
                                        product.kannadaName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "${product.categoryName}${if (product.subcategoryName.isNotBlank()) " • ${product.subcategoryName}" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (product.trackStock) {
                                    val stockLow = product.currentStock <= product.lowStockThreshold
                                    Text(
                                        "Stock: ${BillingCalculator.formatQuantity(product.currentStock, product.unit, settings.weightPrecision)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (stockLow) MaterialTheme.colorScheme.error else EmeraldPaid
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    rateLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SaffronPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (matchingCartLines.isNotEmpty()) {
                                    val totalQty = matchingCartLines.sumOf { it.quantity }
                                    Surface(
                                        color = SoftGoldContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            if (matchingCartLines.size > 1) "${matchingCartLines.size} lines (${BillingCalculator.formatQuantity(totalQty, product.unit, settings.weightPrecision)})"
                                            else "In Cart: ${BillingCalculator.formatQuantity(totalQty, product.unit, settings.weightPrecision)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EspressoInk,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                } else {
                                    Text(
                                        if (product.isWeightUnit()) "Tap to weigh" else "Tap to add",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Cart Summary Bar (Bright Saffron + Warm Gold CTA)
        if (cart.items.isNotEmpty()) {
            Surface(
                color = SaffronPrimary,
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "${cart.items.size} item(s) • ${if (cart.gstInvoice) "GST" else "Non-GST"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )
                        Text(
                            BillingCalculator.formatInr(calculation.grandTotal),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = { showCheckoutSheet = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WarmGoldBright,
                            contentColor = EspressoInk
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("open_checkout_button")
                    ) {
                        Text("Cart & Pay", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                    }
                }
            }
        }
    }

    // Variety Selector & Scale Entry Dialog
    activeEntryProduct?.let { prod ->
        VarietyAndScaleEntryDialog(
            initialProduct = prod,
            allProducts = products,
            preselectedVariantId = preselectedVariantId,
            activeTier = cart.activeTier,
            precision = settings.weightPrecision,
            existingCartItems = cart.items,
            onSaveInlineRate = onSaveInlineRate,
            onQuickAddVariety = onQuickAddVariety,
            onConfirm = { updatedProd, qty, disc, varId, varName, weights, tareKg ->
                onAddOrUpdateItem(updatedProd, qty, disc, varId, varName, weights, tareKg)
                activeEntryProduct = null
                preselectedVariantId = ""
            },
            onDismiss = {
                activeEntryProduct = null
                preselectedVariantId = ""
            }
        )
    }

    if (showQuickAddDialog) {
        QuickAddVarietyDialog(
            products = products,
            categories = categories,
            onAddVarietyToExisting = { target, vName, retail, wholesale, bCode, _ ->
                onQuickAddVariety(target, vName, retail, wholesale, bCode) { savedProd, createdVar ->
                    showQuickAddDialog = false
                    preselectedVariantId = createdVar.id
                    activeEntryProduct = savedProd
                }
            },
            onCreateNewProduct = { newProd, _ ->
                onQuickAddNewProduct(newProd) { saved ->
                    showQuickAddDialog = false
                    preselectedVariantId = saved.effectiveVarieties().firstOrNull()?.id.orEmpty()
                    activeEntryProduct = saved
                }
            },
            onDismiss = { showQuickAddDialog = false }
        )
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = { code ->
                showBarcodeScanner = false
                handleBarcodeMatch(code)
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }

    if (showCheckoutSheet) {
        BillingCheckoutDialog(
            cart = cart,
            calculation = calculation,
            customers = customers,
            settings = settings,
            shopQrUri = shopQrUri,
            resolvedUpiInfo = resolvedUpiInfo,
            onEditCartItem = { item ->
                showCheckoutSheet = false
                preselectedVariantId = item.variantId
                activeEntryProduct = item.product
            },
            onRemoveCartItem = onRemoveItem,
            onSelectCustomer = onSelectCustomer,
            onSetWalkIn = onSetWalkIn,
            onSetTaxConfig = onSetTaxConfig,
            onSetBillDiscount = onSetBillDiscount,
            onSetPaymentInputs = onSetPaymentInputs,
            onSaveCustomerQuick = onSaveCustomerQuick,
            onExtractAndSaveUpi = onExtractAndSaveUpi,
            onSaveDraft = {
                showCheckoutSheet = false
                onFinalize(true)
            },
            onFinalize = {
                showCheckoutSheet = false
                onFinalize(false)
            },
            onDismiss = { showCheckoutSheet = false }
        )
    }

    if (showCancelConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelConfirm = false },
            title = { Text("Cancel Current Bill?") },
            text = { Text("This will clear all items from the current cart.") },
            confirmButton = {
                TextButton(onClick = {
                    showCancelConfirm = false
                    onClearCart()
                }) {
                    Text("Clear Cart", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) { Text("Keep Editing") }
            }
        )
    }
}
