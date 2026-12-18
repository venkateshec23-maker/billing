package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.domain.BillingCalculator
import com.example.model.*
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductsScreen(
    isOwner: Boolean,
    categories: List<Category>,
    subcategories: List<Subcategory>,
    products: List<Product>,
    productImages: Map<String, String>,
    settings: ShopSettings,
    onSaveCategory: (Category?, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onSaveSubcategory: (String, Subcategory?, String) -> Unit,
    onSaveProduct: (Product, Boolean, String?) -> Unit,
    onAdjustStock: (Product, AdjustmentType, Double, String) -> Unit,
    onExportProductsCsv: suspend () -> String,
    onImportProductsCsv: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var showInactive by remember { mutableStateOf(false) }
    var lowStockOnly by remember { mutableStateOf(false) }

    var showCategoryManager by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var isCreatingProduct by remember { mutableStateOf(false) }
    var adjustingProduct by remember { mutableStateOf<Product?>(null) }
    var showSearchScanner by remember { mutableStateOf(false) }
    var csvNotice by remember { mutableStateOf<String?>(null) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val csv = onExportProductsCsv()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    }
                    csvNotice = "Products CSV exported successfully."
                }.onFailure {
                    csvNotice = "Export failed: ${it.localizedMessage}"
                }
            }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (text.isNotBlank()) {
                        onImportProductsCsv(text)
                        csvNotice = "CSV import queued."
                    }
                }.onFailure {
                    csvNotice = "Import failed: ${it.localizedMessage}"
                }
            }
        }
    }

    val filteredProducts = remember(products, searchQuery, selectedCategoryId, showInactive, lowStockOnly) {
        products.filter { p ->
            (showInactive || p.active) &&
                (selectedCategoryId == null || p.categoryId == selectedCategoryId) &&
                (!lowStockOnly || (p.trackStock && p.currentStock <= p.lowStockThreshold)) &&
                (searchQuery.isBlank() ||
                    p.name.contains(searchQuery, ignoreCase = true) ||
                    p.kannadaName.contains(searchQuery, ignoreCase = true) ||
                    p.barcode.equals(searchQuery.trim(), ignoreCase = true) ||
                    p.categoryName.contains(searchQuery, ignoreCase = true) ||
                    p.varieties.any { v ->
                        v.name.contains(searchQuery, ignoreCase = true) ||
                            v.barcode.equals(searchQuery.trim(), ignoreCase = true)
                    })
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Products & Catalogue", style = MaterialTheme.typography.titleLarge, color = ShopMaroon)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (isOwner) {
                                IconButton(
                                    onClick = { showCategoryManager = true },
                                    modifier = Modifier.testTag("manage_categories_button")
                                ) {
                                    Icon(Icons.Default.Category, contentDescription = "Manage categories")
                                }
                                IconButton(
                                    onClick = { importCsvLauncher.launch(arrayOf("text/*", "text/csv")) },
                                    modifier = Modifier.testTag("import_csv_button")
                                ) {
                                    Icon(Icons.Default.FileUpload, contentDescription = "Import products CSV")
                                }
                            }
                            IconButton(
                                onClick = { exportCsvLauncher.launch("shree_sai_products.csv") },
                                modifier = Modifier.testTag("export_csv_button")
                            ) {
                                Icon(Icons.Default.FileDownload, contentDescription = "Export products CSV")
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search product or barcode") },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("products_search_input")
                        )
                        FilledTonalIconButton(
                            onClick = { showSearchScanner = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan barcode")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = lowStockOnly,
                            onClick = { lowStockOnly = !lowStockOnly },
                            label = { Text("Low Stock") }
                        )
                        FilterChip(
                            selected = showInactive,
                            onClick = { showInactive = !showInactive },
                            label = { Text("Show Discontinued") }
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedCategoryId == null,
                                onClick = { selectedCategoryId = null },
                                label = { Text("All (${products.size})") }
                            )
                        }
                        items(categories, key = { it.id }) { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }

                    if (!isOwner) {
                        Surface(
                            color = SoftGoldContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Staff Access: View-only catalogue & stock. Only the Owner can add items, change rates, or adjust stock.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSoftGoldContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (!csvNotice.isNullOrBlank()) {
                        Text(csvNotice!!, style = MaterialTheme.typography.bodySmall, color = EmeraldPaid)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredProducts.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(42.dp), tint = MutedBronze)
                                Spacer(Modifier.height(8.dp))
                                Text("No products match filters", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Tap + Add Product to create a steel, brass, copper, or gift item and its varieties.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(filteredProducts, key = { it.id }) { prod ->
                        val imgUri = productImages[prod.id]
                        val isLow = prod.trackStock && prod.currentStock <= prod.lowStockThreshold
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = isOwner) {
                                    isCreatingProduct = false
                                    editingProduct = prod
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = if (prod.active) MaterialTheme.colorScheme.surface
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!imgUri.isNullOrBlank()) {
                                    AsyncImage(
                                        model = Uri.parse(imgUri),
                                        contentDescription = prod.name,
                                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(Modifier.width(12.dp))
                                } else {
                                    Surface(
                                        color = ShopMaroonContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Inventory2, contentDescription = null, tint = ShopMaroon)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                }

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            prod.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (!prod.active) {
                                            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(4.dp)) {
                                                Text(
                                                    "Disabled",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (prod.kannadaName.isNotBlank()) {
                                        Text(prod.kannadaName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        "${prod.categoryName}${if (prod.subcategoryName.isNotBlank()) " • ${prod.subcategoryName}" else ""}${if (prod.barcode.isNotBlank()) " • #${prod.barcode}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val activeVars = prod.effectiveVarieties().filter { it.active }
                                    if (prod.varieties.isNotEmpty()) {
                                        val minRate = prod.minActiveRatePaise(PriceTier.RETAIL)
                                        val maxRate = prod.maxActiveRatePaise(PriceTier.RETAIL)
                                        val rangeText = if (maxRate > minRate) {
                                            "${BillingCalculator.formatInr(minRate)}–${BillingCalculator.formatInr(maxRate)}"
                                        } else {
                                            BillingCalculator.formatInr(minRate)
                                        }
                                        Text(
                                            "Varieties (${activeVars.size}): $rangeText/${prod.unit}" +
                                                if (prod.warrantyMonths > 0) " • ${prod.warrantyMonths}m W" else "",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ShopMaroon
                                        )
                                        Text(
                                            activeVars.joinToString(", ") { it.name },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedBronze,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else {
                                        Text(
                                            "Retail: ${BillingCalculator.formatInr(prod.retailRatePaise)}/${prod.unit}" +
                                                (if (prod.wholesaleRatePaise > 0L) " • Whole: ${BillingCalculator.formatInr(prod.wholesaleRatePaise)}" else "") +
                                                (if (prod.warrantyMonths > 0) " • ${prod.warrantyMonths}m W" else ""),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ShopMaroon
                                        )
                                    }
                                    if (prod.trackStock) {
                                        Text(
                                            "Stock: ${BillingCalculator.formatQuantity(prod.currentStock, prod.unit, settings.weightPrecision)}" +
                                                if (isLow) " (LOW)" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isLow) CrimsonUdari else EmeraldPaid
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    if (isOwner) {
                                        IconButton(onClick = { adjustingProduct = prod }) {
                                            Icon(Icons.Default.Exposure, contentDescription = "Adjust stock")
                                        }
                                        IconButton(
                                            onClick = {
                                                isCreatingProduct = false
                                                editingProduct = prod
                                            },
                                            modifier = Modifier.testTag("edit_product_${prod.id}")
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit product & rates")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isOwner) {
            ExtendedFloatingActionButton(
                onClick = {
                    isCreatingProduct = true
                    editingProduct = Product(
                        categoryId = categories.firstOrNull()?.id.orEmpty(),
                        categoryName = categories.firstOrNull()?.name.orEmpty(),
                        unit = "kg"
                    )
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add Product") },
                containerColor = ShopMaroon,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_product_fab")
            )
        }
    }

    if (showCategoryManager && isOwner) {
        CategoryManagerDialog(
            categories = categories,
            subcategories = subcategories,
            onSaveCategory = onSaveCategory,
            onDeleteCategory = onDeleteCategory,
            onSaveSubcategory = onSaveSubcategory,
            onDismiss = { showCategoryManager = false }
        )
    }

    editingProduct?.let { prod ->
        ProductEditorDialog(
            initial = prod,
            isNew = isCreatingProduct,
            existingImageUri = productImages[prod.id],
            categories = categories,
            subcategories = subcategories,
            onSave = { updated, localImg ->
                onSaveProduct(updated, isCreatingProduct, localImg)
                editingProduct = null
            },
            onDismiss = { editingProduct = null }
        )
    }

    adjustingProduct?.let { prod ->
        StockAdjustmentDialog(
            product = prod,
            precision = settings.weightPrecision,
            onConfirm = { type, delta, reason ->
                onAdjustStock(prod, type, delta, reason)
                adjustingProduct = null
            },
            onDismiss = { adjustingProduct = null }
        )
    }

    if (showSearchScanner) {
        BarcodeScannerDialog(
            title = "Find Product by Barcode",
            onBarcodeScanned = { code ->
                showSearchScanner = false
                searchQuery = code
            },
            onDismiss = { showSearchScanner = false }
        )
    }
}

@Composable
private fun CategoryManagerDialog(
    categories: List<Category>,
    subcategories: List<Subcategory>,
    onSaveCategory: (Category?, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onSaveSubcategory: (String, Subcategory?, String) -> Unit,
    onDismiss: () -> Unit
) {
    var newCategoryName by remember { mutableStateOf("") }
    var renamingCategory by remember { mutableStateOf<Category?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingCategory by remember { mutableStateOf<Category?>(null) }
    var managingSubsFor by remember { mutableStateOf<Category?>(null) }
    var newSubName by remember { mutableStateOf("") }
    var editingSub by remember { mutableStateOf<Subcategory?>(null) }
    var editSubText by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Categories & Subcategories", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        label = { Text("New Category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("new_category_input")
                    )
                    Button(
                        onClick = {
                            if (newCategoryName.isNotBlank()) {
                                onSaveCategory(null, newCategoryName)
                                newCategoryName = ""
                            }
                        },
                        enabled = newCategoryName.isNotBlank(),
                        modifier = Modifier.height(50.dp)
                    ) { Text("Add") }
                }

                HorizontalDivider()

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false).heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(categories, key = { it.id }) { cat ->
                        val subCount = subcategories.count { it.categoryId == cat.id }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.name, style = MaterialTheme.typography.titleSmall)
                                    Text("$subCount subcategories", style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { managingSubsFor = cat }) {
                                    Icon(Icons.Default.AccountTree, contentDescription = "Subcategories")
                                }
                                IconButton(onClick = {
                                    renamingCategory = cat
                                    renameText = cat.name
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Rename category")
                                }
                                IconButton(onClick = { deletingCategory = cat }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete category", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renamingCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { renamingCategory = null },
            title = { Text("Rename Category") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Category Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameText.isNotBlank()) {
                            onSaveCategory(cat, renameText)
                            renamingCategory = null
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingCategory = null }) { Text("Cancel") }
            }
        )
    }

    deletingCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { deletingCategory = null },
            title = { Text("Delete ${cat.name}?") },
            text = { Text("Deleting a category removes it from quick filters. Existing invoices remain unchanged.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteCategory(cat.id)
                    deletingCategory = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCategory = null }) { Text("Cancel") }
            }
        )
    }

    managingSubsFor?.let { cat ->
        val catSubs = subcategories.filter { it.categoryId == cat.id }
        AlertDialog(
            onDismissRequest = { managingSubsFor = null },
            title = { Text("${cat.name} Subcategories") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newSubName,
                            onValueChange = { newSubName = it },
                            label = { Text("Add Subcategory") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (newSubName.isNotBlank()) {
                                    onSaveSubcategory(cat.id, null, newSubName)
                                    newSubName = ""
                                }
                            },
                            enabled = newSubName.isNotBlank()
                        ) { Text("Add") }
                    }
                    Column(
                        modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        catSubs.forEach { sub ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(sub.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    editingSub = sub
                                    editSubText = sub.name
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit subcategory", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { managingSubsFor = null }) { Text("Done") }
            }
        )
    }

    editingSub?.let { sub ->
        AlertDialog(
            onDismissRequest = { editingSub = null },
            title = { Text("Edit Subcategory") },
            text = {
                OutlinedTextField(
                    value = editSubText,
                    onValueChange = { editSubText = it },
                    label = { Text("Subcategory Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (editSubText.isNotBlank()) {
                        onSaveSubcategory(sub.categoryId, sub, editSubText)
                        editingSub = null
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingSub = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ProductEditorDialog(
    initial: Product,
    isNew: Boolean,
    existingImageUri: String?,
    categories: List<Category>,
    subcategories: List<Subcategory>,
    onSave: (Product, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var kannadaName by remember { mutableStateOf(initial.kannadaName) }
    var selectedCatId by remember { mutableStateOf(initial.categoryId.ifBlank { categories.firstOrNull()?.id.orEmpty() }) }
    var selectedSubId by remember { mutableStateOf(initial.subcategoryId) }
    var unit by remember { mutableStateOf(initial.unit.ifBlank { "kg" }) }
    var customUnit by remember { mutableStateOf(if (initial.unit in listOf("kg", "g", "pcs", "box", "set", "litre")) "" else initial.unit) }
    var retailRate by remember { mutableStateOf(BillingCalculator.paiseToInputString(initial.retailRatePaise)) }
    var wholesaleRate by remember { mutableStateOf(BillingCalculator.paiseToInputString(initial.wholesaleRatePaise)) }
    var regularRate by remember { mutableStateOf(BillingCalculator.paiseToInputString(initial.regularRatePaise)) }
    var specialRate by remember { mutableStateOf(BillingCalculator.paiseToInputString(initial.specialRatePaise)) }
    var purchaseCost by remember { mutableStateOf(BillingCalculator.paiseToInputString(initial.purchaseCostPaise)) }
    var hsnCode by remember { mutableStateOf(initial.hsnCode) }
    var gstRate by remember { mutableStateOf(if (initial.gstRate > 0) initial.gstRate.toString() else "0") }
    var warrantyMonths by remember { mutableStateOf(if (initial.warrantyMonths > 0) initial.warrantyMonths.toString() else "0") }
    var barcode by remember { mutableStateOf(initial.barcode) }
    var trackStock by remember { mutableStateOf(initial.trackStock) }
    var currentStock by remember { mutableStateOf(initial.currentStock.toString()) }
    var lowThreshold by remember { mutableStateOf(initial.lowStockThreshold.toString()) }
    var active by remember { mutableStateOf(initial.active) }
    var varieties by remember { mutableStateOf(initial.varieties) }
    var editingVariant by remember { mutableStateOf<ProductVariant?>(null) }
    var isCreatingVariant by remember { mutableStateOf(false) }
    var pickedImageUri by remember { mutableStateOf(existingImageUri) }
    var showBarcodeScanner by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pickedImageUri = uri.toString()
    }

    val matchingSubs = remember(subcategories, selectedCatId) {
        subcategories.filter { it.categoryId == selectedCatId }
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isNew) "Add Product" else "Edit Product", style = MaterialTheme.typography.titleLarge, color = ShopMaroon)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                // Optional Photo Picker (Android Photo Picker - zero broad storage permissions)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!pickedImageUri.isNullOrBlank()) {
                        AsyncImage(
                            model = Uri.parse(pickedImageUri),
                            contentDescription = "Product image",
                            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (pickedImageUri.isNullOrBlank()) "Upload Photo" else "Change Photo")
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Product Name (English) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                )
                OutlinedTextField(
                    value = kannadaName,
                    onValueChange = { kannadaName = it },
                    label = { Text("Kannada Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Category", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCatId == cat.id,
                            onClick = {
                                selectedCatId = cat.id
                                selectedSubId = ""
                            },
                            label = { Text(cat.name) }
                        )
                    }
                }

                if (matchingSubs.isNotEmpty()) {
                    Text("Subcategory", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        matchingSubs.forEach { sub ->
                            FilterChip(
                                selected = selectedSubId == sub.id,
                                onClick = { selectedSubId = if (selectedSubId == sub.id) "" else sub.id },
                                label = { Text(sub.name) }
                            )
                        }
                    }
                }

                Text("Billing Unit *", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("kg", "g", "pcs", "box", "set", "litre").forEach { u ->
                        FilterChip(
                            selected = unit.equals(u, ignoreCase = true) && customUnit.isBlank(),
                            onClick = { unit = u; customUnit = "" },
                            label = { Text(u) }
                        )
                    }
                }
                OutlinedTextField(
                    value = customUnit,
                    onValueChange = {
                        customUnit = it
                        if (it.isNotBlank()) unit = it.trim()
                    },
                    label = { Text("Or Custom Unit (e.g. dozen, pair)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Customer Price Tiers (₹ per $unit)", style = MaterialTheme.typography.titleSmall, color = ShopMaroon)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = retailRate,
                        onValueChange = { retailRate = it },
                        label = { Text("Retail Rate *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("product_retail_rate_input")
                    )
                    OutlinedTextField(
                        value = wholesaleRate,
                        onValueChange = { wholesaleRate = it },
                        label = { Text("Wholesale") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = regularRate,
                        onValueChange = { regularRate = it },
                        label = { Text("Regular") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = specialRate,
                        onValueChange = { specialRate = it },
                        label = { Text("Special") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purchaseCost,
                        onValueChange = { purchaseCost = it },
                        label = { Text("Purchase Cost (opt.)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = gstRate,
                        onValueChange = { gstRate = it },
                        label = { Text("GST %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = hsnCode,
                        onValueChange = { hsnCode = it },
                        label = { Text("HSN Code") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = warrantyMonths,
                        onValueChange = { if (it.all(Char::isDigit)) warrantyMonths = it },
                        label = { Text("Warranty (mo)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.9f).testTag("product_warranty_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    FilledTonalIconButton(
                        onClick = { showBarcodeScanner = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan barcode for product")
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Track Inventory Stock")
                    Switch(checked = trackStock, onCheckedChange = { trackStock = it })
                }

                if (trackStock) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = currentStock,
                            onValueChange = { currentStock = it },
                            label = { Text("Current Stock ($unit)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lowThreshold,
                            onValueChange = { lowThreshold = it },
                            label = { Text("Low Stock Alert") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider()

                // Unlimited Grade / Gauge / Brand Varieties Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Grade / Gauge / Brand Varieties (${varieties.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = ShopMaroon
                        )
                        Text(
                            "Each variety has its own per-$unit rate & optional barcode",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedBronze
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            isCreatingVariant = true
                            editingVariant = ProductVariant(
                                id = "var_${System.currentTimeMillis()}",
                                retailRatePaise = BillingCalculator.rupeesTextToPaise(retailRate),
                                wholesaleRatePaise = BillingCalculator.rupeesTextToPaise(wholesaleRate),
                                regularRatePaise = BillingCalculator.rupeesTextToPaise(regularRate),
                                specialRatePaise = BillingCalculator.rupeesTextToPaise(specialRate),
                                purchaseCostPaise = BillingCalculator.rupeesTextToPaise(purchaseCost)
                            )
                        },
                        modifier = Modifier.height(48.dp).testTag("add_variety_in_editor_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Variety")
                    }
                }

                if (varieties.isEmpty()) {
                    Surface(
                        color = WarmSurfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "No sub-varieties yet. Bills will use the base rates above, or tap + Variety to add grades like 202, 304, Heavy, Brand, etc.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedBronze,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        varieties.forEach { variant ->
                            Surface(
                                color = if (variant.active) SoftGoldContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            variant.name + if (!variant.active) " (Disabled)" else "",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Retail ${BillingCalculator.formatInr(variant.retailRatePaise)}/$unit" +
                                                (if (variant.wholesaleRatePaise > 0L) " • Whole ${BillingCalculator.formatInr(variant.wholesaleRatePaise)}" else "") +
                                                (if (variant.barcode.isNotBlank()) " • #${variant.barcode}" else ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedBronze
                                        )
                                    }
                                    IconButton(onClick = {
                                        isCreatingVariant = false
                                        editingVariant = variant
                                    }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit variety ${variant.name}")
                                    }
                                    IconButton(onClick = {
                                        varieties = varieties.filterNot { it.id == variant.id }
                                    }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Remove variety ${variant.name}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Active (Available for Billing)")
                    Switch(checked = active, onCheckedChange = { active = it })
                }

                val parsedRetailPaise = BillingCalculator.rupeesTextToPaise(retailRate)
                val fallbackVarietyRatePaise = varieties.firstOrNull { it.active && it.retailRatePaise > 0L }?.retailRatePaise
                    ?: varieties.firstOrNull { it.retailRatePaise > 0L }?.retailRatePaise
                    ?: 0L
                val effectiveRetailPaise = if (parsedRetailPaise > 0L) parsedRetailPaise else fallbackVarietyRatePaise

                Button(
                    onClick = {
                        val catObj = categories.firstOrNull { it.id == selectedCatId }
                        val subObj = matchingSubs.firstOrNull { it.id == selectedSubId }
                        val resolvedUnit = customUnit.trim().ifBlank { unit }
                        val stockVal = currentStock.toDoubleOrNull() ?: 0.0
                        val updated = initial.copy(
                            name = name.trim(),
                            kannadaName = kannadaName.trim(),
                            categoryId = catObj?.id ?: selectedCatId.ifBlank { "other" },
                            categoryName = catObj?.name ?: initial.categoryName.ifBlank { "OTHER ITEMS" },
                            subcategoryId = subObj?.id.orEmpty(),
                            subcategoryName = subObj?.name.orEmpty(),
                            unit = resolvedUnit,
                            retailRatePaise = effectiveRetailPaise,
                            wholesaleRatePaise = BillingCalculator.rupeesTextToPaise(wholesaleRate),
                            regularRatePaise = BillingCalculator.rupeesTextToPaise(regularRate),
                            specialRatePaise = BillingCalculator.rupeesTextToPaise(specialRate),
                            purchaseCostPaise = BillingCalculator.rupeesTextToPaise(purchaseCost),
                            hsnCode = hsnCode.trim(),
                            gstRate = gstRate.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                            warrantyMonths = warrantyMonths.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            barcode = barcode.trim(),
                            varieties = varieties,
                            trackStock = trackStock,
                            currentStock = stockVal,
                            purchasedStock = if (isNew) stockVal.coerceAtLeast(0.0) else initial.purchasedStock,
                            lowStockThreshold = lowThreshold.toDoubleOrNull() ?: 5.0,
                            active = active
                        )
                        onSave(updated, pickedImageUri)
                    },
                    enabled = name.isNotBlank() && effectiveRetailPaise > 0L,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_product_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isNew) "Save Product" else "Save Changes")
                }
            }
        }
    }

    editingVariant?.let { targetVar ->
        VariantEditorDialog(
            initial = targetVar,
            unit = customUnit.trim().ifBlank { unit },
            isNew = isCreatingVariant,
            onSave = { savedVar ->
                varieties = if (varieties.any { it.id == savedVar.id }) {
                    varieties.map { if (it.id == savedVar.id) savedVar else it }
                } else {
                    varieties + savedVar
                }
                if (retailRate.isBlank() && savedVar.retailRatePaise > 0L) {
                    retailRate = BillingCalculator.paiseToInputString(savedVar.retailRatePaise)
                }
                editingVariant = null
            },
            onDismiss = { editingVariant = null }
        )
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            title = "Assign Barcode to Product",
            onBarcodeScanned = { code ->
                barcode = code
                showBarcodeScanner = false
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }
}

@Composable
private fun VariantEditorDialog(
    initial: ProductVariant,
    unit: String,
    isNew: Boolean,
    onSave: (ProductVariant) -> Unit,
    onDismiss: () -> Unit
) {
    var varName by remember(initial.id) { mutableStateOf(initial.name) }
    var retail by remember(initial.id) { mutableStateOf(BillingCalculator.paiseToInputString(initial.retailRatePaise)) }
    var wholesale by remember(initial.id) { mutableStateOf(BillingCalculator.paiseToInputString(initial.wholesaleRatePaise)) }
    var regular by remember(initial.id) { mutableStateOf(BillingCalculator.paiseToInputString(initial.regularRatePaise)) }
    var special by remember(initial.id) { mutableStateOf(BillingCalculator.paiseToInputString(initial.specialRatePaise)) }
    var cost by remember(initial.id) { mutableStateOf(BillingCalculator.paiseToInputString(initial.purchaseCostPaise)) }
    var barcode by remember(initial.id) { mutableStateOf(initial.barcode) }
    var active by remember(initial.id) { mutableStateOf(initial.active) }
    var showScanner by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add Variety / Grade" else "Edit Variety") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = varName,
                    onValueChange = { varName = it },
                    label = { Text("Variety / Grade / Brand Name *") },
                    placeholder = { Text("e.g. 304 Heavy, 22 Gauge, Prestige") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("variant_editor_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = retail,
                        onValueChange = { retail = it },
                        label = { Text("Retail ₹/$unit *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("variant_editor_retail_input")
                    )
                    OutlinedTextField(
                        value = wholesale,
                        onValueChange = { wholesale = it },
                        label = { Text("Wholesale") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = regular,
                        onValueChange = { regular = it },
                        label = { Text("Regular") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = special,
                        onValueChange = { special = it },
                        label = { Text("Special") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = cost,
                    onValueChange = { cost = it },
                    label = { Text("Purchase Cost (opt.)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Variety Barcode (opt.)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(
                        onClick = { showScanner = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan variety barcode")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Variety Active")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
            }
        },
        confirmButton = {
            val rPaise = BillingCalculator.rupeesTextToPaise(retail)
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = varName.trim(),
                            retailRatePaise = rPaise,
                            wholesaleRatePaise = BillingCalculator.rupeesTextToPaise(wholesale),
                            regularRatePaise = BillingCalculator.rupeesTextToPaise(regular),
                            specialRatePaise = BillingCalculator.rupeesTextToPaise(special),
                            purchaseCostPaise = BillingCalculator.rupeesTextToPaise(cost),
                            barcode = barcode.trim(),
                            active = active
                        )
                    )
                },
                enabled = varName.isNotBlank() && rPaise > 0L,
                modifier = Modifier.testTag("variant_editor_save_button")
            ) {
                Text("Save Variety")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showScanner) {
        BarcodeScannerDialog(
            title = "Scan Variety Barcode",
            onBarcodeScanned = { code ->
                barcode = code
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }
}

@Composable
private fun StockAdjustmentDialog(
    product: Product,
    precision: Int,
    onConfirm: (AdjustmentType, Double, String) -> Unit,
    onDismiss: () -> Unit
) {
    var type by remember { mutableStateOf(AdjustmentType.PURCHASE) }
    var deltaText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust Stock: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Current Stock: ${BillingCalculator.formatQuantity(product.currentStock, product.unit, precision)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AdjustmentType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = deltaText,
                    onValueChange = { deltaText = it },
                    label = { Text("Qty Change (${product.unit}, use - for reduction)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason (e.g. New Stock Arrival) *") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            val delta = deltaText.toDoubleOrNull()
            Button(
                onClick = {
                    if (delta != null && delta != 0.0) {
                        onConfirm(type, delta, reason.ifBlank { type.name })
                    }
                },
                enabled = delta != null && delta != 0.0 && reason.trim().isNotBlank()
            ) { Text("Update Stock") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
