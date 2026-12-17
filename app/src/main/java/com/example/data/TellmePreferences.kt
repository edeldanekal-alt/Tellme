package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.tellmeDataStore by preferencesDataStore(name = "tellme_settings_prefs")

enum class TellmeRingtone(val id: String, val label: String, val description: String) {
    CHIME("chime", "Tellme Chime", "Nada pesan klasik Tellme yang cerah"),
    CALL_CLASSIC("call_classic", "Dering Klasik", "Nada dering telepon klasik untuk panggilan VoIP"),
    CRYSTAL("crystal", "Kristal", "Dentingan kristal tiga nada"),
    DOVE("dove", "Kicau Merpati", "Alunan ringan khas merpati Tellme"),
    SOFT("soft", "Nada Lembut", "Lonceng lembut dan tenang"),
    SILENT("silent", "Hening / Senyap", "Notifikasi masuk tanpa suara ringtone");

    companion object {
        val DEFAULT_MESSAGE: TellmeRingtone = CHIME
        val DEFAULT_CALL: TellmeRingtone = CALL_CLASSIC

        fun fromId(id: String?, default: TellmeRingtone = DEFAULT_MESSAGE): TellmeRingtone {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: default
        }
    }
}

enum class AppThemeMode(val id: String, val label: String) {
    DEFAULT("default", "Default (Glass Glossy Green)"),
    DARK("dark", "Dark (Mode Gelap)");

    companion object {
        fun fromId(id: String?): AppThemeMode {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DEFAULT
        }
    }
}

enum class AppLockMode(val id: String, val label: String) {
    PIN_6("pin_6", "PIN 6 Digit"),
    PASSWORD("password", "Password");

    companion object {
        fun fromId(id: String?): AppLockMode {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: PIN_6
        }
    }
}

data class AppLockConfig(
    val enabled: Boolean = false,
    val mode: AppLockMode = AppLockMode.PIN_6,
    val salt: String = "",
    val secretHash: String = ""
)

class TellmePreferences(private val context: Context) {
    private val keyMessageRingtone = stringPreferencesKey("incoming_ringtone_id")
    private val keyCallRingtone = stringPreferencesKey("incoming_call_ringtone_id")
    private val keyTheme = stringPreferencesKey("app_theme_mode")
    private val keyLockEnabled = booleanPreferencesKey("app_lock_enabled")
    private val keyLockMode = stringPreferencesKey("app_lock_mode")
    private val keyLockSalt = stringPreferencesKey("app_lock_salt")
    private val keyLockHash = stringPreferencesKey("app_lock_hash")
    private val keyLastBackupMillis = longPreferencesKey("gdrive_last_backup_millis")
    private val keyExplicitSignedOut = booleanPreferencesKey("explicit_signed_out")

    private fun hiddenMessagesKey(uid: String) =
        stringSetPreferencesKey("hidden_msgs_${uid.ifBlank { "anon" }}")

    val selectedRingtoneFlow: Flow<TellmeRingtone> = context.tellmeDataStore.data.map { prefs ->
        TellmeRingtone.fromId(prefs[keyMessageRingtone], TellmeRingtone.DEFAULT_MESSAGE)
    }

    val selectedCallRingtoneFlow: Flow<TellmeRingtone> = context.tellmeDataStore.data.map { prefs ->
        TellmeRingtone.fromId(prefs[keyCallRingtone], TellmeRingtone.DEFAULT_CALL)
    }

    val themeModeFlow: Flow<AppThemeMode> = context.tellmeDataStore.data.map { prefs ->
        AppThemeMode.fromId(prefs[keyTheme])
    }

    val appLockConfigFlow: Flow<AppLockConfig> = context.tellmeDataStore.data.map { prefs ->
        val enabled = prefs[keyLockEnabled] ?: false
        val salt = prefs[keyLockSalt].orEmpty()
        val hash = prefs[keyLockHash].orEmpty()
        AppLockConfig(
            enabled = enabled && salt.isNotBlank() && hash.isNotBlank(),
            mode = AppLockMode.fromId(prefs[keyLockMode]),
            salt = salt,
            secretHash = hash
        )
    }

    val lastBackupMillisFlow: Flow<Long> = context.tellmeDataStore.data.map { prefs ->
        prefs[keyLastBackupMillis] ?: 0L
    }

    fun hiddenMessageIdsFlow(uid: String): Flow<Set<String>> =
        context.tellmeDataStore.data.map { prefs ->
            prefs[hiddenMessagesKey(uid)] ?: emptySet()
        }

    suspend fun isExplicitlySignedOut(): Boolean {
        return runCatching {
            context.tellmeDataStore.data.first()[keyExplicitSignedOut] ?: false
        }.getOrDefault(false)
    }

    suspend fun setExplicitSignedOut(signedOut: Boolean) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyExplicitSignedOut] = signedOut
        }
    }

    suspend fun setRingtone(ringtone: TellmeRingtone) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyMessageRingtone] = ringtone.id
        }
    }

    suspend fun setCallRingtone(ringtone: TellmeRingtone) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyCallRingtone] = ringtone.id
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyTheme] = mode.id
        }
    }

    suspend fun setAppLock(mode: AppLockMode, salt: String, secretHash: String) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyLockEnabled] = true
            prefs[keyLockMode] = mode.id
            prefs[keyLockSalt] = salt
            prefs[keyLockHash] = secretHash
        }
    }

    suspend fun disableAppLock() {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyLockEnabled] = false
            prefs.remove(keyLockSalt)
            prefs.remove(keyLockHash)
        }
    }

    suspend fun hideMessageForUser(uid: String, messageId: String) {
        if (messageId.isBlank()) return
        context.tellmeDataStore.edit { prefs ->
            val key = hiddenMessagesKey(uid)
            val existing = prefs[key] ?: emptySet()
            prefs[key] = existing + messageId
        }
    }

    suspend fun hideMessagesForUser(uid: String, messageIds: Set<String>) {
        if (messageIds.isEmpty()) return
        context.tellmeDataStore.edit { prefs ->
            val key = hiddenMessagesKey(uid)
            val existing = prefs[key] ?: emptySet()
            prefs[key] = existing + messageIds
        }
    }

    suspend fun setLastBackupMillis(millis: Long) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyLastBackupMillis] = millis
        }
    }
}
