package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.tellmeDataStore by preferencesDataStore(name = "tellme_settings_prefs")

enum class TellmeRingtone(val id: String, val label: String, val description: String) {
    CHIME("chime", "Tellme Chime", "Nada dering klasik Tellme yang cerah"),
    CRYSTAL("crystal", "Kristal", "Dentingan kristal tiga nada"),
    DOVE("dove", "Kicau Merpati", "Alunan ringan khas merpati Tellme"),
    SOFT("soft", "Nada Lembut", "Lonceng lembut dan tenang"),
    SILENT("silent", "Hening / Senyap", "Notifikasi masuk tanpa suara ringtone");

    companion object {
        fun fromId(id: String?): TellmeRingtone {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CHIME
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

class TellmePreferences(private val context: Context) {
    private val keyRingtone = stringPreferencesKey("incoming_ringtone_id")
    private val keyTheme = stringPreferencesKey("app_theme_mode")

    val selectedRingtoneFlow: Flow<TellmeRingtone> = context.tellmeDataStore.data.map { prefs ->
        TellmeRingtone.fromId(prefs[keyRingtone])
    }

    val themeModeFlow: Flow<AppThemeMode> = context.tellmeDataStore.data.map { prefs ->
        AppThemeMode.fromId(prefs[keyTheme])
    }

    suspend fun setRingtone(ringtone: TellmeRingtone) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyRingtone] = ringtone.id
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyTheme] = mode.id
        }
    }
}
