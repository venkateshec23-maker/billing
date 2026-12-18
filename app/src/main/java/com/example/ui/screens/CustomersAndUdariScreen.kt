package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.domain.BillingCalculator
import com.example.domain.InvoicePdfGenerator
import com.example.domain.UpiQrGenerator
import com.example.domain.WhatsAppShareHelper
import com.example.model.*
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CustomersAndUdariScreen(
    initialTab: Int,
    isOwner: Boolean,
    customers: List<Customer>,
    invoices: List<Invoice>,
    udariLedger: List<UdariEntry>,
    settings: ShopSettings,
    shopQrUri: String,
    resolvedUpiInfo: Pair<String, String> = settings.ownerUpiId to settings.ownerUpiName,
    onSaveCustomer: (Customer, Boolean) -> Unit,
    onRecordRepayment: (Customer, Invoice?, Long, String, Boolean, String) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab.coerceIn(0, 1)) } // 0 = All, 1 = Udari Due
    var searchQuery by remember { mutableStateOf("") }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var isNewCustomer by remember { mutableStateOf(false) }
    var detailCustomer by remember { mutableStateOf<Customer?>(null) }

    val totalOutstandingPaise = remember(customers) {
        customers.sumOf { it.outstandingUdariPaise.coerceAtLeast(0L) }
    }

    val visibleCustomers = remember(customers, selectedTab, searchQuery) {
        customers.filter { c ->
            (selectedTab == 0 || c.outstandingUdariPaise > 0L) &&
                (searchQuery.isBlank() ||
                    c.name.contains(searchQuery, ignoreCase = true) ||
                    c.mobile.contains(searchQuery, ignoreCase = true) ||
                    c.address.contains(searchQuery, ignoreCase = true))
        }.sortedByDescending { if (selectedTab == 1) it.outstandingUdariPaise else it.totalPurchasesPaise }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Customers & Udari Khata", style = MaterialTheme.typography.titleLarge, color = ShopMaroon)

                    Card(
                        colors = CardDefaults.cardColors(containerColor = CrimsonUdariContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Total Outstanding Udari", style = MaterialTheme.typography.labelMedium, color = CrimsonUdari)
                                Text(
                                    BillingCalculator.formatInr(totalOutstandingPaise),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = CrimsonUdari,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    "${customers.count { it.outstandingUdariPaise > 0L }} due",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CrimsonUdari,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) { Text("All Customers (${customers.size})") }
                        SegmentedButton(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) { Text("Udari Due (${customers.count { it.outstandingUdariPaise > 0L }})") }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search name, mobile, or address") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("customers_search_input")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (visibleCustomers.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.PeopleOutline, contentDescription = null, modifier = Modifier.size(40.dp), tint = MutedBronze)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    if (selectedTab == 1) "No pending Udari balances" else "No customers added yet",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "Tap + Add Customer or select Walk-in during billing.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(visibleCustomers, key = { it.id }) { cust ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { detailCustomer = cust },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(cust.name, style = MaterialTheme.typography.titleSmall)
                                        Surface(color = SoftGoldContainer, shape = RoundedCornerShape(6.dp)) {
                                            Text(
                                                cust.priceTier,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = OnSoftGoldContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        "${cust.mobile.ifBlank { "No mobile" }}${if (cust.address.isNotBlank()) " • ${cust.address}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Total: ${BillingCalculator.formatInr(cust.totalPurchasesPaise)} • Paid: ${BillingCalculator.formatInr(cust.totalPaidPaise)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    if (cust.outstandingUdariPaise > 0L) {
                                        Text(
                                            BillingCalculator.formatInr(cust.outstandingUdariPaise),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = CrimsonUdari,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text("Udari Due", style = MaterialTheme.typography.labelSmall, color = CrimsonUdari)
                                    } else {
                                        Text("Clear", style = MaterialTheme.typography.labelMedium, color = EmeraldPaid)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                isNewCustomer = true
                editingCustomer = Customer()
            },
            icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
            text = { Text("Add Customer") },
            containerColor = ShopMaroon,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_customer_fab")
        )
    }

    editingCustomer?.let { cust ->
        CustomerEditorDialog(
            initial = cust,
            isNew = isNewCustomer,
            isOwner = isOwner,
            onSave = { updated ->
                onSaveCustomer(updated, isNewCustomer)
                editingCustomer = null
            },
            onDismiss = { editingCustomer = null }
        )
    }

    detailCustomer?.let { latestSnap ->
        val freshCust = customers.firstOrNull { it.id == latestSnap.id } ?: latestSnap
        val custEntries = remember(udariLedger, freshCust.id) {
            udariLedger.filter { it.customerId == freshCust.id }
        }
        val unpaidInvoices = remember(invoices, freshCust.id) {
            invoices.filter {
                it.customerId == freshCust.id &&
                    !it.draft &&
                    it.paymentStatus != PaymentStatus.CANCELLED.name &&
                    it.balanceAmountPaise > 0L
            }
        }
        CustomerUdariDetailDialog(
            customer = freshCust,
            unpaidInvoices = unpaidInvoices,
            entries = custEntries,
            settings = settings,
            shopQrUri = shopQrUri,
            resolvedUpiInfo = resolvedUpiInfo,
            onEditCustomer = {
                isNewCustomer = false
                editingCustomer = freshCust
            },
            onRecordRepayment = { inv, amt, method, upiConfirmed, note ->
                onRecordRepayment(freshCust, inv, amt, method, upiConfirmed, note)
            },
            onDismiss = { detailCustomer = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerEditorDialog(
    initial: Customer,
    isNew: Boolean,
    isOwner: Boolean,
    onSave: (Customer) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var mobile by remember { mutableStateOf(initial.mobile) }
    var address by remember { mutableStateOf(initial.address) }
    var tier by remember { mutableStateOf(safeEnum(initial.priceTier, PriceTier.RETAIL)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add Customer" else "Edit Customer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Customer Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("customer_name_input")
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { mobile = it },
                    label = { Text("Mobile (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                if (isOwner) {
                    Text("Price Tier", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PriceTier.entries.forEach { t ->
                            FilterChip(
                                selected = tier == t,
                                onClick = { tier = t },
                                label = { Text(t.label) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            initial.copy(
                                name = name.trim(),
                                mobile = mobile.trim(),
                                address = address.trim(),
                                priceTier = if (isOwner) tier.name else initial.priceTier.ifBlank { PriceTier.RETAIL.name }
                            )
                        )
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_customer_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CustomerUdariDetailDialog(
    customer: Customer,
    unpaidInvoices: List<Invoice>,
    entries: List<UdariEntry>,
    settings: ShopSettings,
    shopQrUri: String,
    resolvedUpiInfo: Pair<String, String> = settings.ownerUpiId to settings.ownerUpiName,
    onEditCustomer: () -> Unit,
    onRecordRepayment: (Invoice?, Long, String, Boolean, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showRepaymentDialog by remember { mutableStateOf(false) }
    var targetInvoiceForRepay by remember { mutableStateOf<Invoice?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth().heightIn(max = 660.dp)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(customer.name, style = MaterialTheme.typography.titleLarge, color = ShopMaroon)
                        Text(
                            "${customer.mobile.ifBlank { "No mobile" }} • ${customer.priceTier}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row {
                        IconButton(onClick = onEditCustomer) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit customer")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                }

                Surface(color = CrimsonUdariContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Outstanding Udari", style = MaterialTheme.typography.labelMedium, color = CrimsonUdari)
                            Text(
                                BillingCalculator.formatInr(customer.outstandingUdariPaise),
                                style = MaterialTheme.typography.titleLarge,
                                color = CrimsonUdari,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Purchases: ${BillingCalculator.formatInr(customer.totalPurchasesPaise)}", style = MaterialTheme.typography.bodySmall)
                            Text("Paid: ${BillingCalculator.formatInr(customer.totalPaidPaise)}", style = MaterialTheme.typography.bodySmall, color = EmeraldPaid)
                        }
                    }
                }

                if (customer.outstandingUdariPaise > 0L) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                targetInvoiceForRepay = unpaidInvoices.firstOrNull()
                                showRepaymentDialog = true
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("record_repayment_button")
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Receive Payment")
                        }
                        OutlinedButton(
                            onClick = {
                                val msg = buildString {
                                    appendLine("Namaskara ${customer.name},")
                                    appendLine("Friendly reminder from ${settings.shopNameEn}.")
                                    appendLine("Your pending Udari balance is ${BillingCalculator.formatInr(customer.outstandingUdariPaise)}.")
                                    appendLine("Thank you! Contact: ${settings.contacts}")
                                }
                                WhatsAppShareHelper.openWhatsAppChatWithText(context, customer.mobile, msg)
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Chat, contentDescription = "Send WhatsApp reminder")
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val pdf = InvoicePdfGenerator.generateCustomerStatementPdf(context, customer, entries, settings)
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdf)
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/pdf")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Statement PDF")
                    }
                    OutlinedButton(
                        onClick = {
                            val pdf = InvoicePdfGenerator.generateCustomerStatementPdf(context, customer, entries, settings)
                            WhatsAppShareHelper.sharePdfFile(
                                context,
                                pdf,
                                "Udari Statement for ${customer.name} (${BillingCalculator.formatInr(customer.outstandingUdariPaise)} due) — ${settings.shopNameEn}",
                                "Share Customer Statement"
                            )
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share PDF")
                    }
                }

                if (unpaidInvoices.isNotEmpty()) {
                    Text("Unpaid / Partial Bills", style = MaterialTheme.typography.titleSmall)
                    unpaidInvoices.forEach { inv ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(inv.invoiceNumber, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "Total: ${BillingCalculator.formatInr(inv.grandTotalPaise)} • Due: ${BillingCalculator.formatInr(inv.balanceAmountPaise)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CrimsonUdari
                                    )
                                }
                                TextButton(onClick = {
                                    targetInvoiceForRepay = inv
                                    showRepaymentDialog = true
                                }) {
                                    Text("Pay")
                                }
                            }
                        }
                    }
                }

                Text("Udari Ledger History (${entries.size})", style = MaterialTheme.typography.titleSmall)
                if (entries.isEmpty()) {
                    Text(
                        "No Udari ledger entries yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                    entries.forEach { entry ->
                        val color = when (entry.entryType) {
                            UdariEntryType.REPAYMENT.name -> EmeraldPaid
                            UdariEntryType.REVERSAL.name -> MutedBronze
                            else -> CrimsonUdari
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${entry.entryType.replace("_", " ")}${if (entry.invoiceNumber.isNotBlank()) " • ${entry.invoiceNumber}" else ""}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = color
                                    )
                                    Text(entry.note, style = MaterialTheme.typography.bodySmall)
                                    Text(sdf.format(Date(entry.createdAtMillis)), style = MaterialTheme.typography.labelSmall, color = MutedBronze)
                                }
                                Text(
                                    BillingCalculator.formatInr(entry.amountPaise),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = color,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRepaymentDialog) {
        RepaymentDialog(
            customer = customer,
            invoice = targetInvoiceForRepay,
            settings = settings,
            shopQrUri = shopQrUri,
            resolvedUpiInfo = resolvedUpiInfo,
            onConfirm = { amount, method, upiConfirmed, note ->
                onRecordRepayment(targetInvoiceForRepay, amount, method, upiConfirmed, note)
                showRepaymentDialog = false
            },
            onDismiss = { showRepaymentDialog = false }
        )
    }
}

@Composable
fun RepaymentDialog(
    customer: Customer,
    invoice: Invoice?,
    settings: ShopSettings,
    shopQrUri: String,
    resolvedUpiInfo: Pair<String, String> = settings.ownerUpiId to settings.ownerUpiName,
    onConfirm: (Long, String, Boolean, String) -> Unit,
    onDismiss: () -> Unit
) {
    val maxDuePaise = invoice?.balanceAmountPaise ?: customer.outstandingUdariPaise
    var amountText by remember { mutableStateOf(BillingCalculator.paiseToInputString(maxDuePaise)) }
    var method by remember { mutableStateOf("CASH") }
    var upiConfirmed by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var qrMode by remember { mutableStateOf(1) }

    val amountPaise = BillingCalculator.rupeesTextToPaise(amountText)
    val activeUpiId = resolvedUpiInfo.first
    val activeUpiName = resolvedUpiInfo.second.ifBlank { settings.shopNameEn }
    val dynamicQr = remember(activeUpiId, activeUpiName, amountPaise) {
        val uri = UpiQrGenerator.buildUpiUri(activeUpiId, activeUpiName, amountPaise, "Udari Repayment")
        UpiQrGenerator.generateQrBitmap(uri, 380)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Receive Udari Payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Customer: ${customer.name}")
                if (invoice != null) {
                    Text("For Bill: ${invoice.invoiceNumber} (Due: ${BillingCalculator.formatInr(invoice.balanceAmountPaise)})", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount Received (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("repayment_amount_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = method == "CASH",
                        onClick = { method = "CASH" },
                        label = { Text("Cash") }
                    )
                    FilterChip(
                        selected = method == "UPI",
                        onClick = { method = "UPI" },
                        label = { Text("UPI") }
                    )
                }

                if (method == "UPI") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = qrMode == 1, onClick = { qrMode = 1 }, label = { Text("Fixed-Amount QR") })
                        FilterChip(selected = qrMode == 0, onClick = { qrMode = 0 }, label = { Text("Standee Photo") })
                    }
                    if (qrMode == 1 && dynamicQr != null) {
                        Surface(
                            color = androidx.compose.ui.graphics.Color.White,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Image(
                                bitmap = dynamicQr.asImageBitmap(),
                                contentDescription = "Fixed-Amount UPI QR",
                                modifier = Modifier.padding(8.dp).size(150.dp)
                            )
                        }
                        Text(
                            "Locked Amount: ${BillingCalculator.formatInr(amountPaise)} ($activeUpiId)",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldPaid,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    } else if (qrMode == 0 && shopQrUri.isNotBlank()) {
                        AsyncImage(
                            model = Uri.parse(shopQrUri),
                            contentDescription = "Shop QR",
                            modifier = Modifier.size(140.dp).align(Alignment.CenterHorizontally).clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Text(
                            "Set Owner UPI ID or scan standee QR in Checkout/Settings for fixed-amount QR.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = upiConfirmed, onCheckedChange = { upiConfirmed = it })
                        Text("Confirm UPI payment received", style = MaterialTheme.typography.bodySmall)
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(amountPaise, method, upiConfirmed, note) },
                enabled = amountPaise > 0L && (method != "UPI" || upiConfirmed),
                modifier = Modifier.testTag("confirm_repayment_button")
            ) { Text("Record Payment") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
