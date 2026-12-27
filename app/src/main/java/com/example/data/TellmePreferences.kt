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

import org.json.JSONArray
import org.json.JSONObject

private val Context.tellmeDataStore by preferencesDataStore(name = "tellme_settings_prefs")

enum class RingtoneCategory {
    MESSAGE,
    CALL,
    BOTH
}

data class CustomRingtoneItem(
    val id: String,
    val name: String,
    val filePath: String,
    val isForCall: Boolean
)

enum class TellmeRingtone(
    val id: String,
    val label: String,
    val description: String,
    val category: RingtoneCategory = RingtoneCategory.BOTH
) {
    CHIME("chime", "Tellme Chime", "Nada pesan klasik Tellme yang cerah", RingtoneCategory.MESSAGE),
    AURORA("aurora", "Aurora Spark", "Arpeggio modern yang jernih dan ringan", RingtoneCategory.MESSAGE),
    BUBBLE("bubble", "Crystal Pop", "Dentingan pop dua nada yang segar", RingtoneCategory.MESSAGE),
    HARMONY("harmony", "Morning Dew", "Akor hangat lembut untuk pesan masuk", RingtoneCategory.MESSAGE),
    CALL_CLASSIC("call_classic", "Dering Klasik", "Nada dering telepon klasik untuk panggilan VoIP", RingtoneCategory.CALL),
    CALL_DIGITAL("call_digital", "Modern Ring", "Dering telepon digital modern berirama", RingtoneCategory.CALL),
    CALL_MARIMBA("call_marimba", "Marimba Melody", "Melodi marimba ceria untuk suara & video call", RingtoneCategory.CALL),
    CALL_GALAXY("call_galaxy", "Crystal Pulse", "Nada dering kristal elegan bertempo stabil", RingtoneCategory.CALL),
    CRYSTAL("crystal", "Kristal", "Dentingan kristal tiga nada", RingtoneCategory.BOTH),
    DOVE("dove", "Kicau Merpati", "Alunan ringan khas merpati Tellme", RingtoneCategory.BOTH),
    SOFT("soft", "Nada Lembut", "Lonceng lembut dan tenang", RingtoneCategory.BOTH),
    SILENT("silent", "Hening / Senyap", "Notifikasi masuk tanpa suara ringtone", RingtoneCategory.BOTH);

    companion object {
        val DEFAULT_MESSAGE: TellmeRingtone = CHIME
        val DEFAULT_CALL: TellmeRingtone = CALL_CLASSIC

        val MESSAGE_OPTIONS: List<TellmeRingtone>
            get() = entries.filter { it.category == RingtoneCategory.MESSAGE || it.category == RingtoneCategory.BOTH }

        val CALL_OPTIONS: List<TellmeRingtone>
            get() = entries.filter { it.category == RingtoneCategory.CALL || it.category == RingtoneCategory.BOTH }

        fun fromId(id: String?, default: TellmeRingtone = DEFAULT_MESSAGE): TellmeRingtone {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: default
        }
    }
}

enum class AppThemeMode(val id: String, val label: String) {
    DEFAULT("default", "Default (Glass Glossy Green)"),
    DARK("dark", "Dark Crystal Glossy Modern");

    companion object {
        fun fromId(id: String?): AppThemeMode {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DEFAULT
        }
    }
}

