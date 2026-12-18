package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SyncConflictEntity
import com.example.domain.BillingCalculator
import com.example.model.Invoice
import com.example.model.PaymentStatus
import com.example.model.ShopSettings
import com.example.ui.DashboardMetrics
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    settings: ShopSettings,
    deviceCode: String,
    isOwner: Boolean,
    metrics: DashboardMetrics,
    recentInvoices: List<Invoice>,
    pendingOutboxCount: Int,
    isSyncing: Boolean,
    lastBackupMillis: Long,
    conflicts: List<SyncConflictEntity>,
    onSyncNow: () -> Unit,
    onLockSession: () -> Unit,
    onNewBillClick: () -> Unit,
    onProductsClick: () -> Unit,
    onCustomersClick: () -> Unit,
    onUdariClick: () -> Unit,
    onReportsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onBackupClick: () -> Unit,
    onInvoiceClick: (Invoice) -> Unit,
    onResolveConflict: (String) -> Unit
) {
    val needsBackupReminder = remember(lastBackupMillis) {
        lastBackupMillis == 0L || (System.currentTimeMillis() - lastBackupMillis) > 24L * 60L * 60L * 1000L
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Bright Saffron & Warm Gold POS Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(SaffronBright, SaffronPrimary)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.shop_logo),
                                contentDescription = "Shop Logo",
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, WarmGoldBright, CircleShape),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = settings.shopNameEn,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = settings.shopNameKn,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftGoldContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = Color.White.copy(alpha = 0.22f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${if (isOwner) "OWNER" else "STAFF"} • $deviceCode",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        color = if (pendingOutboxCount > 0) AmberPartial else EmeraldPaid,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (pendingOutboxCount > 0) "Pending ($pendingOutboxCount)" else "Synced",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row {
                            IconButton(onClick = onSyncNow, enabled = !isSyncing) {
                                Icon(
                                    imageVector = Icons.Default.Sync,
                                    contentDescription = "Sync now",
                                    tint = Color.White
                                )
                            }
                            if (settings.pinHash.isNotBlank()) {
                                IconButton(onClick = onLockSession) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Lock POS",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // Prominent Quick New Bill CTA
                    Button(
                        onClick = onNewBillClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WarmGoldBright,
                            contentColor = EspressoInk
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("dashboard_new_bill_button")
                    ) {
                        Icon(Icons.Default.AddShoppingCart, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "NEW BILL / SALE",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Sync Conflicts Alert
        items(conflicts, key = { it.id }) { conflict ->
            Card(
                colors = CardDefaults.cardColors(containerColor = CrimsonUdariContainer),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonUdari)
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(conflict.title, style = MaterialTheme.typography.titleSmall, color = CrimsonUdari)
                        Text(conflict.message, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { onResolveConflict(conflict.id) }) {
                        Text("Acknowledge")
                    }
                }
            }
        }

        // Daily Backup Reminder
        if (needsBackupReminder && isOwner) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SoftGoldContainer),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null, tint = OnSoftGoldContainer)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Daily Backup Reminder",
                                style = MaterialTheme.typography.titleSmall,
                                color = OnSoftGoldContainer
                            )
                            Text(
                                "Save a manual JSON backup copy of all shop bills & Udari.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSoftGoldContainer
                            )
                        }
                        TextButton(onClick = onBackupClick) {
                            Text("Backup")
                        }
                    }
                }
            }
        }

        // Today's KPI Metrics Grid
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Today's Shop Summary", style = MaterialTheme.typography.titleMedium)

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Today's Total Sales",
                        value = BillingCalculator.formatInr(metrics.todaySales),
                        accent = ShopMaroon,
                        bg = ShopMaroonContainer,
                        icon = Icons.Default.PointOfSale,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Bills Generated",
                        value = metrics.billsCountToday.toString(),
                        accent = OnSoftGoldContainer,
                        bg = SoftGoldContainer,
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Cash Collected",
                        value = BillingCalculator.formatInr(metrics.todayCash),
                        accent = EmeraldPaid,
                        bg = EmeraldPaidContainer,
                        icon = Icons.Default.Payments,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "UPI Collection",
                        value = BillingCalculator.formatInr(metrics.todayUpi),
                        accent = CobaltUpi,
                        bg = CobaltUpiContainer,
                        icon = Icons.Default.QrCode2,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = "Today's Credit Sales",
                        value = BillingCalculator.formatInr(metrics.todayCredit),
                        accent = AmberPartial,
                        bg = AmberPartialContainer,
                        icon = Icons.Default.Schedule,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Total Pending Udari",
                        value = BillingCalculator.formatInr(metrics.totalOutstandingUdari),
                        accent = CrimsonUdari,
                        bg = CrimsonUdariContainer,
                        icon = Icons.Default.AccountBalanceWallet,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Action Shortcuts
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Quick Actions", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShortcutTile("Products", Icons.Default.Inventory2, onProductsClick, Modifier.weight(1f), "shortcut_products")
                    ShortcutTile("Customers", Icons.Default.People, onCustomersClick, Modifier.weight(1f), "shortcut_customers")
                    ShortcutTile("Udari", Icons.Default.AccountBalanceWallet, onUdariClick, Modifier.weight(1f), "shortcut_udari")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShortcutTile("Reports", Icons.Default.Assessment, onReportsClick, Modifier.weight(1f), "shortcut_reports")
                    ShortcutTile("Settings", Icons.Default.Settings, onSettingsClick, Modifier.weight(1f), "shortcut_settings")
                    ShortcutTile("Backup", Icons.Default.CloudDownload, onBackupClick, Modifier.weight(1f), "shortcut_backup")
                }
            }
        }

        // Recent Transactions
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Bills", style = MaterialTheme.typography.titleMedium)
                Text("${recentInvoices.size} total", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (recentInvoices.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(36.dp), tint = MutedBronze)
                        Spacer(Modifier.height(8.dp))
                        Text("No bills created yet", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Tap NEW BILL / SALE above to create your first bill.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(recentInvoices.take(8), key = { it.id }) { inv ->
                val statusColor = when (inv.paymentStatus) {
                    PaymentStatus.PAID.name -> EmeraldPaid
                    PaymentStatus.PARTIALLY_PAID.name -> AmberPartial
                    PaymentStatus.CANCELLED.name -> MutedBronze
                    else -> CrimsonUdari
                }
                val timeStr = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(inv.createdAtMillis))
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable { onInvoiceClick(inv) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(inv.customerName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${inv.invoiceNumber} • $timeStr",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                BillingCalculator.formatInr(inv.grandTotal),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                inv.paymentStatus.replace("_", " "),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMetricCard(
    title: String,
    value: String,
    accent: Color,
    bg: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(color = bg, shape = RoundedCornerShape(10.dp)) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.padding(8.dp).size(20.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ShortcutTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String
) {
    Card(
        modifier = modifier
            .height(82.dp)
            .testTag(tag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = ShopMaroon, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
