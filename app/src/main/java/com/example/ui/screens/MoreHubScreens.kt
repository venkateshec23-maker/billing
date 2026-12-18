package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.BillingCalculator
import com.example.domain.InvoicePdfGenerator
import com.example.domain.WhatsAppShareHelper
import com.example.model.*
import com.example.ui.MoreSubScreen
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun MoreHubScreen(
    activeSubScreen: MoreSubScreen,
    onSelectSubScreen: (MoreSubScreen) -> Unit,
    isOwner: Boolean,
    deviceCode: String,
    settings: ShopSettings,
    shopQrUri: String,
    resolvedUpiInfo: Pair<String, String>,
    products: List<Product>,
    customers: List<Customer>,
    invoices: List<Invoice>,
    payments: List<PaymentRecord>,
    stockAdjustments: List<StockAdjustment>,
    auditLogs: List<AuditLogEntry>,
    lastBackupMillis: Long,
    onToggleLanguage: () -> Unit,
    onLockSession: () -> Unit,
    onOpenInvoiceDetail: (Invoice) -> Unit,
    onResumeDraft: (Invoice) -> Unit,
    onRecordRepayment: (Customer, Invoice?, Long, String, Boolean, String) -> Unit,
    onCancelInvoice: (Invoice, String) -> Unit,
    onSaveSettings: (ShopSettings) -> Unit,
    onUpdateOwnerPin: (String, String, String) -> Unit,
    onUpdateStaffPin: (String) -> Unit,
    onSaveShopQrUri: (String) -> Unit,
    onSetDeviceCode: (DeviceCode) -> Unit,
    onExportBackupJson: suspend () -> Result<String>,
    onRestoreBackupJson: (String) -> Unit
) {
    if (activeSubScreen != MoreSubScreen.HUB) {
        BackHandler { onSelectSubScreen(MoreSubScreen.HUB) }
    }

    when (activeSubScreen) {
        MoreSubScreen.HUB -> MoreMenuOverview(
            isOwner = isOwner,
            deviceCode = deviceCode,
            settings = settings,
            invoicesCount = invoices.size,
            draftsCount = invoices.count { it.draft },
            lowStockCount = products.count { it.trackStock && it.active && it.currentStock <= it.lowStockThreshold },
            onToggleLanguage = onToggleLanguage,
            onLockSession = onLockSession,
            onSelectSubScreen = onSelectSubScreen
        )

        MoreSubScreen.BILL_HISTORY -> BillHistoryScreen(
            isOwner = isOwner,
            invoices = invoices,
            customers = customers,
            settings = settings,
            shopQrUri = shopQrUri,
            resolvedUpiInfo = resolvedUpiInfo,
            onBack = { onSelectSubScreen(MoreSubScreen.HUB) },
            onOpenInvoiceDetail = onOpenInvoiceDetail,
            onResumeDraft = onResumeDraft,
            onRecordRepayment = onRecordRepayment,
            onCancelInvoice = onCancelInvoice
        )

        MoreSubScreen.REPORTS -> ReportsScreen(
            isOwner = isOwner,
            invoices = invoices,
            payments = payments,
            settings = settings,
            onBack = { onSelectSubScreen(MoreSubScreen.HUB) }
        )

        MoreSubScreen.INVENTORY -> InventoryLogScreen(
            products = products,
            stockAdjustments = stockAdjustments,
            settings = settings,
            onBack = { onSelectSubScreen(MoreSubScreen.HUB) }
        )

        MoreSubScreen.SETTINGS -> ShopSettingsScreen(
            isOwner = isOwner,
            deviceCode = deviceCode,
            settings = settings,
            shopQrUri = shopQrUri,
            lastBackupMillis = lastBackupMillis,
            onBack = { onSelectSubScreen(MoreSubScreen.HUB) },
            onToggleLanguage = onToggleLanguage,
            onSaveSettings = onSaveSettings,
            onUpdateOwnerPin = onUpdateOwnerPin,
            onUpdateStaffPin = onUpdateStaffPin,
            onSaveShopQrUri = onSaveShopQrUri,
            onSetDeviceCode = onSetDeviceCode,
            onExportBackupJson = onExportBackupJson,
            onRestoreBackupJson = onRestoreBackupJson
        )

        MoreSubScreen.AUDIT_LOG -> AuditLogScreen(
            isOwner = isOwner,
            auditLogs = auditLogs,
            onBack = { onSelectSubScreen(MoreSubScreen.HUB) }
        )
    }
}