enum class ChatBackgroundStyle(
    val id: String,
    val label: String,
    val description: String,
    val isDarkArtwork: Boolean = false
) {
    DEFAULT("default", "Polos Bawaan", "Kanvas kaca lembut khas Tellme", false),
    PLAIN_WHITE("plain_white", "Putih Polos", "Latar belakang putih bersih minimalis", false),
    CRYSTAL_MIST("crystal_mist", "Crystal Mist", "Faset kristal mint & biru es lembut", false),
    AURORA_SILK("aurora_silk", "Aurora Silk", "Gelombang sutra pastel cyan & hijau laut", false),
    BOTANICAL_DEW("botanical_dew", "Botanical Dew", "Siluet daun sage lembut bernuansa teduh", false),
    SUNSET_PEARL("sunset_pearl", "Sunset Pearl", "Kabut mutiara lavender & krem lembut", false),
    OBSIDIAN_NEBULA("obsidian_nebula", "Obsidian Crystal", "Prisma kristal gelap mewah kontras tinggi", true);

    companion object {
        val WALLPAPER_CHOICES: List<ChatBackgroundStyle> = listOf(
            PLAIN_WHITE,
            CRYSTAL_MIST,
            AURORA_SILK,
            BOTANICAL_DEW,
            SUNSET_PEARL,
            OBSIDIAN_NEBULA
        )

        fun fromId(id: String?): ChatBackgroundStyle {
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
    private val keyCustomRingtones = stringPreferencesKey("custom_ringtones_json")
    private val keySelectedCustomMessageRingtoneId = stringPreferencesKey("selected_custom_msg_ringtone_id")
    private val keySelectedCustomCallRingtoneId = stringPreferencesKey("selected_custom_call_ringtone_id")
    private val keyTheme = stringPreferencesKey("app_theme_mode")
    private val keyChatBg = stringPreferencesKey("chat_background_style")
    private val keyLockEnabled = booleanPreferencesKey("app_lock_enabled")
    private val keyLockMode = stringPreferencesKey("app_lock_mode")
    private val keyLockSalt = stringPreferencesKey("app_lock_salt")
    private val keyLockHash = stringPreferencesKey("app_lock_hash")
    private val keyLastBackupMillis = longPreferencesKey("gdrive_last_backup_millis")
    private val keyExplicitSignedOut = booleanPreferencesKey("explicit_signed_out")
    private val keySparkleMode = booleanPreferencesKey("sparkle_mode_enabled")
    private val keyVibrateEnabled = booleanPreferencesKey("notif_vibrate_enabled")
    private val keyLastActiveUid = stringPreferencesKey("last_active_uid")

    private fun hiddenMessagesKey(uid: String) =
        stringSetPreferencesKey("hidden_msgs_${uid.ifBlank { "anon" }}")

    private fun hiddenRecentChatsKey(uid: String) =
        stringSetPreferencesKey("hidden_recent_chats_${uid.ifBlank { "anon" }}")

    private fun pinnedChatsOrderKey(uid: String) =
        stringPreferencesKey("pinned_chats_order_${uid.ifBlank { "anon" }}")

    private fun savedMediaUrisKey(uid: String, friendUid: String) =
        stringSetPreferencesKey("saved_media_${uid.ifBlank { "anon" }}_${friendUid.ifBlank { "none" }}")

    private fun parseCustomRingtones(raw: String?): List<CustomRingtoneItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    val path = obj.optString("filePath").trim()
                    if (id.isNotBlank() && path.isNotBlank()) {
                        add(
                            CustomRingtoneItem(
                                id = id,
                                name = name.ifBlank { "Nada Kustom" },
                                filePath = path,
                                isForCall = obj.optBoolean("isForCall", false)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeCustomRingtones(list: List<CustomRingtoneItem>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("filePath", item.filePath)
                    put("isForCall", item.isForCall)
                }
            )
        }
        return arr.toString()
    }

    val selectedRingtoneFlow: Flow<TellmeRingtone> = context.tellmeDataStore.data.map { prefs ->
        TellmeRingtone.fromId(prefs[keyMessageRingtone], TellmeRingtone.DEFAULT_MESSAGE)
    }

    val selectedCallRingtoneFlow: Flow<TellmeRingtone> = context.tellmeDataStore.data.map { prefs ->
        TellmeRingtone.fromId(prefs[keyCallRingtone], TellmeRingtone.DEFAULT_CALL)
    }

    val customRingtonesFlow: Flow<List<CustomRingtoneItem>> = context.tellmeDataStore.data.map { prefs ->
        parseCustomRingtones(prefs[keyCustomRingtones])
    }

    val selectedCustomMessageRingtoneIdFlow: Flow<String> = context.tellmeDataStore.data.map { prefs ->
        prefs[keySelectedCustomMessageRingtoneId].orEmpty()
    }

    val selectedCustomCallRingtoneIdFlow: Flow<String> = context.tellmeDataStore.data.map { prefs ->
        prefs[keySelectedCustomCallRingtoneId].orEmpty()
    }

    suspend fun getSelectedCustomMessageRingtonePath(): String? {
        return runCatching {
            val prefs = context.tellmeDataStore.data.first()
            val selId = prefs[keySelectedCustomMessageRingtoneId].orEmpty()
            if (selId.isBlank()) return@runCatching null
            parseCustomRingtones(prefs[keyCustomRingtones])
                .firstOrNull { it.id == selId && !it.isForCall }
                ?.filePath
        }.getOrNull()
    }

    suspend fun getSelectedCustomCallRingtonePath(): String? {
        return runCatching {
            val prefs = context.tellmeDataStore.data.first()
            val selId = prefs[keySelectedCustomCallRingtoneId].orEmpty()
            if (selId.isBlank()) return@runCatching null
            parseCustomRingtones(prefs[keyCustomRingtones])
                .firstOrNull { it.id == selId && it.isForCall }
                ?.filePath
        }.getOrNull()
    }

    val themeModeFlow: Flow<AppThemeMode> = context.tellmeDataStore.data.map { prefs ->
        AppThemeMode.fromId(prefs[keyTheme])
    }

    val chatBackgroundFlow: Flow<ChatBackgroundStyle> = context.tellmeDataStore.data.map { prefs ->
        ChatBackgroundStyle.fromId(prefs[keyChatBg])
    }

    val sparkleModeFlow: Flow<Boolean> = context.tellmeDataStore.data.map { prefs ->
        prefs[keySparkleMode] ?: false
    }

    val vibrateEnabledFlow: Flow<Boolean> = context.tellmeDataStore.data.map { prefs ->
        prefs[keyVibrateEnabled] ?: true
    }

    fun pinnedChatOrderFlow(uid: String): Flow<List<String>> =
        context.tellmeDataStore.data.map { prefs ->
            prefs[pinnedChatsOrderKey(uid)]
                .orEmpty()
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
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

    suspend fun getHiddenMessageIdsSnapshot(uid: String): Set<String> {
        return runCatching {
            context.tellmeDataStore.data.first()[hiddenMessagesKey(uid)] ?: emptySet()
        }.getOrDefault(emptySet())
    }

    fun hiddenRecentChatUidsFlow(uid: String): Flow<Set<String>> =
        context.tellmeDataStore.data.map { prefs ->
            prefs[hiddenRecentChatsKey(uid)] ?: emptySet()
        }

    suspend fun getHiddenRecentChatUidsSnapshot(uid: String): Set<String> {
        return runCatching {
            context.tellmeDataStore.data.first()[hiddenRecentChatsKey(uid)] ?: emptySet()
        }.getOrDefault(emptySet())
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
            prefs[keySelectedCustomMessageRingtoneId] = ""
        }
    }

    suspend fun setCallRingtone(ringtone: TellmeRingtone) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyCallRingtone] = ringtone.id
            prefs[keySelectedCustomCallRingtoneId] = ""
        }
    }

    suspend fun addCustomRingtone(item: CustomRingtoneItem, selectImmediately: Boolean = true) {
        context.tellmeDataStore.edit { prefs ->
            val current = parseCustomRingtones(prefs[keyCustomRingtones])
            val updated = (current.filterNot { it.id == item.id }) + item
            prefs[keyCustomRingtones] = encodeCustomRingtones(updated)
            if (selectImmediately) {
                if (item.isForCall) {
                    prefs[keySelectedCustomCallRingtoneId] = item.id
                } else {
                    prefs[keySelectedCustomMessageRingtoneId] = item.id
                }
            }
        }
    }

    suspend fun selectCustomMessageRingtone(id: String) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keySelectedCustomMessageRingtoneId] = id
        }
    }

    suspend fun selectCustomCallRingtone(id: String) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keySelectedCustomCallRingtoneId] = id
        }
    }

    suspend fun deleteCustomRingtone(id: String): CustomRingtoneItem? {
        var removed: CustomRingtoneItem? = null
        context.tellmeDataStore.edit { prefs ->
            val current = parseCustomRingtones(prefs[keyCustomRingtones])
            removed = current.firstOrNull { it.id == id }
            val updated = current.filterNot { it.id == id }
            prefs[keyCustomRingtones] = encodeCustomRingtones(updated)
            if (prefs[keySelectedCustomMessageRingtoneId] == id) {
                prefs[keySelectedCustomMessageRingtoneId] = ""
            }
            if (prefs[keySelectedCustomCallRingtoneId] == id) {
                prefs[keySelectedCustomCallRingtoneId] = ""
            }
        }
        return removed
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyTheme] = mode.id
        }
    }

    suspend fun setChatBackground(style: ChatBackgroundStyle) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyChatBg] = style.id
        }
    }

    suspend fun setSparkleMode(enabled: Boolean) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keySparkleMode] = enabled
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

    suspend fun hideRecentChatsForUser(uid: String, friendUids: Set<String>) {
        if (friendUids.isEmpty()) return
        context.tellmeDataStore.edit { prefs ->
            val key = hiddenRecentChatsKey(uid)
            val existing = prefs[key] ?: emptySet()
            prefs[key] = existing + friendUids
        }
    }

    suspend fun unhideRecentChatForUser(uid: String, friendUid: String) {
        if (friendUid.isBlank()) return
        context.tellmeDataStore.edit { prefs ->
            val key = hiddenRecentChatsKey(uid)
            val existing = prefs[key] ?: emptySet()
            if (friendUid in existing) {
                prefs[key] = existing - friendUid
            }
        }
    }

    suspend fun setLastBackupMillis(millis: Long) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyLastBackupMillis] = millis
        }
    }

    suspend fun setVibrateEnabled(enabled: Boolean) {
        context.tellmeDataStore.edit { prefs ->
            prefs[keyVibrateEnabled] = enabled
        }
    }

    suspend fun setLastActiveUid(uid: String) {
        context.tellmeDataStore.edit { prefs ->
            if (uid.isBlank()) prefs.remove(keyLastActiveUid)
            else prefs[keyLastActiveUid] = uid
        }
    }

    suspend fun getLastActiveUid(): String {
        return runCatching {
            context.tellmeDataStore.data.first()[keyLastActiveUid].orEmpty()
        }.getOrDefault("")
    }

    suspend fun getPinnedChatOrderSnapshot(uid: String): List<String> {
        return runCatching {
            context.tellmeDataStore.data.first()[pinnedChatsOrderKey(uid)]
                .orEmpty()
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        }.getOrDefault(emptyList())
    }

    suspend fun savePinnedChatOrder(uid: String, orderedFriendUids: List<String>) {
        val clean = orderedFriendUids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        context.tellmeDataStore.edit { prefs ->
            if (clean.isEmpty()) prefs.remove(pinnedChatsOrderKey(uid))
            else prefs[pinnedChatsOrderKey(uid)] = clean.joinToString(",")
        }
    }

    suspend fun recordSavedMediaUri(uid: String, friendUid: String, uriString: String) {
        if (uid.isBlank() || friendUid.isBlank() || uriString.isBlank()) return
        context.tellmeDataStore.edit { prefs ->
            val key = savedMediaUrisKey(uid, friendUid)
            val existing = prefs[key] ?: emptySet()
            prefs[key] = existing + uriString
        }
    }

    suspend fun getAndClearSavedMediaUris(uid: String, friendUid: String): Set<String> {
        if (uid.isBlank() || friendUid.isBlank()) return emptySet()
        val key = savedMediaUrisKey(uid, friendUid)
        val existing = runCatching {
            context.tellmeDataStore.data.first()[key] ?: emptySet()
        }.getOrDefault(emptySet())
        if (existing.isNotEmpty()) {
            context.tellmeDataStore.edit { prefs -> prefs.remove(key) }
        }
        return existing
    }
}
