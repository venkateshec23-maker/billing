package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
    settings: ShopSettings,
    shopQrUri: String,
    lastBackupMillis: Long,
    onBack: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSaveSettings: (ShopSettings) -> Unit,
    onUpdateOwnerPin: (String, String, String) -> Unit,
    onUpdateStaffPin: (String) -> Unit,
    onSaveShopQrUri: (String) -> Unit,
    onSetDeviceCode: (DeviceCode) -> Unit,
    onExportBackupJson: suspend () -> Result<String>,
    onRestoreBackupJson: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = LocalAppStrings.current

    var shopNameEn by remember(settings.shopNameEn) { mutableStateOf(settings.shopNameEn) }
    var shopNameKn by remember(settings.shopNameKn) { mutableStateOf(settings.shopNameKn) }
    var address by remember(settings.address) { mutableStateOf(settings.address) }
    var contacts by remember(settings.contacts) { mutableStateOf(settings.contacts) }
    var gstin by remember(settings.gstin) { mutableStateOf(settings.gstin) }
    var defaultGst by remember(settings.defaultGstEnabled) { mutableStateOf(settings.defaultGstEnabled) }
    var includeKn by remember(settings.includeKannadaOnInvoice) { mutableStateOf(settings.includeKannadaOnInvoice) }
    var weightPrecision by remember(settings.weightPrecision) { mutableStateOf(settings.weightPrecision) }
    var roundingMode by remember(settings.roundingMode) { mutableStateOf(safeEnum(settings.roundingMode, RoundingMode.NEAREST_RUPEE)) }
    var maxStaffDiscount by remember(settings.maxStaffDiscountPercent) { mutableStateOf(settings.maxStaffDiscountPercent.toString()) }
    var autoLockMinutes by remember(settings.autoLockMinutes) { mutableStateOf(settings.autoLockMinutes.toString()) }
    var ownerUpiId by remember(settings.ownerUpiId) { mutableStateOf(settings.ownerUpiId) }
    var ownerUpiName by remember(settings.ownerUpiName) { mutableStateOf(settings.ownerUpiName) }
    var extractedNotice by remember { mutableStateOf<String?>(null) }

    // PIN Management
    var currentOwnerPin by remember { mutableStateOf("") }
    var newOwnerPin by remember { mutableStateOf("") }
    var confirmOwnerPin by remember { mutableStateOf("") }
    var newStaffPin by remember { mutableStateOf("") }

    // Backup / Restore
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    val sdf = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    val qrPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSaveShopQrUri(uri.toString())
            val parsed = UpiQrGenerator.decodeUpiFromImageUri(context, uri)
            if (parsed != null) {
                ownerUpiId = parsed.upiId
                if (parsed.payeeName.isNotBlank()) ownerUpiName = parsed.payeeName
                extractedNotice = "Extracted UPI ID: ${parsed.upiId}. Tap Save Settings below."
            } else {
                extractedNotice = "QR image saved. Enter UPI ID below for fixed-amount QR."
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                onExportBackupJson().onSuccess { jsonStr ->
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(jsonStr.toByteArray(Charsets.UTF_8)) }
                        backupStatus = "JSON backup exported successfully."
                    }.onFailure { backupStatus = "Export failed: ${it.localizedMessage}" }
                }.onFailure { backupStatus = "Export error: ${it.localizedMessage}" }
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
                }.onFailure { backupStatus = "Could not read file: ${it.localizedMessage}" }
            }
        }
    }

    val previewQr = remember(ownerUpiId, ownerUpiName) {
        val uri = UpiQrGenerator.buildUpiUri(ownerUpiId, ownerUpiName, 0L, shopNameEn)
        UpiQrGenerator.generateQrBitmap(uri, 240)
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar(s.settingsTitle, onBack)

        if (!isOwner) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(s.ownerAccessRequired, style = MaterialTheme.typography.titleMedium)
            }
            return
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Language & Terminal ID
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Language & Terminal ID", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("App Language: ${s.language.label}")
                            FilledTonalButton(
                                onClick = onToggleLanguage,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("settings_language_toggle")
                            ) {
                                Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.languageToggleLabel)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DeviceCode.entries.forEach { code ->
                                FilterChip(
                                    selected = deviceCode == code.name,
                                    onClick = { onSetDeviceCode(code) },
                                    label = { Text(code.name) }
                                )
                            }
                        }
                    }
                }
            }

            // Shop Details & GSTIN
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Shop Identity & GSTIN", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        OutlinedTextField(value = shopNameEn, onValueChange = { shopNameEn = it }, label = { Text("Shop Name (English)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = shopNameKn, onValueChange = { shopNameKn = it }, label = { Text("Shop Name (Kannada)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Shop Address") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = contacts, onValueChange = { contacts = it }, label = { Text("Contact Numbers") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = gstin, onValueChange = { gstin = it.uppercase() }, label = { Text("Shop GSTIN") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("settings_gstin_input"))
                    }
                }
            }

            // Billing, Staff Discount Limit & Auto-lock
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Billing Rules & Security", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = maxStaffDiscount,
                                onValueChange = { if (it.all(Char::isDigit)) maxStaffDiscount = it },
                                label = { Text("Max Staff Disc %") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("settings_max_staff_discount_input")
                            )
                            OutlinedTextField(
                                value = autoLockMinutes,
                                onValueChange = { if (it.all(Char::isDigit)) autoLockMinutes = it },
                                label = { Text("Auto-Lock (min)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("settings_auto_lock_input")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Include Kannada on A4 PDF")
                            Switch(checked = includeKn, onCheckedChange = { includeKn = it })
                        }
                        Text("Rounding Mode", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RoundingMode.entries.forEach { mode ->
                                FilterChip(selected = roundingMode == mode, onClick = { roundingMode = mode }, label = { Text(mode.label) })
                            }
                        }
                        Text("Weight Precision", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 2, 3).forEach { dec ->
                                FilterChip(selected = weightPrecision == dec, onClick = { weightPrecision = dec }, label = { Text("$dec dec") })
                            }
                        }
                    }
                }
            }

            // Shop UPI QR Setup
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("UPI QR Setup", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        Text(s.upiQrNotProofNote, style = MaterialTheme.typography.labelSmall, color = CrimsonUdari, fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (shopQrUri.isNotBlank()) {
                                AsyncImage(
                                    model = Uri.parse(shopQrUri),
                                    contentDescription = "Uploaded Shop QR",
                                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            OutlinedButton(
                                onClick = { qrPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("upload_shop_qr_button")
                            ) {
                                Icon(Icons.Default.QrCode2, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (shopQrUri.isBlank()) "Upload QR Photo" else "Change QR Photo")
                            }
                        }
                        if (!extractedNotice.isNullOrBlank()) {
                            Text(extractedNotice!!, style = MaterialTheme.typography.bodySmall, color = EmeraldPaid)
                        }
                        OutlinedTextField(
                            value = ownerUpiId,
                            onValueChange = { ownerUpiId = it.trim() },
                            label = { Text("Owner UPI ID (e.g. name@okaxis)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("owner_upi_id_input")
                        )
                        OutlinedTextField(
                            value = ownerUpiName,
                            onValueChange = { ownerUpiName = it },
                            label = { Text("Payee Display Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (previewQr != null) {
                            Image(
                                bitmap = previewQr.asImageBitmap(),
                                contentDescription = "UPI QR Preview",
                                modifier = Modifier.size(110.dp).align(Alignment.CenterHorizontally)
                            )
                        }
                    }
                }
            }

            item {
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
                                maxStaffDiscountPercent = (maxStaffDiscount.toIntOrNull() ?: 10).coerceIn(0, 100),
                                autoLockMinutes = (autoLockMinutes.toIntOrNull() ?: 5).coerceIn(0, 120),
                                ownerUpiId = ownerUpiId.trim(),
                                ownerUpiName = ownerUpiName.trim()
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("save_settings_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Shop Settings")
                }
            }

            // Owner & Staff PIN Management
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Owner & Staff PIN Management (PBKDF2)", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        OutlinedTextField(
                            value = currentOwnerPin,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) currentOwnerPin = it },
                            label = { Text("Current Owner PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newOwnerPin,
                                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) newOwnerPin = it },
                                label = { Text("New Owner PIN") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = confirmOwnerPin,
                                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmOwnerPin = it },
                                label = { Text("Confirm") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onUpdateOwnerPin(currentOwnerPin, newOwnerPin, confirmOwnerPin)
                                currentOwnerPin = ""; newOwnerPin = ""; confirmOwnerPin = ""
                            },
                            enabled = currentOwnerPin.length >= 4 && newOwnerPin.length >= 4,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text("Update Owner PIN") }

                        HorizontalDivider()

                        OutlinedTextField(
                            value = newStaffPin,
                            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) newStaffPin = it },
                            label = { Text("Staff PIN (leave blank to clear)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                onUpdateStaffPin(newStaffPin)
                                newStaffPin = ""
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text(if (newStaffPin.isBlank()) "Clear Staff PIN" else "Save Staff PIN") }
                    }
                }
            }

            // Local JSON Backup & Restore
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Offline JSON Backup & Restore", style = MaterialTheme.typography.titleMedium, color = ShopMaroon)
                        Text(
                            if (lastBackupMillis > 0L) "Last backup: ${sdf.format(Date(lastBackupMillis))}"
                            else "No manual backup taken yet on this phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                exportJsonLauncher.launch("shree_sai_backup_$stamp.json")
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("export_backup_json_button")
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(s.backupNowButton)
                        }
                        OutlinedButton(
                            onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/plain")) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("restore_backup_json_button")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(s.restoreBackupButton)
                        }
                        if (!backupStatus.isNullOrBlank()) {
                            Text(backupStatus!!, style = MaterialTheme.typography.bodySmall, color = EmeraldPaid)
                        }
                    }
                }
            }
        }
    }

    pendingRestoreJson?.let { raw ->
        AlertDialog(
            onDismissRequest = { pendingRestoreJson = null },
            title = { Text(s.restoreWarningTitle) },
            text = { Text(s.restoreWarningMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreBackupJson(raw)
                        pendingRestoreJson = null
                        backupStatus = "Backup restore completed."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonUdari)
                ) { Text(s.confirmRestoreButton) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreJson = null }) { Text(s.cancelButton) }
            }
        )
    }
}
