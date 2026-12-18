package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.domain.BillCalculationSummary
import com.example.domain.BillingCalculator
import com.example.domain.UpiQrGenerator
import com.example.model.*
import com.example.ui.BillingCartState
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.theme.EmeraldPaid
import com.example.ui.theme.EmeraldPaidContainer
import com.example.ui.theme.ShopMaroon
import com.example.ui.theme.SoftGoldContainer

@Composable
fun BillingCheckoutDialog(
    cart: BillingCartState,
    calculation: BillCalculationSummary,
    customers: List<Customer>,
    settings: ShopSettings,
    shopQrUri: String,
    resolvedUpiInfo: Pair<String, String>,
    onEditCartItem: (CartItem) -> Unit,
    onRemoveCartItem: (String) -> Unit,
    onSelectCustomer: (Customer?) -> Unit,
    onSetWalkIn: (String, String) -> Unit,
    onSetTaxConfig: (Boolean, Boolean, Boolean) -> Unit,
    onSetBillDiscount: (Double) -> Unit,
    onSetPaymentInputs: (PaymentMethod, Double?, Double?, Boolean?) -> Unit,
    onSaveCustomerQuick: (Customer) -> Unit,
    onExtractAndSaveUpi: (String, String) -> Unit,
    onSaveDraft: () -> Unit,
    onFinalize: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var customerSearch by remember { mutableStateOf("") }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var showQuickAddCustomer by remember { mutableStateOf(false) }
    var showStandeeScanner by remember { mutableStateOf(false) }
    var qrExtractMessage by remember { mutableStateOf<String?>(null) }

    var discountText by remember(cart.billDiscount) {
        mutableStateOf(if (cart.billDiscount > 0.0) cart.billDiscount.toString() else "")
    }
    var cashText by remember(cart.cashInput) {
        mutableStateOf(if (cart.cashInput > 0.0) cart.cashInput.toString() else "")
    }
    var upiText by remember(cart.upiInput) {
        mutableStateOf(if (cart.upiInput > 0.0) cart.upiInput.toString() else "")
    }
    // Always default to 1 (Fixed-Amount Dynamic UPI QR) so amount is pre-written on scan
    var qrMode by remember { mutableStateOf(1) }

    val qrPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val parsed = UpiQrGenerator.decodeUpiFromImageUri(context, uri)
            if (parsed != null) {
                onExtractAndSaveUpi(parsed.upiId, parsed.payeeName)
                qrExtractMessage = "UPI ID detected: ${parsed.upiId}"
                qrMode = 1
            } else {
                qrExtractMessage = "No UPI ID found in image. Try camera scan or enter UPI ID in Settings."
            }
        }
    }

    val paySummary = remember(calculation.grandTotal, cart.paymentMethod, cart.cashInput, cart.upiInput, cart.upiConfirmed) {
        BillingCalculator.calculatePayments(
            grandTotal = calculation.grandTotal,
            selectedMethod = cart.paymentMethod,
            cashInput = cart.cashInput,
            upiInput = cart.upiInput,
            upiConfirmed = cart.upiConfirmed
        )
    }

    val upiAmountForQr = when (cart.paymentMethod) {
        PaymentMethod.UPI -> calculation.grandTotal
        PaymentMethod.SPLIT -> cart.upiInput
        else -> 0.0
    }

    val activeUpiId = resolvedUpiInfo.first
    val activeUpiName = resolvedUpiInfo.second.ifBlank { settings.shopNameEn }

    val dynamicQrBitmap = remember(activeUpiId, activeUpiName, upiAmountForQr) {
        val uri = UpiQrGenerator.buildUpiUri(
            upiId = activeUpiId,
            payeeName = activeUpiName,
            amount = upiAmountForQr,
            transactionNote = settings.shopNameEn
        )
        UpiQrGenerator.generateQrBitmap(uri, 460)
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 700.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Checkout & Payment", style = MaterialTheme.typography.titleLarge, color = ShopMaroon)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close checkout")
                    }
                }

                // Cart Items Review
                Text("Cart Items (${cart.items.size})", style = MaterialTheme.typography.titleSmall)
                cart.items.forEach { item ->
                    val weightDetail = BillingCalculator.formatWeightBreakdown(
                        item.weightEntriesKg,
                        item.tareWeightKg,
                        settings.weightPrecision
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.displayName(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${BillingCalculator.formatQuantity(item.quantity, item.product.unit, settings.weightPrecision)} × ${BillingCalculator.formatInr(item.unitRate)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (weightDetail.isNotBlank()) {
                                    Text(
                                        weightDetail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                BillingCalculator.formatInr((item.quantity * item.unitRate - item.itemDiscount).coerceAtLeast(0.0)),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { onEditCartItem(item) }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit item", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onRemoveCartItem(item.lineKey) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove item", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Customer Selection (Mobile Optional)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Customer", style = MaterialTheme.typography.labelMedium)
                        Text(
                            cart.selectedCustomer?.let { "${it.name} (${it.priceTier})" }
                                ?: "${cart.walkInName} (${cart.activeTier.label})",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    TextButton(onClick = { showCustomerPicker = !showCustomerPicker }) {
                        Text(if (showCustomerPicker) "Hide" else "Select")
                    }
                    TextButton(onClick = { showQuickAddCustomer = true }) {
                        Text("+ New")
                    }
                }

                if (showCustomerPicker) {
                    OutlinedTextField(
                        value = customerSearch,
                        onValueChange = { customerSearch = it },
                        label = { Text("Search customer name / mobile") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { onSelectCustomer(null); showCustomerPicker = false },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Walk-in Customer (No mobile needed)")
                    }
                    customers.filter {
                        customerSearch.isBlank() ||
                            it.name.contains(customerSearch, true) ||
                            it.mobile.contains(customerSearch, true)
                    }.take(5).forEach { cust ->
                        Card(
                            onClick = { onSelectCustomer(cust); showCustomerPicker = false },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(cust.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text("${cust.mobile.ifBlank { "No mobile" }} • ${cust.priceTier}", style = MaterialTheme.typography.bodySmall)
                                }
                                if (cust.outstandingUdari > 0.0) {
                                    Text(
                                        "Due: ${BillingCalculator.formatInr(cust.outstandingUdari)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                } else if (cart.selectedCustomer == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cart.walkInName,
                            onValueChange = { onSetWalkIn(it, cart.walkInMobile) },
                            label = { Text("Customer Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = cart.walkInMobile,
                            onValueChange = { onSetWalkIn(cart.walkInName, it) },
                            label = { Text("Mobile (opt.)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Discount & Tax Toggles
                OutlinedTextField(
                    value = discountText,
                    onValueChange = {
                        discountText = it
                        onSetBillDiscount(it.toDoubleOrNull() ?: 0.0)
                    },
                    label = { Text("Bill Discount ₹") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = cart.gstInvoice,
                        onClick = { onSetTaxConfig(!cart.gstInvoice, cart.interstate, cart.taxInclusive) },
                        label = { Text(if (cart.gstInvoice) "GST Invoice" else "Non-GST") }
                    )
                    if (cart.gstInvoice) {
                        FilterChip(
                            selected = cart.interstate,
                            onClick = { onSetTaxConfig(cart.gstInvoice, !cart.interstate, cart.taxInclusive) },
                            label = { Text(if (cart.interstate) "IGST" else "CGST+SGST") }
                        )
                        FilterChip(
                            selected = cart.taxInclusive,
                            onClick = { onSetTaxConfig(cart.gstInvoice, cart.interstate, !cart.taxInclusive) },
                            label = { Text(if (cart.taxInclusive) "Inclusive" else "Exclusive") }
                        )
                    }
                }

                // Grand Total Box
                Surface(color = SoftGoldContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Subtotal", style = MaterialTheme.typography.bodySmall)
                            Text(BillingCalculator.formatInr(calculation.subtotal), style = MaterialTheme.typography.bodySmall)
                        }
                        if (calculation.gstInvoiceOrTax() > 0.0) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total GST", style = MaterialTheme.typography.bodySmall)
                                Text(BillingCalculator.formatInr(calculation.gstInvoiceOrTax()), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Grand Total", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                BillingCalculator.formatInr(calculation.grandTotal),
                                style = MaterialTheme.typography.titleLarge,
                                color = ShopMaroon,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Payment Method Selection
                Text("Payment Method", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        PaymentMethod.CASH to "Cash",
                        PaymentMethod.UPI to "UPI",
                        PaymentMethod.CREDIT_UDARI to "Udari",
                        PaymentMethod.SPLIT to "Split"
                    ).forEach { (method, label) ->
                        FilterChip(
                            selected = cart.paymentMethod == method,
                            onClick = { onSetPaymentInputs(method, null, null, null) },
                            label = { Text(label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (cart.paymentMethod == PaymentMethod.SPLIT) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cashText,
                            onValueChange = {
                                cashText = it
                                onSetPaymentInputs(PaymentMethod.SPLIT, it.toDoubleOrNull() ?: 0.0, null, null)
                            },
                            label = { Text("Cash ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("split_cash_input")
                        )
                        OutlinedTextField(
                            value = upiText,
                            onValueChange = {
                                upiText = it
                                onSetPaymentInputs(PaymentMethod.SPLIT, null, it.toDoubleOrNull() ?: 0.0, null)
                            },
                            label = { Text("UPI ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("split_upi_input")
                        )
                    }
                }

                // Fixed-Amount UPI QR Display & Manual Confirmation (for UPI or Split with UPI > 0)
                if (cart.paymentMethod == PaymentMethod.UPI ||
                    (cart.paymentMethod == PaymentMethod.SPLIT && cart.upiInput > 0.0)
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = qrMode == 1,
                                    onClick = { qrMode = 1 },
                                    label = { Text("Fixed-Amount QR") }
                                )
                                FilterChip(
                                    selected = qrMode == 0,
                                    onClick = { qrMode = 0 },
                                    label = { Text("Standee Photo") }
                                )
                            }

                            if (qrMode == 1) {
                                if (dynamicQrBitmap != null) {
                                    Surface(
                                        color = Color.White,
                                        shape = RoundedCornerShape(14.dp),
                                        shadowElevation = 2.dp
                                    ) {
                                        Image(
                                            bitmap = dynamicQrBitmap.asImageBitmap(),
                                            contentDescription = "Fixed-Amount UPI QR",
                                            modifier = Modifier.padding(10.dp).size(180.dp)
                                        )
                                    }
                                    Surface(
                                        color = EmeraldPaidContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                "Amount Pre-filled: ${BillingCalculator.formatInr(upiAmountForQr)}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = EmeraldPaid,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.testTag("fixed_upi_amount_badge")
                                            )
                                            Text(
                                                "Payee: $activeUpiId • Auto-fills in GPay/PhonePe/Paytm",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        color = SoftGoldContainer,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                "Scan your shop standee QR once so buyer UPI apps auto-fill ${BillingCalculator.formatInr(upiAmountForQr)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                OutlinedButton(
                                                    onClick = { showStandeeScanner = true },
                                                    modifier = Modifier.weight(1f).height(48.dp)
                                                ) {
                                                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Scan QR")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        qrPhotoPicker.launch(
                                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    },
                                                    modifier = Modifier.weight(1f).height(48.dp)
                                                ) {
                                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("From Photo")
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                if (shopQrUri.isNotBlank()) {
                                    AsyncImage(
                                        model = Uri.parse(shopQrUri),
                                        contentDescription = "Shop UPI QR",
                                        modifier = Modifier.size(170.dp).clip(RoundedCornerShape(10.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                    Text(
                                        "Static standee photo (buyer types amount manually)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text(
                                        "No Shop QR uploaded yet. Upload in Settings -> Payment QR.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            if (!qrExtractMessage.isNullOrBlank()) {
                                Text(
                                    qrExtractMessage!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ShopMaroon
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = cart.upiConfirmed,
                                    onCheckedChange = { checked ->
                                        onSetPaymentInputs(cart.paymentMethod, null, null, checked)
                                    },
                                    modifier = Modifier.testTag("upi_confirm_checkbox")
                                )
                                Text(
                                    "I confirm UPI payment has arrived in bank/app",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Paid vs Udari Balance Summary
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Paid Now: ${BillingCalculator.formatInr(paySummary.paidAmount)}", color = EmeraldPaid, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Udari Balance: ${BillingCalculator.formatInr(paySummary.balanceAmount)}",
                        color = if (paySummary.balanceAmount > 0.0) MaterialTheme.colorScheme.error else EmeraldPaid,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onSaveDraft,
                        modifier = Modifier.weight(1f).height(50.dp).testTag("save_draft_button")
                    ) {
                        Text("Save Draft")
                    }
                    Button(
                        onClick = onFinalize,
                        modifier = Modifier.weight(1.4f).height(50.dp).testTag("finalize_bill_button")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Finalize Bill")
                    }
                }
            }
        }
    }

    if (showStandeeScanner) {
        BarcodeScannerDialog(
            title = "Scan Shop Counter UPI QR",
            onBarcodeScanned = { raw ->
                showStandeeScanner = false
                val parsed = UpiQrGenerator.extractUpiFromUriText(raw)
                if (parsed != null) {
                    onExtractAndSaveUpi(parsed.upiId, parsed.payeeName)
                    qrExtractMessage = "UPI ID detected: ${parsed.upiId}"
                    qrMode = 1
                } else {
                    qrExtractMessage = "Could not extract a UPI ID (pa=...) from scanned QR."
                }
            },
            onDismiss = { showStandeeScanner = false }
        )
    }

    if (showQuickAddCustomer) {
        QuickCustomerDialog(
            onSave = { cust ->
                onSaveCustomerQuick(cust)
                showQuickAddCustomer = false
            },
            onDismiss = { showQuickAddCustomer = false }
        )
    }
}

private fun BillCalculationSummary.gstInvoiceOrTax(): Double = cgstTotal + sgstTotal + igstTotal

@Composable
private fun QuickCustomerDialog(
    onSave: (Customer) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Customer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Customer Name *") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Mobile (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address (optional)") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(Customer(name = name.trim(), mobile = mobile.trim(), address = address.trim()))
                    }
                },
                enabled = name.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
