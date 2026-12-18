package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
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
import androidx.core.content.FileProvider
import com.example.R
import com.example.domain.BillingCalculator
import com.example.domain.InvoicePdfGenerator
import com.example.domain.WhatsAppShareHelper
import com.example.model.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class MoreSubScreen {
    MENU,
    BILL_HISTORY,
    REPORTS,
    INVENTORY_LOG,
    SETTINGS,
    BACKUP_AND_AUDIT
}

@Composable
fun MoreHubScreen(
    activeSubScreen: MoreSubScreen,
    onSelectSubScreen: (MoreSubScreen) -> Unit,
    isOwner: Boolean,
    deviceCode: String,
    workspace: ShopWorkspace?,
    settings: ShopSettings,
    shopQrUri: String,
    resolvedUpiInfo: Pair<String, String> = settings.ownerUpiId to settings.ownerUpiName,
    products: List<Product>,
    customers: List<Customer>,
    invoices: List<Invoice>,
    payments: List<PaymentRecord>,
    stockAdjustments: List<StockAdjustment>,
    auditLogs: List<AuditLogEntry>,
    pendingOutboxCount: Int,
    lastBackupMillis: Long,
    onSyncNow: () -> Unit,
    onOpenInvoiceDetail: (Invoice) -> Unit,
    onResumeDraft: (Invoice) -> Unit,
    onRecordRepayment: (Customer, Invoice?, Double, String, Boolean, String) -> Unit,
    onCancelInvoice: (Invoice, String) -> Unit,
    onSaveSettings: (ShopSettings, String?) -> Unit,
    onSaveShopQrUri: (String) -> Unit,
    onSetDeviceCode: (DeviceCode) -> Unit,
    onExportBackupJson: suspend () -> Result<String>,
    onRestoreBackupJson: (String) -> Unit,
    onSignOut: () -> Unit
) {
    if (activeSubScreen != MoreSubScreen.MENU) {
        BackHandler { onSelectSubScreen(MoreSubScreen.MENU) }
    }

    when (activeSubScreen) {
        MoreSubScreen.MENU -> MoreMenuOverview(
            isOwner = isOwner,
            deviceCode = deviceCode,
            workspace = workspace,
            settings = settings,
            invoicesCount = invoices.size,
            draftsCount = invoices.count { it.draft },
            lowStockCount = products.count { it.trackStock && it.active && it.currentStock <= it.lowStockThreshold },
            pendingOutboxCount = pendingOutboxCount,
            onSyncNow = onSyncNow,
            onSelectSubScreen = onSelectSubScreen,
            onSignOut = onSignOut
        )

        MoreSubScreen.BILL_HISTORY -> BillHistoryScreen(
            isOwner = isOwner,
            invoices = invoices,
            customers = customers,
            settings = settings,
            shopQrUri = shopQrUri,
            resolvedUpiInfo = resolvedUpiInfo,
            onBack = { onSelectSubScreen(MoreSubScreen.MENU) },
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
            onBack = { onSelectSubScreen(MoreSubScreen.MENU) }
        )

        MoreSubScreen.INVENTORY_LOG -> InventoryLogScreen(
            products = products,
            stockAdjustments = stockAdjustments,
            settings = settings,
            onBack = { onSelectSubScreen(MoreSubScreen.MENU) }
        )

        MoreSubScreen.SETTINGS -> ShopSettingsScreen(
            isOwner = isOwner,
            deviceCode = deviceCode,
            workspace = workspace,
            settings = settings,
            shopQrUri = shopQrUri,
            onBack = { onSelectSubScreen(MoreSubScreen.MENU) },
            onSaveSettings = onSaveSettings,
            onSaveShopQrUri = onSaveShopQrUri,
            onSetDeviceCode = onSetDeviceCode
        )

        MoreSubScreen.BACKUP_AND_AUDIT -> BackupAndAuditScreen(
            isOwner = isOwner,
            lastBackupMillis = lastBackupMillis,
            auditLogs = auditLogs,
            onBack = { onSelectSubScreen(MoreSubScreen.MENU) },
            onExportBackupJson = onExportBackupJson,
            onRestoreBackupJson = onRestoreBackupJson
        )
    }
}

