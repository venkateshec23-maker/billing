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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.domain.BillCalculationSummary
import com.example.domain.BillingCalculator
import com.example.model.*
import com.example.ui.BillingCartState
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.theme.EmeraldPaid
import com.example.ui.theme.ShopMaroon
import com.example.ui.theme.SoftGoldContainer
import com.example.ui.theme.TempleGold

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BillingScreen(
    categories: List<Category>,
    subcategories: List<Subcategory>,
    products: List<Product>,
    customers: List<Customer>,
    settings: ShopSettings,
    shopQrUri: String,
    cart: BillingCartState,
    calculation: BillCalculationSummary,
    onAddOrUpdateItem: (Product, Double, Double) -> Unit,
    onRemoveItem: (String) -> Unit,
    onSelectCustomer: (Customer?) -> Unit,
    onSetTier: (PriceTier) -> Unit,
    onSetWalkIn: (String, String) -> Unit,
    onSetTaxConfig: (Boolean, Boolean, Boolean) -> Unit,
    onSetBillDiscount: (Double) -> Unit,
    onSetPaymentInputs: (PaymentMethod, Double?, Double?, Boolean?) -> Unit,
    onSaveCustomerQuick: (Customer) -> Unit,
    onFinalize: (Boolean) -> Unit,
    onClearCart: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var selectedSubcategoryId by remember { mutableStateOf<String?>(null) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var activeEntryProduct by remember { mutableStateOf<Product?>(null) }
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
                    p.barcode.equals(searchQuery.trim(), ignoreCase = true))
        }
    }

    val visibleSubcategories = remember(subcategories, selectedCategoryId) {
        if (selectedCategoryId == null) emptyList()
        else subcategories.filter { it.categoryId == selectedCategoryId }
    }

    fun handleBarcodeMatch(code: String) {
        val matched = products.firstOrNull { it.active && it.barcode.equals(code.trim(), ignoreCase = true) }
        if (matched != null) {
            barcodeNotice = null
            activeEntryProduct = matched
        } else {
            barcodeNotice = "No active product found for barcode: $code"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Search & Scanner Bar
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
                        placeholder = { Text("Search product or scan barcode") },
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
                                val exact = products.firstOrNull { it.active && it.barcode.equals(searchQuery.trim(), true) }
                                if (exact != null) {
                                    activeEntryProduct = exact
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

                // Tier & Tax Quick Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Tier:", style = MaterialTheme.typography.labelMedium)
                        AssistChip(
                            onClick = {
                                val next = PriceTier.entries[(cart.activeTier.ordinal + 1) % PriceTier.entries.size]
                                onSetTier(next)
                            },
                            label = { Text(cart.activeTier.label) }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = cart.gstInvoice,
                            onClick = { onSetTaxConfig(!cart.gstInvoice, cart.interstate, cart.taxInclusive) },
                            label = { Text(if (cart.gstInvoice) "GST ON" else "Non-GST") }
                        )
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
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.Inventory, contentDescription = null, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("No products found", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Add products in the Products tab or clear search filters.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(activeProducts, key = { it.id }) { product ->
                    val rate = product.rateForTier(cart.activeTier)
                    val inCart = cart.items.firstOrNull { it.product.id == product.id }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activeEntryProduct = product },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(product.name, style = MaterialTheme.typography.titleSmall)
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
                                    "${BillingCalculator.formatInr(rate)}/${product.unit}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ShopMaroon,
                                    fontWeight = FontWeight.Bold
                                )
                                if (inCart != null) {
                                    Surface(
                                        color = SoftGoldContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            "In Cart: ${BillingCalculator.formatQuantity(inCart.quantity, product.unit, settings.weightPrecision)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                } else {
                                    Text("Tap to add", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Cart Summary Bar
        if (cart.items.isNotEmpty()) {
            Surface(
                color = ShopMaroon,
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
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                        Text(
                            BillingCalculator.formatInr(calculation.grandTotal),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = { showCheckoutSheet = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TempleGold,
                            contentColor = androidx.compose.ui.graphics.Color(0xFF281700)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("open_checkout_button")
                    ) {
                        Text("Cart & Pay", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Default.ArrowForward, contentDescription = null)
                    }
                }
            }
        }
    }

    // Weight / Piece Input Dialog
    activeEntryProduct?.let { prod ->
        val existingItem = cart.items.firstOrNull { it.product.id == prod.id }
        QuantityWeightEntryDialog(
            product = prod,
            rate = prod.rateForTier(cart.activeTier),
            precision = settings.weightPrecision,
            initialQuantity = existingItem?.quantity,
            initialDiscount = existingItem?.itemDiscount ?: 0.0,
            onConfirm = { qty, disc ->
                onAddOrUpdateItem(prod, qty, disc)
                activeEntryProduct = null
            },
            onDismiss = { activeEntryProduct = null }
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
            onEditCartItem = { item ->
                showCheckoutSheet = false
                activeEntryProduct = item.product
            },
            onRemoveCartItem = onRemoveItem,
            onSelectCustomer = onSelectCustomer,
            onSetWalkIn = onSetWalkIn,
            onSetTaxConfig = onSetTaxConfig,
            onSetBillDiscount = onSetBillDiscount,
            onSetPaymentInputs = onSetPaymentInputs,
            onSaveCustomerQuick = onSaveCustomerQuick,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuantityWeightEntryDialog(
    product: Product,
    rate: Double,
    precision: Int,
    initialQuantity: Double?,
    initialDiscount: Double,
    onConfirm: (Double, Double) -> Unit,
    onDismiss: () -> Unit
) {
    val isWeight = product.isWeightUnit()
    var useGramsMode by remember { mutableStateOf(product.unit.equals("g", ignoreCase = true)) }
    var inputText by remember {
        mutableStateOf(
            when {
                initialQuantity != null && isWeight && useGramsMode -> (initialQuantity * 1000.0).toInt().toString()
                initialQuantity != null && isWeight -> initialQuantity.toString()
                initialQuantity != null -> initialQuantity.toInt().coerceAtLeast(1).toString()
                isWeight -> ""
                else -> "1"
            }
        )
    }
    var itemDiscountText by remember {
        mutableStateOf(if (initialDiscount > 0.0) initialDiscount.toString() else "")
    }

    val rawNum = inputText.toDoubleOrNull() ?: 0.0
    val qtyInBillingUnit = if (isWeight && useGramsMode) {
        BillingCalculator.gramsToKilograms(rawNum, precision)
    } else if (isWeight) {
        BillingCalculator.roundToDecimals(rawNum, precision)
    } else {
        rawNum.coerceAtLeast(0.0)
    }

    val grossAmount = BillingCalculator.roundToDecimals(qtyInBillingUnit * rate, 2)
    val itemDiscount = (itemDiscountText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, grossAmount)
    val netPreview = (grossAmount - itemDiscount).coerceAtLeast(0.0)

    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(product.name, style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                Text(
                    "Saved Rate (Locked): ${BillingCalculator.formatInr(rate)} / ${product.unit}",
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldPaid
                )

                if (isWeight) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !useGramsMode,
                            onClick = {
                                if (useGramsMode) {
                                    val kg = BillingCalculator.gramsToKilograms(inputText.toDoubleOrNull() ?: 0.0, precision)
                                    inputText = if (kg > 0.0) kg.toString() else ""
                                    useGramsMode = false
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) { Text("Kilograms (kg)") }
                        SegmentedButton(
                            selected = useGramsMode,
                            onClick = {
                                if (!useGramsMode) {
                                    val g = ((inputText.toDoubleOrNull() ?: 0.0) * 1000.0).toInt()
                                    inputText = if (g > 0) g.toString() else ""
                                    useGramsMode = true
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) { Text("Grams (g)") }
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = { Text(if (useGramsMode) "Enter Weight in Grams (e.g. 750)" else "Enter Weight in kg (e.g. 2.500)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("weight_entry_input")
                    )

                    Text("Quick Weight Presets", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val presets = if (useGramsMode) {
                            listOf("250" to "250g", "500" to "500g", "750" to "750g", "1000" to "1 kg", "1250" to "1.25 kg", "2500" to "2.5 kg")
                        } else {
                            listOf("0.250" to "0.250 kg", "0.500" to "0.500 kg", "0.750" to "0.750 kg", "1.000" to "1.000 kg", "1.250" to "1.250 kg", "2.500" to "2.500 kg", "2.750" to "2.750 kg")
                        }
                        presets.forEach { (valStr, label) ->
                            AssistChip(onClick = { inputText = valStr }, label = { Text(label) })
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                val next = ((inputText.toDoubleOrNull() ?: 1.0) - 1.0).coerceAtLeast(1.0)
                                inputText = next.toInt().toString()
                            },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease quantity")
                        }
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            label = { Text("Qty (${product.unit})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("qty_entry_input")
                        )
                        FilledTonalIconButton(
                            onClick = {
                                val next = (inputText.toDoubleOrNull() ?: 0.0) + 1.0
                                inputText = next.toInt().toString()
                            },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Increase quantity")
                        }
                    }
                }

                OutlinedTextField(
                    value = itemDiscountText,
                    onValueChange = { itemDiscountText = it },
                    label = { Text("Item Discount ₹ (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(color = SoftGoldContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Converted: ${BillingCalculator.formatQuantity(qtyInBillingUnit, product.unit, precision)} × ${BillingCalculator.formatInr(rate)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Line Total: ${BillingCalculator.formatInr(netPreview)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = ShopMaroon,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = { onConfirm(qtyInBillingUnit, itemDiscount) },
                        enabled = qtyInBillingUnit > 0.0,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("confirm_add_item_button")
                    ) {
                        Text("Add to Cart")
                    }
                }
            }
        }
    }
}
