package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "shree_sai_prefs")

class LocalPreferences(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        val KEY_ACTIVE_SHOP_ID = stringPreferencesKey("active_shop_id")
        val KEY_DEVICE_CODE = stringPreferencesKey("device_code")
        val KEY_LAST_BACKUP_MILLIS = longPreferencesKey("last_backup_millis")
        val KEY_SHOP_QR_URI = stringPreferencesKey("shop_qr_uri")
        val KEY_PRODUCT_IMAGES_JSON = stringPreferencesKey("product_images_json")
        val KEY_PIN_LOCK_ENABLED = booleanPreferencesKey("pin_lock_enabled")
        val KEY_INVOICE_COUNTER = longPreferencesKey("invoice_counter")
        val KEY_SCANNED_UPI_ID = stringPreferencesKey("scanned_upi_id")
        val KEY_SCANNED_UPI_NAME = stringPreferencesKey("scanned_upi_name")
    }

    val activeShopId: Flow<String> = context.dataStore.data.map { it[KEY_ACTIVE_SHOP_ID] ?: "" }
    val deviceCode: Flow<String> = context.dataStore.data.map { it[KEY_DEVICE_CODE] ?: "D1" }
    val lastBackupMillis: Flow<Long> = context.dataStore.data.map { it[KEY_LAST_BACKUP_MILLIS] ?: 0L }
    val shopQrUri: Flow<String> = context.dataStore.data.map { it[KEY_SHOP_QR_URI] ?: "" }
    val pinLockEnabled: Flow<Boolean> = context.dataStore.data.map { it[KEY_PIN_LOCK_ENABLED] ?: false }
    val scannedUpiInfo: Flow<Pair<String, String>> = context.dataStore.data.map {
        (it[KEY_SCANNED_UPI_ID] ?: "") to (it[KEY_SCANNED_UPI_NAME] ?: "")
    }

    val productImagesMap: Flow<Map<String, String>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_PRODUCT_IMAGES_JSON].orEmpty()
        if (raw.isBlank()) emptyMap()
        else runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    suspend fun setActiveShopId(shopId: String) {
        context.dataStore.edit { it[KEY_ACTIVE_SHOP_ID] = shopId }
    }

    suspend fun setDeviceCode(code: String) {
        context.dataStore.edit { it[KEY_DEVICE_CODE] = code }
    }

    suspend fun setLastBackupMillis(millis: Long) {
        context.dataStore.edit { it[KEY_LAST_BACKUP_MILLIS] = millis }
    }

    suspend fun setShopQrUri(uri: String) {
        context.dataStore.edit { it[KEY_SHOP_QR_URI] = uri }
    }

    suspend fun setScannedUpiInfo(upiId: String, payeeName: String) {
        context.dataStore.edit {
            it[KEY_SCANNED_UPI_ID] = upiId.trim()
            if (payeeName.isNotBlank()) it[KEY_SCANNED_UPI_NAME] = payeeName.trim()
        }
    }

    suspend fun setPinLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_PIN_LOCK_ENABLED] = enabled }
    }

    suspend fun setProductImageUri(productId: String, uri: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_PRODUCT_IMAGES_JSON].orEmpty().let {
                if (it.isBlank()) emptyMap()
                else runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrDefault(emptyMap())
            }.toMutableMap()
            if (uri.isBlank()) current.remove(productId) else current[productId] = uri
            prefs[KEY_PRODUCT_IMAGES_JSON] = json.encodeToString(current)
        }
    }

    suspend fun nextInvoiceSeq(): Long {
        var next = 1L
        context.dataStore.edit { prefs ->
            val cur = prefs[KEY_INVOICE_COUNTER] ?: 0L
            next = cur + 1L
            prefs[KEY_INVOICE_COUNTER] = next
        }
        return next
    }
}