@Composable
private fun MoreMenuOverview(
    isOwner: Boolean,
    deviceCode: String,
    settings: ShopSettings,
    invoicesCount: Int,
    draftsCount: Int,
    lowStockCount: Int,
    onToggleLanguage: () -> Unit,
    onLockSession: () -> Unit,
    onSelectSubScreen: (MoreSubScreen) -> Unit
) {
    val s = LocalAppStrings.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ShopMaroon),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.shop_logo),
                        contentDescription = "Shop Logo",
                        modifier = Modifier.size(54.dp).clip(CircleShape).border(2.dp, TempleGold, CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(settings.shopNameEn, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            "${if (isOwner) s.ownerRole else s.staffRole} • Terminal $deviceCode",
                            style = MaterialTheme.typography.bodySmall,
                            color = TempleGoldBright
                        )
                    }
                    IconButton(onClick = onToggleLanguage) {
                        Icon(Icons.Default.Translate, contentDescription = s.languageToggleLabel, tint = Color.White)
                    }
                }
            }
        }

        item {
            Surface(color = EmeraldPaidContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.OfflinePin, contentDescription = null, tint = EmeraldPaid, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${s.offlineBadge} • 100% local Room SQLite database",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldPaid,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        item {
            MoreMenuItemCard(
                title = s.billHistoryTitle,
                subtitle = "$invoicesCount bills ($draftsCount drafts) • Search item, serial #, customer",
                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                tag = "menu_bill_history",
                onClick = { onSelectSubScreen(MoreSubScreen.BILL_HISTORY) }
            )
        }

        item {
            MoreMenuItemCard(
                title = s.inventoryTitle,
                subtitle = "$lowStockCount low-stock item(s) • Purchase & correction ledger",
                icon = Icons.Default.Inventory,
                tag = "menu_inventory",
                onClick = { onSelectSubScreen(MoreSubScreen.INVENTORY) }
            )
        }

        if (isOwner) {
            item {
                MoreMenuItemCard(
                    title = s.reportsTitle,
                    subtitle = "Daily / Monthly / Yearly • Category & item sales • CSV/PDF",
                    icon = Icons.Default.Assessment,
                    tag = "menu_reports",
                    onClick = { onSelectSubScreen(MoreSubScreen.REPORTS) }
                )
            }

            item {
                MoreMenuItemCard(
                    title = s.settingsTitle,
                    subtitle = "Owner/Staff PINs, auto-lock, UPI QR, language & JSON backup",
                    icon = Icons.Default.Settings,
                    tag = "menu_settings",
                    onClick = { onSelectSubScreen(MoreSubScreen.SETTINGS) }
                )
            }

            item {
                MoreMenuItemCard(
                    title = s.auditLogTitle,
                    subtitle = "Price changes, cancellations, stock & backup history",
                    icon = Icons.Default.History,
                    tag = "menu_audit_log",
                    onClick = { onSelectSubScreen(MoreSubScreen.AUDIT_LOG) }
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onLockSession,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("lock_pos_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ShopMaroon)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("${s.lockPos} POS")
            }
        }
    }
}

@Composable
private fun MoreMenuItemCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag(tag).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = ShopMaroonContainer, shape = RoundedCornerShape(12.dp)) {
                Icon(icon, contentDescription = null, tint = ShopMaroon, modifier = Modifier.padding(10.dp).size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MutedBronze)
        }
    }
}

@Composable
fun SubScreenTopBar(title: String, onBack: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = ShopMaroon)
        }
    }
}