@Composable
private fun MoreMenuOverview(
    isOwner: Boolean,
    deviceCode: String,
    workspace: ShopWorkspace?,
    settings: ShopSettings,
    invoicesCount: Int,
    draftsCount: Int,
    lowStockCount: Int,
    pendingOutboxCount: Int,
    onSyncNow: () -> Unit,
    onSelectSubScreen: (MoreSubScreen) -> Unit,
    onSignOut: () -> Unit
) {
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
                        modifier = Modifier.size(56.dp).clip(CircleShape).border(2.dp, TempleGold, CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(settings.shopNameEn, style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            "${if (isOwner) "OWNER" else "STAFF"} • Terminal $deviceCode",
                            style = MaterialTheme.typography.bodySmall,
                            color = TempleGoldBright
                        )
                        if (!workspace?.joinCode.isNullOrBlank()) {
                            Text(
                                "Shop Join Code: ${workspace?.joinCode}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                    FilledTonalIconButton(onClick = onSyncNow) {
                        Icon(Icons.Default.Sync, contentDescription = "Sync now")
                    }
                }
            }
        }

        item {
            Surface(
                color = if (pendingOutboxCount > 0) AmberPartialContainer else EmeraldPaidContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (pendingOutboxCount > 0) "$pendingOutboxCount offline record(s) queued to sync"
                        else "Cloud Sync Active • All devices synced",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (pendingOutboxCount > 0) AmberPartial else EmeraldPaid,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        item {
            MoreMenuItemCard(
                title = "Bill History & Drafts",
                subtitle = "$invoicesCount bills ($draftsCount drafts) • PDF & WhatsApp share",
                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                tag = "menu_bill_history",
                onClick = { onSelectSubScreen(MoreSubScreen.BILL_HISTORY) }
            )
        }

        item {
            MoreMenuItemCard(
                title = "Sales, GST & Profit Reports",
                subtitle = if (isOwner) "Daily / Monthly / Yearly reports & CSV/PDF export" else "Owner access only",
                icon = Icons.Default.Assessment,
                tag = "menu_reports",
                onClick = { onSelectSubScreen(MoreSubScreen.REPORTS) }
            )
        }

        item {
            MoreMenuItemCard(
                title = "Inventory & Stock Log",
                subtitle = "$lowStockCount low-stock item(s) • Purchase & adjustment ledger",
                icon = Icons.Default.Inventory,
                tag = "menu_inventory",
                onClick = { onSelectSubScreen(MoreSubScreen.INVENTORY_LOG) }
            )
        }

        item {
            MoreMenuItemCard(
                title = "Shop Settings, UPI QR & PIN",
                subtitle = "Header, Kannada toggle, UPI QR, Shop PIN & 3-phone setup",
                icon = Icons.Default.Settings,
                tag = "menu_settings",
                onClick = { onSelectSubScreen(MoreSubScreen.SETTINGS) }
            )
        }

        item {
            MoreMenuItemCard(
                title = "JSON Backup, Restore & Audit Log",
                subtitle = "Manual full-database backup file & owner audit history",
                icon = Icons.Default.Backup,
                tag = "menu_backup",
                onClick = { onSelectSubScreen(MoreSubScreen.BACKUP_AND_AUDIT) }
            )
        }

        item {
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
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
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
    resolvedUpiInfo: Pair<String, String> = settings.ownerUpiId to settings.ownerUpiName,
    onBack: () -> Unit,
    onOpenInvoiceDetail: (Invoice) -> Unit,
    onResumeDraft: (Invoice) -> Unit,
    onRecordRepayment: (Customer, Invoice?, Double, String, Boolean, String) -> Unit,
    onCancelInvoice: (Invoice, String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var cancelingInvoice by remember { mutableStateOf<Invoice?>(null) }
    var cancelReason by remember { mutableStateOf("") }
    var repayTarget by remember { mutableStateOf<Pair<Customer, Invoice>?>(null) }

    val filtered = remember(invoices, search, statusFilter) {
        invoices.filter { inv ->
            val matchStatus = when (statusFilter) {
                "ALL" -> true
                "DRAFT" -> inv.draft
                else -> !inv.draft && inv.paymentStatus == statusFilter
            }
            val matchQuery = search.isBlank() ||
                inv.invoiceNumber.contains(search, true) ||
                inv.customerName.contains(search, true) ||
                inv.customerMobile.contains(search, true)
            matchStatus && matchQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar("Bill History & Drafts", onBack)

        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search invoice #, customer, mobile") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    PaymentStatus.CANCELLED.name -> MutedBronze
                    PaymentStatus.DRAFT.name -> CobaltUpi
                    else -> CrimsonUdari
                }
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenInvoiceDetail(inv) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(inv.invoiceNumber, style = MaterialTheme.typography.titleSmall, color = ShopMaroon)
                                Text(
                                    "${inv.customerName} • ${sdf.format(Date(inv.createdAtMillis))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(BillingCalculator.formatInr(inv.grandTotal), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(inv.paymentStatus.replace("_", " "), style = MaterialTheme.typography.labelSmall, color = statusColor)
                            }
                        }

                        if (inv.balanceAmount > 0.01 && !inv.draft && inv.paymentStatus != PaymentStatus.CANCELLED.name) {
                            Text(
                                "Due Balance: ${BillingCalculator.formatInr(inv.balanceAmount)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = CrimsonUdari
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (inv.draft) {
                                OutlinedButton(
                                    onClick = { onResumeDraft(inv) },
                                    modifier = Modifier.height(48.dp)
                                ) { Text("Resume Draft") }
                            } else {
                                OutlinedButton(
                                    onClick = { onOpenInvoiceDetail(inv) },
                                    modifier = Modifier.height(48.dp)
                                ) { Text("PDF / WhatsApp") }

                                if (inv.balanceAmount > 0.01 && inv.paymentStatus != PaymentStatus.CANCELLED.name && inv.customerId.isNotBlank()) {
                                    val matchedCust = customers.firstOrNull { it.id == inv.customerId }
                                    if (matchedCust != null) {
                                        TextButton(
                                            onClick = { repayTarget = matchedCust to inv },
                                            modifier = Modifier.height(48.dp)
                                        ) { Text("Collect Due") }
                                    }
                                }

                                if (isOwner && inv.paymentStatus != PaymentStatus.CANCELLED.name) {
                                    TextButton(
                                        onClick = {
                                            cancelingInvoice = inv
                                            cancelReason = ""
                                        },
                                        modifier = Modifier.height(48.dp)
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
                    Text("Cancelling reverses product stock, customer total purchases, and any Udari balance.")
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
            onConfirm = { amt, method, upiOk, note ->
                onRecordRepayment(cust, inv, amt, method, upiOk, note)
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
    var range by remember { mutableStateOf(0) } // 0=Today, 1=Week, 2=Month, 3=Year, 4=All
    var exportNotice by remember { mutableStateOf<String?>(null) }

    val startMillis = remember(range) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        when (range) {
            0 -> cal.timeInMillis
            1 -> cal.apply { add(Calendar.DAY_OF_YEAR, -6) }.timeInMillis
            2 -> cal.apply { set(Calendar.DAY_OF_MONTH, 1) }.timeInMillis
            3 -> cal.apply { set(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
            else -> 0L
        }
    }

    val activeInvoices = remember(invoices, startMillis) {
        invoices.filter { !it.draft && it.paymentStatus != PaymentStatus.CANCELLED.name && it.createdAtMillis >= startMillis }
    }
    val rangePayments = remember(payments, startMillis) {
        payments.filter { it.createdAtMillis >= startMillis }
    }

    val totalSales = activeInvoices.sumOf { it.grandTotal }
    val totalCash = rangePayments.filter { it.method == "CASH" }.sumOf { it.amount }
    val totalUpi = rangePayments.filter { it.method == "UPI" }.sumOf { it.amount }
    val totalCredit = activeInvoices.sumOf { it.balanceAmount }
    val totalDiscount = activeInvoices.sumOf { it.itemDiscountsTotal + it.billDiscount }
    val totalTaxable = activeInvoices.filter { it.gstInvoice }.sumOf { it.taxableValue }
    val totalCgst = activeInvoices.filter { it.gstInvoice }.sumOf { it.cgstTotal }
    val totalSgst = activeInvoices.filter { it.gstInvoice }.sumOf { it.sgstTotal }
    val totalIgst = activeInvoices.filter { it.gstInvoice }.sumOf { it.igstTotal }

    val allLines = remember(activeInvoices) { activeInvoices.flatMap { it.items } }
    val costedLines = remember(allLines) { allLines.filter { it.purchaseCostSnapshot > 0.0 } }
    val knownCostRevenue = costedLines.sumOf { it.lineTotal }
    val knownPurchaseCost = costedLines.sumOf { it.purchaseCostSnapshot * it.quantity }
    val knownProfit = BillingCalculator.roundToDecimals(knownCostRevenue - knownPurchaseCost, 2)

    val byCategory = remember(allLines) {
        allLines.groupBy { it.categoryName.ifBlank { "OTHER" } }
            .mapValues { (_, list) -> list.sumOf { it.lineTotal } }
            .entries.sortedByDescending { it.value }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val sb = StringBuilder("invoiceNumber,dateMillis,customerName,gstInvoice,taxableValue,cgst,sgst,igst,grandTotal,cashPaid,upiPaid,balance\n")
                activeInvoices.forEach { inv ->
                    sb.append("${inv.invoiceNumber},${inv.createdAtMillis},\"${inv.customerName}\",${inv.gstInvoice},${inv.taxableValue},${inv.cgstTotal},${inv.sgstTotal},${inv.igstTotal},${inv.grandTotal},${inv.cashPaid},${inv.upiPaid},${inv.balanceAmount}\n")
                }
                context.contentResolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
                exportNotice = "Sales report CSV exported."
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar("Sales & GST Reports", onBack)

        if (!isOwner) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Card(colors = CardDefaults.cardColors(containerColor = SoftGoldContainer)) {
                    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = OnSoftGoldContainer, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Owner Access Required", style = MaterialTheme.typography.titleMedium, color = OnSoftGoldContainer)
                        Text(
                            "Full financial reports, GST summaries, and profit margins are restricted to the Shop Owner.",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnSoftGoldContainer
                        )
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
                val ranges = listOf("Today", "Week", "Month", "Year", "All")
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ranges.indices.toList()) { idx ->
                        FilterChip(selected = range == idx, onClick = { range = idx }, label = { Text(ranges[idx]) })
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Sales & Collections (${activeInvoices.size} Bills)", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        ReportRow("Total Sales", BillingCalculator.formatInr(totalSales), ShopMaroon)
                        ReportRow("Cash Collected", BillingCalculator.formatInr(totalCash), EmeraldPaid)
                        ReportRow("UPI Collection", BillingCalculator.formatInr(totalUpi), CobaltUpi)
                        ReportRow("Credit / Udari Balance", BillingCalculator.formatInr(totalCredit), CrimsonUdari)
                        ReportRow("Discounts Given", BillingCalculator.formatInr(totalDiscount), MutedBronze)
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("GST Tax Summary", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        ReportRow("GST Taxable Value", BillingCalculator.formatInr(totalTaxable))
                        ReportRow("CGST", BillingCalculator.formatInr(totalCgst))
                        ReportRow("SGST", BillingCalculator.formatInr(totalSgst))
                        ReportRow("IGST", BillingCalculator.formatInr(totalIgst))
                    }
                }
            }

            item {
                Card(colors = CardDefaults.cardColors(containerColor = SoftGoldContainer)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Real Profit (Configured Costs Only)", style = MaterialTheme.typography.titleMedium, color = OnSoftGoldContainer)
                        if (costedLines.isEmpty()) {
                            Text(
                                "Purchase cost is not entered on these items yet. Edit products to add Purchase Cost for profit tracking.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSoftGoldContainer
                            )
                        } else {
                            ReportRow("Revenue (${costedLines.size}/${allLines.size} items)", BillingCalculator.formatInr(knownCostRevenue), OnSoftGoldContainer)
                            ReportRow("Purchase Cost", BillingCalculator.formatInr(knownPurchaseCost), OnSoftGoldContainer)
                            ReportRow("Gross Profit", BillingCalculator.formatInr(knownProfit), EmeraldPaid)
                        }
                    }
                }
            }

            if (byCategory.isNotEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Category Breakdown", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                            byCategory.forEach { (cat, amt) ->
                                ReportRow(cat, BillingCalculator.formatInr(amt))
                            }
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
                                "Total Sales: ${BillingCalculator.formatInr(totalSales)}",
                                "Cash Collected: ${BillingCalculator.formatInr(totalCash)}",
                                "UPI Collection: ${BillingCalculator.formatInr(totalUpi)}",
                                "Credit Balance: ${BillingCalculator.formatInr(totalCredit)}",
                                "GST CGST/SGST/IGST: ${BillingCalculator.formatInr(totalCgst)} / ${BillingCalculator.formatInr(totalSgst)} / ${BillingCalculator.formatInr(totalIgst)}",
                                "Real Profit (Known Cost items): ${BillingCalculator.formatInr(knownProfit)}"
                            ) + byCategory.map { "${it.key}: ${BillingCalculator.formatInr(it.value)}" }
                            val pdf = InvoicePdfGenerator.generateSalesReportPdf(context, "Sales Report", lines, settings)
                            WhatsAppShareHelper.sharePdfFile(context, pdf, "${settings.shopNameEn} Sales Report", "Share Sales Report PDF")
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Share PDF")
                    }
                    Button(
                        onClick = { exportCsvLauncher.launch("shree_sai_sales_report.csv") },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Export CSV")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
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
    val tracked = remember(products) { products.filter { it.trackStock } }
    val lowStock = remember(tracked) { tracked.filter { it.active && it.currentStock <= it.lowStockThreshold } }
    val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar("Inventory & Stock Log", onBack)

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
                item { Text("Low Stock Alerts", style = MaterialTheme.typography.titleMedium, color = CrimsonUdari) }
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

            item { Text("Recent Stock Adjustments (${stockAdjustments.size})", style = MaterialTheme.typography.titleMedium) }
            if (stockAdjustments.isEmpty()) {
                item {
                    Text(
                        "No stock adjustments recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(stockAdjustments, key = { it.id }) { adj ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${adj.productName} (${adj.adjustmentType})", style = MaterialTheme.typography.titleSmall)
                                Text("${adj.reason} • ${sdf.format(Date(adj.createdAtMillis))}", style = MaterialTheme.typography.bodySmall)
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
