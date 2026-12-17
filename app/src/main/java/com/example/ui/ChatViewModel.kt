package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppLockConfig
import com.example.data.AppLockMode
import com.example.data.AppThemeMode
import com.example.data.AttachmentType
import com.example.data.ChatAttachment
import com.example.data.ChatMessage
import com.example.data.FirebasePushIdDecoder
import com.example.data.ForwardPayload
import com.example.data.FriendRequest
import com.example.data.GoogleDriveBackupHelper
import com.example.data.MediaAttachmentHelper
import com.example.data.PrivateMessage
import com.example.data.TellmeCrypto
import com.example.data.TellmePreferences
import com.example.data.TellmeRepository
import com.example.data.TellmeRingtone
import com.example.data.TellmeUser
import com.example.data.VoipCallSession
import com.example.data.VoipCallStatus
import com.example.notifications.TellmeNotificationHelper
import com.example.notifications.TellmeSoundPlayer
import com.example.voip.TellmeVoipEngine
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class MainTab {
    CHATS,
    PUBLIC_CHAT,
    FRIENDS
}

data class TellmeUiState(
    val showSplash: Boolean = true,
    val isProfileLoading: Boolean = false,
    val currentUser: TellmeUser? = null,
    val showProfileCreatedBanner: Boolean = false,
    val profileLoadError: String? = null,
    val selectedTab: MainTab = MainTab.CHATS,
    val showMyProfile: Boolean = false,
    val showSettings: Boolean = false,
    val activePrivateFriend: TellmeUser? = null,

    // App Settings (DataStore)
    val selectedRingtone: TellmeRingtone = TellmeRingtone.DEFAULT_MESSAGE,
    val selectedCallRingtone: TellmeRingtone = TellmeRingtone.DEFAULT_CALL,
    val themeMode: AppThemeMode = AppThemeMode.DEFAULT,

    // App Lock (PIN 6 Digit / Password)
    val appLockConfig: AppLockConfig = AppLockConfig(),
    val isAppLocked: Boolean = false,
    val appLockError: String? = null,

    // Per-user hidden ("Delete for me") messages
    val hiddenMessageIds: Set<String> = emptySet(),

    // Google Drive Cloud Backup & Restore
    val isDriveBusy: Boolean = false,
    val driveStatusMessage: String? = null,
    val lastBackupMillis: Long = 0L,

    // Create profile form
    val isCreatingProfile: Boolean = false,
    val createProfileError: String? = null,

    // Profile actions
    val isUpdatingName: Boolean = false,
    val isUpdatingPhoto: Boolean = false,
    val isUpdatingStealth: Boolean = false,
    val profileActionMessage: String? = null,

    // Friends, Requests & Blocklist
    val friends: List<TellmeUser> = emptyList(),
    val incomingFriendRequests: List<FriendRequest> = emptyList(),
    val blockedUsers: List<TellmeUser> = emptyList(),
    val isLoadingFriends: Boolean = false,
    val addFriendInput: String = "",
    val isAddingFriend: Boolean = false,
    val addFriendFeedback: String? = null,
    val addFriendIsError: Boolean = false,
    val inspectedFriendProfile: TellmeUser? = null,

    // Forward & Toast Feedback
    val pendingForwardPayload: ForwardPayload? = null,
    val toastFeedback: String? = null,

    // VoIP Call State
    val activeCall: VoipCallSession? = null,
    val isCallMuted: Boolean = false,
    val isCallSpeakerOn: Boolean = false,

    // Public chat (chat-umum)
    val publicMessages: List<ChatMessage> = emptyList(),
    val publicMessageInput: String = "",
    val isSendingPublic: Boolean = false,
    val isInitialPublicLoading: Boolean = true,
    val isOnline: Boolean = true,
    val publicChatError: String? = null,

    // Private 1-on-1 chat
    val privateMessages: List<PrivateMessage> = emptyList(),
    val privateMessageInput: String = "",
    val isSendingPrivate: Boolean = false,
    val isInitialPrivateLoading: Boolean = false,
    val privateChatError: String? = null
)

class ChatViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: TellmeRepository = TellmeRepository(),
    private val preferences: TellmePreferences = TellmePreferences(application.applicationContext)
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(TellmeUiState())
    val uiState: StateFlow<TellmeUiState> = _uiState.asStateFlow()

    private val voipEngine = TellmeVoipEngine(application.applicationContext, repository)
    private var voipStartedCallId: String? = null

    private var pendingPublicMessages = listOf<ChatMessage>()
    private var pendingPrivateMessages = listOf<PrivateMessage>()
    private var activeAuthUid: String? = null
    private var hiddenMessagesJob: Job? = null
    private var appLockInitialized = false
    private var suppressNextBackgroundLock = false

    // Notification tracking sets (seeded on first fetch so old history does not notify)
    private var publicInitialized = false
    private val seenPublicIds = mutableSetOf<String>()
    private val initializedPrivateRooms = mutableSetOf<String>()
    private val seenPrivateIds = mutableMapOf<String, MutableSet<String>>()
    private val seenFriendRequestUids = mutableSetOf<String>()
    private var friendReqInitialized = false
    private var pollTick = 0

    init {
        TellmeNotificationHelper.ensureChannels(
            context = application.applicationContext,
            messageRingtone = TellmeRingtone.DEFAULT_MESSAGE,
            callRingtone = TellmeRingtone.DEFAULT_CALL
        )

        viewModelScope.launch {
            preferences.selectedRingtoneFlow.collect { ringtone ->
                _uiState.update { it.copy(selectedRingtone = ringtone) }
                TellmeNotificationHelper.ensureChannels(
                    context = getApplication<Application>().applicationContext,
                    messageRingtone = ringtone,
                    callRingtone = _uiState.value.selectedCallRingtone
                )
            }
        }

        viewModelScope.launch {
            preferences.selectedCallRingtoneFlow.collect { callRingtone ->
                _uiState.update { it.copy(selectedCallRingtone = callRingtone) }
                TellmeNotificationHelper.ensureChannels(
                    context = getApplication<Application>().applicationContext,
                    messageRingtone = _uiState.value.selectedRingtone,
                    callRingtone = callRingtone
                )
            }
        }

        viewModelScope.launch {
            preferences.themeModeFlow.collect { mode ->
                _uiState.update { it.copy(themeMode = mode) }
            }
        }

        viewModelScope.launch {
            preferences.appLockConfigFlow.collect { config ->
                _uiState.update { state ->
                    val shouldLock = if (!config.enabled) {
                        false
                    } else if (!appLockInitialized) {
                        true
                    } else {
                        state.isAppLocked
                    }
                    appLockInitialized = true
                    state.copy(
                        appLockConfig = config,
                        isAppLocked = shouldLock,
                        appLockError = if (!config.enabled) null else state.appLockError
                    )
                }
            }
        }

        viewModelScope.launch {
            preferences.lastBackupMillisFlow.collect { millis ->
                _uiState.update { it.copy(lastBackupMillis = millis) }
            }
        }

        viewModelScope.launch {
            delay(2100L)
            _uiState.update { it.copy(showSplash = false) }
        }

        // 2-second auto-refresh loop for chat-umum, private chat, friends, requests, VoIP & notifications
        viewModelScope.launch {
            while (isActive) {
                val state = _uiState.value
                val user = state.currentUser
                if (user != null && !state.showProfileCreatedBanner) {
                    pollTick++
                    refreshPublicMessages(user)

                    val privateFriend = state.activePrivateFriend
                    if (privateFriend != null) {
                        refreshPrivateMessages(user, privateFriend)
                    } else if (pollTick % 2 == 0) {
                        refreshFriendsAndRequests(user.uid)
                        checkFriendsPrivateNotifications(user, state.friends)
                    }

                    pollVoipCallState(user)
                }
                delay(2000L)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        voipEngine.stop()
        TellmeSoundPlayer.stopCallRingTone()
        TellmeSoundPlayer.stopPreview()
    }

    fun clearToastFeedback() {
        _uiState.update { it.copy(toastFeedback = null) }
    }

    fun onAuthUserChanged(firebaseUser: FirebaseUser?) {
        val newUid = firebaseUser?.uid
        if (newUid == null) {
            activeAuthUid = null
            hiddenMessagesJob?.cancel()
            hiddenMessagesJob = null
            voipEngine.stop()
            voipStartedCallId = null
            TellmeSoundPlayer.stopCallRingTone()
            pendingPublicMessages = emptyList()
            pendingPrivateMessages = emptyList()
            publicInitialized = false
            seenPublicIds.clear()
            initializedPrivateRooms.clear()
            seenPrivateIds.clear()
            friendReqInitialized = false
            seenFriendRequestUids.clear()
            _uiState.update { state ->
                TellmeUiState(
                    showSplash = state.showSplash,
                    selectedRingtone = state.selectedRingtone,
                    selectedCallRingtone = state.selectedCallRingtone,
                    themeMode = state.themeMode,
                    appLockConfig = state.appLockConfig,
                    isAppLocked = false,
                    lastBackupMillis = state.lastBackupMillis
                )
            }
            return
        }

        if (newUid == activeAuthUid && _uiState.value.currentUser != null) {
            return
        }
        activeAuthUid = newUid
        hiddenMessagesJob?.cancel()
        hiddenMessagesJob = viewModelScope.launch {
            preferences.hiddenMessageIdsFlow(newUid).collect { hiddenIds ->
                _uiState.update { it.copy(hiddenMessageIds = hiddenIds) }
            }
        }
        loadUserProfile(newUid)
    }

    fun retryLoadProfile(uid: String) {
        loadUserProfile(uid)
    }

    private fun loadUserProfile(uid: String) {
        _uiState.update {
            it.copy(
                isProfileLoading = true,
                profileLoadError = null
            )
        }
        viewModelScope.launch {
            val result = repository.fetchUserProfile(uid)
            result.fold(
                onSuccess = { profile ->
                    _uiState.update {
                        it.copy(
                            isProfileLoading = false,
                            currentUser = profile?.copy(isOnline = true),
                            showProfileCreatedBanner = false,
                            profileLoadError = null
                        )
                    }
                    if (profile != null) {
                        repository.updateStealthAndPresence(
                            uid = profile.uid,
                            isOnline = true,
                            stealthMode = profile.stealthMode
                        )
                        val remoteHidden = repository.fetchHiddenMessageIds(profile.uid).getOrNull()
                        if (!remoteHidden.isNullOrEmpty()) {
                            preferences.hideMessagesForUser(profile.uid, remoteHidden)
                        }
                        refreshFriendsAndRequests(profile.uid)
                        refreshPublicMessages(profile)
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isProfileLoading = false,
                            profileLoadError = error.localizedMessage
                                ?: "Gagal memeriksa profil di Firebase"
                        )
                    }
                }
            )
        }
    }

    fun createProfile(
        firebaseUser: FirebaseUser,
        rawUsername: String
    ) {
        val cleaned = rawUsername.trim()
        val validRegex = Regex("^[a-zA-Z0-9_]{3,24}$")
        if (cleaned.isEmpty()) {
            _uiState.update { it.copy(createProfileError = "Username wajib diisi") }
            return
        }
        if (!validRegex.matches(cleaned)) {
            _uiState.update {
                it.copy(
                    createProfileError =
                        "Gunakan 3–24 huruf, angka, atau garis bawah (_) tanpa spasi"
                )
            }
            return
        }

        _uiState.update { it.copy(isCreatingProfile = true, createProfileError = null) }
        viewModelScope.launch {
            val email = firebaseUser.email.orEmpty()
            val nama = firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: cleaned
            val foto = firebaseUser.photoUrl?.toString().orEmpty()

            val result = repository.createUserProfile(
                uid = firebaseUser.uid,
                username = cleaned,
                email = email,
                nama = nama,
                foto = foto
            )

            result.fold(
                onSuccess = { createdUser ->
                    _uiState.update {
                        it.copy(
                            isCreatingProfile = false,
                            currentUser = createdUser,
                            showProfileCreatedBanner = true,
                            createProfileError = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isCreatingProfile = false,
                            createProfileError = error.localizedMessage
                                ?: "Gagal menyimpan profil"
                        )
                    }
                }
            )
        }
    }

    fun clearCreateProfileError() {
        _uiState.update { it.copy(createProfileError = null) }
    }

    fun completeProfileOnboarding() {
        val user = _uiState.value.currentUser
        _uiState.update { it.copy(showProfileCreatedBanner = false) }
        if (user != null) {
            viewModelScope.launch {
                refreshFriendsAndRequests(user.uid)
                refreshPublicMessages(user)
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            when (tab) {
                MainTab.PUBLIC_CHAT -> refreshPublicMessages(user)
                MainTab.CHATS, MainTab.FRIENDS -> refreshFriendsAndRequests(user.uid)
            }
        }
    }

    fun openMyProfile() {
        _uiState.update { it.copy(showMyProfile = true, showSettings = false, profileActionMessage = null) }
    }

    fun closeMyProfile() {
        _uiState.update { it.copy(showMyProfile = false, profileActionMessage = null) }
    }

    fun openSettings() {
        _uiState.update {
            it.copy(
                showSettings = true,
                showMyProfile = false,
                driveStatusMessage = null
            )
        }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false, driveStatusMessage = null) }
    }

    fun selectRingtone(ringtone: TellmeRingtone) {
        viewModelScope.launch {
            preferences.setRingtone(ringtone)
        }
    }

    fun selectCallRingtone(ringtone: TellmeRingtone) {
        viewModelScope.launch {
            preferences.setCallRingtone(ringtone)
        }
    }

    fun selectThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            preferences.setThemeMode(mode)
        }
    }

    fun saveAppLock(mode: AppLockMode, secret: String) {
        viewModelScope.launch {
            val salt = TellmeCrypto.generateSaltHex()
            val hash = TellmeCrypto.hashAppLockSecret(salt, secret)
            preferences.setAppLock(mode, salt, hash)
            _uiState.update {
                it.copy(
                    isAppLocked = false,
                    appLockError = null,
                    toastFeedback = "Kunci aplikasi (${mode.label}) aktif"
                )
            }
        }
    }

    fun disableAppLock() {
        viewModelScope.launch {
            preferences.disableAppLock()
            _uiState.update {
                it.copy(
                    isAppLocked = false,
                    appLockError = null,
                    toastFeedback = "Kunci aplikasi dimatikan"
                )
            }
        }
    }

    fun verifyUnlockSecret(secret: String) {
        val config = _uiState.value.appLockConfig
        val valid = TellmeCrypto.verifyAppLockSecret(config.salt, secret, config.secretHash)
        if (valid) {
            _uiState.update { it.copy(isAppLocked = false, appLockError = null) }
        } else {
            _uiState.update {
                it.copy(
                    appLockError = if (config.mode == AppLockMode.PIN_6) {
                        "PIN 6 digit salah. Coba lagi."
                    } else {
                        "Password salah. Coba lagi."
                    }
                )
            }
        }
    }

    fun clearAppLockError() {
        _uiState.update { it.copy(appLockError = null) }
    }

    fun suppressNextBackgroundLockOnce() {
        suppressNextBackgroundLock = true
    }

    fun onAppBackgrounded() {
        if (suppressNextBackgroundLock) {
            suppressNextBackgroundLock = false
            return
        }
        val state = _uiState.value
        if (state.appLockConfig.enabled && state.currentUser != null && !state.isDriveBusy) {
            _uiState.update { it.copy(isAppLocked = true, appLockError = null) }
        }
    }

    fun setDriveStatusError(message: String) {
        _uiState.update { it.copy(isDriveBusy = false, driveStatusMessage = message) }
    }

    fun backupChatsToGoogleDrive(accessToken: String) {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.isDriveBusy) return
        _uiState.update {
            it.copy(
                isDriveBusy = true,
                driveStatusMessage = "Mengenkripsi & mengunggah backup ke Google Drive…"
            )
        }
        viewModelScope.launch {
            val exportRes = repository.exportCloudBackupPayload(user.uid)
            exportRes.fold(
                onSuccess = { envelope ->
                    val uploadRes = GoogleDriveBackupHelper.uploadEncryptedBackup(accessToken, envelope)
                    uploadRes.fold(
                        onSuccess = {
                            val now = System.currentTimeMillis()
                            preferences.setLastBackupMillis(now)
                            _uiState.update {
                                it.copy(
                                    isDriveBusy = false,
                                    lastBackupMillis = now,
                                    driveStatusMessage = "Backup terenkripsi berhasil disimpan di Google Drive Anda.",
                                    toastFeedback = "Backup Google Drive berhasil"
                                )
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    isDriveBusy = false,
                                    driveStatusMessage = err.message ?: "Gagal mengunggah backup ke Google Drive"
                                )
                            }
                        }
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isDriveBusy = false,
                            driveStatusMessage = err.message ?: "Gagal menyiapkan data backup"
                        )
                    }
                }
            )
        }
    }

    fun restoreChatsFromGoogleDrive(accessToken: String) {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.isDriveBusy) return
        _uiState.update {
            it.copy(
                isDriveBusy = true,
                driveStatusMessage = "Mengunduh & memulihkan backup dari Google Drive…"
            )
        }
        viewModelScope.launch {
            val downloadRes = GoogleDriveBackupHelper.downloadEncryptedBackup(accessToken)
            downloadRes.fold(
                onSuccess = { encryptedJson ->
                    val restoreRes = repository.restoreCloudBackupPayload(user.uid, encryptedJson)
                    restoreRes.fold(
                        onSuccess = { summary ->
                            val remoteHidden = repository.fetchHiddenMessageIds(user.uid).getOrNull()
                            if (!remoteHidden.isNullOrEmpty()) {
                                preferences.hideMessagesForUser(user.uid, remoteHidden)
                            }
                            refreshFriendsAndRequests(user.uid)
                            refreshPublicMessages(user)
                            _uiState.update {
                                it.copy(
                                    isDriveBusy = false,
                                    driveStatusMessage = summary,
                                    toastFeedback = "Data chat berhasil dipulihkan"
                                )
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    isDriveBusy = false,
                                    driveStatusMessage = err.message ?: "Gagal memulihkan data backup"
                                )
                            }
                        }
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isDriveBusy = false,
                            driveStatusMessage = err.message ?: "Gagal mengunduh backup dari Google Drive"
                        )
                    }
                }
            )
        }
    }

    fun updateProfileName(newNama: String) {
        val user = _uiState.value.currentUser ?: return
        val clean = newNama.trim()
        if (clean.isEmpty() || _uiState.value.isUpdatingName) return
        _uiState.update { it.copy(isUpdatingName = true, profileActionMessage = null) }
        viewModelScope.launch {
            val result = repository.updateProfileName(user.uid, clean)
            result.fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(
                            isUpdatingName = false,
                            currentUser = state.currentUser?.copy(nama = clean),
                            profileActionMessage = "Nama berhasil diubah menjadi $clean"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isUpdatingName = false,
                            profileActionMessage = err.localizedMessage ?: "Gagal mengubah nama"
                        )
                    }
                }
            )
        }
    }

    fun updateProfilePhoto(uri: Uri) {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.isUpdatingPhoto) return
        _uiState.update { it.copy(isUpdatingPhoto = true, profileActionMessage = null) }

        viewModelScope.launch {
            val encodedResult = MediaAttachmentHelper.encodeProfileAvatar(
                getApplication<Application>().applicationContext,
                uri
            )
            encodedResult.fold(
                onSuccess = { dataUri ->
                    val saveResult = repository.updateProfilePhoto(user.uid, dataUri)
                    saveResult.fold(
                        onSuccess = {
                            _uiState.update { state ->
                                state.copy(
                                    isUpdatingPhoto = false,
                                    currentUser = state.currentUser?.copy(foto = dataUri),
                                    profileActionMessage = "Foto profil berhasil diperbarui"
                                )
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    isUpdatingPhoto = false,
                                    profileActionMessage = err.localizedMessage
                                        ?: "Gagal menyimpan foto profil"
                                )
                            }
                        }
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isUpdatingPhoto = false,
                            profileActionMessage = err.localizedMessage ?: "Gagal memproses foto"
                        )
                    }
                }
            )
        }
    }

    fun toggleStealthMode(enabled: Boolean) {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.isUpdatingStealth) return
        _uiState.update {
            it.copy(
                isUpdatingStealth = true,
                currentUser = user.copy(stealthMode = enabled),
                profileActionMessage = null
            )
        }
        viewModelScope.launch {
            val result = repository.updateStealthAndPresence(
                uid = user.uid,
                isOnline = true,
                stealthMode = enabled
            )
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isUpdatingStealth = false,
                            profileActionMessage = if (enabled) {
                                "Mode Stealth aktif: Anda tampak Offline bagi teman"
                            } else {
                                "Mode Stealth nonaktif: Anda tampak Online"
                            }
                        )
                    }
                },
                onFailure = {
                    _uiState.update { state ->
                        state.copy(
                            isUpdatingStealth = false,
                            currentUser = state.currentUser?.copy(stealthMode = !enabled),
                            profileActionMessage = "Gagal mengubah Mode Stealth"
                        )
                    }
                }
            )
        }
    }

    suspend fun markOfflineBeforeSignOut() {
        val user = _uiState.value.currentUser ?: return
        voipEngine.stop()
        TellmeSoundPlayer.stopCallRingTone()
        runCatching {
            repository.updateStealthAndPresence(
                uid = user.uid,
                isOnline = false,
                stealthMode = user.stealthMode
            )
        }
    }

    // =====================================================================
    // FRIEND PROFILE MODAL, FRIEND REQUESTS & BLOCKING
    // =====================================================================

    fun inspectFriendProfile(friend: TellmeUser) {
        _uiState.update { it.copy(inspectedFriendProfile = friend) }
    }

    fun dismissInspectedFriendProfile() {
        _uiState.update { it.copy(inspectedFriendProfile = null) }
    }

    fun onAddFriendInputChanged(value: String) {
        _uiState.update {
            it.copy(
                addFriendInput = value,
                addFriendFeedback = null
            )
        }
    }

    fun addFriend() {
        val user = _uiState.value.currentUser ?: return
        val query = _uiState.value.addFriendInput.trim()
        if (query.isEmpty()) {
            _uiState.update {
                it.copy(
                    addFriendFeedback = "Masukkan Username atau PIN Teman terlebih dahulu",
                    addFriendIsError = true
                )
            }
            return
        }
        if (_uiState.value.isAddingFriend) return

        _uiState.update {
            it.copy(isAddingFriend = true, addFriendFeedback = null)
        }

        viewModelScope.launch {
            val result = repository.sendFriendRequest(user, query)
            result.fold(
                onSuccess = { msg ->
                    _uiState.update {
                        it.copy(
                            isAddingFriend = false,
                            addFriendInput = "",
                            addFriendFeedback = msg,
                            addFriendIsError = false
                        )
                    }
                    refreshFriendsAndRequests(user.uid)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isAddingFriend = false,
                            addFriendFeedback = error.message
                                ?: "Username / PIN tidak ditemukan",
                            addFriendIsError = true
                        )
                    }
                }
            )
        }
    }

    fun acceptFriendRequest(request: FriendRequest) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val result = repository.acceptFriendRequest(user.uid, request.fromUid)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            toastFeedback = "Berhasil berteman dengan ${request.fromUsername}",
                            incomingFriendRequests = it.incomingFriendRequests.filterNot { r ->
                                r.fromUid == request.fromUid
                            }
                        )
                    }
                    refreshFriendsAndRequests(user.uid)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(toastFeedback = err.message ?: "Gagal menyetujui permintaan")
                    }
                }
            )
        }
    }

    fun declineFriendRequest(request: FriendRequest) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.declineFriendRequest(user.uid, request.fromUid)
            _uiState.update {
                it.copy(
                    toastFeedback = "Permintaan dari ${request.fromUsername} ditolak",
                    incomingFriendRequests = it.incomingFriendRequests.filterNot { r ->
                        r.fromUid == request.fromUid
                    }
                )
            }
        }
    }

    fun blockUser(target: TellmeUser) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val result = repository.blockUser(user.uid, target.uid)
            result.fold(
                onSuccess = {
                    if (_uiState.value.activePrivateFriend?.uid == target.uid) {
                        closePrivateChat()
                    }
                    if (_uiState.value.activeCall?.peerUid(user.uid) == target.uid) {
                        endActiveCall()
                    }
                    _uiState.update {
                        it.copy(
                            inspectedFriendProfile = null,
                            toastFeedback = "${target.username} telah diblokir"
                        )
                    }
                    refreshFriendsAndRequests(user.uid)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(toastFeedback = err.message ?: "Gagal memblokir pengguna")
                    }
                }
            )
        }
    }

    fun blockUserByUsername(rawUsername: String) {
        val user = _uiState.value.currentUser ?: return
        val clean = rawUsername.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val result = repository.blockUserByUsername(user.uid, clean)
            result.fold(
                onSuccess = { blockedName ->
                    if (_uiState.value.activePrivateFriend?.username.equals(blockedName, ignoreCase = true)) {
                        closePrivateChat()
                    }
                    _uiState.update {
                        it.copy(toastFeedback = "$blockedName telah diblokir")
                    }
                    refreshFriendsAndRequests(user.uid)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(toastFeedback = err.message ?: "Gagal memblokir $clean")
                    }
                }
            )
        }
    }

    fun unblockUser(target: TellmeUser) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val result = repository.unblockUser(user.uid, target.uid)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(toastFeedback = "Blokir untuk ${target.username} dibuka")
                    }
                    refreshFriendsAndRequests(user.uid)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(toastFeedback = err.message ?: "Gagal membuka blokir")
                    }
                }
            )
        }
    }

    private suspend fun refreshFriendsAndRequests(myUid: String) {
        if (_uiState.value.friends.isEmpty()) {
            _uiState.update { it.copy(isLoadingFriends = true) }
        }
        val friendsRes = repository.fetchFriends(myUid)
        val reqRes = repository.fetchIncomingFriendRequests(myUid)
        val blockedRes = repository.fetchBlockedUsers(myUid)

        friendsRes.fold(
            onSuccess = { list ->
                val activeFriendUid = _uiState.value.activePrivateFriend?.uid
                val updatedActiveFriend = activeFriendUid?.let { uid ->
                    list.firstOrNull { it.uid == uid }
                }
                val newReqs = reqRes.getOrElse { _uiState.value.incomingFriendRequests }
                val blocked = blockedRes.getOrElse { _uiState.value.blockedUsers }

                if (!friendReqInitialized) {
                    friendReqInitialized = true
                    seenFriendRequestUids.addAll(newReqs.map { it.fromUid })
                } else {
                    val unseenReq = newReqs.firstOrNull { it.fromUid !in seenFriendRequestUids }
                    seenFriendRequestUids.addAll(newReqs.map { it.fromUid })
                    if (unseenReq != null) {
                        TellmeNotificationHelper.showIncomingMessageNotification(
                            context = getApplication<Application>().applicationContext,
                            title = "Permintaan Pertemanan Baru",
                            body = "${unseenReq.fromUsername} ingin menambahkan Anda sebagai teman.",
                            notificationId = 3000 + unseenReq.fromUid.hashCode(),
                            ringtone = _uiState.value.selectedRingtone
                        )
                    }
                }

                _uiState.update { state ->
                    state.copy(
                        friends = list,
                        incomingFriendRequests = newReqs,
                        blockedUsers = blocked,
                        activePrivateFriend = updatedActiveFriend ?: state.activePrivateFriend,
                        isLoadingFriends = false,
                        isOnline = true
                    )
                }
            },
            onFailure = {
                _uiState.update {
                    it.copy(
                        isLoadingFriends = false,
                        isOnline = false
                    )
                }
            }
        )
    }

    // =====================================================================
    // MEDIA SAVE, MESSAGE FORWARD & DELETE
    // =====================================================================

    fun saveAttachmentToDevice(messageId: String, attachment: ChatAttachment) {
        viewModelScope.launch {
            val res = MediaAttachmentHelper.saveAttachmentToDevice(
                getApplication<Application>().applicationContext,
                messageId,
                attachment
            )
            res.fold(
                onSuccess = { msg -> _uiState.update { it.copy(toastFeedback = msg) } },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(toastFeedback = err.message ?: "Gagal menyimpan file ke perangkat")
                    }
                }
            )
        }
    }

    fun openForwardPicker(payload: ForwardPayload) {
        _uiState.update { it.copy(pendingForwardPayload = payload) }
    }

    fun dismissForwardPicker() {
        _uiState.update { it.copy(pendingForwardPayload = null) }
    }

    fun forwardToPublic() {
        val payload = _uiState.value.pendingForwardPayload ?: return
        val user = _uiState.value.currentUser ?: return
        _uiState.update { it.copy(pendingForwardPayload = null) }
        val sender = user.username.ifBlank { user.nama }
        viewModelScope.launch {
            val res = repository.sendMessage(sender, payload.text, payload.attachment)
            res.fold(
                onSuccess = {
                    TellmeSoundPlayer.playOutgoingSentPing(getApplication<Application>().applicationContext)
                    _uiState.update { it.copy(toastFeedback = "Pesan diteruskan ke Chat Umum") }
                    refreshPublicMessages(user)
                },
                onFailure = {
                    _uiState.update { it.copy(toastFeedback = "Gagal meneruskan pesan") }
                }
            )
        }
    }

    fun forwardToFriend(friend: TellmeUser) {
        val payload = _uiState.value.pendingForwardPayload ?: return
        val user = _uiState.value.currentUser ?: return
        _uiState.update { it.copy(pendingForwardPayload = null) }
        viewModelScope.launch {
            val res = repository.sendPrivateMessage(
                myUid = user.uid,
                myUsername = user.username,
                friendUid = friend.uid,
                text = payload.text,
                attachment = payload.attachment
            )
            res.fold(
                onSuccess = {
                    TellmeSoundPlayer.playOutgoingSentPing(getApplication<Application>().applicationContext)
                    _uiState.update {
                        it.copy(toastFeedback = "Pesan diteruskan ke ${friend.username}")
                    }
                    if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                        refreshPrivateMessages(user, friend)
                    }
                },
                onFailure = {
                    _uiState.update { it.copy(toastFeedback = "Gagal meneruskan pesan") }
                }
            )
        }
    }

    fun deleteMessageForMe(messageId: String) {
        val user = _uiState.value.currentUser ?: return
        if (messageId.isBlank()) return
        viewModelScope.launch {
            preferences.hideMessageForUser(user.uid, messageId)
            repository.hideMessageForUser(user.uid, messageId)
            _uiState.update {
                it.copy(
                    hiddenMessageIds = it.hiddenMessageIds + messageId,
                    publicMessages = it.publicMessages.filterNot { m -> m.id == messageId },
                    privateMessages = it.privateMessages.filterNot { m -> m.id == messageId },
                    toastFeedback = "Pesan dihapus untuk Anda"
                )
            }
        }
    }

    fun deletePublicMessageForEveryone(messageId: String) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val res = repository.deletePublicMessage(messageId)
            res.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            publicMessages = it.publicMessages.filterNot { m -> m.id == messageId },
                            toastFeedback = "Pesan dihapus untuk semua orang"
                        )
                    }
                    refreshPublicMessages(user)
                },
                onFailure = {
                    _uiState.update { it.copy(toastFeedback = "Gagal menghapus pesan") }
                }
            )
        }
    }

    fun deletePrivateMessageForEveryone(messageId: String) {
        val user = _uiState.value.currentUser ?: return
        val friend = _uiState.value.activePrivateFriend ?: return
        viewModelScope.launch {
            val res = repository.deletePrivateMessage(user.uid, friend.uid, messageId)
            res.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            privateMessages = it.privateMessages.filterNot { m -> m.id == messageId },
                            toastFeedback = "Pesan dihapus untuk semua orang"
                        )
                    }
                    refreshPrivateMessages(user, friend)
                },
                onFailure = {
                    _uiState.update { it.copy(toastFeedback = "Gagal menghapus pesan") }
                }
            )
        }
    }

    // =====================================================================
    // PUBLIC CHAT (chat-umum) + ATTACHMENTS + VOICE NOTES
    // =====================================================================

    fun onPublicMessageInputChanged(text: String) {
        _uiState.update { it.copy(publicMessageInput = text, publicChatError = null) }
    }

    fun appendEmojiToPublicInput(emoji: String) {
        _uiState.update {
            it.copy(publicMessageInput = it.publicMessageInput + emoji, publicChatError = null)
        }
    }

    fun backspacePublicInput() {
        _uiState.update { state ->
            val current = state.publicMessageInput
            if (current.isEmpty()) return@update state
            val lastCodePoint = Character.codePointBefore(current, current.length)
            val charCount = Character.charCount(lastCodePoint)
            state.copy(publicMessageInput = current.dropLast(charCount))
        }
    }

    fun clearPublicChatError() {
        _uiState.update { it.copy(publicChatError = null) }
    }

    fun sendPublicMessage(attachment: ChatAttachment? = null) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        val sender = user.username.ifBlank { user.nama }
        val text = state.publicMessageInput.trim()
        if (text.isEmpty() && attachment == null) return
        if (state.isSendingPublic) return

        val now = System.currentTimeMillis()
        val displayText = text.ifBlank { attachmentSummary(attachment) }
        val optimistic = ChatMessage(
            id = "pending_$now",
            sender = sender,
            text = displayText,
            timestampMillis = now,
            formattedTime = FirebasePushIdDecoder.formatHourMinute(now),
            isPending = true,
            attachment = attachment
        )
        pendingPublicMessages = pendingPublicMessages + optimistic

        _uiState.update {
            it.copy(
                publicMessageInput = if (attachment == null) "" else it.publicMessageInput,
                isSendingPublic = true,
                publicChatError = null,
                publicMessages = it.publicMessages + optimistic
            )
        }

        viewModelScope.launch {
            val result = repository.sendMessage(sender, text, attachment)
            pendingPublicMessages = pendingPublicMessages.filterNot { it.id == optimistic.id }

            result.fold(
                onSuccess = { createdKey ->
                    if (createdKey.isNotBlank()) seenPublicIds.add(createdKey)
                    TellmeSoundPlayer.playOutgoingSentPing(getApplication<Application>().applicationContext)
                    _uiState.update { it.copy(isSendingPublic = false, isOnline = true) }
                    refreshPublicMessages(user)
                },
                onFailure = {
                    _uiState.update { s ->
                        s.copy(
                            isSendingPublic = false,
                            isOnline = false,
                            publicMessageInput = if (attachment == null) {
                                s.publicMessageInput.ifBlank { text }
                            } else {
                                s.publicMessageInput
                            },
                            publicMessages = s.publicMessages.filterNot { it.id == optimistic.id },
                            publicChatError = "Gagal mengirim pesan. Periksa koneksi internet Anda."
                        )
                    }
                }
            )
        }
    }

    fun sendPublicMediaAttachment(uri: Uri, type: AttachmentType) {
        val context = getApplication<Application>().applicationContext
        _uiState.update { it.copy(isSendingPublic = true, publicChatError = null) }
        viewModelScope.launch {
            val encoded = when (type) {
                AttachmentType.IMAGE -> MediaAttachmentHelper.encodeImageAttachment(context, uri)
                AttachmentType.VIDEO, AttachmentType.OFFICE ->
                    MediaAttachmentHelper.encodeFileAttachment(context, uri, type)
                else -> Result.failure(IllegalArgumentException("Tipe lampiran tidak didukung"))
            }
            _uiState.update { it.copy(isSendingPublic = false) }
            encoded.fold(
                onSuccess = { attachment -> sendPublicMessage(attachment) },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(publicChatError = err.message ?: "Gagal melampirkan file")
                    }
                }
            )
        }
    }

    fun sendPublicVoiceNote(file: File, durationSec: Int) {
        _uiState.update { it.copy(isSendingPublic = true, publicChatError = null) }
        viewModelScope.launch {
            val encoded = MediaAttachmentHelper.encodeVoiceAttachment(file, durationSec)
            runCatching { file.delete() }
            _uiState.update { it.copy(isSendingPublic = false) }
            encoded.fold(
                onSuccess = { attachment -> sendPublicMessage(attachment) },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(publicChatError = err.message ?: "Gagal memproses voice note")
                    }
                }
            )
        }
    }

    private suspend fun refreshPublicMessages(user: TellmeUser) {
        val result = repository.fetchMessages()
        result.fold(
            onSuccess = { serverMessages ->
                val blockedUsernames = _uiState.value.blockedUsers.map { it.username.lowercase() }.toSet()
                if (!publicInitialized) {
                    publicInitialized = true
                    seenPublicIds.addAll(serverMessages.map { it.id })
                } else {
                    val newOnes = serverMessages.filter {
                        it.id !in seenPublicIds &&
                            !it.sender.equals(user.username, ignoreCase = true) &&
                            it.sender.lowercase() !in blockedUsernames
                    }
                    seenPublicIds.addAll(serverMessages.map { it.id })
                    val latest = newOnes.lastOrNull()
                    if (latest != null) {
                        val state = _uiState.value
                        val isWatchingPublic = state.activePrivateFriend == null &&
                            !state.showMyProfile &&
                            !state.showSettings &&
                            state.selectedTab == MainTab.PUBLIC_CHAT
                        if (!isWatchingPublic) {
                            TellmeNotificationHelper.showIncomingMessageNotification(
                                context = getApplication<Application>().applicationContext,
                                title = "Chat Umum • ${latest.sender}",
                                body = latest.text.ifBlank { attachmentSummary(latest.attachment) },
                                notificationId = 1001,
                                ringtone = state.selectedRingtone
                            )
                        }
                    }
                }

                _uiState.update { state ->
                    state.copy(
                        publicMessages = serverMessages + pendingPublicMessages,
                        isOnline = true,
                        isInitialPublicLoading = false
                    )
                }
            },
            onFailure = {
                _uiState.update { state ->
                    state.copy(
                        isOnline = false,
                        isInitialPublicLoading = false
                    )
                }
            }
        )
    }

    // =====================================================================
    // PRIVATE 1-ON-1 CHAT + ATTACHMENTS + VOICE NOTES
    // =====================================================================

    fun openPrivateChat(friend: TellmeUser) {
        val user = _uiState.value.currentUser ?: return
        pendingPrivateMessages = emptyList()
        _uiState.update {
            it.copy(
                activePrivateFriend = friend,
                showSettings = false,
                showMyProfile = false,
                privateMessages = emptyList(),
                privateMessageInput = "",
                isInitialPrivateLoading = true,
                privateChatError = null
            )
        }
        viewModelScope.launch {
            refreshPrivateMessages(user, friend)
        }
    }

    fun closePrivateChat() {
        pendingPrivateMessages = emptyList()
        _uiState.update {
            it.copy(
                activePrivateFriend = null,
                privateMessages = emptyList(),
                privateMessageInput = "",
                privateChatError = null
            )
        }
    }

    fun onPrivateMessageInputChanged(text: String) {
        _uiState.update { it.copy(privateMessageInput = text, privateChatError = null) }
    }

    fun appendEmojiToPrivateInput(emoji: String) {
        _uiState.update {
            it.copy(privateMessageInput = it.privateMessageInput + emoji, privateChatError = null)
        }
    }

    fun backspacePrivateInput() {
        _uiState.update { state ->
            val current = state.privateMessageInput
            if (current.isEmpty()) return@update state
            val lastCodePoint = Character.codePointBefore(current, current.length)
            val charCount = Character.charCount(lastCodePoint)
            state.copy(privateMessageInput = current.dropLast(charCount))
        }
    }

    fun clearPrivateChatError() {
        _uiState.update { it.copy(privateChatError = null) }
    }

    fun sendPrivateMessage(attachment: ChatAttachment? = null) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        val friend = state.activePrivateFriend ?: return
        val text = state.privateMessageInput.trim()
        if (text.isEmpty() && attachment == null) return
        if (state.isSendingPrivate) return

        val now = System.currentTimeMillis()
        val displayText = text.ifBlank { attachmentSummary(attachment) }
        val optimistic = PrivateMessage(
            id = "pending_priv_$now",
            senderUid = user.uid,
            senderName = user.username,
            text = displayText,
            timestampMillis = now,
            formattedTime = FirebasePushIdDecoder.formatHourMinute(now),
            isPending = true,
            attachment = attachment
        )
        pendingPrivateMessages = pendingPrivateMessages + optimistic

        _uiState.update {
            it.copy(
                privateMessageInput = if (attachment == null) "" else it.privateMessageInput,
                isSendingPrivate = true,
                privateChatError = null,
                privateMessages = it.privateMessages + optimistic
            )
        }

        viewModelScope.launch {
            val result = repository.sendPrivateMessage(
                myUid = user.uid,
                myUsername = user.username,
                friendUid = friend.uid,
                text = text,
                attachment = attachment
            )
            pendingPrivateMessages = pendingPrivateMessages.filterNot { it.id == optimistic.id }

            result.fold(
                onSuccess = { createdKey ->
                    if (createdKey.isNotBlank()) {
                        seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }.add(createdKey)
                    }
                    TellmeSoundPlayer.playOutgoingSentPing(getApplication<Application>().applicationContext)
                    _uiState.update { it.copy(isSendingPrivate = false, isOnline = true) }
                    refreshPrivateMessages(user, friend)
                },
                onFailure = { err ->
                    _uiState.update { s ->
                        s.copy(
                            isSendingPrivate = false,
                            isOnline = false,
                            privateMessageInput = if (attachment == null) {
                                s.privateMessageInput.ifBlank { text }
                            } else {
                                s.privateMessageInput
                            },
                            privateMessages = s.privateMessages.filterNot { it.id == optimistic.id },
                            privateChatError = err.message ?: "Gagal mengirim pesan pribadi."
                        )
                    }
                }
            )
        }
    }

    fun sendPrivateMediaAttachment(uri: Uri, type: AttachmentType) {
        val context = getApplication<Application>().applicationContext
        _uiState.update { it.copy(isSendingPrivate = true, privateChatError = null) }
        viewModelScope.launch {
            val encoded = when (type) {
                AttachmentType.IMAGE -> MediaAttachmentHelper.encodeImageAttachment(context, uri)
                AttachmentType.VIDEO, AttachmentType.OFFICE ->
                    MediaAttachmentHelper.encodeFileAttachment(context, uri, type)
                else -> Result.failure(IllegalArgumentException("Tipe lampiran tidak didukung"))
            }
            _uiState.update { it.copy(isSendingPrivate = false) }
            encoded.fold(
                onSuccess = { attachment -> sendPrivateMessage(attachment) },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(privateChatError = err.message ?: "Gagal melampirkan file")
                    }
                }
            )
        }
    }

    fun sendPrivateVoiceNote(file: File, durationSec: Int) {
        _uiState.update { it.copy(isSendingPrivate = true, privateChatError = null) }
        viewModelScope.launch {
            val encoded = MediaAttachmentHelper.encodeVoiceAttachment(file, durationSec)
            runCatching { file.delete() }
            _uiState.update { it.copy(isSendingPrivate = false) }
            encoded.fold(
                onSuccess = { attachment -> sendPrivateMessage(attachment) },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(privateChatError = err.message ?: "Gagal memproses voice note")
                    }
                }
            )
        }
    }

    private suspend fun refreshPrivateMessages(user: TellmeUser, friend: TellmeUser) {
        val result = repository.fetchPrivateMessages(user.uid, friend.uid)
        result.fold(
            onSuccess = { serverMessages ->
                val seenSet = seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }
                if (!initializedPrivateRooms.contains(friend.uid)) {
                    initializedPrivateRooms.add(friend.uid)
                    seenSet.addAll(serverMessages.map { it.id })
                } else {
                    seenSet.addAll(serverMessages.map { it.id })
                }

                _uiState.update { state ->
                    if (state.activePrivateFriend?.uid != friend.uid) return@update state
                    state.copy(
                        privateMessages = serverMessages + pendingPrivateMessages,
                        isOnline = true,
                        isInitialPrivateLoading = false
                    )
                }
            },
            onFailure = {
                _uiState.update { state ->
                    state.copy(
                        isOnline = false,
                        isInitialPrivateLoading = false
                    )
                }
            }
        )
    }

    private suspend fun checkFriendsPrivateNotifications(
        user: TellmeUser,
        friends: List<TellmeUser>
    ) {
        val ringtone = _uiState.value.selectedRingtone
        friends.take(10).forEach { friend ->
            val result = repository.fetchPrivateMessages(user.uid, friend.uid)
            val msgs = result.getOrNull() ?: return@forEach
            val seenSet = seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }
            if (!initializedPrivateRooms.contains(friend.uid)) {
                initializedPrivateRooms.add(friend.uid)
                seenSet.addAll(msgs.map { it.id })
            } else {
                val incoming = msgs.filter {
                    it.id !in seenSet && it.senderUid != user.uid
                }
                seenSet.addAll(msgs.map { it.id })
                val latest = incoming.lastOrNull()
                if (latest != null) {
                    TellmeNotificationHelper.showIncomingMessageNotification(
                        context = getApplication<Application>().applicationContext,
                        title = "Pesan dari ${friend.username}",
                        body = latest.text.ifBlank { attachmentSummary(latest.attachment) },
                        notificationId = 2000 + friend.uid.hashCode(),
                        ringtone = ringtone
                    )
                }
            }
        }
    }

    // =====================================================================
    // ENCRYPTED VOIP CALL LIFECYCLE
    // =====================================================================

    fun startVoiceCall(friend: TellmeUser) {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.activeCall != null) return
        viewModelScope.launch {
            val res = repository.initiateVoipCall(user, friend)
            res.fold(
                onSuccess = { session ->
                    voipStartedCallId = null
                    _uiState.update {
                        it.copy(
                            activeCall = session,
                            isCallMuted = false,
                            isCallSpeakerOn = false
                        )
                    }
                    TellmeSoundPlayer.startCallRingTone(
                        getApplication<Application>().applicationContext,
                        _uiState.value.selectedCallRingtone,
                        isIncoming = false
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(toastFeedback = err.message ?: "Gagal memulai panggilan VoIP")
                    }
                }
            )
        }
    }

    fun acceptIncomingCall() {
        val session = _uiState.value.activeCall ?: return
        val user = _uiState.value.currentUser ?: return
        TellmeSoundPlayer.stopCallRingTone()
        TellmeNotificationHelper.cancelNotification(
            getApplication<Application>().applicationContext,
            9001
        )
        viewModelScope.launch {
            repository.updateCallStatus(session, VoipCallStatus.CONNECTED)
            val connected = session.copy(status = VoipCallStatus.CONNECTED)
            _uiState.update { it.copy(activeCall = connected) }
            startVoipEngineIfNeeded(connected, user.uid)
        }
    }

    fun declineIncomingCall() {
        val session = _uiState.value.activeCall ?: return
        TellmeSoundPlayer.stopCallRingTone()
        TellmeNotificationHelper.cancelNotification(
            getApplication<Application>().applicationContext,
            9001
        )
        voipEngine.stop()
        voipStartedCallId = null
        _uiState.update {
            it.copy(activeCall = null, isCallMuted = false, isCallSpeakerOn = false)
        }
        viewModelScope.launch {
            repository.updateCallStatus(session, VoipCallStatus.DECLINED)
        }
    }

    fun endActiveCall() {
        val session = _uiState.value.activeCall ?: return
        TellmeSoundPlayer.stopCallRingTone()
        TellmeNotificationHelper.cancelNotification(
            getApplication<Application>().applicationContext,
            9001
        )
        voipEngine.stop()
        voipStartedCallId = null
        _uiState.update {
            it.copy(activeCall = null, isCallMuted = false, isCallSpeakerOn = false)
        }
        viewModelScope.launch {
            repository.updateCallStatus(session, VoipCallStatus.ENDED)
        }
    }

    fun toggleCallMute() {
        val next = !_uiState.value.isCallMuted
        voipEngine.setMuted(next)
        _uiState.update { it.copy(isCallMuted = next) }
    }

    fun toggleCallSpeaker() {
        val next = !_uiState.value.isCallSpeakerOn
        voipEngine.setSpeakerphone(next)
        _uiState.update { it.copy(isCallSpeakerOn = next) }
    }

    private suspend fun pollVoipCallState(user: TellmeUser) {
        val currentCall = _uiState.value.activeCall
        if (currentCall == null) {
            val incoming = repository.fetchIncomingCall(user.uid).getOrNull()
            if (incoming != null && incoming.status == VoipCallStatus.RINGING) {
                val blocked = repository.isBlockedEitherWay(user.uid, incoming.callerUid)
                if (blocked) {
                    repository.updateCallStatus(incoming, VoipCallStatus.DECLINED)
                } else {
                    _uiState.update {
                        it.copy(
                            activeCall = incoming,
                            isCallMuted = false,
                            isCallSpeakerOn = false
                        )
                    }
                    val callRingtone = _uiState.value.selectedCallRingtone
                    TellmeNotificationHelper.showIncomingCallNotification(
                        context = getApplication<Application>().applicationContext,
                        callerName = incoming.callerName,
                        callRingtone = callRingtone
                    )
                    TellmeSoundPlayer.startCallRingTone(
                        context = getApplication<Application>().applicationContext,
                        ringtone = callRingtone,
                        isIncoming = true
                    )
                }
            }
        } else {
            val remote = repository.fetchCallSession(currentCall.callId).getOrNull()
            if (remote == null ||
                remote.status == VoipCallStatus.ENDED ||
                remote.status == VoipCallStatus.DECLINED
            ) {
                TellmeSoundPlayer.stopCallRingTone()
                TellmeNotificationHelper.cancelNotification(
                    getApplication<Application>().applicationContext,
                    9001
                )
                voipEngine.stop()
                voipStartedCallId = null
                val reason = if (remote?.status == VoipCallStatus.DECLINED) {
                    "Panggilan ditolak"
                } else {
                    "Panggilan berakhir"
                }
                _uiState.update {
                    it.copy(
                        activeCall = null,
                        isCallMuted = false,
                        isCallSpeakerOn = false,
                        toastFeedback = reason
                    )
                }
            } else if (remote.status == VoipCallStatus.CONNECTED) {
                TellmeSoundPlayer.stopCallRingTone()
                TellmeNotificationHelper.cancelNotification(
                    getApplication<Application>().applicationContext,
                    9001
                )
                _uiState.update { it.copy(activeCall = remote) }
                startVoipEngineIfNeeded(remote, user.uid)
            }
        }
    }

    private fun startVoipEngineIfNeeded(session: VoipCallSession, myUid: String) {
        if (voipStartedCallId == session.callId) return
        voipStartedCallId = session.callId
        voipEngine.start(
            scope = viewModelScope,
            callId = session.callId,
            roomId = session.roomId,
            myUid = myUid,
            peerUid = session.peerUid(myUid),
            speakerOn = _uiState.value.isCallSpeakerOn
        )
    }

    private fun attachmentSummary(attachment: ChatAttachment?): String {
        return when (attachment?.type) {
            AttachmentType.VOICE -> "🎤 Voice Note (${attachment.durationSec}d)"
            AttachmentType.IMAGE -> "📷 Gambar"
            AttachmentType.VIDEO -> "🎬 Video"
            AttachmentType.OFFICE -> "📄 ${attachment.fileName}"
            else -> ""
        }
    }
}