@Composable
private fun BillHistoryScreen(
    isOwner: Boolean,
    invoices: List<Invoice>,
    customers: List<Customer>,
    settings: ShopSettings,
    shopQrUri: String,
    resolvedUpiInfo: Pair<String, String>,
    onBack: () -> Unit,
    onOpenInvoiceDetail: (Invoice) -> Unit,
    onResumeDraft: (Invoice) -> Unit,
    onRecordRepayment: (Customer, Invoice?, Long, String, Boolean, String) -> Unit,
    onCancelInvoice: (Invoice, String) -> Unit
) {
    val s = LocalAppStrings.current
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var cancelingInvoice by remember { mutableStateOf<Invoice?>(null) }
    var cancelReason by remember { mutableStateOf("") }
    var repayTarget by remember { mutableStateOf<Pair<Customer, Invoice>?>(null) }

    val filtered = remember(invoices, search, statusFilter) {
        val q = search.trim()
        invoices.filter { inv ->
            val matchStatus = when (statusFilter) {
                "ALL" -> true
                "DRAFT" -> inv.draft
                else -> !inv.draft && inv.paymentStatus == statusFilter
            }
            val matchQuery = q.isBlank() ||
                inv.invoiceNumber.contains(q, true) ||
                inv.customerName.contains(q, true) ||
                inv.customerMobile.contains(q, true) ||
                inv.items.any { line ->
                    line.productName.contains(q, true) ||
                        line.variantName.contains(q, true) ||
                        line.serialNumber.contains(q, true)
                }
            matchStatus && matchQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar(s.billHistoryTitle, onBack)

        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text(s.searchBillsHint) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("bill_history_search_input")
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val statuses = listOf("ALL", "PAID", "PARTIALLY_PAID", "CREDIT_UDARI", "DRAFT", "CANCELLED")
                items(statuses) { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = { Text(st.replace("_", " ")) }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { inv ->
                val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                val statusColor = when (inv.paymentStatus) {
                    PaymentStatus.PAID.name -> EmeraldPaid
                    PaymentStatus.PARTIALLY_PAID.name -> AmberPartial
                    PaymentStatus.CANCELLED.name -> CrimsonUdari
                    PaymentStatus.DRAFT.name -> CobaltUpi
                    else -> CrimsonUdari
                }
                val serials = inv.items.mapNotNull { it.serialNumber.takeIf(String::isNotBlank) }
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenInvoiceDetail(inv) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${inv.invoiceNumber} • ${if (inv.gstInvoice) "GST" else "Normal"}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ShopMaroon
                                )
                                Text(
                                    "${inv.customerName} • ${sdf.format(Date(inv.createdAtMillis))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (serials.isNotEmpty()) {
                                    Text(
                                        "S/N: ${serials.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ShopMaroon
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(BillingCalculator.formatInr(inv.grandTotalPaise), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(inv.paymentStatus.replace("_", " "), style = MaterialTheme.typography.labelSmall, color = statusColor)
                            }
                        }

                        if (inv.balanceAmountPaise > 0L && !inv.draft && inv.paymentStatus != PaymentStatus.CANCELLED.name) {
                            Text(
                                "Due Balance: ${BillingCalculator.formatInr(inv.balanceAmountPaise)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = CrimsonUdari
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (inv.draft) {
                                OutlinedButton(
                                    onClick = { onResumeDraft(inv) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("Resume Draft") }
                            } else {
                                OutlinedButton(
                                    onClick = { onOpenInvoiceDetail(inv) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) { Text("PDF / WhatsApp") }

                                if (inv.balanceAmountPaise > 0L && inv.paymentStatus != PaymentStatus.CANCELLED.name && inv.customerId.isNotBlank()) {
                                    val matchedCust = customers.firstOrNull { it.id == inv.customerId }
                                    if (matchedCust != null) {
                                        TextButton(
                                            onClick = { repayTarget = matchedCust to inv },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) { Text("Collect Due") }
                                    }
                                }

                                if (isOwner && inv.paymentStatus != PaymentStatus.CANCELLED.name) {
                                    TextButton(
                                        onClick = {
                                            cancelingInvoice = inv
                                            cancelReason = ""
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Cancel", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    cancelingInvoice?.let { inv ->
        AlertDialog(
            onDismissRequest = { cancelingInvoice = null },
            title = { Text("Cancel ${inv.invoiceNumber}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.reversalNote)
                    OutlinedTextField(
                        value = cancelReason,
                        onValueChange = { cancelReason = it },
                        label = { Text("Cancellation Reason *") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelInvoice(inv, cancelReason.ifBlank { "Cancelled by Owner" })
                        cancelingInvoice = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Confirm Cancel") }
            },
            dismissButton = {
                TextButton(onClick = { cancelingInvoice = null }) { Text("Keep Bill") }
            }
        )
    }

    repayTarget?.let { (cust, inv) ->
        RepaymentDialog(
            customer = cust,
            invoice = inv,
            settings = settings,
            shopQrUri = shopQrUri,
            resolvedUpiInfo = resolvedUpiInfo,
            onConfirm = { amtPaise, method, upiOk, note ->
                onRecordRepayment(cust, inv, amtPaise, method, upiOk, note)
                repayTarget = null
            },
            onDismiss = { repayTarget = null }
        )
    }
}

@Composable
private fun ReportsScreen(
    isOwner: Boolean,
    invoices: List<Invoice>,
    payments: List<PaymentRecord>,
    settings: ShopSettings,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = LocalAppStrings.current
    var range by remember { mutableStateOf(0) } // 0=Daily, 1=Monthly, 2=Yearly, 3=All
    var exportNotice by remember { mutableStateOf<String?>(null) }

    val startMillis = remember(range) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        when (range) {
            0 -> cal.timeInMillis
            1 -> cal.apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
            2 -> cal.apply { set(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
            else -> 0L
        }
    }

    val activeInvoices = remember(invoices, startMillis) {
        invoices.filter { !it.draft && it.paymentStatus != PaymentStatus.CANCELLED.name && it.createdAtMillis >= startMillis }
    }
    val rangePayments = remember(payments, startMillis) {
        payments.filter { it.createdAtMillis >= startMillis }
    }

    val totalSalesPaise = activeInvoices.sumOf { it.grandTotalPaise }
    val totalCashPaise = rangePayments.filter { it.method.equals("CASH", true) }.sumOf { it.amountPaise }.coerceAtLeast(0L)
    val totalUpiPaise = rangePayments.filter { it.method.equals("UPI", true) && it.upiConfirmed }.sumOf { it.amountPaise }.coerceAtLeast(0L)
    val totalCreditPaise = activeInvoices.sumOf { it.balanceAmountPaise }
    val totalDiscountPaise = activeInvoices.sumOf { it.itemDiscountsTotalPaise + it.billDiscountPaise }
    val totalTaxablePaise = activeInvoices.filter { it.gstInvoice }.sumOf { it.taxableValuePaise }
    val totalCgstPaise = activeInvoices.filter { it.gstInvoice }.sumOf { it.cgstTotalPaise }
    val totalSgstPaise = activeInvoices.filter { it.gstInvoice }.sumOf { it.sgstTotalPaise }
    val totalIgstPaise = activeInvoices.filter { it.gstInvoice }.sumOf { it.igstTotalPaise }

    val allLines = remember(activeInvoices) { activeInvoices.flatMap { it.items } }
    val costedLines = remember(allLines) { allLines.filter { it.purchaseCostSnapshotPaise > 0L } }
    val knownCostRevenuePaise = costedLines.sumOf { it.lineTotalPaise }
    val knownPurchaseCostPaise = costedLines.sumOf { BillingCalculator.lineGrossPaise(it.quantity, it.purchaseCostSnapshotPaise) }
    val knownProfitPaise = knownCostRevenuePaise - knownPurchaseCostPaise

    val byCategory = remember(allLines) {
        allLines.groupBy { it.categoryName.ifBlank { "OTHER" } }
            .mapValues { (_, list) -> list.sumOf { it.lineTotalPaise } }
            .entries.sortedByDescending { it.value }
    }
    val byItem = remember(allLines) {
        allLines.groupBy { it.displayName() }
            .mapValues { (_, list) -> list.sumOf { it.lineTotalPaise } }
            .entries.sortedByDescending { it.value }
            .take(15)
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val sb = StringBuilder("invoiceNumber,dateMillis,customerName,gstInvoice,taxableRs,cgstRs,sgstRs,igstRs,grandTotalRs,cashPaidRs,upiPaidRs,balanceRs\n")
                activeInvoices.forEach { inv ->
                    sb.append(
                        "${inv.invoiceNumber},${inv.createdAtMillis},\"${inv.customerName}\",${inv.gstInvoice}," +
                            "${BillingCalculator.paiseToRupeesDecimal(inv.taxableValuePaise)}," +
                            "${BillingCalculator.paiseToRupeesDecimal(inv.cgstTotalPaise)}," +
                            "${BillingCalculator.paiseToRupeesDecimal(inv.sgstTotalPaise)}," +
                            "${BillingCalculator.paiseToRupeesDecimal(inv.igstTotalPaise)}," +
                            "${BillingCalculator.paiseToRupeesDecimal(inv.grandTotalPaise)}," +
                            "${BillingCalculator.paiseToRupeesDecimal(inv.cashPaidPaise)}," +
                            "${BillingCalculator.paiseToRupeesDecimal(inv.upiPaidPaise)}," +
                            "${BillingCalculator.paiseToRupeesDecimal(inv.balanceAmountPaise)}\n"
                    )
                }
                context.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
                exportNotice = "Sales report CSV exported."
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar(s.reportsTitle, onBack)

        if (!isOwner) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Card(colors = CardDefaults.cardColors(containerColor = SoftGoldContainer)) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = OnSoftGoldContainer, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(s.ownerAccessRequired, style = MaterialTheme.typography.titleMedium, color = OnSoftGoldContainer)
                    }
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val ranges = listOf(s.dailyTab, s.monthlyTab, s.yearlyTab, s.allTimeTab)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ranges.indices.toList()) { idx ->
                        FilterChip(selected = range == idx, onClick = { range = idx }, label = { Text(ranges[idx]) })
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Sales & Collections (${activeInvoices.size} Bills)", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        ReportRow("Total Sales", BillingCalculator.formatInr(totalSalesPaise), ShopMaroon)
                        ReportRow("Cash Collected", BillingCalculator.formatInr(totalCashPaise), EmeraldPaid)
                        ReportRow("UPI (Confirmed)", BillingCalculator.formatInr(totalUpiPaise), CobaltUpi)
                        ReportRow("Credit / Udari", BillingCalculator.formatInr(totalCreditPaise), CrimsonUdari)
                        ReportRow("Discounts Given", BillingCalculator.formatInr(totalDiscountPaise), MutedBronze)
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("GST Tax Summary", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        ReportRow("Taxable Value", BillingCalculator.formatInr(totalTaxablePaise))
                        ReportRow("CGST", BillingCalculator.formatInr(totalCgstPaise))
                        ReportRow("SGST", BillingCalculator.formatInr(totalSgstPaise))
                        ReportRow("IGST", BillingCalculator.formatInr(totalIgstPaise))
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = SoftGoldContainer)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Gross Profit (Configured Costs)", style = MaterialTheme.typography.titleMedium, color = OnSoftGoldContainer)
                        if (costedLines.isEmpty()) {
                            Text("Add Purchase Cost on items to track profit.", style = MaterialTheme.typography.bodySmall, color = OnSoftGoldContainer)
                        } else {
                            ReportRow("Revenue (${costedLines.size}/${allLines.size} lines)", BillingCalculator.formatInr(knownCostRevenuePaise), OnSoftGoldContainer)
                            ReportRow("Purchase Cost", BillingCalculator.formatInr(knownPurchaseCostPaise), OnSoftGoldContainer)
                            ReportRow("Gross Profit", BillingCalculator.formatInr(knownProfitPaise), EmeraldPaid)
                        }
                    }
                }
            }

            if (byCategory.isNotEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Category Sales", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                            byCategory.forEach { (cat, amt) -> ReportRow(cat, BillingCalculator.formatInr(amt)) }
                        }
                    }
                }
            }

            if (byItem.isNotEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Top Item Sales", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                            byItem.forEach { (item, amt) -> ReportRow(item, BillingCalculator.formatInr(amt)) }
                        }
                    }
                }
            }

            if (!exportNotice.isNullOrBlank()) {
                item { Text(exportNotice!!, style = MaterialTheme.typography.bodySmall, color = EmeraldPaid) }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val lines = listOf(
                                "Bills Count: ${activeInvoices.size}",
                                "Total Sales: ${BillingCalculator.formatInr(totalSalesPaise)}",
                                "Cash Collected: ${BillingCalculator.formatInr(totalCashPaise)}",
                                "UPI (Confirmed): ${BillingCalculator.formatInr(totalUpiPaise)}",
                                "Credit / Udari: ${BillingCalculator.formatInr(totalCreditPaise)}",
                                "Discounts: ${BillingCalculator.formatInr(totalDiscountPaise)}",
                                "GST CGST/SGST/IGST: ${BillingCalculator.formatInr(totalCgstPaise)} / ${BillingCalculator.formatInr(totalSgstPaise)} / ${BillingCalculator.formatInr(totalIgstPaise)}",
                                "Gross Profit (costed lines): ${BillingCalculator.formatInr(knownProfitPaise)}"
                            ) + byCategory.map { "Cat ${it.key}: ${BillingCalculator.formatInr(it.value)}" } +
                                byItem.map { "Item ${it.key}: ${BillingCalculator.formatInr(it.value)}" }
                            val pdf = InvoicePdfGenerator.generateSalesReportPdf(context, "Sales Report", lines, settings)
                            WhatsAppShareHelper.sharePdfFile(context, pdf, "${settings.shopNameEn} Sales Report", "Share Sales Report PDF")
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(s.exportPdfButton)
                    }
                    Button(
                        onClick = { exportCsvLauncher.launch("shree_sai_sales_report.csv") },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(s.exportCsvButton)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun InventoryLogScreen(
    products: List<Product>,
    stockAdjustments: List<StockAdjustment>,
    settings: ShopSettings,
    onBack: () -> Unit
) {
    val s = LocalAppStrings.current
    val tracked = remember(products) { products.filter { it.trackStock } }
    val lowStock = remember(tracked) { tracked.filter { it.active && it.currentStock <= it.lowStockThreshold } }
    val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar(s.inventoryTitle, onBack)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = if (lowStock.isEmpty()) EmeraldPaidContainer else CrimsonUdariContainer)) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (lowStock.isEmpty()) Icons.Default.CheckCircle else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (lowStock.isEmpty()) EmeraldPaid else CrimsonUdari
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (lowStock.isEmpty()) "All tracked items are above low-stock threshold"
                            else "${lowStock.size} product(s) running low on stock",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (lowStock.isEmpty()) EmeraldPaid else CrimsonUdari
                        )
                    }
                }
            }

            if (lowStock.isNotEmpty()) {
                item { Text(s.lowStockAlerts, style = MaterialTheme.typography.titleMedium, color = CrimsonUdari) }
                items(lowStock, key = { "low_${it.id}" }) { p ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(p.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Purchased: ${BillingCalculator.formatQuantity(p.purchasedStock, p.unit, settings.weightPrecision)} • Sold: ${BillingCalculator.formatQuantity(p.soldStock, p.unit, settings.weightPrecision)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text(
                                BillingCalculator.formatQuantity(p.currentStock, p.unit, settings.weightPrecision),
                                style = MaterialTheme.typography.titleSmall,
                                color = CrimsonUdari,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            item { Text("Stock Adjustments (${stockAdjustments.size})", style = MaterialTheme.typography.titleMedium) }
            if (stockAdjustments.isEmpty()) {
                item { Text("No stock adjustments recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(stockAdjustments, key = { it.id }) { adj ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${adj.productName} (${adj.adjustmentType})", style = MaterialTheme.typography.titleSmall)
                                Text("${adj.reason} • ${adj.recordedByRole} • ${sdf.format(Date(adj.createdAtMillis))}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                (if (adj.delta >= 0) "+" else "") + adj.delta.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (adj.delta >= 0) EmeraldPaid else CrimsonUdari,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditLogScreen(
    isOwner: Boolean,
    auditLogs: List<AuditLogEntry>,
    onBack: () -> Unit
) {
    val s = LocalAppStrings.current
    val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar(s.auditLogTitle, onBack)
        if (!isOwner) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(s.ownerAccessRequired)
            }
            return
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (auditLogs.isEmpty()) {
                item { Text("No audit events recorded yet.", style = MaterialTheme.typography.bodySmall) }
            } else {
                items(auditLogs, key = { it.id }) { log ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${log.action} (${log.actorRole})", style = MaterialTheme.typography.labelLarge, color = ShopMaroon)
                                Text(sdf.format(Date(log.createdAtMillis)), style = MaterialTheme.typography.labelSmall, color = MutedBronze)
                            }
                            Text(log.details, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
