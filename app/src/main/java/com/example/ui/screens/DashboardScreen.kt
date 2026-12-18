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
    lastBackupMillis: Long,
    onToggleLanguage: () -> Unit,
    onLockSession: () -> Unit,
    onNewBillClick: () -> Unit,
    onProductsClick: () -> Unit,
    onInventoryClick: () -> Unit,
    onUdariClick: () -> Unit,
    onReportsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onBackupClick: () -> Unit,
    onInvoiceClick: (Invoice) -> Unit
) {
    val s = LocalAppStrings.current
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
                                            text = "${if (isOwner) s.ownerRole else s.staffRole} • $deviceCode",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        color = EmeraldPaid,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = s.offlineBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row {
                            IconButton(
                                onClick = onToggleLanguage,
                                modifier = Modifier.testTag("dashboard_language_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Translate,
                                    contentDescription = s.languageToggleLabel,
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = onLockSession,
                                modifier = Modifier.testTag("dashboard_lock_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = s.lockPos,
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onNewBillClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WarmGoldBright,
                            contentColor = EspressoInk
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .testTag("dashboard_new_bill_button")
                    ) {
                        Icon(Icons.Default.AddShoppingCart, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = s.quickNewBill.uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (metrics.lowStockProducts.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CrimsonUdariContainer),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = CrimsonUdari)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${s.lowStockAlerts} (${metrics.lowStockProducts.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = CrimsonUdari
                            )
                            Text(
                                metrics.lowStockProducts.take(3).joinToString(", ") {
                                    "${it.name} (${BillingCalculator.formatQuantity(it.currentStock, it.unit, settings.weightPrecision)})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonUdari
                            )
                        }
                        TextButton(onClick = onInventoryClick) { Text("View") }
                    }
                }
            }
        }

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
                                "Backup Reminder",
                                style = MaterialTheme.typography.titleSmall,
                                color = OnSoftGoldContainer
                            )
                            Text(
                                s.backupReminder,
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSoftGoldContainer
                            )
                        }
                        TextButton(onClick = onBackupClick) { Text("Backup") }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(s.todaySales, style = MaterialTheme.typography.titleMedium)

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = s.todaySales,
                        value = BillingCalculator.formatInr(metrics.todaySalesPaise),
                        accent = ShopMaroon,
                        bg = ShopMaroonContainer,
                        icon = Icons.Default.PointOfSale,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Bills",
                        value = metrics.todayInvoiceCount.toString(),
                        accent = OnSoftGoldContainer,
                        bg = SoftGoldContainer,
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = s.cashCollected,
                        value = BillingCalculator.formatInr(metrics.cashCollectedPaise),
                        accent = EmeraldPaid,
                        bg = EmeraldPaidContainer,
                        icon = Icons.Default.Payments,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = s.upiCollected,
                        value = BillingCalculator.formatInr(metrics.upiCollectedPaise),
                        accent = CobaltUpi,
                        bg = CobaltUpiContainer,
                        icon = Icons.Default.QrCode2,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        title = s.creditGiven,
                        value = BillingCalculator.formatInr(metrics.creditGivenPaise),
                        accent = AmberPartial,
                        bg = AmberPartialContainer,
                        icon = Icons.Default.Schedule,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = s.pendingUdari,
                        value = BillingCalculator.formatInr(metrics.pendingUdariPaise),
                        accent = CrimsonUdari,
                        bg = CrimsonUdariContainer,
                        icon = Icons.Default.AccountBalanceWallet,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Quick Actions", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShortcutTile(s.navProducts, Icons.Default.Inventory2, onProductsClick, Modifier.weight(1f), "shortcut_products")
                    ShortcutTile(s.inventoryTitle.substringBefore(" "), Icons.Default.Warehouse, onInventoryClick, Modifier.weight(1f), "shortcut_inventory")
                    ShortcutTile(s.navUdari, Icons.Default.AccountBalanceWallet, onUdariClick, Modifier.weight(1f), "shortcut_udari")
                }
                if (isOwner) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ShortcutTile(s.quickReports, Icons.Default.Assessment, onReportsClick, Modifier.weight(1f), "shortcut_reports")
                        ShortcutTile(s.settingsTitle.substringBefore(" "), Icons.Default.Settings, onSettingsClick, Modifier.weight(1f), "shortcut_settings")
                        ShortcutTile("Backup", Icons.Default.CloudDownload, onBackupClick, Modifier.weight(1f), "shortcut_backup")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.recentBills, style = MaterialTheme.typography.titleMedium)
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
                        Text(s.noBillsYet, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        } else {
            items(recentInvoices.take(8), key = { it.id }) { inv ->
                val statusColor = when (inv.paymentStatus) {
                    PaymentStatus.PAID.name -> EmeraldPaid
                    PaymentStatus.PARTIALLY_PAID.name -> AmberPartial
                    PaymentStatus.CANCELLED.name -> CrimsonUdari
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
                                "${inv.invoiceNumber} • $timeStr • ${if (inv.gstInvoice) "GST" else "Normal"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                BillingCalculator.formatInr(inv.grandTotalPaise),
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
            .heightIn(min = 82.dp)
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
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
