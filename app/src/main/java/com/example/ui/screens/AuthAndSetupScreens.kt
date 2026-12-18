package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.TempleGold

@Composable
fun OwnerPinSetupScreen(
    onSetupPins: (ownerPin: String, confirmPin: String, staffPin: String) -> Unit,
    onToggleLanguage: () -> Unit
) {
    val s = LocalAppStrings.current
    var ownerPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var staffPin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                onClick = onToggleLanguage,
                modifier = Modifier.heightIn(min = 48.dp).testTag("setup_language_toggle")
            ) {
                Icon(Icons.Default.Translate, contentDescription = s.languageToggleLabel, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.languageToggleLabel, fontWeight = FontWeight.SemiBold)
            }
        }

        Image(
            painter = painterResource(R.drawable.shop_logo),
            contentDescription = s.shopSubtitle,
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(IvoryBackground),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = s.appTitle,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = s.shopSubtitle,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(20.dp))
        Card(
            modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(s.setupOwnerPinTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Text(
                    s.setupOwnerPinSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = ownerPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) ownerPin = it },
                    label = { Text(s.ownerPinLabel) },
                    singleLine = true,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    trailingIcon = {
                        IconButton(onClick = { showPin = !showPin }) {
                            Icon(
                                if (showPin) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle PIN visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("setup_owner_pin_input")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) confirmPin = it },
                    label = { Text(s.confirmOwnerPinLabel) },
                    singleLine = true,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("setup_confirm_pin_input")
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                OutlinedTextField(
                    value = staffPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) staffPin = it },
                    label = { Text(s.optionalStaffPinLabel) },
                    supportingText = { Text(s.optionalStaffPinHint) },
                    singleLine = true,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("setup_staff_pin_input")
                )

                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { onSetupPins(ownerPin, confirmPin, staffPin) },
                    enabled = ownerPin.length >= 4 && confirmPin.length >= 4,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("setup_save_pins_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.LockOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(s.savePinsAndStart, fontWeight = FontWeight.Bold)
                }

                AssistChip(
                    onClick = {},
                    enabled = false,
                    label = { Text(s.offlineBadge, style = MaterialTheme.typography.labelMedium) },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

@Composable
fun ShopLockScreen(
    hasStaffPin: Boolean,
    onUnlock: (String) -> Unit,
    onToggleLanguage: () -> Unit
) {
    val s = LocalAppStrings.current
    var pin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        TempleGold.copy(alpha = 0.28f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(
                onClick = onToggleLanguage,
                modifier = Modifier.heightIn(min = 48.dp).testTag("lock_language_toggle")
            ) {
                Icon(Icons.Default.Translate, contentDescription = s.languageToggleLabel, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.languageToggleLabel, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(16.dp))
        Image(
            painter = painterResource(R.drawable.shop_logo),
            contentDescription = s.shopSubtitle,
            modifier = Modifier.size(92.dp).clip(CircleShape).background(IvoryBackground),
            contentScale = ContentScale.Crop
        )
        Spacer(Modifier.height(16.dp))
        Text(
            s.lockScreenTitle,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            s.lockScreenSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth().widthIn(max = 400.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin = it },
                    label = { Text(s.enterPinLabel) },
                    singleLine = true,
                    visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    trailingIcon = {
                        IconButton(onClick = { showPin = !showPin }) {
                            Icon(
                                if (showPin) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Toggle PIN visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("lock_pin_input")
                )
                Button(
                    onClick = {
                        onUnlock(pin)
                        pin = ""
                    },
                    enabled = pin.length >= 4,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("lock_unlock_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.LockOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(s.unlockButton, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = if (hasStaffPin) s.staffPinConfiguredHint else s.ownerOnlyHint,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
