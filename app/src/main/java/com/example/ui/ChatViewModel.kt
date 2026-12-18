package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppLockConfig
import com.example.data.AppLockMode
import com.example.data.AppThemeMode
import com.example.data.AttachmentType
import com.example.data.CallLogDirection
import com.example.data.CallLogEntry
import com.example.data.ChatAttachment
import com.example.data.ChatBackgroundStyle
import com.example.data.ChatMessage
import com.example.data.FirebasePushIdDecoder
import com.example.data.ForwardPayload
import com.example.data.FriendRequest
import com.example.data.GoogleDriveBackupHelper
import com.example.data.MediaAttachmentHelper
import com.example.data.MessageDeliveryState
import com.example.data.PrivateMessage
import com.example.data.TellmeCrypto
import com.example.data.TellmePreferences
import com.example.data.TellmeRepository
import com.example.data.TellmeRingtone
import com.example.data.TellmeUser
import com.example.data.VoipCallSession
import com.example.data.VoipCallStatus
import com.example.data.VoipCallType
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

enum class BannerKind {
    MESSAGE,
    FRIEND_REQUEST,
    FRIEND_CONFIRMED,
    VOICE_CALL,
    VIDEO_CALL
}

data class InAppBannerAlert(
    val id: String,
    val kind: BannerKind,
    val title: String,
    val body: String,
    val targetFriend: TellmeUser? = null
)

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
    val chatBackground: ChatBackgroundStyle = ChatBackgroundStyle.DEFAULT,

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

    // Forward, Heads-Up Banner & Toast Feedback
    val pendingForwardPayload: ForwardPayload? = null,
    val topBannerAlert: InAppBannerAlert? = null,
    val toastFeedback: String? = null,

    // VoIP Voice / Video Call & Call Logs
    val activeCall: VoipCallSession? = null,
    val isCallMuted: Boolean = false,
    val isCallSpeakerOn: Boolean = false,
    val isVideoCallCameraOn: Boolean = true,
    val useFrontCamera: Boolean = true,
    val callLogs: List<CallLogEntry> = emptyList(),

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
    val isPrivateFriendTyping: Boolean = false,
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
    val remoteVideoBitmap: StateFlow<Bitmap?> = voipEngine.remoteVideoBitmap
    private var voipStartedCallId: String? = null
    private var callConnectedAtMillis: Long = 0L
    private val loggedCallIds = mutableSetOf<String>()

    private var pendingPublicMessages = listOf<ChatMessage>()
    private var pendingPrivateMessages = listOf<PrivateMessage>()
    private var activeAuthUid: String? = null
    private var hiddenMessagesJob: Job? = null
    private var bannerDismissJob: Job? = null
    private var typingIdleJob: Job? = null
    private var incomingCallObserverJob: Job? = null
    private var activeCallObserverJob: Job? = null
    private var friendsSignalObserverJob: Job? = null
    private var requestsSignalObserverJob: Job? = null
    private var publicChatObserverJob: Job? = null
    private var privateRoomsObserverJob: Job? = null
    private var observedPrivateRoomsKey: String = ""
    private var lastTypingSentMillis: Long = 0L
    private var appLockInitialized = false
    private var suppressNextBackgroundLock = false

    @Volatile
    private var isAppInForeground = true

    // Notification tracking sets (seeded on first fetch so old history does not notify)
    private var publicInitialized = false
    private val seenPublicIds = mutableSetOf<String>()
    private val initializedPrivateRooms = mutableSetOf<String>()
    private val seenPrivateIds = mutableMapOf<String, MutableSet<String>>()
    private val seenFriendRequestUids = mutableSetOf<String>()
    private var friendReqInitialized = false
    private val seenFriendUids = mutableSetOf<String>()
    private val selfAcceptedFriendUids = mutableSetOf<String>()
    private var friendsListInitialized = false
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
            preferences.chatBackgroundFlow.collect { bg ->
                _uiState.update { it.copy(chatBackground = bg) }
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

        // Periodic sync loop (typing indicator, read receipts, & backup polling alongside Firebase SDK listeners)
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
                    }
                    if (pollTick % 2 == 0) {
                        refreshFriendsAndRequests(user.uid)
                        checkFriendsPrivateNotifications(
                            user = user,
                            friends = _uiState.value.friends,
                            openFriendUid = if (isAppInForeground) privateFriend?.uid else null
                        )
                    }
                    pollVoipCallState(user)
                }
                val delayMs = if (_uiState.value.activePrivateFriend != null) 1400L else 2200L
                delay(delayMs)
            }
        }
    }

    fun setAppForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
    }

    override fun onCleared() {
        super.onCleared()
        stopRealtimeObservers()
        voipEngine.stop()
        TellmeSoundPlayer.stopCallRingTone()
        TellmeSoundPlayer.stopPreview()
    }

    fun clearToastFeedback() {
        _uiState.update { it.copy(toastFeedback = null) }
    }

    fun dismissTopBannerAlert() {
        bannerDismissJob?.cancel()
        _uiState.update { it.copy(topBannerAlert = null) }
    }

    private fun showTopBanner(alert: InAppBannerAlert, autoDismissMillis: Long = 4500L) {
        bannerDismissJob?.cancel()
        _uiState.update { it.copy(topBannerAlert = alert) }
        if (autoDismissMillis > 0L) {
            bannerDismissJob = viewModelScope.launch {
                delay(autoDismissMillis)
                _uiState.update { current ->
                    if (current.topBannerAlert?.id == alert.id) current.copy(topBannerAlert = null)
                    else current
                }
            }
        }
    }

    private fun stopRealtimeObservers() {
        incomingCallObserverJob?.cancel()
        incomingCallObserverJob = null
        activeCallObserverJob?.cancel()
        activeCallObserverJob = null
        friendsSignalObserverJob?.cancel()
        friendsSignalObserverJob = null
        requestsSignalObserverJob?.cancel()
        requestsSignalObserverJob = null
        publicChatObserverJob?.cancel()
        publicChatObserverJob = null
        privateRoomsObserverJob?.cancel()
        privateRoomsObserverJob = null
        observedPrivateRoomsKey = ""
    }

    private fun startRealtimeObservers(user: TellmeUser) {
        stopRealtimeObservers()

        // 1. Firebase SDK Real-Time Incoming VoIP Call Listener (onValue + onChildAdded)
        incomingCallObserverJob = viewModelScope.launch {
            repository.observeIncomingCall(user.uid).collect { incoming ->
                val activeUser = _uiState.value.currentUser ?: return@collect
                if (incoming != null && incoming.status == VoipCallStatus.RINGING) {
                    handleIncomingCallSession(activeUser, incoming)
                }
            }
        }

        // 2. Firebase SDK Real-Time Friend Request Listener
        requestsSignalObserverJob = viewModelScope.launch {
            repository.observeIncomingFriendRequestsSignal(user.uid).collect {
                val activeUser = _uiState.value.currentUser ?: return@collect
                refreshFriendsAndRequests(activeUser.uid)
            }
        }

        // 3. Firebase SDK Real-Time Friends Listener (Detects Confirmed Requests Instantly)
        friendsSignalObserverJob = viewModelScope.launch {
            repository.observeFriendsSignal(user.uid).collect {
                val activeUser = _uiState.value.currentUser ?: return@collect
                refreshFriendsAndRequests(activeUser.uid)
            }
        }

        // 4. Firebase SDK Real-Time Public Chat Listener
        publicChatObserverJob = viewModelScope.launch {
            repository.observePublicChatSignal().collect {
                val activeUser = _uiState.value.currentUser ?: return@collect
                if (!_uiState.value.showProfileCreatedBanner) {
                    refreshPublicMessages(activeUser)
                }
            }
        }
    }

    private fun syncPrivateRoomObservers(user: TellmeUser, friends: List<TellmeUser>) {
        val rooms = friends.map { com.example.data.PinGenerator.buildPrivateRoomId(user.uid, it.uid) }.sorted()
        val key = rooms.joinToString(",")
        if (key == observedPrivateRoomsKey) return
        observedPrivateRoomsKey = key
        privateRoomsObserverJob?.cancel()
        if (rooms.isEmpty()) return

        privateRoomsObserverJob = viewModelScope.launch {
            rooms.forEach { roomId ->
                launch {
                    repository.observePrivateRoomSignal(roomId).collect {
                        val current = _uiState.value.currentUser ?: return@collect
                        if (_uiState.value.showProfileCreatedBanner) return@collect
                        val openFriend = _uiState.value.activePrivateFriend
                        if (openFriend != null &&
                            com.example.data.PinGenerator.buildPrivateRoomId(current.uid, openFriend.uid) == roomId
                        ) {
                            refreshPrivateMessages(current, openFriend)
                        } else {
                            val matchingFriend = _uiState.value.friends.firstOrNull {
                                com.example.data.PinGenerator.buildPrivateRoomId(current.uid, it.uid) == roomId
                            }
                            if (matchingFriend != null) {
                                checkFriendsPrivateNotifications(
                                    user = current,
                                    friends = listOf(matchingFriend),
                                    openFriendUid = if (isAppInForeground) openFriend?.uid else null
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun onAuthUserChanged(firebaseUser: FirebaseUser?) {
        val newUid = firebaseUser?.uid
        if (newUid == null) {
            activeAuthUid = null
            stopRealtimeObservers()
            hiddenMessagesJob?.cancel()
            hiddenMessagesJob = null
            bannerDismissJob?.cancel()
            voipEngine.stop()
            voipStartedCallId = null
            callConnectedAtMillis = 0L
            loggedCallIds.clear()
            TellmeSoundPlayer.stopCallRingTone()
            pendingPublicMessages = emptyList()
            pendingPrivateMessages = emptyList()
            publicInitialized = false
            seenPublicIds.clear()
            initializedPrivateRooms.clear()
            seenPrivateIds.clear()
            friendReqInitialized = false
            seenFriendRequestUids.clear()
            friendsListInitialized = false
            seenFriendUids.clear()
            selfAcceptedFriendUids.clear()
            _uiState.update { state ->
                TellmeUiState(
                    showSplash = state.showSplash,
                    selectedRingtone = state.selectedRingtone,
                    selectedCallRingtone = state.selectedCallRingtone,
                    themeMode = state.themeMode,
                    chatBackground = state.chatBackground,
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
                    val combinedHidden = if (profile != null) {
                        val localHidden = preferences.getHiddenMessageIdsSnapshot(profile.uid)
                        val remoteHidden = repository.fetchHiddenMessageIds(profile.uid).getOrNull().orEmpty()
                        if (remoteHidden.isNotEmpty()) {
                            preferences.hideMessagesForUser(profile.uid, remoteHidden)
                        }
                        localHidden + remoteHidden
                    } else {
                        emptySet()
                    }
                    _uiState.update {
                        it.copy(
                            isProfileLoading = false,
                            currentUser = profile?.copy(isOnline = true),
                            hiddenMessageIds = it.hiddenMessageIds + combinedHidden,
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
                        launch { repository.refreshAndSyncFcmToken(profile.uid) }
                        refreshCallLogs(profile.uid)
                        refreshFriendsAndRequests(profile.uid)
                        refreshPublicMessages(profile)
                        startRealtimeObservers(profile)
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
                launch { repository.refreshAndSyncFcmToken(user.uid) }
                refreshFriendsAndRequests(user.uid)
                refreshPublicMessages(user)
                startRealtimeObservers(user)
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            when (tab) {
                MainTab.PUBLIC_CHAT -> refreshPublicMessages(user)
                MainTab.CHATS -> {
                    refreshFriendsAndRequests(user.uid)
                    refreshCallLogs(user.uid)
                }
                MainTab.FRIENDS -> refreshFriendsAndRequests(user.uid)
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

    fun selectChatBackground(style: ChatBackgroundStyle) {
        viewModelScope.launch {
            preferences.setChatBackground(style)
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

    fun updateProfilePhoto(
        uri: Uri,
        cropSquare: Boolean = false,
        zoomScale: Float = 1f,
        panXFraction: Float = 0f,
        panYFraction: Float = 0f
    ) {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.isUpdatingPhoto) return
        _uiState.update { it.copy(isUpdatingPhoto = true, profileActionMessage = null) }

        viewModelScope.launch {
            val encodedResult = MediaAttachmentHelper.encodeProfileAvatarWithOptions(
                context = getApplication<Application>().applicationContext,
                uri = uri,
                cropSquare = cropSquare,
                zoomScale = zoomScale,
                panXFraction = panXFraction,
                panYFraction = panYFraction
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
        selfAcceptedFriendUids.add(request.fromUid)
        seenFriendUids.add(request.fromUid)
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
                    selfAcceptedFriendUids.remove(request.fromUid)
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
                val appCtx = getApplication<Application>().applicationContext
                val msgTone = _uiState.value.selectedRingtone

                if (!friendReqInitialized) {
                    friendReqInitialized = true
                    seenFriendRequestUids.addAll(newReqs.map { it.fromUid })
                } else {
                    val unseenReq = newReqs.firstOrNull { it.fromUid !in seenFriendRequestUids }
                    seenFriendRequestUids.addAll(newReqs.map { it.fromUid })
                    if (unseenReq != null) {
                        TellmeNotificationHelper.showIncomingFriendRequestNotification(
                            context = appCtx,
                            fromUsername = unseenReq.fromUsername,
                            notificationId = 3000 + unseenReq.fromUid.hashCode(),
                            ringtone = msgTone,
                            silentInNotification = isAppInForeground
                        )
                        if (isAppInForeground) {
                            TellmeSoundPlayer.playIncomingMessageTone(appCtx, msgTone)
                        }
                        showTopBanner(
                            InAppBannerAlert(
                                id = "req_${unseenReq.fromUid}_${unseenReq.createdAt}",
                                kind = BannerKind.FRIEND_REQUEST,
                                title = "Permintaan Pertemanan Baru",
                                body = "${unseenReq.fromUsername} ingin menambahkan Anda sebagai teman."
                            )
                        )
                    }
                }

                if (!friendsListInitialized) {
                    friendsListInitialized = true
                    seenFriendUids.addAll(list.map { it.uid })
                } else {
                    val confirmedFriend = list.firstOrNull {
                        it.uid !in seenFriendUids && it.uid !in selfAcceptedFriendUids
                    }
                    seenFriendUids.addAll(list.map { it.uid })
                    selfAcceptedFriendUids.retainAll(list.map { it.uid }.toSet())
                    if (confirmedFriend != null) {
                        val name = confirmedFriend.username.ifBlank { confirmedFriend.nama }
                        TellmeNotificationHelper.showFriendRequestConfirmedNotification(
                            context = appCtx,
                            friendUsername = name,
                            notificationId = 4000 + confirmedFriend.uid.hashCode(),
                            ringtone = msgTone,
                            silentInNotification = isAppInForeground
                        )
                        if (isAppInForeground) {
                            TellmeSoundPlayer.playIncomingMessageTone(appCtx, msgTone)
                        }
                        showTopBanner(
                            InAppBannerAlert(
                                id = "confirmed_${confirmedFriend.uid}_${System.currentTimeMillis()}",
                                kind = BannerKind.FRIEND_CONFIRMED,
                                title = "Permintaan Pertemanan Disetujui",
                                body = "$name telah menyetujui permintaan pertemanan Anda.",
                                targetFriend = confirmedFriend
                            )
                        )
                    }
                }

                _uiState.value.currentUser?.let { activeUser ->
                    syncPrivateRoomObservers(activeUser, list)
                }

                val latestCallLogs = if (pollTick % 4 == 0 || _uiState.value.callLogs.isEmpty()) {
                    repository.fetchCallLogs(myUid).getOrElse { _uiState.value.callLogs }
                } else {
                    _uiState.value.callLogs
                }

                _uiState.update { state ->
                    state.copy(
                        friends = list,
                        incomingFriendRequests = newReqs,
                        blockedUsers = blocked,
                        callLogs = latestCallLogs,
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
                attachment = payload.attachment,
                friendVisibleOnline = friend.isVisibleOnline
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
            preferences.hideMessageForUser(user.uid, messageId)
            val res = repository.deletePublicMessage(messageId, actorUid = user.uid)
            res.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            hiddenMessageIds = it.hiddenMessageIds + messageId,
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
            preferences.hideMessageForUser(user.uid, messageId)
            val res = repository.deletePrivateMessage(user.uid, friend.uid, messageId)
            res.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            hiddenMessageIds = it.hiddenMessageIds + messageId,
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
                        val isWatchingPublic = isAppInForeground &&
                            state.activePrivateFriend == null &&
                            !state.showMyProfile &&
                            !state.showSettings &&
                            state.selectedTab == MainTab.PUBLIC_CHAT
                        val appCtx = getApplication<Application>().applicationContext
                        if (!isWatchingPublic) {
                            val notifTitle = "Chat Umum • ${latest.sender}"
                            val notifBody = latest.text.ifBlank { attachmentSummary(latest.attachment) }
                            TellmeNotificationHelper.showIncomingMessageNotification(
                                context = appCtx,
                                title = notifTitle,
                                body = notifBody,
                                notificationId = 1001,
                                ringtone = state.selectedRingtone,
                                silentInNotification = isAppInForeground
                            )
                            if (isAppInForeground) {
                                TellmeSoundPlayer.playIncomingMessageTone(appCtx, state.selectedRingtone)
                            }
                            showTopBanner(
                                InAppBannerAlert(
                                    id = "pub_${latest.id}",
                                    kind = BannerKind.MESSAGE,
                                    title = notifTitle,
                                    body = notifBody
                                )
                            )
                        }
                    }
                }

                val currentFriends = _uiState.value.friends
                val publicTickState = when {
                    user.stealthMode -> MessageDeliveryState.SENT_OFFLINE_SINGLE
                    currentFriends.isNotEmpty() && currentFriends.none { it.isVisibleOnline } ->
                        MessageDeliveryState.SENT_OFFLINE_SINGLE
                    else -> MessageDeliveryState.DELIVERED_DOUBLE_GRAY
                }
                val hiddenSet = _uiState.value.hiddenMessageIds
                val resolvedServerMessages = serverMessages
                    .filterNot { it.id in hiddenSet }
                    .map { msg -> msg.copy(deliveryState = publicTickState) }

                _uiState.update { state ->
                    state.copy(
                        publicMessages = resolvedServerMessages + pendingPublicMessages,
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
        typingIdleJob?.cancel()
        lastTypingSentMillis = 0L
        _uiState.update {
            it.copy(
                activePrivateFriend = friend,
                showSettings = false,
                showMyProfile = false,
                privateMessages = emptyList(),
                privateMessageInput = "",
                isInitialPrivateLoading = true,
                isPrivateFriendTyping = false,
                privateChatError = null
            )
        }
        viewModelScope.launch {
            refreshPrivateMessages(user, friend)
        }
    }

    fun closePrivateChat() {
        val user = _uiState.value.currentUser
        val friend = _uiState.value.activePrivateFriend
        typingIdleJob?.cancel()
        lastTypingSentMillis = 0L
        if (user != null && friend != null) {
            viewModelScope.launch {
                repository.setPrivateTypingStatus(user.uid, friend.uid, false)
            }
        }
        pendingPrivateMessages = emptyList()
        _uiState.update {
            it.copy(
                activePrivateFriend = null,
                privateMessages = emptyList(),
                privateMessageInput = "",
                isPrivateFriendTyping = false,
                privateChatError = null
            )
        }
    }

    private fun notifyPrivateTypingActivity(hasText: Boolean) {
        val user = _uiState.value.currentUser ?: return
        val friend = _uiState.value.activePrivateFriend ?: return
        if (!hasText) {
            typingIdleJob?.cancel()
            lastTypingSentMillis = 0L
            viewModelScope.launch {
                repository.setPrivateTypingStatus(user.uid, friend.uid, false)
            }
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastTypingSentMillis > 2500L) {
            lastTypingSentMillis = now
            viewModelScope.launch {
                repository.setPrivateTypingStatus(user.uid, friend.uid, true)
            }
        }
        typingIdleJob?.cancel()
        typingIdleJob = viewModelScope.launch {
            delay(4500L)
            lastTypingSentMillis = 0L
            repository.setPrivateTypingStatus(user.uid, friend.uid, false)
        }
    }

    fun onPrivateMessageInputChanged(text: String) {
        _uiState.update { it.copy(privateMessageInput = text, privateChatError = null) }
        notifyPrivateTypingActivity(text.isNotEmpty())
    }

    fun appendEmojiToPrivateInput(emoji: String) {
        val next = _uiState.value.privateMessageInput + emoji
        _uiState.update {
            it.copy(privateMessageInput = next, privateChatError = null)
        }
        notifyPrivateTypingActivity(next.isNotEmpty())
    }

    fun backspacePrivateInput() {
        var remainingNotEmpty = false
        _uiState.update { state ->
            val current = state.privateMessageInput
            if (current.isEmpty()) return@update state
            val lastCodePoint = Character.codePointBefore(current, current.length)
            val charCount = Character.charCount(lastCodePoint)
            val updated = current.dropLast(charCount)
            remainingNotEmpty = updated.isNotEmpty()
            state.copy(privateMessageInput = updated)
        }
        notifyPrivateTypingActivity(remainingNotEmpty)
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
        typingIdleJob?.cancel()
        lastTypingSentMillis = 0L

        _uiState.update {
            it.copy(
                privateMessageInput = if (attachment == null) "" else it.privateMessageInput,
                isSendingPrivate = true,
                privateChatError = null,
                privateMessages = it.privateMessages + optimistic
            )
        }

        viewModelScope.launch {
            repository.setPrivateTypingStatus(user.uid, friend.uid, false)
            val latestFriend = _uiState.value.friends.firstOrNull { it.uid == friend.uid } ?: friend
            val result = repository.sendPrivateMessage(
                myUid = user.uid,
                myUsername = user.username,
                friendUid = friend.uid,
                text = text,
                attachment = attachment,
                friendVisibleOnline = latestFriend.isVisibleOnline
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
        val currentFriend = _uiState.value.friends.firstOrNull { it.uid == friend.uid } ?: friend
        val result = repository.fetchPrivateChatSnapshot(
            myUid = user.uid,
            friendUid = friend.uid,
            friendVisibleOnline = currentFriend.isVisibleOnline
        )
        result.fold(
            onSuccess = { snapshot ->
                val hiddenSet = _uiState.value.hiddenMessageIds
                val serverMessages = if (hiddenSet.isEmpty()) {
                    snapshot.messages
                } else {
                    snapshot.messages.filterNot { it.id in hiddenSet }
                }
                val seenSet = seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }
                if (!initializedPrivateRooms.contains(friend.uid)) {
                    initializedPrivateRooms.add(friend.uid)
                    seenSet.addAll(serverMessages.map { it.id })
                } else {
                    val incomingWhileOpen = serverMessages.filter {
                        it.id !in seenSet && it.senderUid != user.uid
                    }
                    seenSet.addAll(serverMessages.map { it.id })
                    if (incomingWhileOpen.isNotEmpty()) {
                        val appCtx = getApplication<Application>().applicationContext
                        if (isAppInForeground) {
                            TellmeSoundPlayer.playIncomingMessageTone(
                                context = appCtx,
                                ringtone = _uiState.value.selectedRingtone,
                                volume = 0.58f
                            )
                        } else {
                            val latest = incomingWhileOpen.last()
                            val notifTitle = "Pesan dari ${friend.username}"
                            val notifBody = latest.text.ifBlank { attachmentSummary(latest.attachment) }
                            TellmeNotificationHelper.showIncomingMessageNotification(
                                context = appCtx,
                                title = notifTitle,
                                body = notifBody,
                                notificationId = 2000 + friend.uid.hashCode(),
                                ringtone = _uiState.value.selectedRingtone,
                                silentInNotification = false
                            )
                        }
                    }
                }

                // Mark incoming messages as read only when my own stealth mode is OFF
                val latestPeerMsgTs = serverMessages
                    .filter { it.senderUid == friend.uid }
                    .maxOfOrNull { it.timestampMillis } ?: 0L
                if (latestPeerMsgTs > 0L && !user.stealthMode) {
                    repository.markPrivateChatRead(user.uid, friend.uid, latestPeerMsgTs)
                }

                _uiState.update { state ->
                    if (state.activePrivateFriend?.uid != friend.uid) return@update state
                    state.copy(
                        privateMessages = serverMessages + pendingPrivateMessages,
                        isPrivateFriendTyping = snapshot.isFriendTyping,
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
        friends: List<TellmeUser>,
        openFriendUid: String? = null
    ) {
        val ringtone = _uiState.value.selectedRingtone
        val appCtx = getApplication<Application>().applicationContext
        friends.forEach { friend ->
            if (friend.uid == openFriendUid) return@forEach
            val result = repository.fetchPrivateMessages(
                myUid = user.uid,
                friendUid = friend.uid,
                friendVisibleOnline = friend.isVisibleOnline
            )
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
                    if (!user.stealthMode) {
                        val maxTs = incoming.maxOfOrNull { it.timestampMillis } ?: System.currentTimeMillis()
                        repository.markPrivateChatDelivered(user.uid, friend.uid, maxTs)
                    }
                    val notifTitle = "Pesan dari ${friend.username}"
                    val notifBody = latest.text.ifBlank { attachmentSummary(latest.attachment) }
                    TellmeNotificationHelper.showIncomingMessageNotification(
                        context = appCtx,
                        title = notifTitle,
                        body = notifBody,
                        notificationId = 2000 + friend.uid.hashCode(),
                        ringtone = ringtone,
                        silentInNotification = isAppInForeground
                    )
                    if (isAppInForeground) {
                        TellmeSoundPlayer.playIncomingMessageTone(appCtx, ringtone)
                    }
                    showTopBanner(
                        InAppBannerAlert(
                            id = "priv_${latest.id}",
                            kind = BannerKind.MESSAGE,
                            title = notifTitle,
                            body = notifBody,
                            targetFriend = friend
                        )
                    )
                }
            }
        }
    }

    // =====================================================================
    // ENCRYPTED VOIP VOICE / VIDEO CALL LIFECYCLE & CALL LOGS
    // =====================================================================

    private suspend fun refreshCallLogs(myUid: String) {
        val res = repository.fetchCallLogs(myUid)
        res.onSuccess { logs ->
            _uiState.update { it.copy(callLogs = logs) }
        }
    }

    fun deleteCallLog(logId: String) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.deleteCallLog(user.uid, logId)
            _uiState.update { state ->
                state.copy(callLogs = state.callLogs.filterNot { it.id == logId })
            }
        }
    }

    private fun recordCallLogIfNeeded(
        session: VoipCallSession,
        myUid: String,
        endedByRemoteStatus: VoipCallStatus? = null
    ) {
        if (session.callId.isBlank() || !loggedCallIds.add(session.callId)) return
        val wasConnected = callConnectedAtMillis > 0L
        val durationSec = if (wasConnected) {
            ((System.currentTimeMillis() - callConnectedAtMillis) / 1000L).toInt().coerceAtLeast(1)
        } else {
            0
        }
        val direction = when {
            session.callerUid == myUid -> CallLogDirection.OUTGOING
            wasConnected -> CallLogDirection.INCOMING
            endedByRemoteStatus == VoipCallStatus.DECLINED -> CallLogDirection.MISSED
            else -> CallLogDirection.MISSED
        }
        val entry = CallLogEntry(
            id = session.callId,
            peerUid = session.peerUid(myUid),
            peerName = session.peerName(myUid),
            peerFoto = session.peerFoto(myUid),
            callType = session.callType,
            direction = direction,
            timestampMillis = session.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            durationSec = durationSec
        )
        _uiState.update { state ->
            state.copy(
                callLogs = (listOf(entry) + state.callLogs.filterNot { it.id == entry.id })
                    .sortedByDescending { it.timestampMillis }
            )
        }
        viewModelScope.launch {
            repository.saveCallLog(myUid, entry)
        }
    }

    fun startVoiceCall(friend: TellmeUser) {
        startCall(friend, VoipCallType.AUDIO)
    }

    fun startVideoCall(friend: TellmeUser) {
        startCall(friend, VoipCallType.VIDEO)
    }

    private fun startCall(friend: TellmeUser, callType: VoipCallType) {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.activeCall != null) return
        viewModelScope.launch {
            val res = repository.initiateVoipCall(user, friend, callType)
            res.fold(
                onSuccess = { session ->
                    voipStartedCallId = null
                    callConnectedAtMillis = 0L
                    val isVideo = callType == VoipCallType.VIDEO
                    _uiState.update {
                        it.copy(
                            activeCall = session,
                            isCallMuted = false,
                            isCallSpeakerOn = isVideo,
                            isVideoCallCameraOn = true,
                            useFrontCamera = true
                        )
                    }
                    startActiveCallObserver(user, session.callId)
                    TellmeSoundPlayer.startCallRingTone(
                        getApplication<Application>().applicationContext,
                        _uiState.value.selectedCallRingtone,
                        isIncoming = false
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(toastFeedback = err.message ?: "Gagal memulai panggilan")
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
        dismissTopBannerAlert()
        viewModelScope.launch {
            repository.updateCallStatus(session, VoipCallStatus.CONNECTED)
            val connected = session.copy(status = VoipCallStatus.CONNECTED)
            val isVideo = connected.callType == VoipCallType.VIDEO
            _uiState.update {
                it.copy(
                    activeCall = connected,
                    isCallSpeakerOn = isVideo || it.isCallSpeakerOn,
                    isVideoCallCameraOn = true,
                    useFrontCamera = true
                )
            }
            startActiveCallObserver(user, connected.callId)
            startVoipEngineIfNeeded(connected, user.uid)
        }
    }

    fun declineIncomingCall() {
        val session = _uiState.value.activeCall ?: return
        val user = _uiState.value.currentUser
        activeCallObserverJob?.cancel()
        activeCallObserverJob = null
        TellmeSoundPlayer.stopCallRingTone()
        TellmeNotificationHelper.cancelNotification(
            getApplication<Application>().applicationContext,
            9001
        )
        dismissTopBannerAlert()
        if (user != null) {
            recordCallLogIfNeeded(session, user.uid, VoipCallStatus.DECLINED)
        }
        voipEngine.stop()
        voipStartedCallId = null
        callConnectedAtMillis = 0L
        _uiState.update {
            it.copy(
                activeCall = null,
                isCallMuted = false,
                isCallSpeakerOn = false,
                isVideoCallCameraOn = true
            )
        }
        viewModelScope.launch {
            repository.updateCallStatus(session, VoipCallStatus.DECLINED)
        }
    }

    fun endActiveCall() {
        val session = _uiState.value.activeCall ?: return
        val user = _uiState.value.currentUser
        activeCallObserverJob?.cancel()
        activeCallObserverJob = null
        TellmeSoundPlayer.stopCallRingTone()
        TellmeNotificationHelper.cancelNotification(
            getApplication<Application>().applicationContext,
            9001
        )
        dismissTopBannerAlert()
        if (user != null) {
            recordCallLogIfNeeded(session, user.uid, VoipCallStatus.ENDED)
        }
        voipEngine.stop()
        voipStartedCallId = null
        callConnectedAtMillis = 0L
        _uiState.update {
            it.copy(
                activeCall = null,
                isCallMuted = false,
                isCallSpeakerOn = false,
                isVideoCallCameraOn = true
            )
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

    fun toggleCallCamera() {
        val next = !_uiState.value.isVideoCallCameraOn
        _uiState.update { it.copy(isVideoCallCameraOn = next) }
        if (!next) {
            voipEngine.notifyLocalVideoPaused()
        }
    }

    fun flipCallCamera() {
        _uiState.update { it.copy(useFrontCamera = !it.useFrontCamera) }
    }

    fun sendLocalVideoFrame(jpegBytes: ByteArray) {
        if (_uiState.value.isVideoCallCameraOn) {
            voipEngine.sendLocalVideoFrame(jpegBytes)
        }
    }

    private fun startActiveCallObserver(user: TellmeUser, callId: String) {
        activeCallObserverJob?.cancel()
        activeCallObserverJob = viewModelScope.launch {
            repository.observeCallSession(callId).collect { remote ->
                val currentCall = _uiState.value.activeCall ?: return@collect
                if (currentCall.callId != callId) return@collect
                applyRemoteCallSessionUpdate(user, currentCall, remote)
            }
        }
    }

    private suspend fun handleIncomingCallSession(user: TellmeUser, incoming: VoipCallSession) {
        if (_uiState.value.activeCall != null) return
        val blocked = repository.isBlockedEitherWay(user.uid, incoming.callerUid)
        if (blocked) {
            repository.updateCallStatus(incoming, VoipCallStatus.DECLINED)
            return
        }
        val isVideo = incoming.callType == VoipCallType.VIDEO
        callConnectedAtMillis = 0L
        _uiState.update {
            it.copy(
                activeCall = incoming,
                isCallMuted = false,
                isCallSpeakerOn = isVideo,
                isVideoCallCameraOn = true,
                useFrontCamera = true
            )
        }
        startActiveCallObserver(user, incoming.callId)
        val appCtx = getApplication<Application>().applicationContext
        val callRingtone = _uiState.value.selectedCallRingtone
        TellmeNotificationHelper.showIncomingCallNotification(
            context = appCtx,
            callerName = incoming.callerName,
            callRingtone = callRingtone,
            isVideoCall = isVideo,
            silentInNotification = true
        )
        showTopBanner(
            InAppBannerAlert(
                id = "call_${incoming.callId}",
                kind = if (isVideo) BannerKind.VIDEO_CALL else BannerKind.VOICE_CALL,
                title = if (isVideo) "Video Call Masuk" else "Panggilan Suara Masuk",
                body = "${incoming.callerName} sedang memanggil Anda…"
            ),
            autoDismissMillis = 15_000L
        )
        TellmeSoundPlayer.startCallRingTone(
            context = appCtx,
            ringtone = callRingtone,
            isIncoming = true
        )
    }

    private fun applyRemoteCallSessionUpdate(
        user: TellmeUser,
        currentCall: VoipCallSession,
        remote: VoipCallSession?
    ) {
        if (remote == null ||
            remote.status == VoipCallStatus.ENDED ||
            remote.status == VoipCallStatus.DECLINED
        ) {
            activeCallObserverJob?.cancel()
            activeCallObserverJob = null
            TellmeSoundPlayer.stopCallRingTone()
            TellmeNotificationHelper.cancelNotification(
                getApplication<Application>().applicationContext,
                9001
            )
            dismissTopBannerAlert()
            recordCallLogIfNeeded(currentCall, user.uid, remote?.status)
            voipEngine.stop()
            voipStartedCallId = null
            callConnectedAtMillis = 0L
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
                    isVideoCallCameraOn = true,
                    toastFeedback = reason
                )
            }
        } else if (remote.status == VoipCallStatus.CONNECTED) {
            TellmeSoundPlayer.stopCallRingTone()
            TellmeNotificationHelper.cancelNotification(
                getApplication<Application>().applicationContext,
                9001
            )
            dismissTopBannerAlert()
            _uiState.update { it.copy(activeCall = remote) }
            startVoipEngineIfNeeded(remote, user.uid)
        }
    }

    private suspend fun pollVoipCallState(user: TellmeUser) {
        val currentCall = _uiState.value.activeCall
        if (currentCall == null) {
            val incoming = repository.fetchIncomingCall(user.uid).getOrNull()
            if (incoming != null && incoming.status == VoipCallStatus.RINGING) {
                handleIncomingCallSession(user, incoming)
            }
        } else {
            val remote = repository.fetchCallSession(currentCall.callId).getOrNull()
            applyRemoteCallSessionUpdate(user, currentCall, remote)
        }
    }

    private fun startVoipEngineIfNeeded(session: VoipCallSession, myUid: String) {
        if (voipStartedCallId == session.callId) return
        voipStartedCallId = session.callId
        callConnectedAtMillis = System.currentTimeMillis()
        val isVideo = session.callType == VoipCallType.VIDEO
        voipEngine.start(
            scope = viewModelScope,
            callId = session.callId,
            roomId = session.roomId,
            myUid = myUid,
            peerUid = session.peerUid(myUid),
            speakerOn = _uiState.value.isCallSpeakerOn || isVideo,
            isVideoCall = isVideo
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
