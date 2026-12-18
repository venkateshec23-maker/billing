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
import com.example.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BillingCheckoutDialog(
    cart: BillingCartState,
    calculation: BillCalculationSummary,
    customers: List<Customer>,
    settings: ShopSettings,
    isOwner: Boolean,
    shopQrUri: String,
    resolvedUpiInfo: Pair<String, String>,
    onEditCartItem: (CartItem) -> Unit,
    onRemoveCartItem: (String) -> Unit,
    onSelectCustomer: (Customer?) -> Unit,
    onCustomerNameChange: (String) -> Unit,
    onCustomerMobileChange: (String) -> Unit,
    onCustomerGstinChange: (String) -> Unit,
    onSetTaxConfig: (Boolean, Boolean, Boolean) -> Unit,
    onSetBillDiscountPaise: (Long) -> Unit,
    onSetPaymentInputs: (PaymentMethod, Long, Long, Boolean) -> Unit,
    onSaveCustomerQuick: (Customer) -> Unit,
    onExtractAndSaveUpi: (String, String) -> Unit,
    onSaveDraft: () -> Unit,
    onSaveNormalBill: () -> Unit,
    onSaveGstBill: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val s = LocalAppStrings.current
    var customerSearch by remember { mutableStateOf("") }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var showQuickAddCustomer by remember { mutableStateOf(false) }
    var showStandeeScanner by remember { mutableStateOf(false) }
    var qrExtractMessage by remember { mutableStateOf<String?>(null) }

    var discountText by remember(cart.billDiscountPaise) {
        mutableStateOf(BillingCalculator.paiseToInputString(cart.billDiscountPaise))
    }
    var cashText by remember(cart.cashInputPaise) {
        mutableStateOf(BillingCalculator.paiseToInputString(cart.cashInputPaise))
    }
    var upiText by remember(cart.upiInputPaise) {
        mutableStateOf(BillingCalculator.paiseToInputString(cart.upiInputPaise))
    }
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
                qrExtractMessage = "No UPI ID found in image. Enter UPI ID in Settings."
            }
        }
    }

    val gstPreview = remember(cart, settings) {
        val rounding = safeEnum(settings.roundingMode, RoundingMode.NEAREST_RUPEE)
        BillingCalculator.calculateLineAndBill(
            cartItems = cart.items,
            billDiscountPaise = cart.billDiscountPaise,
            gstEnabled = true,
            interstate = cart.interstate,
            taxInclusive = cart.taxInclusive,
            roundingMode = rounding
        )
    }
    val normalPreview = remember(cart, settings) {
        val rounding = safeEnum(settings.roundingMode, RoundingMode.NEAREST_RUPEE)
        BillingCalculator.calculateLineAndBill(
            cartItems = cart.items,
            billDiscountPaise = cart.billDiscountPaise,
            gstEnabled = false,
            interstate = false,
            taxInclusive = false,
            roundingMode = rounding
        )
    }

    val activeCalc = if (cart.gstEnabled) gstPreview else normalPreview
    val paySummary = remember(activeCalc.grandTotalPaise, cart.paymentMethod, cart.cashInputPaise, cart.upiInputPaise, cart.upiConfirmed) {
        BillingCalculator.calculatePayments(
            grandTotalPaise = activeCalc.grandTotalPaise,
            selectedMethod = cart.paymentMethod,
            cashInputPaise = cart.cashInputPaise,
            upiInputPaise = cart.upiInputPaise,
            upiConfirmed = cart.upiConfirmed
        )
    }

    val totalDiscountPaise = activeCalc.itemDiscountsTotalPaise + activeCalc.billDiscountPaise
    val staffMaxDiscPaise = BillingCalculator.maxDiscountAllowedPaise(
        activeCalc.subtotalPaise,
        settings.maxStaffDiscountPercent
    )
    val exceedsStaffCap = !isOwner && totalDiscountPaise > staffMaxDiscPaise

    val upiAmountPaiseForQr = when (cart.paymentMethod) {
        PaymentMethod.UPI -> activeCalc.grandTotalPaise
        PaymentMethod.SPLIT -> cart.upiInputPaise
        else -> 0L
    }

    val activeUpiId = resolvedUpiInfo.first
    val activeUpiName = resolvedUpiInfo.second.ifBlank { settings.shopNameEn }

    val dynamicQrBitmap = remember(activeUpiId, activeUpiName, upiAmountPaiseForQr) {
        val uri = UpiQrGenerator.buildUpiUri(
            upiId = activeUpiId,
            payeeName = activeUpiName,
            amountPaise = upiAmountPaiseForQr,
            transactionNote = settings.shopNameEn
        )
        UpiQrGenerator.generateQrBitmap(uri, 460)
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 720.dp)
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
                        Icon(Icons.Default.Close, contentDescription = s.closeButton)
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
                    val lineGross = BillingCalculator.lineGrossPaise(item.quantity, item.unitRatePaise)
                    val lineNet = (lineGross - item.itemDiscountPaise).coerceAtLeast(0L)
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
                                    "${BillingCalculator.formatQuantity(item.quantity, item.product.unit, settings.weightPrecision)} × ${BillingCalculator.formatInr(item.unitRatePaise)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (weightDetail.isNotBlank()) {
                                    Text(weightDetail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (item.serialNumber.isNotBlank()) {
                                    Text("S/N: ${item.serialNumber}", style = MaterialTheme.typography.labelSmall, color = ShopMaroon)
                                }
                            }
                            Text(
                                BillingCalculator.formatInr(lineNet),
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

                // Customer Mobile Auto-Lookup & Name
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Customer", style = MaterialTheme.typography.titleSmall)
                    Row {
                        TextButton(onClick = { showCustomerPicker = !showCustomerPicker }) {
                            Text(if (showCustomerPicker) "Hide List" else "Saved List")
                        }
                        TextButton(onClick = { showQuickAddCustomer = true }) {
                            Text("+ New")
                        }
                    }
                }

                if (showCustomerPicker) {
                    OutlinedTextField(
                        value = customerSearch,
                        onValueChange = { customerSearch = it },
                        label = { Text("Search name / mobile") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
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
                                if (cust.outstandingUdariPaise > 0L) {
                                    Text(
                                        "Due: ${BillingCalculator.formatInr(cust.outstandingUdariPaise)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cart.customerMobile,
                        onValueChange = onCustomerMobileChange,
                        label = { Text(s.customerMobileLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        supportingText = if (cart.autoFilledCustomer) {
                            { Text(s.customerAutoFilled, color = EmeraldPaid) }
                        } else null,
                        modifier = Modifier.weight(1f).testTag("checkout_customer_mobile")
                    )
                    OutlinedTextField(
                        value = cart.customerName,
                        onValueChange = onCustomerNameChange,
                        label = { Text(s.customerNameLabel) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("checkout_customer_name")
                    )
                }

                // Bill Discount + Staff Cap Check
                OutlinedTextField(
                    value = discountText,
                    onValueChange = {
                        discountText = it
                        onSetBillDiscountPaise(BillingCalculator.rupeesTextToPaise(it))
                    },
                    label = { Text("${s.billDiscountLabel} (₹)") },
                    isError = exceedsStaffCap,
                    supportingText = if (exceedsStaffCap) {
                        {
                            Text(
                                String.format(s.staffDiscountCapWarning, settings.maxStaffDiscountPercent) +
                                    " (max ${BillingCalculator.formatInr(staffMaxDiscPaise)})",
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("checkout_discount_input")
                )

                // GST options (also selectable before hitting Save GST Bill)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = cart.interstate,
                        onClick = { onSetTaxConfig(cart.gstEnabled, !cart.interstate, cart.taxInclusive) },
                        label = { Text(s.interstateIgstLabel) }
                    )
                    FilterChip(
                        selected = cart.taxInclusive,
                        onClick = { onSetTaxConfig(cart.gstEnabled, cart.interstate, !cart.taxInclusive) },
                        label = { Text(if (cart.taxInclusive) s.gstInclusiveLabel else s.gstExclusiveLabel) }
                    )
                }
                OutlinedTextField(
                    value = cart.customerGstin,
                    onValueChange = onCustomerGstinChange,
                    label = { Text("${s.gstinLabel} (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Side-by-Side Normal vs GST Totals Summary
                Surface(color = SoftGoldContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Subtotal", style = MaterialTheme.typography.bodySmall)
                            Text(BillingCalculator.formatInr(normalPreview.subtotalPaise), style = MaterialTheme.typography.bodySmall)
                        }
                        if (totalDiscountPaise > 0L) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Total Discount", style = MaterialTheme.typography.bodySmall)
                                Text("-${BillingCalculator.formatInr(totalDiscountPaise)}", style = MaterialTheme.typography.bodySmall, color = EmeraldPaid)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Normal Bill Total", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(BillingCalculator.formatInr(normalPreview.grandTotalPaise), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EspressoInk)
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("GST Bill Total (+${BillingCalculator.formatInr(gstPreview.totalTaxPaise)} tax)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ShopMaroon)
                            Text(BillingCalculator.formatInr(gstPreview.grandTotalPaise), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ShopMaroon)
                        }
                    }
                }

                // Payment Method Selection
                Text(s.paymentModeLabel, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        PaymentMethod.CASH to s.cashLabel,
                        PaymentMethod.UPI to s.upiLabel,
                        PaymentMethod.CREDIT_UDARI to s.udariLabel,
                        PaymentMethod.SPLIT to s.splitLabel
                    ).forEach { (method, label) ->
                        FilterChip(
                            selected = cart.paymentMethod == method,
                            onClick = { onSetPaymentInputs(method, cart.cashInputPaise, cart.upiInputPaise, cart.upiConfirmed) },
                            label = { Text(label, maxLines = 1) },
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
                                onSetPaymentInputs(
                                    PaymentMethod.SPLIT,
                                    BillingCalculator.rupeesTextToPaise(it),
                                    cart.upiInputPaise,
                                    cart.upiConfirmed
                                )
                            },
                            label = { Text("${s.cashLabel} ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("split_cash_input")
                        )
                        OutlinedTextField(
                            value = upiText,
                            onValueChange = {
                                upiText = it
                                onSetPaymentInputs(
                                    PaymentMethod.SPLIT,
                                    cart.cashInputPaise,
                                    BillingCalculator.rupeesTextToPaise(it),
                                    cart.upiConfirmed
                                )
                            },
                            label = { Text("${s.upiLabel} ₹") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("split_upi_input")
                        )
                    }
                }

                if (cart.paymentMethod == PaymentMethod.UPI ||
                    (cart.paymentMethod == PaymentMethod.SPLIT && cart.upiInputPaise > 0L)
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
                                FilterChip(selected = qrMode == 1, onClick = { qrMode = 1 }, label = { Text("Fixed-Amount QR") })
                                FilterChip(selected = qrMode == 0, onClick = { qrMode = 0 }, label = { Text("Shop QR Photo") })
                            }

                            if (qrMode == 1) {
                                if (dynamicQrBitmap != null) {
                                    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), shadowElevation = 2.dp) {
                                        Image(
                                            bitmap = dynamicQrBitmap.asImageBitmap(),
                                            contentDescription = "Fixed-Amount UPI QR",
                                            modifier = Modifier.padding(10.dp).size(170.dp)
                                        )
                                    }
                                    Surface(color = EmeraldPaidContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                "Pre-filled: ${BillingCalculator.formatInr(upiAmountPaiseForQr)}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = EmeraldPaid,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.testTag("fixed_upi_amount_badge")
                                            )
                                            Text("Payee: $activeUpiId", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                } else {
                                    Text(
                                        "Set your Shop UPI ID in Settings or scan standee QR to show fixed-amount QR.",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (isOwner) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            OutlinedButton(
                                                onClick = { showStandeeScanner = true },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Text("Scan QR")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    qrPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                                },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Text("Photo")
                                            }
                                        }
                                    }
                                }
                            } else if (shopQrUri.isNotBlank()) {
                                AsyncImage(
                                    model = Uri.parse(shopQrUri),
                                    contentDescription = "Shop UPI QR",
                                    modifier = Modifier.size(160.dp).clip(RoundedCornerShape(10.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Text("No Shop QR uploaded yet. Upload in Settings.", style = MaterialTheme.typography.bodySmall)
                            }

                            if (!qrExtractMessage.isNullOrBlank()) {
                                Text(qrExtractMessage!!, style = MaterialTheme.typography.labelSmall, color = ShopMaroon)
                            }

                            Text(
                                s.upiQrNotProofNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonUdari,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(
                                    checked = cart.upiConfirmed,
                                    onCheckedChange = { checked ->
                                        onSetPaymentInputs(cart.paymentMethod, cart.cashInputPaise, cart.upiInputPaise, checked)
                                    },
                                    modifier = Modifier.testTag("upi_confirm_checkbox")
                                )
                                Text(s.upiConfirmReceivedLabel, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Paid vs Udari Balance Preview
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Paid Now: ${BillingCalculator.formatInr(paySummary.paidAmountPaise)}", color = EmeraldPaid, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Udari: ${BillingCalculator.formatInr(paySummary.balanceAmountPaise)}",
                        color = if (paySummary.balanceAmountPaise > 0L) MaterialTheme.colorScheme.error else EmeraldPaid,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // TWO REQUIRED SAVE BUTTONS ON EVERY BILL: Save Normal Bill + Save GST Bill
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onSaveNormalBill,
                        enabled = !exceedsStaffCap,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SaffronPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("save_normal_bill_button")
                    ) {
                        Text(s.saveNormalBill, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onSaveGstBill,
                        enabled = !exceedsStaffCap,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ShopMaroon,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("save_gst_bill_button")
                    ) {
                        Text(s.saveGstBill, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onSaveDraft,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_draft_button")
                ) {
                    Text(s.saveDraftBill)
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
                    qrExtractMessage = "Could not extract UPI ID from scanned QR."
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
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") }, singleLine = true)
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Mobile") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true
                )
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address (optional)") })
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(Customer(name = name.trim(), mobile = mobile.trim(), address = address.trim())) },
                enabled = name.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
