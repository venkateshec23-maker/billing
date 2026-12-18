package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.UpiQrGenerator
import com.example.model.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShopSettingsScreen(
    isOwner: Boolean,
    deviceCode: String,
    workspace: ShopWorkspace?,
    settings: ShopSettings,
    shopQrUri: String,
    onBack: () -> Unit,
    onSaveSettings: (ShopSettings, String?) -> Unit,
    onSaveShopQrUri: (String) -> Unit,
    onSetDeviceCode: (DeviceCode) -> Unit
) {
    val context = LocalContext.current
    var shopNameEn by remember(settings.shopNameEn) { mutableStateOf(settings.shopNameEn) }
    var shopNameKn by remember(settings.shopNameKn) { mutableStateOf(settings.shopNameKn) }
    var address by remember(settings.address) { mutableStateOf(settings.address) }
    var contacts by remember(settings.contacts) { mutableStateOf(settings.contacts) }
    var gstin by remember(settings.gstin) { mutableStateOf(settings.gstin) }
    var defaultGst by remember(settings.defaultGstEnabled) { mutableStateOf(settings.defaultGstEnabled) }
    var includeKn by remember(settings.includeKannadaOnInvoice) { mutableStateOf(settings.includeKannadaOnInvoice) }
    var weightPrecision by remember(settings.weightPrecision) { mutableStateOf(settings.weightPrecision) }
    var roundingMode by remember(settings.roundingMode) { mutableStateOf(safeEnum(settings.roundingMode, RoundingMode.NEAREST_RUPEE)) }
    var ownerUpiId by remember(settings.ownerUpiId) { mutableStateOf(settings.ownerUpiId) }
    var ownerUpiName by remember(settings.ownerUpiName) { mutableStateOf(settings.ownerUpiName) }
    var shopQrLabel by remember(settings.shopQrLabel) { mutableStateOf(settings.shopQrLabel) }
    var newPin by remember { mutableStateOf("") }
    var extractedNotice by remember { mutableStateOf<String?>(null) }

    val qrPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSaveShopQrUri(uri.toString())
            val parsed = UpiQrGenerator.decodeUpiFromImageUri(context, uri)
            if (parsed != null) {
                ownerUpiId = parsed.upiId
                if (parsed.payeeName.isNotBlank()) ownerUpiName = parsed.payeeName
                extractedNotice = "Extracted UPI ID: ${parsed.upiId} — tap Save Settings below so all 3 phones use Fixed-Amount QR!"
            } else {
                extractedNotice = "QR image saved. Enter your UPI ID below for Fixed-Amount dynamic QR."
            }
        }
    }

    val previewQr = remember(ownerUpiId, ownerUpiName) {
        val uri = UpiQrGenerator.buildUpiUri(ownerUpiId, ownerUpiName, 0.0, shopNameEn)
        UpiQrGenerator.generateQrBitmap(uri, 260)
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar("Shop Settings & UPI QR", onBack)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Terminal & 3-Device Sync Code
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("3-Phone Sync & Terminal ID", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        if (!workspace?.joinCode.isNullOrBlank()) {
                            Surface(color = SoftGoldContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Shop Join Code (Share with Phone 2 & Phone 3)", style = MaterialTheme.typography.labelSmall, color = OnSoftGoldContainer)
                                    Text(workspace?.joinCode.orEmpty(), style = MaterialTheme.typography.headlineSmall, color = OnSoftGoldContainer, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DeviceCode.entries.forEach { code ->
                                FilterChip(
                                    selected = deviceCode == code.name,
                                    onClick = { onSetDeviceCode(code) },
                                    label = { Text("Terminal ${code.name}") }
                                )
                            }
                        }
                    }
                }
            }

            // Shop Header & GSTIN
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Shop Identity & Invoice Header", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        OutlinedTextField(
                            value = shopNameEn,
                            onValueChange = { shopNameEn = it },
                            label = { Text("Shop Name (English)") },
                            enabled = isOwner,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = shopNameKn,
                            onValueChange = { shopNameKn = it },
                            label = { Text("Shop Name (Kannada)") },
                            enabled = isOwner,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Shop Address") },
                            enabled = isOwner,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = contacts,
                            onValueChange = { contacts = it },
                            label = { Text("Contact Numbers") },
                            enabled = isOwner,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = gstin,
                            onValueChange = { gstin = it.uppercase() },
                            label = { Text("GSTIN") },
                            enabled = isOwner,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_gstin_input")
                        )
                    }
                }
            }

            // Billing Preferences
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Billing, Weight & Rounding", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Enable GST by Default")
                            Switch(checked = defaultGst, onCheckedChange = { if (isOwner) defaultGst = it }, enabled = isOwner)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Include Kannada on Invoice PDF")
                            Switch(checked = includeKn, onCheckedChange = { if (isOwner) includeKn = it }, enabled = isOwner)
                        }
                        Text("Weight Precision (Decimal Places)", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 2, 3).forEach { dec ->
                                FilterChip(
                                    selected = weightPrecision == dec,
                                    onClick = { if (isOwner) weightPrecision = dec },
                                    label = { Text("$dec decimals") }
                                )
                            }
                        }
                        Text("Rounding Mode", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            RoundingMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = roundingMode == mode,
                                    onClick = { if (isOwner) roundingMode = mode },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                    }
                }
            }

            // Option 1 & Option 2 Payment QR
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Payment QR Setup (Manual Confirmation)", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        Text(
                            "Option 1: Upload your printed Shop Counter UPI QR photo (stored on this device).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (shopQrUri.isNotBlank()) {
                                AsyncImage(
                                    model = Uri.parse(shopQrUri),
                                    contentDescription = "Uploaded Shop QR",
                                    modifier = Modifier.size(80.dp).clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            OutlinedButton(
                                onClick = { qrPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.height(48.dp).testTag("upload_shop_qr_button")
                            ) {
                                Icon(Icons.Default.QrCode2, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (shopQrUri.isBlank()) "Upload Shop QR Image" else "Change Shop QR")
                            }
                        }

                        if (!extractedNotice.isNullOrBlank()) {
                            Text(
                                extractedNotice!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldPaid,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        HorizontalDivider()

                        Text(
                            "Option 2: Owner UPI ID (generates bill-amount dynamic QR across all 3 phones).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = ownerUpiId,
                            onValueChange = { ownerUpiId = it.trim() },
                            label = { Text("Owner UPI ID (e.g. name@okaxis)") },
                            enabled = isOwner,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("owner_upi_id_input")
                        )
                        OutlinedTextField(
                            value = ownerUpiName,
                            onValueChange = { ownerUpiName = it },
                            label = { Text("Payee Display Name") },
                            enabled = isOwner,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = shopQrLabel,
                            onValueChange = { shopQrLabel = it },
                            label = { Text("QR Label") },
                            enabled = isOwner,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (previewQr != null) {
                            Image(
                                bitmap = previewQr.asImageBitmap(),
                                contentDescription = "UPI QR Preview",
                                modifier = Modifier.size(120.dp).align(Alignment.CenterHorizontally)
                            )
                        }
                    }
                }
            }

            // Single Shop PIN
            if (isOwner) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Single Shop PIN", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                            OutlinedTextField(
                                value = newPin,
                                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) newPin = it },
                                label = { Text("New Shop PIN (4–6 digits, leave blank to keep current)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    onSaveSettings(
                                        settings.copy(
                                            shopNameEn = shopNameEn.trim().ifBlank { settings.shopNameEn },
                                            shopNameKn = shopNameKn.trim().ifBlank { settings.shopNameKn },
                                            address = address.trim().ifBlank { settings.address },
                                            contacts = contacts.trim().ifBlank { settings.contacts },
                                            gstin = gstin.trim(),
                                            defaultGstEnabled = defaultGst,
                                            includeKannadaOnInvoice = includeKn,
                                            weightPrecision = weightPrecision,
                                            roundingMode = roundingMode.name,
                                            ownerUpiId = ownerUpiId.trim(),
                                            ownerUpiName = ownerUpiName.trim(),
                                            shopQrLabel = shopQrLabel.trim()
                                        ),
                                        newPin.takeIf { it.length >= 4 }
                                    )
                                    newPin = ""
                                },
                                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_settings_button")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Save All Shop Settings")
                            }
                        }
                    }
                }
            }

            // Firebase Spark Free-Tier Documentation Card
            item {
                Card(colors = CardDefaults.cardColors(containerColor = EmeraldPaidContainer)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Free-Full-Time Cloud Sync (Firebase Spark Plan)", style = MaterialTheme.typography.titleSmall, color = EmeraldPaid)
                        Text(
                            "• ₹0/month hosting & sync across 3 shop phones\n" +
                                "• Free daily quota: 50,000 reads, 20,000 writes, 20,000 deletes/day\n" +
                                "• Storage: 1 GiB Cloud Firestore + 10 GiB/month bandwidth\n" +
                                "• Full offline Room SQLite queue syncs automatically when internet returns.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BackupAndAuditScreen(
    isOwner: Boolean,
    lastBackupMillis: Long,
    auditLogs: List<AuditLogEntry>,
    onBack: () -> Unit,
    onExportBackupJson: suspend () -> Result<String>,
    onRestoreBackupJson: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                onExportBackupJson()
                    .onSuccess { jsonStr ->
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { it.write(jsonStr.toByteArray(Charsets.UTF_8)) }
                            statusMsg = "Full shop JSON backup exported successfully."
                        }.onFailure {
                            statusMsg = "File write error: ${it.localizedMessage}"
                        }
                    }
                    .onFailure { statusMsg = "Export error: ${it.localizedMessage}" }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (raw.isNotBlank()) pendingRestoreJson = raw
                }.onFailure {
                    statusMsg = "Could not read backup file: ${it.localizedMessage}"
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar("Backup, Restore & Audit Log", onBack)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Manual JSON Backup (Separate from Cloud Sync)", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        Text(
                            if (lastBackupMillis > 0L) "Last manual backup: ${sdf.format(Date(lastBackupMillis))}"
                            else "No manual backup file exported on this phone yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportJsonLauncher.launch("shree_sai_backup_$stamp.json")
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("export_backup_json_button")
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Export Full Shop Backup (.json)")
                        }

                        if (isOwner) {
                            OutlinedButton(
                                onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/plain")) },
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("restore_backup_json_button")
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Restore from Backup (.json)")
                            }
                        }

                        if (!statusMsg.isNullOrBlank()) {
                            Text(statusMsg!!, style = MaterialTheme.typography.bodySmall, color = EmeraldPaid)
                        }
                    }
                }
            }

            if (isOwner) {
                item { Text("Owner Audit Log (${auditLogs.size})", style = MaterialTheme.typography.titleMedium) }
                if (auditLogs.isEmpty()) {
                    item {
                        Text(
                            "No owner audit events logged yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(auditLogs, key = { it.id }) { log ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(log.action, style = MaterialTheme.typography.labelLarge, color = ShopMaroon)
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

    pendingRestoreJson?.let { raw ->
        AlertDialog(
            onDismissRequest = { pendingRestoreJson = null },
            title = { Text("Restore Shop Backup?") },
            text = { Text("This will restore categories, products, customers, invoices, and Udari ledger entries from the selected backup file.") },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreBackupJson(raw)
                        pendingRestoreJson = null
                        statusMsg = "Backup restore completed."
                    }
                ) { Text("Restore Now") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreJson = null }) { Text("Cancel") }
            }
        )
    }
}
