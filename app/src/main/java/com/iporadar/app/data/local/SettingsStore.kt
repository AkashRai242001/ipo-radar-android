package com.iporadar.app.data.local

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.iporadar.app.domain.ScanFrequency
import com.iporadar.app.domain.ScanSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ipo_radar_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val ENCRYPTED_GEMINI_KEY = stringPreferencesKey("enc_gemini_api_key")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val CUSTOM_MODEL = stringPreferencesKey("custom_model")
        val USE_PAID_SEARCH = booleanPreferencesKey("use_paid_search_grounding")
        val AUTO_SCAN_ENABLED = booleanPreferencesKey("auto_scan_enabled")
        val SCAN_FREQUENCY = stringPreferencesKey("scan_frequency")
        val INCLUDE_SME = booleanPreferencesKey("include_sme")
        val NOTIFY_ALL_VERDICTS = booleanPreferencesKey("notify_all_verdicts")
        val MAX_SLOTS = intPreferencesKey("max_slots")
    }

    private val aead: Aead? by lazy {
        runCatching {
            AeadConfig.register()
            val handle = AndroidKeysetManager.Builder()
                .withSharedPref(
                    context.applicationContext,
                    "ipo_radar_tink_keyset",
                    "ipo_radar_tink_keyset_prefs"
                )
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .withMasterKeyUri("android-keystore://ipo_radar_master_key")
                .build()
                .keysetHandle
            handle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        }.getOrNull()
    }

    val settingsFlow: Flow<ScanSettings> = context.dataStore.data.map { prefs ->
        val encrypted = prefs[Keys.ENCRYPTED_GEMINI_KEY] ?: ""
        val apiKey = decrypt(encrypted)
        ScanSettings(
            geminiApiKey = apiKey,
            geminiModel = prefs[Keys.GEMINI_MODEL] ?: ScanSettings.DEFAULT_GEMINI_MODEL,
            customModel = prefs[Keys.CUSTOM_MODEL] ?: "",
            usePaidSearchGrounding = prefs[Keys.USE_PAID_SEARCH] ?: false,
            autoScanEnabled = prefs[Keys.AUTO_SCAN_ENABLED] ?: true,
            scanFrequency = ScanFrequency.fromId(prefs[Keys.SCAN_FREQUENCY]),
            includeSme = prefs[Keys.INCLUDE_SME] ?: false,
            notifyAllVerdicts = prefs[Keys.NOTIFY_ALL_VERDICTS] ?: true,
            maxSlots = prefs[Keys.MAX_SLOTS] ?: 2
        )
    }

    suspend fun getSettings(): ScanSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (ScanSettings) -> ScanSettings) {
        val current = getSettings()
        val updated = transform(current)
        val encryptedKey = if (updated.geminiApiKey.isBlank()) "" else encrypt(updated.geminiApiKey.trim())
        context.dataStore.edit { prefs ->
            prefs[Keys.ENCRYPTED_GEMINI_KEY] = encryptedKey
            prefs[Keys.GEMINI_MODEL] = updated.geminiModel
            prefs[Keys.CUSTOM_MODEL] = updated.customModel.trim()
            prefs[Keys.USE_PAID_SEARCH] = updated.usePaidSearchGrounding
            prefs[Keys.AUTO_SCAN_ENABLED] = updated.autoScanEnabled
            prefs[Keys.SCAN_FREQUENCY] = updated.scanFrequency.id
            prefs[Keys.INCLUDE_SME] = updated.includeSme
            prefs[Keys.NOTIFY_ALL_VERDICTS] = updated.notifyAllVerdicts
            prefs[Keys.MAX_SLOTS] = updated.maxSlots.coerceIn(1, 5)
        }
    }

    private fun encrypt(plain: String): String {
        val cipher = aead ?: return ""
        val encrypted = cipher.encrypt(plain.toByteArray(Charsets.UTF_8), AAD)
        return Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        if (encoded.isBlank()) return ""
        val cipher = aead ?: return ""
        return runCatching {
            val bytes = Base64.decode(encoded, Base64.NO_WRAP)
            String(cipher.decrypt(bytes, AAD), Charsets.UTF_8)
        }.getOrDefault("")
    }

    companion object {
        private val AAD = "com.iporadar.app.gemini_key".toByteArray(Charsets.UTF_8)
    }
}
