package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.domain.BillingCalculator
import com.example.model.*
import com.example.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VarietyAndScaleEntryDialog(
    initialProduct: Product,
    allProducts: List<Product>,
    preselectedVariantId: String,
    activeTier: PriceTier,
    precision: Int,
    isOwner: Boolean,
    maxStaffDiscountPercent: Int,
    existingCartItems: List<CartItem>,
    onSaveInlineRate: (product: Product, variant: ProductVariant?, newRetailRatePaise: Long, onSaved: (Product, ProductVariant?) -> Unit) -> Unit,
    onQuickAddVariety: (product: Product, varietyName: String, retailRatePaise: Long, wholesaleRatePaise: Long, barcode: String, onSaved: (Product, ProductVariant) -> Unit) -> Unit,
    onConfirm: (
        product: Product,
        quantity: Double,
        itemDiscountPaise: Long,
        variant: ProductVariant?,
        weightEntriesKg: List<Double>,
        tareWeightKg: Double,
        serialNumber: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val liveProduct = remember(allProducts, initialProduct) {
        allProducts.firstOrNull { it.id == initialProduct.id } ?: initialProduct
    }
    val activeVarieties = remember(liveProduct.varieties) { liveProduct.effectiveVarieties() }

    var selectedVariantId by remember(liveProduct.id, preselectedVariantId) {
        mutableStateOf(
            when {
                preselectedVariantId.isNotBlank() && activeVarieties.any { it.id == preselectedVariantId } -> preselectedVariantId
                activeVarieties.isNotEmpty() -> {
                    val inCart = existingCartItems.firstOrNull { it.product.id == liveProduct.id && it.variantId.isNotBlank() }
                    if (inCart != null && activeVarieties.any { it.id == inCart.variantId }) inCart.variantId
                    else activeVarieties.first().id
                }
                else -> ""
            }
        )
    }

    val existingLine = remember(existingCartItems, liveProduct.id, selectedVariantId) {
        existingCartItems.firstOrNull { it.product.id == liveProduct.id && it.variantId == selectedVariantId }
    }

    val selectedVariant = remember(liveProduct, selectedVariantId) {
        liveProduct.findVariant(selectedVariantId)
    }
    val activeRatePaise = remember(liveProduct, selectedVariantId, activeTier) {
        liveProduct.rateForTierPaise(activeTier, selectedVariantId)
    }

    val isWeight = liveProduct.isWeightUnit()

    // Inline rate editor state (OWNER ONLY)
    var showEditRate by remember { mutableStateOf(false) }
    var editRateText by remember(activeRatePaise, selectedVariantId) {
        mutableStateOf(BillingCalculator.paiseToInputString(activeRatePaise))
    }

    // Inline add new variety state (OWNER ONLY)
    var showAddVariety by remember { mutableStateOf(false) }
    var newVarName by remember { mutableStateOf("") }
    var newVarRateText by remember { mutableStateOf("") }

    // Serial number (optional, used for warranty lookup)
    var serialNumber by remember(existingLine) {
        mutableStateOf(existingLine?.serialNumber.orEmpty())
    }

    // Weight state: separate kg + g boxes, optional tare, multi-weight entries
    var kgText by remember(existingLine) {
        mutableStateOf(
            if (isWeight && existingLine != null && existingLine.weightEntriesKg.size <= 1) {
                val gross = existingLine.weightEntriesKg.firstOrNull() ?: (existingLine.quantity + existingLine.tareWeightKg)
                val wholeKg = gross.toInt()
                if (wholeKg > 0) wholeKg.toString() else ""
            } else ""
        )
    }
    var gramsText by remember(existingLine) {
        mutableStateOf(
            if (isWeight && existingLine != null && existingLine.weightEntriesKg.size <= 1) {
                val gross = existingLine.weightEntriesKg.firstOrNull() ?: (existingLine.quantity + existingLine.tareWeightKg)
                val remGrams = kotlin.math.round((gross - gross.toInt()) * 1000.0).toInt()
                if (remGrams > 0) remGrams.toString() else ""
            } else ""
        )
    }
    var accumulatedReadings by remember(existingLine) {
        mutableStateOf(
            if (isWeight && existingLine != null && existingLine.weightEntriesKg.size > 1) {
                existingLine.weightEntriesKg
            } else emptyList()
        )
    }

    var showTareRow by remember(existingLine) {
        mutableStateOf((existingLine?.tareWeightKg ?: 0.0) > 0.0001)
    }
    var tareKgText by remember(existingLine) {
        mutableStateOf(existingLine?.tareWeightKg?.takeIf { it >= 1.0 }?.toInt()?.toString() ?: "")
    }
    var tareGramsText by remember(existingLine) {
        mutableStateOf(
            existingLine?.tareWeightKg?.let { t ->
                val rem = kotlin.math.round((t - t.toInt()) * 1000.0).toInt()
                if (rem > 0) rem.toString() else ""
            } ?: ""
        )
    }

    // Non-weight piece quantity state
    var pieceQtyText by remember(existingLine) {
        mutableStateOf(
            if (!isWeight) {
                val q = existingLine?.quantity ?: 1.0
                if (kotlin.math.abs(q - kotlin.math.round(q)) < 0.001) q.toInt().coerceAtLeast(1).toString()
                else q.toString()
            } else "1"
        )
    }

    var itemDiscountText by remember(existingLine) {
        mutableStateOf(BillingCalculator.paiseToInputString(existingLine?.itemDiscountPaise ?: 0L))
    }

    val typedGrossKg = remember(kgText, gramsText, precision) {
        val kgVal = kgText.toDoubleOrNull() ?: 0.0
        val gVal = gramsText.toDoubleOrNull() ?: 0.0
        BillingCalculator.combineKgGrams(kgVal, gVal, precision)
    }
    val allReadings = remember(accumulatedReadings, typedGrossKg) {
        if (typedGrossKg > 0.0001) accumulatedReadings + typedGrossKg else accumulatedReadings
    }
    val totalGrossKg = remember(allReadings, precision) {
        BillingCalculator.sumWeightsKg(allReadings, precision)
    }
    val tareKg = remember(showTareRow, tareKgText, tareGramsText, precision) {
        if (!showTareRow) 0.0
        else BillingCalculator.combineKgGrams(
            tareKgText.toDoubleOrNull() ?: 0.0,
            tareGramsText.toDoubleOrNull() ?: 0.0,
            precision
        )
    }
    val netQty = remember(isWeight, totalGrossKg, tareKg, pieceQtyText, precision) {
        if (isWeight) {
            BillingCalculator.netWeightAfterTare(totalGrossKg, tareKg, precision)
        } else {
            (pieceQtyText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
        }
    }

    val grossPaise = remember(netQty, activeRatePaise) {
        BillingCalculator.lineGrossPaise(netQty, activeRatePaise)
    }
    val rawDiscPaise = BillingCalculator.rupeesTextToPaise(itemDiscountText).coerceIn(0L, grossPaise)
    val staffMaxDiscPaise = remember(grossPaise, maxStaffDiscountPercent) {
        BillingCalculator.maxDiscountAllowedPaise(grossPaise, maxStaffDiscountPercent)
    }
    val exceedsStaffCap = !isOwner && rawDiscPaise > staffMaxDiscPaise
    val netPreviewPaise = (grossPaise - rawDiscPaise).coerceAtLeast(0L)

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 700.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(liveProduct.name, style = MaterialTheme.typography.titleLarge, color = SaffronDeep)
                        if (liveProduct.kannadaName.isNotBlank()) {
                            Text(
                                liveProduct.kannadaName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (liveProduct.warrantyMonths > 0) {
                            Surface(color = EmeraldPaidContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    "${s.warrantyLabel}: ${liveProduct.warrantyMonths} months",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldPaid,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = s.closeButton)
                    }
                }

                // Grade / Gauge / Brand Variety Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (activeVarieties.isNotEmpty()) "Select Variety / Grade" else "Varieties",
                            style = MaterialTheme.typography.labelLarge,
                            color = EspressoInk
                        )
                        if (isOwner) {
                            TextButton(
                                onClick = { showAddVariety = !showAddVariety },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_add_variety_toggle")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (showAddVariety) s.cancelButton else "+ Variety")
                            }
                        }
                    }

                    if (activeVarieties.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            activeVarieties.forEach { variant ->
                                val vRate = variant.rateForTierPaise(activeTier)
                                FilterChip(
                                    selected = selectedVariantId == variant.id,
                                    onClick = { selectedVariantId = variant.id },
                                    label = {
                                        Text("${variant.name} (${BillingCalculator.formatInr(vRate)}/${liveProduct.unit})")
                                    },
                                    modifier = Modifier.testTag("variant_chip_${variant.id}")
                                )
                            }
                        }
                    }
                }

                // Inline Quick-Add Variety Box (OWNER ONLY)
                AnimatedVisibility(visible = showAddVariety && isOwner) {
                    Surface(
                        color = SoftGoldContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Add New Grade / Brand Variety", style = MaterialTheme.typography.labelLarge, color = SaffronDeep)
                            OutlinedTextField(
                                value = newVarName,
                                onValueChange = { newVarName = it },
                                label = { Text("Variety (e.g. 304 Heavy / Salem)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("inline_new_variety_name")
                            )
                            OutlinedTextField(
                                value = newVarRateText,
                                onValueChange = { newVarRateText = it },
                                label = { Text("Rate ₹ / ${liveProduct.unit} *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("inline_new_variety_rate")
                            )
                            val rPaise = BillingCalculator.rupeesTextToPaise(newVarRateText)
                            Button(
                                onClick = {
                                    if (newVarName.isNotBlank() && rPaise > 0L) {
                                        onQuickAddVariety(liveProduct, newVarName.trim(), rPaise, 0L, "") { _, created ->
                                            selectedVariantId = created.id
                                            showAddVariety = false
                                            newVarName = ""
                                            newVarRateText = ""
                                        }
                                    }
                                },
                                enabled = newVarName.isNotBlank() && rPaise > 0L,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("inline_save_variety_button")
                            ) {
                                Text("Save Variety & Select")
                            }
                        }
                    }
                }

                // Fixed Rate Banner + Owner-only Inline Rate Edit
                Surface(
                    color = SaffronContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Fixed ${activeTier.label} Rate",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnSaffronContainer
                                )
                                Text(
                                    "${BillingCalculator.formatInr(activeRatePaise)} / ${liveProduct.unit}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SaffronDeep,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (isOwner) {
                                TextButton(
                                    onClick = {
                                        editRateText = BillingCalculator.paiseToInputString(activeRatePaise)
                                        showEditRate = !showEditRate
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("inline_edit_rate_button")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (showEditRate) s.cancelButton else "Edit Rate")
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = OnSaffronContainer)
                                    Spacer(Modifier.width(4.dp))
                                    Text(s.ownerRateOnlyHint, style = MaterialTheme.typography.labelSmall, color = OnSaffronContainer)
                                }
                            }
                        }

                        AnimatedVisibility(visible = showEditRate && isOwner) {
                            val newPaise = BillingCalculator.rupeesTextToPaise(editRateText)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                OutlinedTextField(
                                    value = editRateText,
                                    onValueChange = { editRateText = it },
                                    label = { Text("New Rate ₹/${liveProduct.unit}") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("inline_rate_input")
                                )
                                Button(
                                    onClick = {
                                        if (newPaise > 0L) {
                                            onSaveInlineRate(liveProduct, selectedVariant, newPaise) { _, _ ->
                                                showEditRate = false
                                            }
                                        }
                                    },
                                    enabled = newPaise > 0L,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("inline_save_rate_button")
                                ) {
                                    Text(s.saveButton)
                                }
                            }
                        }
                    }
                }

                if (isWeight) {
                    Text("Scale Reading (kg + grams)", style = MaterialTheme.typography.labelLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = kgText,
                            onValueChange = { kgText = it },
                            label = { Text("kg") },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("weight_kg_input")
                        )
                        OutlinedTextField(
                            value = gramsText,
                            onValueChange = { gramsText = it },
                            label = { Text("grams (g)") },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("weight_grams_input")
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            Triple("0", "250", "250g"),
                            Triple("0", "500", "500g"),
                            Triple("0", "750", "750g"),
                            Triple("1", "0", "1 kg"),
                            Triple("1", "500", "1.5 kg"),
                            Triple("2", "500", "2.5 kg")
                        ).forEach { (k, g, label) ->
                            AssistChip(
                                onClick = { kgText = if (k == "0") "" else k; gramsText = if (g == "0") "" else g },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (typedGrossKg > 0.0001) {
                                    accumulatedReadings = accumulatedReadings + typedGrossKg
                                    kgText = ""
                                    gramsText = ""
                                }
                            },
                            enabled = typedGrossKg > 0.0001,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("add_weight_reading_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.addWeightButton)
                        }
                        FilterChip(
                            selected = showTareRow,
                            onClick = { showTareRow = !showTareRow },
                            label = { Text("Tare") },
                            leadingIcon = {
                                Icon(Icons.Default.Scale, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("tare_toggle_chip")
                        )
                    }

                    if (accumulatedReadings.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Stacked Pieces (${accumulatedReadings.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = SaffronDeep
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                accumulatedReadings.forEachIndexed { idx, readingKg ->
                                    InputChip(
                                        selected = true,
                                        onClick = {
                                            accumulatedReadings = accumulatedReadings.filterIndexed { i, _ -> i != idx }
                                        },
                                        label = {
                                            Text("#${idx + 1}: ${String.format(Locale.US, "%.3f", readingKg)} kg")
                                        },
                                        trailingIcon = {
                                            Icon(Icons.Default.Close, contentDescription = "Remove reading", modifier = Modifier.size(14.dp))
                                        }
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = showTareRow) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Basket / Tray Tare Weight (subtracted)", style = MaterialTheme.typography.labelMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = tareKgText,
                                        onValueChange = { tareKgText = it },
                                        label = { Text("Tare kg") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("tare_kg_input")
                                    )
                                    OutlinedTextField(
                                        value = tareGramsText,
                                        onValueChange = { tareGramsText = it },
                                        label = { Text("Tare g") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("tare_grams_input")
                                    )
                                }
                            }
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
                                val next = ((pieceQtyText.toDoubleOrNull() ?: 1.0) - 1.0).coerceAtLeast(1.0)
                                pieceQtyText = next.toInt().toString()
                            },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease quantity")
                        }
                        OutlinedTextField(
                            value = pieceQtyText,
                            onValueChange = { pieceQtyText = it },
                            label = { Text("Qty (${liveProduct.unit})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("qty_entry_input")
                        )
                        FilledTonalIconButton(
                            onClick = {
                                val next = (pieceQtyText.toDoubleOrNull() ?: 0.0) + 1.0
                                pieceQtyText = next.toInt().toString()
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
                    isError = exceedsStaffCap,
                    supportingText = if (exceedsStaffCap) {
                        {
                            Text(
                                String.format(s.staffDiscountCapWarning, maxStaffDiscountPercent) +
                                    " (max ${BillingCalculator.formatInr(staffMaxDiscPaise)})",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("item_discount_input")
                )

                OutlinedTextField(
                    value = serialNumber,
                    onValueChange = { serialNumber = it },
                    label = { Text(s.serialNumberLabel) },
                    leadingIcon = { Icon(Icons.Default.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("item_serial_input")
                )

                // Live Saffron & Gold Total Preview Box
                Surface(
                    color = SoftGoldContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isWeight && tareKg > 0.0001) {
                            Text(
                                "Gross: ${BillingCalculator.formatQuantity(totalGrossKg, liveProduct.unit, precision)} − Tare: ${BillingCalculator.formatQuantity(tareKg, liveProduct.unit, precision)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = EspressoInk
                            )
                        }
                        Text(
                            "${if (isWeight) "Net Weight" else "Quantity"}: ${BillingCalculator.formatQuantity(netQty, liveProduct.unit, precision)} × ${BillingCalculator.formatInr(activeRatePaise)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EspressoInk
                        )
                        Text(
                            "Line Total: ${BillingCalculator.formatInr(netPreviewPaise)}",
                            style = MaterialTheme.typography.titleLarge,
                            color = SaffronDeep,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("live_line_total_text")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(s.cancelButton)
                    }
                    Button(
                        onClick = {
                            onConfirm(
                                liveProduct,
                                netQty,
                                rawDiscPaise,
                                selectedVariant,
                                if (isWeight) allReadings else emptyList(),
                                if (isWeight) tareKg else 0.0,
                                serialNumber.trim()
                            )
                        },
                        enabled = netQty > 0.0 && activeRatePaise > 0L && !exceedsStaffCap,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SaffronPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).testTag("confirm_add_item_button")
                    ) {
                        Text("Add to Cart", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAddVarietyDialog(
    products: List<Product>,
    categories: List<Category>,
    onAddVarietyToExisting: (
        product: Product,
        varietyName: String,
        retailRatePaise: Long,
        wholesaleRatePaise: Long,
        barcode: String,
        onSaved: (Product, ProductVariant) -> Unit
    ) -> Unit,
    onCreateNewProduct: (product: Product, onSaved: (Product) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    var mode by remember { mutableStateOf(0) }
    var selectedExisting by remember { mutableStateOf(products.firstOrNull { it.active }) }
    var productSearch by remember { mutableStateOf("") }

    var productName by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(categories.firstOrNull()) }
    var selectedUnit by remember { mutableStateOf("kg") }
    var varietyName by remember { mutableStateOf("") }
    var retailRateText by remember { mutableStateOf("") }
    var wholesaleRateText by remember { mutableStateOf("") }
    var gstRateText by remember { mutableStateOf("") }
    var hsnCode by remember { mutableStateOf("") }
    var warrantyMonthsText by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }

    val matchingExisting = remember(products, productSearch) {
        products.filter {
            it.active && (productSearch.isBlank() || it.name.contains(productSearch, ignoreCase = true))
        }.take(6)
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 680.dp)) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Quick Add Item / Variety", style = MaterialTheme.typography.titleLarge, color = SaffronDeep)
                Text(
                    "Save new items, grades, gauges, or brands with their fixed per-kg or per-piece rate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mode == 0,
                        onClick = { mode = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("New Item") }
                    SegmentedButton(
                        selected = mode == 1,
                        onClick = { mode = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Add Variety") }
                }

                if (mode == 0) {
                    OutlinedTextField(
                        value = productName,
                        onValueChange = { productName = it },
                        label = { Text("Item Family Name (e.g. Steel Vessel) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("quick_add_product_name")
                    )

                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory?.id == cat.id,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.name) }
                            )
                        }
                    }

                    Text("Billing Unit", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("kg", "g", "pcs", "box", "set").forEach { u ->
                            FilterChip(
                                selected = selectedUnit == u,
                                onClick = { selectedUnit = u },
                                label = { Text(u) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = gstRateText,
                            onValueChange = { gstRateText = it },
                            label = { Text(s.gstPercentLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = hsnCode,
                            onValueChange = { hsnCode = it },
                            label = { Text(s.hsnCodeLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = warrantyMonthsText,
                        onValueChange = { if (it.all(Char::isDigit)) warrantyMonthsText = it },
                        label = { Text(s.warrantyMonthsLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = productSearch,
                        onValueChange = { productSearch = it },
                        label = { Text("Search Existing Product") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    matchingExisting.forEach { p ->
                        FilterChip(
                            selected = selectedExisting?.id == p.id,
                            onClick = { selectedExisting = p },
                            label = { Text("${p.name} (${p.unit})") }
                        )
                    }
                }

                OutlinedTextField(
                    value = varietyName,
                    onValueChange = { varietyName = it },
                    label = { Text(if (mode == 0) "Grade / Gauge / Brand (optional)" else "New Variety Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("quick_add_variety_name")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = retailRateText,
                        onValueChange = { retailRateText = it },
                        label = { Text("Retail Rate ₹ *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("quick_add_retail_rate")
                    )
                    OutlinedTextField(
                        value = wholesaleRateText,
                        onValueChange = { wholesaleRateText = it },
                        label = { Text("Wholesale ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text("Barcode (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val retailPaise = BillingCalculator.rupeesTextToPaise(retailRateText)
                val wholesalePaise = BillingCalculator.rupeesTextToPaise(wholesaleRateText)
                val canSave = retailPaise > 0L && (
                    (mode == 0 && productName.isNotBlank()) ||
                        (mode == 1 && selectedExisting != null && varietyName.isNotBlank())
                    )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(s.cancelButton)
                    }
                    Button(
                        onClick = {
                            if (mode == 0) {
                                val cat = selectedCategory ?: categories.firstOrNull()
                                val initialVarieties = if (varietyName.isNotBlank()) {
                                    listOf(
                                        ProductVariant(
                                            id = "var_1",
                                            name = varietyName.trim(),
                                            retailRatePaise = retailPaise,
                                            wholesaleRatePaise = wholesalePaise,
                                            barcode = barcode.trim(),
                                            active = true
                                        )
                                    )
                                } else emptyList()
                                val newProd = Product(
                                    name = productName.trim(),
                                    categoryId = cat?.id ?: "cat_0_steel",
                                    categoryName = cat?.name ?: "STEEL",
                                    unit = selectedUnit,
                                    retailRatePaise = retailPaise,
                                    wholesaleRatePaise = wholesalePaise,
                                    hsnCode = hsnCode.trim(),
                                    gstRate = gstRateText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                    warrantyMonths = warrantyMonthsText.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                    barcode = if (initialVarieties.isEmpty()) barcode.trim() else "",
                                    varieties = initialVarieties,
                                    trackStock = false,
                                    active = true
                                )
                                onCreateNewProduct(newProd) { }
                            } else {
                                selectedExisting?.let { target ->
                                    onAddVarietyToExisting(
                                        target,
                                        varietyName.trim(),
                                        retailPaise,
                                        wholesalePaise,
                                        barcode.trim()
                                    ) { _, _ -> }
                                }
                            }
                        },
                        enabled = canSave,
                        modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).testTag("quick_add_save_button")
                    ) {
                        Text("Save & Weigh")
                    }
                }
            }
        }
    }
}
