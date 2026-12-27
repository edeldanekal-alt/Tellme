package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppLockConfig
import com.example.data.AppLockMode
import com.example.data.AppThemeMode
import com.example.data.AttachmentType
import com.example.data.BlockedByMeException
import com.example.data.CallLogDirection
import com.example.data.CallLogEntry
import com.example.data.ChatAttachment
import com.example.data.ChatBackgroundStyle
import com.example.data.ChatMessage
import com.example.data.CloudinaryUploader
import com.example.data.CustomRingtoneItem
import com.example.data.CustomStickerItem
import com.example.data.CustomStickerStore
import com.example.data.FirebasePushIdDecoder
import com.example.data.ForwardPayload
import com.example.data.FriendRequest
import com.example.data.GoogleDriveBackupHelper
import com.example.data.GroupInvite
import com.example.data.MediaAttachmentHelper
import com.example.data.MessageDeliveryState
import com.example.data.OutgoingFriendRequest
import com.example.data.PinGenerator
import com.example.data.PrivateMessage
import com.example.data.TellmeCrypto
import com.example.data.TellmeDatabase
import com.example.data.TellmeGroup
import com.example.data.TellmeLocalMediaStore
import com.example.data.TellmeMediaCacheManager
import com.example.data.TellmeOfflineCache
import com.example.data.TellmePreferences
import com.example.data.TellmeRepository
import com.example.data.TellmeRingtone
import com.example.data.StatusMediaType
import com.example.data.TellmeStatusItem
import com.example.data.TellmeStatusRepository
import com.example.data.TellmeUser
import com.example.data.UserStatusGroup
import com.example.data.VideoCompressor
import com.example.data.VoipCallSession
import com.example.data.VoipCallStatus
import com.example.data.VoipCallType
import com.example.data.resolveMessageDeliveryState
import com.example.ui.components.CartoonSticker
import com.example.notifications.CallNotificationDismissReceiver
import com.example.notifications.TellmeNotificationHelper
import com.example.notifications.TellmeSoundPlayer
import com.example.notifications.TellmeTransferService
import com.example.voip.TellmeWebRtcEngine
import com.example.voip.VoipNetworkQuality
import com.example.voip.WebRtcDebugInfo
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import org.webrtc.EglBase
import org.webrtc.VideoTrack
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class MainTab {
    CHATS,
    STATUS,
    GROUPS,
    FRIENDS
}

enum class BannerKind {
    MESSAGE,
    GROUP_MESSAGE,
    GROUP_INVITE,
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
    val targetFriend: TellmeUser? = null,
    val targetGroup: TellmeGroup? = null
)

data class TellmeUiState(
    val showSplash: Boolean = true,
    val isProfileLoading: Boolean = false,
    val currentUser: TellmeUser? = null,
    val showProfileCreatedBanner: Boolean = false,
    val profileLoadError: String? = null,
    val isOfflineMode: Boolean = false,
    val selectedTab: MainTab = MainTab.CHATS,
    val showMyProfile: Boolean = false,
    val showSettings: Boolean = false,
    val activePrivateFriend: TellmeUser? = null,
    val activeGroup: TellmeGroup? = null,

    // App Settings (DataStore)
    val selectedRingtone: TellmeRingtone = TellmeRingtone.DEFAULT_MESSAGE,
    val selectedCallRingtone: TellmeRingtone = TellmeRingtone.DEFAULT_CALL,
    val customRingtones: List<CustomRingtoneItem> = emptyList(),
    val selectedCustomMessageRingtoneId: String = "",
    val selectedCustomCallRingtoneId: String = "",
    val customStickers: List<CustomStickerItem> = emptyList(),
    val vibrateEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DEFAULT,
    val chatBackground: ChatBackgroundStyle = ChatBackgroundStyle.DEFAULT,
    val sparkleModeEnabled: Boolean = false,

    // App Lock (PIN 6 Digit / Password)
    val appLockConfig: AppLockConfig = AppLockConfig(),
    val isAppLocked: Boolean = false,
    val appLockError: String? = null,

    // Per-user hidden ("Delete for me") messages, pinned & hidden Recent chats
    val hiddenMessageIds: Set<String> = emptySet(),
    val hiddenRecentChatUids: Set<String> = emptySet(),
    val pinnedChatOrder: List<String> = emptyList(),
    val privateChatSearchIndex: Map<String, String> = emptyMap(),
    val privateChatLastTimestamp: Map<String, Long> = emptyMap(),
    val privateChatUnreadCounts: Map<String, Int> = emptyMap(),

    // Google Drive Cloud Backup & Restore
    val isDriveBusy: Boolean = false,
    val driveProgress: Float = 0f,
    val driveProgressLabel: String = "",
    val driveStatusMessage: String? = null,
    val lastBackupMillis: Long = 0L,

    // Create profile form
    val isCreatingProfile: Boolean = false,
    val createProfileError: String? = null,

    // Profile actions
    val isUpdatingName: Boolean = false,
    val isUpdatingPhoto: Boolean = false,
    val isUpdatingStealth: Boolean = false,
    val isUpdatingStatus: Boolean = false,
    val profileActionMessage: String? = null,

    // Friends, Requests & Blocklist
    val friends: List<TellmeUser> = emptyList(),
    val incomingFriendRequests: List<FriendRequest> = emptyList(),
    val outgoingFriendRequests: List<OutgoingFriendRequest> = emptyList(),
    val blockedUsers: List<TellmeUser> = emptyList(),
    val isLoadingFriends: Boolean = false,
    val isRefreshingHome: Boolean = false,
    val addFriendInput: String = "",
    val isAddingFriend: Boolean = false,
    val addFriendFeedback: String? = null,
    val addFriendIsError: Boolean = false,
    val addFriendBlockedTarget: TellmeUser? = null,
    val blockedCallTarget: TellmeUser? = null,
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
    val isCallMinimized: Boolean = false,
    val callLogs: List<CallLogEntry> = emptyList(),

    // Connectivity indicator
    val isOnline: Boolean = true,

    // Groups & Invites (acceptance gated)
    val groups: List<TellmeGroup> = emptyList(),
    val incomingGroupInvites: List<GroupInvite> = emptyList(),
    val isCreatingGroup: Boolean = false,
    val groupMessages: List<PrivateMessage> = emptyList(),
    val groupMessageInput: String = "",
    val isSendingGroup: Boolean = false,
    val isInitialGroupLoading: Boolean = false,
    val isLoadingOlderGroupMessages: Boolean = false,
    val hasMoreOlderGroupMessages: Boolean = false,
    val groupChatError: String? = null,

    // Private 1-on-1 chat
    val privateMessages: List<PrivateMessage> = emptyList(),
    val privateMessageInput: String = "",
    val isSendingPrivate: Boolean = false,
    val isInitialPrivateLoading: Boolean = false,
    val isLoadingOlderPrivateMessages: Boolean = false,
    val hasMoreOlderPrivateMessages: Boolean = false,
    val isPrivateFriendTyping: Boolean = false,
    val privateChatError: String? = null,

    // Storage management
    val storageCacheBytes: Long = 0L,
    val storageDbBytes: Long = 0L,
    val isClearingCache: Boolean = false,

    // Cleared-before timestamps ("Hapus chat ini untuk saya")
    val privateChatClearedBeforeTs: Map<String, Long> = emptyMap(),

    // Reply / Edit state (private & group)
    val replyingToPrivateMessage: PrivateMessage? = null,
    val editingPrivateMessage: PrivateMessage? = null,
    val replyingToGroupMessage: PrivateMessage? = null,
    val editingGroupMessage: PrivateMessage? = null,

    // Group voice/video conference signaling
    val groupCallParticipants: List<TellmeUser> = emptyList(),
    val isInGroupCall: Boolean = false,

    // WhatsApp-style Status Updates (24h Photo/Video + optional MP3 music)
    val myStatuses: List<TellmeStatusItem> = emptyList(),
    val friendStatusGroups: List<UserStatusGroup> = emptyList(),
    val viewedStatusIds: Set<String> = emptySet(),
    val showStatusComposer: Boolean = false,
    val isUploadingStatus: Boolean = false,
    val statusUploadProgress: Int = 0,
    val statusUploadLabel: String = "",
    val statusUploadError: String? = null
)

class ChatViewModel @JvmOverloads constructor(
    application: Application,
    private val repository: TellmeRepository = TellmeRepository(),
    private val preferences: TellmePreferences = TellmePreferences(application.applicationContext)
) : AndroidViewModel(application) {

    private val offlineCache = TellmeOfflineCache(application.applicationContext)

    private val _uiState = MutableStateFlow(TellmeUiState())
    val uiState: StateFlow<TellmeUiState> = _uiState.asStateFlow()

    private val voipEngine = TellmeWebRtcEngine(application.applicationContext, repository)
    val eglContext: StateFlow<EglBase.Context?> = voipEngine.eglContext
    val localVideoTrack: StateFlow<VideoTrack?> = voipEngine.localVideoTrack
    val remoteVideoTrack: StateFlow<VideoTrack?> = voipEngine.remoteVideoTrack
    val voipNetworkQuality: StateFlow<VoipNetworkQuality> = voipEngine.networkQuality
    val iceConnected: StateFlow<Boolean> = voipEngine.iceConnected
    val webrtcDebugInfo: StateFlow<WebRtcDebugInfo> = voipEngine.debugInfo
    private var voipStartedCallId: String? = null
    private var callConnectedAtMillis: Long = 0L
    private val loggedCallIds = mutableSetOf<String>()
    private val inFlightSendIds = mutableSetOf<String>()
    private var outgoingCallWriteCompleted = true
    private var outgoingCallTimeoutJob: Job? = null

    private var pendingGroupMessages = listOf<PrivateMessage>()
    private var pendingPrivateMessages = listOf<PrivateMessage>()
    private val activePrivateMessagesMap = LinkedHashMap<String, PrivateMessage>()
    private var activePrivateChatJob: Job? = null
    private var activePrivateMetaJob: Job? = null
    private var activePrivateRoomId: String? = null
    private var activePrivatePeerDeliveredTs: Long = 0L
    private var activePrivatePeerReadTs: Long = 0L
    private var activePrivateDeletedIds: Set<String> = emptySet()
    private var activePrivateInitialBatchDone = false
    private var pendingNotificationChatId: String? = null
    private var pendingNotificationSenderUid: String? = null
    private var pendingNotificationTab: String? = null
    private var pendingOpenRequests: Boolean = false
    private var activeAuthUid: String? = null
    private var hiddenMessagesJob: Job? = null
    private var hiddenRecentChatsJob: Job? = null
    private var pinnedChatsJob: Job? = null
    private var friendshipRepairDoneForUid: String? = null
    private var wasOnlineForFlush = true
    private var bannerDismissJob: Job? = null
    private var typingIdleJob: Job? = null
    private var incomingCallObserverJob: Job? = null
    @Volatile
    private var observedIncomingCallUid: String = ""
    private var activeCallObserverJob: Job? = null
    private var friendsSignalObserverJob: Job? = null
    private var requestsSignalObserverJob: Job? = null
    private var outgoingRequestsSignalObserverJob: Job? = null
    private var privateRoomsObserverJob: Job? = null
    private var observedPrivateRoomsKey: String = ""
    private var userGroupsObserverJob: Job? = null
    private var groupInvitesObserverJob: Job? = null
    private var groupChatsObserverJob: Job? = null
    private var observedGroupChatsKey: String = ""
    private var connectionObserverJob: Job? = null
    private var offlineGraceJob: Job? = null
    private var deliveryFallbackTickerJob: Job? = null
    private var serverTimeOffsetObserverJob: Job? = null
    private var privateCacheSaveJob: Job? = null
    private var groupCallObserverJob: Job? = null
    private var usersPresenceObserverJob: Job? = null
    private var observedPresenceKey: String = ""
    private var statusesObserverJob: Job? = null
    private var viewedStatusesObserverJob: Job? = null
    private var observedStatusUidsKey: String = ""
    private var latestRawStatusesByUser: Map<String, List<TellmeStatusItem>> = emptyMap()
    private var outgoingRingbackStartedCallId: String? = null
    private val pausedUploadMsgIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val cancelledUploadMsgIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val pausedVideoUploads = java.util.concurrent.ConcurrentHashMap<String, PausedVideoUploadState>()
    private val activeMediaUploadJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
    private val activeMediaTempFiles = java.util.concurrent.ConcurrentHashMap<String, File>()
    private var validatedNetworkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var firebaseInfoConnected = false
    @Volatile private var hasValidatedNetwork = false
    private val fallbackLoggedMsgIds = mutableSetOf<String>()
    private var lastTypingSentMillis: Long = 0L
    private var appLockInitialized = false
    private var suppressNextBackgroundLock = false

    @Volatile
    private var isAppInForeground = true

    // Notification tracking sets (seeded on first fetch so old history does not notify)
    private var initialPrivateCheckDone = false
    private val initializedPrivateRooms = mutableSetOf<String>()
    private val seenPrivateIds = mutableMapOf<String, MutableSet<String>>()
    private val initializedGroupChats = mutableSetOf<String>()
    private val seenGroupMessageIds = mutableMapOf<String, MutableSet<String>>()
    private var groupInvitesInitialized = false
    private val seenGroupInviteIds = mutableSetOf<String>()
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
                    callRingtone = _uiState.value.selectedCallRingtone,
                    vibrateEnabled = _uiState.value.vibrateEnabled
                )
            }
        }

        viewModelScope.launch {
            preferences.selectedCallRingtoneFlow.collect { callRingtone ->
                _uiState.update { it.copy(selectedCallRingtone = callRingtone) }
                TellmeNotificationHelper.ensureChannels(
                    context = getApplication<Application>().applicationContext,
                    messageRingtone = _uiState.value.selectedRingtone,
                    callRingtone = callRingtone,
                    vibrateEnabled = _uiState.value.vibrateEnabled
                )
            }
        }

        viewModelScope.launch {
            preferences.customRingtonesFlow.collect { items ->
                _uiState.update { it.copy(customRingtones = items) }
            }
        }

        viewModelScope.launch {
            preferences.selectedCustomMessageRingtoneIdFlow.collect { id ->
                _uiState.update { it.copy(selectedCustomMessageRingtoneId = id) }
            }
        }

        viewModelScope.launch {
            preferences.selectedCustomCallRingtoneIdFlow.collect { id ->
                _uiState.update { it.copy(selectedCustomCallRingtoneId = id) }
            }
        }

        viewModelScope.launch {
            val loaded = CustomStickerStore.loadAll(getApplication<Application>().applicationContext)
            _uiState.update { it.copy(customStickers = loaded) }
            CustomStickerStore.updates.collect {
                val refreshed = CustomStickerStore.loadAll(getApplication<Application>().applicationContext)
                _uiState.update { it.copy(customStickers = refreshed) }
            }
        }

        viewModelScope.launch {
            preferences.vibrateEnabledFlow.collect { enabled ->
                _uiState.update { it.copy(vibrateEnabled = enabled) }
                TellmeNotificationHelper.ensureChannels(
                    context = getApplication<Application>().applicationContext,
                    messageRingtone = _uiState.value.selectedRingtone,
                    callRingtone = _uiState.value.selectedCallRingtone,
                    vibrateEnabled = enabled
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
            preferences.sparkleModeFlow.collect { enabled ->
                _uiState.update { it.copy(sparkleModeEnabled = enabled) }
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

        // Fast splash dismissal: skip login flash when a cached signed-in session exists
        viewModelScope.launch {
            val signedOut = preferences.isExplicitlySignedOut()
            val lastUid = if (!signedOut) preferences.getLastActiveUid() else ""
            if (lastUid.isNotBlank()) {
                val cached = offlineCache.loadSnapshot(lastUid)
                if (cached?.user != null) {
                    val initialValidated = checkHasValidatedNetworkNow()
                    hasValidatedNetwork = initialValidated
                    seenFriendUids.addAll(cached.friends.map { it.uid })
                    _uiState.update { state ->
                        if (state.currentUser != null) state
                        else state.copy(
                            isProfileLoading = false,
                            currentUser = cached.user.copy(isOnline = initialValidated),
                            friends = cached.friends,
                            groups = cached.groups,
                            callLogs = cached.callLogs,
                            privateChatUnreadCounts = cached.privateChatUnreadCounts,
                            privateChatClearedBeforeTs = cached.privateChatClearedBeforeTs,
                            isOnline = initialValidated,
                            isOfflineMode = !initialValidated,
                            showProfileCreatedBanner = false,
                            profileLoadError = null
                        )
                    }
                }
                delay(200L)
                _uiState.update { it.copy(showSplash = false) }
            } else {
                delay(200L)
                _uiState.update { it.copy(showSplash = false) }
            }
        }

        // Lightweight loop: only refreshes active group room or active call backup alongside realtime Firebase listeners.
        // Friendlist polling removed (handled by realtime observeFriendsSignal). Presence heartbeat runs every 60s while foregrounded.
        viewModelScope.launch {
            var lastPresenceHeartbeatMs = System.currentTimeMillis()
            while (isActive) {
                val state = _uiState.value
                val user = state.currentUser
                if (user != null && !state.showProfileCreatedBanner) {
                    val activeGroup = state.activeGroup
                    if (activeGroup != null) {
                        refreshGroupMessages(user, activeGroup)
                    }
                    if (state.activeCall != null) {
                        pollVoipCallState(user)
                    }
                    val nowMs = System.currentTimeMillis()
                    if (isAppInForeground && nowMs - lastPresenceHeartbeatMs >= 60_000L) {
                        lastPresenceHeartbeatMs = nowMs
                        viewModelScope.launch {
                            runCatching {
                                repository.updateStealthAndPresence(
                                    uid = user.uid,
                                    isOnline = true,
                                    stealthMode = user.stealthMode
                                )
                            }
                        }
                    }
                }
                val delayMs = when {
                    _uiState.value.activeCall != null -> 2000L
                    _uiState.value.activeGroup != null -> 2000L
                    else -> 10_000L
                }
                delay(delayMs)
            }
        }
    }

    fun setAppForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
        val user = _uiState.value.currentUser
        val friend = _uiState.value.activePrivateFriend
        if (inForeground) {
            if (user != null) {
                viewModelScope.launch {
                    runCatching {
                        repository.updateStealthAndPresence(
                            uid = user.uid,
                            isOnline = true,
                            stealthMode = user.stealthMode
                        )
                    }
                }
            }
            if (user != null && friend != null && activePrivateChatJob == null) {
                attachActivePrivateChatListeners(user, friend)
            }
        } else {
            if (user != null) {
                TellmeTransferService.ioScope.launch {
                    runCatching {
                        repository.updateStealthAndPresence(
                            uid = user.uid,
                            isOnline = false,
                            stealthMode = user.stealthMode
                        )
                    }
                }
            }
            detachActivePrivateChatListeners()
        }
    }

    override fun onCleared() {
        super.onCleared()
        detachActivePrivateChatListeners()
        stopIncomingCallListener()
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

    private fun stopIncomingCallListener() {
        incomingCallObserverJob?.cancel()
        incomingCallObserverJob = null
        observedIncomingCallUid = ""
    }

    private fun ensureIncomingCallListener(uid: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        if (observedIncomingCallUid == cleanUid && incomingCallObserverJob?.isActive == true) {
            return
        }
        stopIncomingCallListener()
        observedIncomingCallUid = cleanUid
        voipEngine.warmUp()
        incomingCallObserverJob = viewModelScope.launch {
            repository.observeIncomingCall(cleanUid).collect { incoming ->
                if (incoming != null && incoming.status == VoipCallStatus.RINGING) {
                    val activeUser = _uiState.value.currentUser ?: TellmeUser(
                        uid = cleanUid,
                        username = "",
                        nama = ""
                    )
                    handleIncomingCallSession(activeUser, incoming)
                }
            }
        }
    }

    private fun stopRealtimeObservers() {
        activeCallObserverJob?.cancel()
        activeCallObserverJob = null
        friendsSignalObserverJob?.cancel()
        friendsSignalObserverJob = null
        requestsSignalObserverJob?.cancel()
        requestsSignalObserverJob = null
        outgoingRequestsSignalObserverJob?.cancel()
        outgoingRequestsSignalObserverJob = null
        privateRoomsObserverJob?.cancel()
        privateRoomsObserverJob = null
        observedPrivateRoomsKey = ""
        userGroupsObserverJob?.cancel()
        userGroupsObserverJob = null
        groupInvitesObserverJob?.cancel()
        groupInvitesObserverJob = null
        groupChatsObserverJob?.cancel()
        groupChatsObserverJob = null
        observedGroupChatsKey = ""
        connectionObserverJob?.cancel()
        connectionObserverJob = null
        offlineGraceJob?.cancel()
        offlineGraceJob = null
        unregisterValidatedNetworkCallback()
        serverTimeOffsetObserverJob?.cancel()
        serverTimeOffsetObserverJob = null
        outgoingCallTimeoutJob?.cancel()
        outgoingCallTimeoutJob = null
        usersPresenceObserverJob?.cancel()
        usersPresenceObserverJob = null
        observedPresenceKey = ""
        statusesObserverJob?.cancel()
        statusesObserverJob = null
        viewedStatusesObserverJob?.cancel()
        viewedStatusesObserverJob = null
        observedStatusUidsKey = ""
        latestRawStatusesByUser = emptyMap()
    }

    private fun refreshPresenceSubscription() {
        val state = _uiState.value
        val myUid = state.currentUser?.uid
        syncStatusObservers()
        val uids = buildSet {
            state.friends.forEach { add(it.uid) }
            state.activePrivateFriend?.uid?.let { add(it) }
            state.inspectedFriendProfile?.uid?.let { add(it) }
        }.filter { it.isNotBlank() && it != myUid }.sorted()
        val key = uids.joinToString(",")
        if (key == observedPresenceKey && (key.isEmpty() || usersPresenceObserverJob?.isActive == true)) {
            return
        }
        usersPresenceObserverJob?.cancel()
        usersPresenceObserverJob = null
        observedPresenceKey = key
        if (uids.isEmpty()) return
        usersPresenceObserverJob = viewModelScope.launch {
            repository.observeUsersPresence(uids).collect { presenceMap ->
                if (presenceMap.isEmpty()) return@collect
                _uiState.update { cur ->
                    val updatedFriends = cur.friends.map { f ->
                        val p = presenceMap[f.uid] ?: return@map f
                        f.copy(
                            isOnline = p.isOnline,
                            stealthMode = p.stealthMode,
                            lastSeen = maxOf(f.lastSeen, p.lastSeen)
                        )
                    }
                    val updatedActive = cur.activePrivateFriend?.let { f ->
                        val p = presenceMap[f.uid]
                        if (p != null) {
                            f.copy(
                                isOnline = p.isOnline,
                                stealthMode = p.stealthMode,
                                lastSeen = maxOf(f.lastSeen, p.lastSeen)
                            )
                        } else {
                            f
                        }
                    }
                    val updatedInspected = cur.inspectedFriendProfile?.let { f ->
                        val p = presenceMap[f.uid]
                        if (p != null) {
                            f.copy(
                                isOnline = p.isOnline,
                                stealthMode = p.stealthMode,
                                lastSeen = maxOf(f.lastSeen, p.lastSeen)
                            )
                        } else {
                            f
                        }
                    }
                    cur.copy(
                        friends = updatedFriends,
                        activePrivateFriend = updatedActive,
                        inspectedFriendProfile = updatedInspected
                    )
                }
            }
        }
    }

    /**
     * Checks whether ANY active network (WiFi or Cellular — even when Airplane Mode is ON
     * with WiFi manually enabled!) currently has NET_CAPABILITY_VALIDATED.
     * Airplane Mode is intentionally NEVER inspected.
     */
    private fun checkHasValidatedNetworkNow(): Boolean {
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return runCatching {
            val activeCaps = cm.getNetworkCapabilities(cm.activeNetwork)
            if (activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) {
                return@runCatching true
            }
            @Suppress("DEPRECATION")
            cm.allNetworks.any { net ->
                val caps = cm.getNetworkCapabilities(net)
                caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }.getOrDefault(false)
    }

    private fun registerValidatedNetworkCallback() {
        unregisterValidatedNetworkCallback()
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        hasValidatedNetwork = checkHasValidatedNetworkNow()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                hasValidatedNetwork = checkHasValidatedNetworkNow()
                evaluateConnectivityState(reason = "network_available")
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val validated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                hasValidatedNetwork = validated || checkHasValidatedNetworkNow()
                evaluateConnectivityState(reason = "caps_validated=$validated")
            }

            override fun onLost(network: Network) {
                hasValidatedNetwork = checkHasValidatedNetworkNow()
                evaluateConnectivityState(reason = "network_lost")
            }
        }
        validatedNetworkCallback = cb
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, cb)
        }.onFailure { err ->
            Log.w("TellmeNet", "NetworkCallback registration failed: ${err.message}")
        }
    }

    private fun unregisterValidatedNetworkCallback() {
        val cb = validatedNetworkCallback ?: return
        validatedNetworkCallback = null
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun markConnectionOnline(reason: String) {
        offlineGraceJob?.cancel()
        offlineGraceJob = null
        val reconnected = !wasOnlineForFlush
        wasOnlineForFlush = true
        _uiState.update { state ->
            if (state.isOnline && !state.isOfflineMode) state
            else state.copy(isOnline = true, isOfflineMode = false)
        }
        if (reconnected) {
            Log.d("TellmeNet", "ONLINE ($reason)")
            val activeUser = _uiState.value.currentUser
            val activeFriend = _uiState.value.activePrivateFriend
            if (activeUser != null && activeFriend != null) {
                viewModelScope.launch {
                    flushPendingPrivateMessages(activeUser, activeFriend)
                }
                publishActivePrivateMessages(activeUser, activeFriend)
            }
        }
    }

    private fun evaluateConnectivityState(reason: String) {
        if (firebaseInfoConnected || hasValidatedNetwork) {
            markConnectionOnline(reason)
            return
        }
        // Only show "Offline - menampilkan data terakhir" after >5s with BOTH
        // .info/connected == false AND no NET_CAPABILITY_VALIDATED network.
        if (offlineGraceJob?.isActive == true) return
        offlineGraceJob = viewModelScope.launch {
            delay(5_000L)
            hasValidatedNetwork = checkHasValidatedNetworkNow()
            if (!firebaseInfoConnected && !hasValidatedNetwork) {
                wasOnlineForFlush = false
                Log.d("TellmeNet", "OFFLINE after 5s grace ($reason)")
                _uiState.update { state ->
                    if (!state.isOnline && state.isOfflineMode) state
                    else state.copy(isOnline = false, isOfflineMode = true)
                }
            } else {
                markConnectionOnline("grace_recovered")
            }
        }
    }

    private fun startRealtimeObservers(user: TellmeUser) {
        stopRealtimeObservers()

        // -1. Sync Firebase server time offset (.info/serverTimeOffset) against phone clock skew
        serverTimeOffsetObserverJob = viewModelScope.launch {
            repository.observeServerTimeOffset().collect { }
        }

        // 0. Real-time connectivity: Firebase .info/connected + NET_CAPABILITY_VALIDATED (never checks Airplane Mode!)
        registerValidatedNetworkCallback()
        if (hasValidatedNetwork) {
            markConnectionOnline("initial_validated_network")
        }
        connectionObserverJob = viewModelScope.launch {
            repository.observeConnectionState().collect { connected ->
                firebaseInfoConnected = connected
                hasValidatedNetwork = checkHasValidatedNetworkNow()
                if (connected) {
                    markConnectionOnline("firebase_info_connected")
                    val activeUser = _uiState.value.currentUser
                    val activeFriend = _uiState.value.activePrivateFriend
                    if (activeUser != null && activeFriend != null) {
                        publishActivePrivateMessages(activeUser, activeFriend)
                    }
                } else {
                    evaluateConnectivityState("firebase_info_disconnected")
                }
            }
        }

        // Pre-warm WebRTC EglBase + PeerConnectionFactory in background for 0ms call startup
        voipEngine.warmUp()

        // 1. Keep Firestore + RTDB real-time incoming call listener attached continuously while logged in
        ensureIncomingCallListener(user.uid)

        // 2. Firebase SDK Real-Time Friend Request Listener
        requestsSignalObserverJob = viewModelScope.launch {
            repository.observeIncomingFriendRequestsSignal(user.uid).collect {
                val activeUser = _uiState.value.currentUser ?: return@collect
                refreshFriendsAndRequests(activeUser.uid)
            }
        }

        // 2b. Firebase SDK Real-Time Outgoing Pending Friend Request Listener
        outgoingRequestsSignalObserverJob = viewModelScope.launch {
            repository.observeOutgoingFriendRequestsSignal(user.uid).collect {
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

        // 4. Firebase SDK Real-Time Joined Groups Listener
        userGroupsObserverJob = viewModelScope.launch {
            repository.observeUserGroupsSignal(user.uid).collect {
                val activeUser = _uiState.value.currentUser ?: return@collect
                refreshGroupsAndInvites(activeUser.uid)
            }
        }

        // 5. Firebase SDK Real-Time Group Invites Listener
        groupInvitesObserverJob = viewModelScope.launch {
            repository.observeGroupInvitesSignal(user.uid).collect {
                val activeUser = _uiState.value.currentUser ?: return@collect
                refreshGroupsAndInvites(activeUser.uid)
            }
        }

        // 6. Real-Time WhatsApp-style Status Updates (24h Photo / Video + MP3)
        viewedStatusesObserverJob = viewModelScope.launch {
            TellmeStatusRepository.observeViewedStatusIds(user.uid).collect { viewedIds ->
                _uiState.update { it.copy(viewedStatusIds = viewedIds) }
                publishStatusListFromRaw()
            }
        }
        syncStatusObservers(force = true)
    }

    private fun syncPrivateRoomObservers(user: TellmeUser, friends: List<TellmeUser>) {
        val rooms = friends.map { PinGenerator.buildPrivateRoomId(user.uid, it.uid) }.sorted()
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
                            PinGenerator.buildPrivateRoomId(current.uid, openFriend.uid) == roomId
                        ) {
                            // Open private chat is driven directly by ChildEventListener; never re-fetch!
                            return@collect
                        } else {
                            val matchingFriend = _uiState.value.friends.firstOrNull {
                                PinGenerator.buildPrivateRoomId(current.uid, it.uid) == roomId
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

    private fun syncGroupChatObservers(user: TellmeUser, groups: List<TellmeGroup>) {
        val ids = groups.map { it.groupId }.sorted()
        val key = ids.joinToString(",")
        if (key == observedGroupChatsKey) return
        observedGroupChatsKey = key
        groupChatsObserverJob?.cancel()
        if (ids.isEmpty()) return

        groupChatsObserverJob = viewModelScope.launch {
            ids.forEach { gid ->
                launch {
                    repository.observeGroupChatSignal(gid).collect {
                        val current = _uiState.value.currentUser ?: return@collect
                        if (_uiState.value.showProfileCreatedBanner) return@collect
                        val openGroup = _uiState.value.activeGroup
                        if (openGroup != null && openGroup.groupId == gid) {
                            refreshGroupMessages(current, openGroup)
                        } else {
                            val matchingGroup = _uiState.value.groups.firstOrNull { it.groupId == gid }
                            if (matchingGroup != null) {
                                checkGroupChatNotifications(current, matchingGroup)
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
            friendshipRepairDoneForUid = null
            stopRealtimeObservers()
            hiddenMessagesJob?.cancel()
            hiddenMessagesJob = null
            hiddenRecentChatsJob?.cancel()
            hiddenRecentChatsJob = null
            pinnedChatsJob?.cancel()
            pinnedChatsJob = null
            bannerDismissJob?.cancel()
            stopIncomingCallListener()
            viewModelScope.launch { preferences.setLastActiveUid("") }
            voipEngine.stop()
            voipStartedCallId = null
            callConnectedAtMillis = 0L
            loggedCallIds.clear()
            TellmeSoundPlayer.stopCallRingTone()
            pendingGroupMessages = emptyList()
            pendingPrivateMessages = emptyList()
            initialPrivateCheckDone = false
            initializedPrivateRooms.clear()
            seenPrivateIds.clear()
            initializedGroupChats.clear()
            seenGroupMessageIds.clear()
            groupInvitesInitialized = false
            seenGroupInviteIds.clear()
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
                    vibrateEnabled = state.vibrateEnabled,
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
            ensureIncomingCallListener(newUid)
            return
        }
        activeAuthUid = newUid
        // Attach real-time incoming call listener immediately on login (stays alive across screens & onStop)
        ensureIncomingCallListener(newUid)
        viewModelScope.launch { preferences.setLastActiveUid(newUid) }
        hiddenMessagesJob?.cancel()
        hiddenMessagesJob = viewModelScope.launch {
            preferences.hiddenMessageIdsFlow(newUid).collect { hiddenIds ->
                _uiState.update { it.copy(hiddenMessageIds = hiddenIds) }
            }
        }
        hiddenRecentChatsJob?.cancel()
        hiddenRecentChatsJob = viewModelScope.launch {
            preferences.hiddenRecentChatUidsFlow(newUid).collect { hiddenUids ->
                _uiState.update { it.copy(hiddenRecentChatUids = hiddenUids) }
            }
        }
        pinnedChatsJob?.cancel()
        pinnedChatsJob = viewModelScope.launch {
            preferences.pinnedChatOrderFlow(newUid).collect { order ->
                _uiState.update { it.copy(pinnedChatOrder = order) }
            }
        }
        loadUserProfile(newUid)
    }

    fun retryLoadProfile(uid: String) {
        loadUserProfile(uid)
    }

    private fun loadUserProfile(uid: String) {
        viewModelScope.launch {
            val cached = offlineCache.loadSnapshot(uid)
            val localHidden = preferences.getHiddenMessageIdsSnapshot(uid)
            val localHiddenRecent = preferences.getHiddenRecentChatUidsSnapshot(uid)
            val localPinnedOrder = preferences.getPinnedChatOrderSnapshot(uid)
            val initialValidated = checkHasValidatedNetworkNow()
            hasValidatedNetwork = initialValidated
            val cachedSearchIndex = buildSearchIndexFromCache(uid, cached?.privateChats.orEmpty())
            val cachedTimestamps = buildMap<String, Long> {
                putAll(buildLastTimestampFromCache(uid, cached?.privateChats.orEmpty()))
                cached?.privateChatTimestamps?.forEach { (k, v) ->
                    val prev = this[k] ?: 0L
                    if (v > prev) put(k, v)
                }
            }
            if (cached?.user != null) {
                seenFriendUids.addAll(cached.friends.map { it.uid })
                repository.keepSyncedCoreData(uid, cached.friends.map { it.uid })
                _uiState.update {
                    it.copy(
                        showSplash = false,
                        isProfileLoading = false,
                        currentUser = cached.user.copy(isOnline = initialValidated),
                        friends = cached.friends,
                        groups = cached.groups,
                        callLogs = cached.callLogs,
                        hiddenMessageIds = it.hiddenMessageIds + localHidden,
                        hiddenRecentChatUids = it.hiddenRecentChatUids + localHiddenRecent,
                        pinnedChatOrder = localPinnedOrder,
                        privateChatSearchIndex = cachedSearchIndex,
                        privateChatLastTimestamp = cachedTimestamps,
                        privateChatUnreadCounts = cached.privateChatUnreadCounts,
                        privateChatClearedBeforeTs = cached.privateChatClearedBeforeTs,
                        isOnline = initialValidated,
                        isOfflineMode = !initialValidated,
                        showProfileCreatedBanner = false,
                        profileLoadError = null
                    )
                }
                refreshPresenceSubscription()
            } else {
                _uiState.update {
                    it.copy(
                        isProfileLoading = true,
                        hiddenRecentChatUids = it.hiddenRecentChatUids + localHiddenRecent,
                        pinnedChatOrder = localPinnedOrder,
                        privateChatSearchIndex = cachedSearchIndex,
                        privateChatLastTimestamp = cachedTimestamps,
                        privateChatUnreadCounts = cached?.privateChatUnreadCounts.orEmpty(),
                        privateChatClearedBeforeTs = cached?.privateChatClearedBeforeTs.orEmpty(),
                        profileLoadError = null
                    )
                }
            }

            val result = repository.fetchUserProfile(uid, useCache = false)
            result.fold(
                onSuccess = { profile ->
                    val combinedHidden = if (profile != null) {
                        val remoteHidden = repository.fetchHiddenMessageIds(profile.uid).getOrNull().orEmpty()
                        if (remoteHidden.isNotEmpty()) {
                            preferences.hideMessagesForUser(profile.uid, remoteHidden)
                        }
                        localHidden + remoteHidden
                    } else {
                        emptySet()
                    }
                    val onlineProfile = profile?.copy(isOnline = true)
                    if (onlineProfile != null) {
                        offlineCache.saveUser(onlineProfile)
                    }
                    _uiState.update {
                        it.copy(
                            isProfileLoading = false,
                            currentUser = onlineProfile,
                            hiddenMessageIds = it.hiddenMessageIds + combinedHidden,
                            showProfileCreatedBanner = false,
                            profileLoadError = null,
                            isOnline = true,
                            isOfflineMode = false
                        )
                    }
                    if (onlineProfile != null) {
                        repository.updateStealthAndPresence(
                            uid = onlineProfile.uid,
                            isOnline = true,
                            stealthMode = onlineProfile.stealthMode
                        )
                        viewModelScope.launch {
                            repository.refreshAndSaveUserFcmToken(onlineProfile.uid)
                        }
                        startRealtimeObservers(onlineProfile)
                        viewModelScope.launch { refreshCallLogs(onlineProfile.uid) }
                        viewModelScope.launch { refreshFriendsAndRequests(onlineProfile.uid) }
                    }
                },
                onFailure = { error ->
                    if (cached?.user != null) {
                        // Offline read-only mode: keep cached profile, friends, groups, and chat histories
                        _uiState.update {
                            it.copy(
                                isProfileLoading = false,
                                isOnline = false,
                                isOfflineMode = true,
                                profileLoadError = null
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isProfileLoading = false,
                                isOnline = false,
                                profileLoadError = TellmeRepository.friendlyNetworkMessage(
                                    error,
                                    TellmeRepository.NO_CONNECTION_TEXT
                                )
                            )
                        }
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
                    offlineCache.saveUser(createdUser)
                    _uiState.update {
                        it.copy(
                            isCreatingProfile = false,
                            currentUser = createdUser,
                            showProfileCreatedBanner = true,
                            createProfileError = null,
                            isOnline = true,
                            isOfflineMode = false
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isCreatingProfile = false,
                            createProfileError = TellmeRepository.friendlyNetworkMessage(
                                error,
                                "Gagal menyimpan profil"
                            )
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
                startRealtimeObservers(user)
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            when (tab) {
                MainTab.CHATS -> {
                    refreshFriendsAndRequests(user.uid)
                    refreshCallLogs(user.uid)
                }
                MainTab.STATUS -> syncStatusObservers(force = true)
                MainTab.GROUPS -> refreshGroupsAndInvites(user.uid)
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
        refreshStorageStats()
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            val stats = TellmeMediaCacheManager.getStorageStats(getApplication<Application>().applicationContext)
            _uiState.update {
                it.copy(
                    storageCacheBytes = stats.cacheBytes,
                    storageDbBytes = stats.databaseBytes
                )
            }
        }
    }

    fun clearAppCache() {
        if (_uiState.value.isClearingCache) return
        _uiState.update { it.copy(isClearingCache = true) }
        viewModelScope.launch {
            val appCtx = getApplication<Application>().applicationContext
            val freed = TellmeMediaCacheManager.clearCacheOnly(appCtx)
            val stats = TellmeMediaCacheManager.getStorageStats(appCtx)
            _uiState.update {
                it.copy(
                    isClearingCache = false,
                    storageCacheBytes = stats.cacheBytes,
                    storageDbBytes = stats.databaseBytes,
                    toastFeedback = if (freed > 0L) {
                        "Cache dibersihkan (${TellmeMediaCacheManager.formatBytes(freed)})"
                    } else {
                        "Cache sudah bersih"
                    }
                )
            }
        }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false, driveStatusMessage = null) }
    }

    private fun activeCustomMessageRingtonePath(): String? {
        val state = _uiState.value
        val id = state.selectedCustomMessageRingtoneId
        if (id.isBlank()) return null
        return state.customRingtones.firstOrNull { it.id == id && !it.isForCall }?.filePath
    }

    private fun activeCustomCallRingtonePath(): String? {
        val state = _uiState.value
        val id = state.selectedCustomCallRingtoneId
        if (id.isBlank()) return null
        return state.customRingtones.firstOrNull { it.id == id && it.isForCall }?.filePath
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

    fun selectCustomMessageRingtone(item: CustomRingtoneItem) {
        viewModelScope.launch {
            preferences.selectCustomMessageRingtone(item.id)
        }
        TellmeSoundPlayer.previewCustomAudioFile(item.filePath)
    }

    fun selectCustomCallRingtone(item: CustomRingtoneItem) {
        viewModelScope.launch {
            preferences.selectCustomCallRingtone(item.id)
        }
        TellmeSoundPlayer.previewCustomAudioFile(item.filePath)
    }

    fun importCustomRingtone(uri: Uri, isForCall: Boolean) {
        val appCtx = getApplication<Application>().applicationContext
        viewModelScope.launch {
            val res = CustomStickerStore.copyRingtoneToInternal(appCtx, uri, isForCall)
            res.fold(
                onSuccess = { item ->
                    preferences.addCustomRingtone(item, selectImmediately = true)
                    TellmeSoundPlayer.previewCustomAudioFile(item.filePath)
                    _uiState.update { it.copy(toastFeedback = "Ringtone \"${item.name}\" ditambahkan") }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(toastFeedback = err.message ?: "Gagal menambahkan ringtone") }
                }
            )
        }
    }

    fun deleteCustomRingtone(item: CustomRingtoneItem) {
        viewModelScope.launch {
            val removed = preferences.deleteCustomRingtone(item.id)
            if (removed != null) {
                runCatching { java.io.File(removed.filePath).delete() }
            }
            _uiState.update { it.copy(toastFeedback = "Ringtone \"${item.name}\" dihapus") }
        }
    }

    fun onCustomStickerCreated(item: CustomStickerItem) {
        _uiState.update {
            it.copy(
                customStickers = listOf(item) + it.customStickers.filterNot { s -> s.id == item.id },
                toastFeedback = "Stiker \"${item.label}\" disimpan"
            )
        }
    }

    fun deleteCustomSticker(item: CustomStickerItem) {
        val appCtx = getApplication<Application>().applicationContext
        viewModelScope.launch {
            val updated = CustomStickerStore.deleteSticker(appCtx, item.id)
            _uiState.update {
                it.copy(
                    customStickers = updated,
                    toastFeedback = "Stiker \"${item.label}\" dihapus"
                )
            }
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

    fun setSparkleMode(enabled: Boolean) {
        _uiState.update { it.copy(sparkleModeEnabled = enabled) }
        viewModelScope.launch {
            preferences.setSparkleMode(enabled)
        }
    }

    fun setVibrateEnabled(enabled: Boolean) {
        _uiState.update { it.copy(vibrateEnabled = enabled) }
        TellmeNotificationHelper.ensureChannels(
            context = getApplication<Application>().applicationContext,
            messageRingtone = _uiState.value.selectedRingtone,
            callRingtone = _uiState.value.selectedCallRingtone,
            vibrateEnabled = enabled
        )
        viewModelScope.launch {
            preferences.setVibrateEnabled(enabled)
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
        _uiState.update {
            it.copy(
                isDriveBusy = false,
                driveProgress = 0f,
                driveProgressLabel = "",
                driveStatusMessage = message
            )
        }
    }

    fun backupChatsToGoogleDrive(accessToken: String) {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.isDriveBusy) return
        val appCtx = getApplication<Application>().applicationContext
        _uiState.update {
            it.copy(
                isDriveBusy = true,
                driveProgress = 0.02f,
                driveProgressLabel = "Menyiapkan backup…",
                driveStatusMessage = "Menyiapkan & mengenkripsi backup di latar belakang…"
            )
        }
        TellmeTransferService.launchTask(
            context = appCtx,
            title = "Backup Google Drive Tellme",
            initialDetail = "Menyiapkan data…"
        ) { reportServiceProgress ->
            val exportRes = repository.exportCloudBackupPayload(user.uid) { frac, label ->
                val mapped = (frac * 0.45f).coerceIn(0.02f, 0.45f)
                reportServiceProgress(mapped, label)
                _uiState.update {
                    it.copy(
                        driveProgress = mapped,
                        driveProgressLabel = label
                    )
                }
            }
            exportRes.fold(
                onSuccess = { envelope ->
                    val uploadRes = GoogleDriveBackupHelper.uploadEncryptedBackup(
                        accessToken = accessToken,
                        encryptedPayloadJson = envelope
                    ) { frac, label ->
                        val mapped = (0.45f + frac * 0.55f).coerceIn(0.45f, 0.99f)
                        reportServiceProgress(mapped, label)
                        _uiState.update {
                            it.copy(
                                driveProgress = mapped,
                                driveProgressLabel = label
                            )
                        }
                    }
                    uploadRes.fold(
                        onSuccess = {
                            val now = System.currentTimeMillis()
                            preferences.setLastBackupMillis(now)
                            reportServiceProgress(1f, "Backup selesai")
                            _uiState.update {
                                it.copy(
                                    isDriveBusy = false,
                                    driveProgress = 1f,
                                    driveProgressLabel = "Selesai",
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
                                    driveProgress = 0f,
                                    driveProgressLabel = "",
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
                            driveProgress = 0f,
                            driveProgressLabel = "",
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
        val appCtx = getApplication<Application>().applicationContext
        _uiState.update {
            it.copy(
                isDriveBusy = true,
                driveProgress = 0.02f,
                driveProgressLabel = "Menghubungkan ke Google Drive…",
                driveStatusMessage = "Mengunduh & memulihkan backup di latar belakang…"
            )
        }
        TellmeTransferService.launchTask(
            context = appCtx,
            title = "Restore Google Drive Tellme",
            initialDetail = "Mencari file backup…"
        ) { reportServiceProgress ->
            val downloadRes = GoogleDriveBackupHelper.downloadEncryptedBackup(accessToken) { frac, label ->
                val mapped = (frac * 0.45f).coerceIn(0.02f, 0.45f)
                reportServiceProgress(mapped, label)
                _uiState.update {
                    it.copy(
                        driveProgress = mapped,
                        driveProgressLabel = label
                    )
                }
            }
            downloadRes.fold(
                onSuccess = { encryptedJson ->
                    val restoreRes = repository.restoreCloudBackupPayload(
                        myUid = user.uid,
                        rawEnvelopeJson = encryptedJson
                    ) { frac, label ->
                        val mapped = (0.45f + frac * 0.55f).coerceIn(0.45f, 0.99f)
                        reportServiceProgress(mapped, label)
                        _uiState.update {
                            it.copy(
                                driveProgress = mapped,
                                driveProgressLabel = label
                            )
                        }
                    }
                    restoreRes.fold(
                        onSuccess = { summary ->
                            val remoteHidden = repository.fetchHiddenMessageIds(user.uid).getOrNull()
                            if (!remoteHidden.isNullOrEmpty()) {
                                preferences.hideMessagesForUser(user.uid, remoteHidden)
                            }
                            refreshFriendsAndRequests(user.uid)
                            reportServiceProgress(1f, "Restore selesai")
                            _uiState.update {
                                it.copy(
                                    isDriveBusy = false,
                                    driveProgress = 1f,
                                    driveProgressLabel = "Selesai",
                                    driveStatusMessage = summary,
                                    toastFeedback = "Data chat berhasil dipulihkan"
                                )
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    isDriveBusy = false,
                                    driveProgress = 0f,
                                    driveProgressLabel = "",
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
                            driveProgress = 0f,
                            driveProgressLabel = "",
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
                    val updatedUser = _uiState.value.currentUser?.copy(nama = clean)
                    if (updatedUser != null) offlineCache.saveUser(updatedUser)
                    _uiState.update { state ->
                        state.copy(
                            isUpdatingName = false,
                            currentUser = updatedUser ?: state.currentUser,
                            profileActionMessage = "Nama berhasil diubah menjadi $clean"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isUpdatingName = false,
                            profileActionMessage = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal mengubah nama"
                            )
                        )
                    }
                }
            )
        }
    }

    fun updateProfileStatus(newStatus: String) {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.isUpdatingStatus) return
        val clean = newStatus.trim().take(140)
        _uiState.update { it.copy(isUpdatingStatus = true, profileActionMessage = null) }
        viewModelScope.launch {
            val result = repository.updateProfileStatus(user.uid, clean)
            result.fold(
                onSuccess = { updatedAt ->
                    val updatedUser = _uiState.value.currentUser?.copy(
                        statusText = clean,
                        statusUpdatedAt = updatedAt
                    )
                    if (updatedUser != null) offlineCache.saveUser(updatedUser)
                    _uiState.update { state ->
                        state.copy(
                            isUpdatingStatus = false,
                            currentUser = updatedUser ?: state.currentUser,
                            profileActionMessage = if (clean.isBlank()) {
                                "Status profil dikosongkan"
                            } else {
                                "Status diperbarui: \"$clean\""
                            }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isUpdatingStatus = false,
                            profileActionMessage = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal memperbarui status"
                            )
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
                            val updatedUser = _uiState.value.currentUser?.copy(foto = dataUri)
                            if (updatedUser != null) offlineCache.saveUser(updatedUser)
                            _uiState.update { state ->
                                state.copy(
                                    isUpdatingPhoto = false,
                                    currentUser = updatedUser ?: state.currentUser,
                                    profileActionMessage = "Foto profil berhasil diperbarui"
                                )
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    isUpdatingPhoto = false,
                                    profileActionMessage = TellmeRepository.friendlyNetworkMessage(
                                        err,
                                        "Gagal menyimpan foto profil"
                                    )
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
                    _uiState.value.currentUser?.let { offlineCache.saveUser(it) }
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
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            isUpdatingStealth = false,
                            currentUser = state.currentUser?.copy(stealthMode = !enabled),
                            profileActionMessage = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal mengubah Mode Stealth"
                            )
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
            withTimeoutOrNull(1_000L) {
                repository.updateStealthAndPresence(
                    uid = user.uid,
                    isOnline = false,
                    stealthMode = user.stealthMode
                )
            }
        }
    }

    // =====================================================================
    // FRIEND PROFILE MODAL, FRIEND REQUESTS & BLOCKING
    // =====================================================================

    fun inspectFriendProfile(friend: TellmeUser) {
        _uiState.update { it.copy(inspectedFriendProfile = friend) }
        refreshPresenceSubscription()
    }

    fun dismissInspectedFriendProfile() {
        _uiState.update { it.copy(inspectedFriendProfile = null) }
    }

    fun onAddFriendInputChanged(value: String) {
        _uiState.update {
            it.copy(
                addFriendInput = value,
                addFriendFeedback = null,
                addFriendBlockedTarget = null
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
                    addFriendIsError = true,
                    addFriendBlockedTarget = null
                )
            }
            return
        }
        if (_uiState.value.isAddingFriend) return

        _uiState.update {
            it.copy(isAddingFriend = true, addFriendFeedback = null, addFriendBlockedTarget = null)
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
                            addFriendIsError = false,
                            addFriendBlockedTarget = null
                        )
                    }
                    refreshFriendsAndRequests(user.uid)
                },
                onFailure = { error ->
                    val blockedTarget = (error as? BlockedByMeException)?.targetUser
                    _uiState.update {
                        it.copy(
                            isAddingFriend = false,
                            addFriendFeedback = error.message
                                ?: "Username / PIN tidak ditemukan",
                            addFriendIsError = true,
                            addFriendBlockedTarget = blockedTarget
                        )
                    }
                }
            )
        }
    }

    fun acceptFriendRequest(request: FriendRequest) {
        val user = _uiState.value.currentUser ?: return
        val prevRequests = _uiState.value.incomingFriendRequests
        selfAcceptedFriendUids.add(request.fromUid)
        seenFriendUids.add(request.fromUid)
        // Optimistic 0ms UI update
        _uiState.update {
            it.copy(
                toastFeedback = "Berhasil berteman dengan ${request.fromUsername}",
                incomingFriendRequests = it.incomingFriendRequests.filterNot { r ->
                    r.fromUid == request.fromUid
                }
            )
        }
        viewModelScope.launch {
            val result = repository.acceptFriendRequest(user.uid, request.fromUid)
            result.fold(
                onSuccess = { refreshFriendsAndRequests(user.uid) },
                onFailure = { err ->
                    selfAcceptedFriendUids.remove(request.fromUid)
                    _uiState.update {
                        it.copy(
                            incomingFriendRequests = prevRequests,
                            toastFeedback = err.message ?: "Gagal menyetujui permintaan"
                        )
                    }
                }
            )
        }
    }

    fun declineFriendRequest(request: FriendRequest) {
        val user = _uiState.value.currentUser ?: return
        val prevRequests = _uiState.value.incomingFriendRequests
        // Optimistic 0ms UI update
        _uiState.update {
            it.copy(
                toastFeedback = "Permintaan dari ${request.fromUsername} ditolak",
                incomingFriendRequests = it.incomingFriendRequests.filterNot { r ->
                    r.fromUid == request.fromUid
                }
            )
        }
        viewModelScope.launch {
            runCatching { repository.declineFriendRequest(user.uid, request.fromUid) }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            incomingFriendRequests = prevRequests,
                            toastFeedback = err.message ?: "Gagal menolak permintaan"
                        )
                    }
                }
        }
    }

    fun cancelOutgoingFriendRequest(request: OutgoingFriendRequest) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val result = repository.cancelOutgoingFriendRequest(user.uid, request.toUid)
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            toastFeedback = "Permintaan ke ${request.toUsername} dibatalkan",
                            outgoingFriendRequests = it.outgoingFriendRequests.filterNot { r ->
                                r.toUid == request.toUid
                            }
                        )
                    }
                    refreshFriendsAndRequests(user.uid)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal membatalkan permintaan"
                            )
                        )
                    }
                }
            )
        }
    }

    fun unfriendUser(target: TellmeUser) {
        val user = _uiState.value.currentUser ?: return
        val prevFriends = _uiState.value.friends
        val nextFriends = prevFriends.filterNot { it.uid == target.uid }
        seenFriendUids.remove(target.uid)

        if (_uiState.value.activePrivateFriend?.uid == target.uid) {
            closePrivateChat()
        }
        if (_uiState.value.activeCall?.peerUid(user.uid) == target.uid) {
            endActiveCall()
        }
        _uiState.update {
            it.copy(
                friends = nextFriends,
                inspectedFriendProfile = null,
                toastFeedback = "Pertemanan dengan ${target.username.ifBlank { target.nama }} dihapus"
            )
        }
        viewModelScope.launch {
            offlineCache.saveFriends(user.uid, nextFriends)
            val result = repository.unfriendUser(user.uid, target.uid)
            result.fold(
                onSuccess = { refreshFriendsAndRequests(user.uid) },
                onFailure = { err ->
                    seenFriendUids.add(target.uid)
                    _uiState.update {
                        it.copy(
                            friends = prevFriends,
                            toastFeedback = err.message ?: "Gagal menghapus pertemanan"
                        )
                    }
                    offlineCache.saveFriends(user.uid, prevFriends)
                }
            )
        }
    }

    fun blockUser(target: TellmeUser) {
        val user = _uiState.value.currentUser ?: return
        val prevFriends = _uiState.value.friends
        val prevBlocked = _uiState.value.blockedUsers
        val nextFriends = prevFriends.filterNot { it.uid == target.uid }
        val nextBlocked = (prevBlocked.filterNot { it.uid == target.uid }) + target

        // Optimistic 0ms UI update (never deletes friendship in RTDB; only separates Blocked list)
        if (_uiState.value.activePrivateFriend?.uid == target.uid) {
            closePrivateChat()
        }
        if (_uiState.value.activeCall?.peerUid(user.uid) == target.uid) {
            endActiveCall()
        }
        _uiState.update {
            it.copy(
                friends = nextFriends,
                blockedUsers = nextBlocked,
                inspectedFriendProfile = null,
                toastFeedback = "${target.username} telah diblokir"
            )
        }
        viewModelScope.launch {
            offlineCache.saveFriends(user.uid, nextFriends)
            val result = repository.blockUser(user.uid, target.uid)
            result.fold(
                onSuccess = { refreshFriendsAndRequests(user.uid) },
                onFailure = { err ->
                    // Rollback on failure
                    _uiState.update {
                        it.copy(
                            friends = prevFriends,
                            blockedUsers = prevBlocked,
                            toastFeedback = err.message ?: "Gagal memblokir pengguna"
                        )
                    }
                    offlineCache.saveFriends(user.uid, prevFriends)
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
        val prevFriends = _uiState.value.friends
        val prevBlocked = _uiState.value.blockedUsers
        val prevHidden = _uiState.value.hiddenRecentChatUids
        val nextBlocked = prevBlocked.filterNot { it.uid == target.uid }
        val nextFriends = if (prevFriends.any { it.uid == target.uid }) prevFriends else prevFriends + target
        val nextHidden = prevHidden - target.uid

        // Optimistic 0ms UI update: restore directly to friendlist & recent chats without re-adding
        _uiState.update { state ->
            state.copy(
                blockedUsers = nextBlocked,
                friends = nextFriends,
                hiddenRecentChatUids = nextHidden,
                addFriendBlockedTarget = if (state.addFriendBlockedTarget?.uid == target.uid) null else state.addFriendBlockedTarget,
                blockedCallTarget = if (state.blockedCallTarget?.uid == target.uid) null else state.blockedCallTarget,
                toastFeedback = "Blokir untuk ${target.username} dibuka"
            )
        }
        viewModelScope.launch {
            preferences.unhideRecentChatForUser(user.uid, target.uid)
            offlineCache.saveFriends(user.uid, nextFriends)
            val result = repository.unblockUser(user.uid, target.uid)
            result.fold(
                onSuccess = { refreshFriendsAndRequests(user.uid) },
                onFailure = { err ->
                    // Rollback on failure
                    _uiState.update {
                        it.copy(
                            friends = prevFriends,
                            blockedUsers = prevBlocked,
                            hiddenRecentChatUids = prevHidden,
                            toastFeedback = err.message ?: "Gagal membuka blokir"
                        )
                    }
                    offlineCache.saveFriends(user.uid, prevFriends)
                }
            )
        }
    }

    fun showBlockedCallDialog(friend: TellmeUser) {
        _uiState.update { it.copy(blockedCallTarget = friend) }
    }

    fun dismissBlockedCallDialog() {
        _uiState.update { it.copy(blockedCallTarget = null) }
    }

    private suspend fun refreshFriendsAndRequests(myUid: String) {
        if (_uiState.value.friends.isEmpty()) {
            _uiState.update { it.copy(isLoadingFriends = true) }
        }
        try {
            // 1. Fetch friends FIRST with strict timeout so Recent Chats & Friends appear immediately!
            val friendsRes = withTimeoutOrNull(9_000L) {
                repository.fetchFriends(myUid, useProfileCache = true)
            } ?: Result.failure(java.net.SocketTimeoutException("Timeout memuat daftar teman"))

            friendsRes.fold(
                onSuccess = { list ->
                    val activeFriendUid = _uiState.value.activePrivateFriend?.uid
                    val updatedActiveFriend = activeFriendUid?.let { uid ->
                        list.firstOrNull { it.uid == uid }
                    }
                    val appCtx = getApplication<Application>().applicationContext
                    val msgTone = _uiState.value.selectedRingtone
                    val vibrateOn = _uiState.value.vibrateEnabled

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
                                silentInNotification = isAppInForeground,
                                vibrateEnabled = vibrateOn
                            )
                            if (isAppInForeground) {
                                TellmeSoundPlayer.playIncomingMessageTone(
                                    context = appCtx,
                                    ringtone = msgTone,
                                    customFilePath = activeCustomMessageRingtonePath()
                                )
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

                    // Publish friends IMMEDIATELY and clear loading spinner — loading Recent Chats proves we are ONLINE!
                    markConnectionOnline("friends_loaded")
                    _uiState.update { state ->
                        state.copy(
                            friends = list,
                            activePrivateFriend = updatedActiveFriend ?: state.activePrivateFriend,
                            isLoadingFriends = false,
                            isOnline = true,
                            isOfflineMode = false
                        )
                    }
                    repository.keepSyncedCoreData(myUid, list.map { it.uid })
                    viewModelScope.launch { offlineCache.saveFriends(myUid, list) }

                    _uiState.value.currentUser?.let { activeUser ->
                        syncPrivateRoomObservers(activeUser, list)
                    }
                    refreshPresenceSubscription()

                    if (!pendingNotificationChatId.isNullOrBlank() || !pendingNotificationSenderUid.isNullOrBlank()) {
                        handleNotificationChatIntent(pendingNotificationChatId, pendingNotificationSenderUid)
                    } else if (!pendingNotificationTab.isNullOrBlank() || pendingOpenRequests) {
                        handleNotificationTabIntent(pendingNotificationTab, pendingOpenRequests)
                    }

                    // 2. Run secondary fetches (requests, blocked, groups, invites, call logs, unread check) asynchronously
                    viewModelScope.launch {
                        val (tuple4, outRes) = coroutineScope {
                            val rDeferred = async { withTimeoutOrNull(6_000L) { repository.fetchIncomingFriendRequests(myUid) } }
                            val bDeferred = async { withTimeoutOrNull(6_000L) { repository.fetchBlockedUsers(myUid) } }
                            val gDeferred = async { withTimeoutOrNull(6_000L) { repository.fetchUserGroups(myUid) } }
                            val iDeferred = async { withTimeoutOrNull(6_000L) { repository.fetchIncomingGroupInvites(myUid) } }
                            val outDeferred = async { withTimeoutOrNull(6_000L) { repository.fetchOutgoingFriendRequests(myUid) } }
                            listOf(
                                rDeferred.await(),
                                bDeferred.await(),
                                gDeferred.await(),
                                iDeferred.await()
                            ) to outDeferred.await()
                        }
                        @Suppress("UNCHECKED_CAST")
                        val newReqs = (tuple4[0] as? Result<List<FriendRequest>>)?.getOrElse { _uiState.value.incomingFriendRequests }
                            ?: _uiState.value.incomingFriendRequests
                        @Suppress("UNCHECKED_CAST")
                        val blocked = (tuple4[1] as? Result<List<TellmeUser>>)?.getOrElse { _uiState.value.blockedUsers }
                            ?: _uiState.value.blockedUsers
                        @Suppress("UNCHECKED_CAST")
                        val groupsList = (tuple4[2] as? Result<List<TellmeGroup>>)?.getOrElse { _uiState.value.groups }
                            ?: _uiState.value.groups
                        @Suppress("UNCHECKED_CAST")
                        val groupInvites = (tuple4[3] as? Result<List<GroupInvite>>)?.getOrElse { _uiState.value.incomingGroupInvites }
                            ?: _uiState.value.incomingGroupInvites
                        val outgoingReqs = outRes?.getOrElse { _uiState.value.outgoingFriendRequests }
                            ?: _uiState.value.outgoingFriendRequests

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
                                    silentInNotification = isAppInForeground,
                                    vibrateEnabled = vibrateOn
                                )
                                if (isAppInForeground) {
                                    TellmeSoundPlayer.playIncomingMessageTone(
                                        context = appCtx,
                                        ringtone = msgTone,
                                        customFilePath = activeCustomMessageRingtonePath()
                                    )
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

                        handleGroupInvitesNotification(groupInvites)

                        val latestCallLogs = if (pollTick % 4 == 0 || _uiState.value.callLogs.isEmpty()) {
                            withTimeoutOrNull(6_000L) { repository.fetchCallLogs(myUid) }
                                ?.getOrElse { _uiState.value.callLogs } ?: _uiState.value.callLogs
                        } else {
                            _uiState.value.callLogs
                        }

                        offlineCache.saveGroups(myUid, groupsList)
                        offlineCache.saveCallLogs(myUid, latestCallLogs)

                        _uiState.value.currentUser?.let { activeUser ->
                            syncGroupChatObservers(activeUser, groupsList)
                        }

                        val activeGroupUpdated = _uiState.value.activeGroup?.let { cur ->
                            groupsList.firstOrNull { it.groupId == cur.groupId }
                        }

                        _uiState.update { state ->
                            state.copy(
                                incomingFriendRequests = newReqs,
                                outgoingFriendRequests = outgoingReqs,
                                blockedUsers = blocked,
                                groups = groupsList,
                                incomingGroupInvites = groupInvites,
                                callLogs = latestCallLogs,
                                activeGroup = activeGroupUpdated ?: state.activeGroup
                            )
                        }

                        // Compute unread counts & private notifications in background without delaying frontpage
                        _uiState.value.currentUser?.let { activeUser ->
                            if (!initialPrivateCheckDone) {
                                initialPrivateCheckDone = true
                                launch {
                                    checkFriendsPrivateNotifications(
                                        user = activeUser,
                                        friends = list,
                                        openFriendUid = _uiState.value.activePrivateFriend?.uid
                                    )
                                }
                            }
                        }

                        // One-time repair for friendships previously dropped by old block/call bugs
                        if (friendshipRepairDoneForUid != myUid) {
                            friendshipRepairDoneForUid = myUid
                            val blockedSet = blocked.map { it.uid }.toSet()
                            val knownPeers = (latestCallLogs.map { it.peerUid } + _uiState.value.privateChatLastTimestamp.keys)
                                .filter { it.isNotBlank() && it != myUid && it !in blockedSet }
                                .toSet()
                            if (knownPeers.isNotEmpty()) {
                                launch {
                                    val repaired = repository.repairFriendshipsOneTime(myUid, knownPeers).getOrDefault(0)
                                    if (repaired > 0) {
                                        refreshFriendsAndRequests(myUid)
                                    }
                                }
                            }
                        }
                    }
                },
                onFailure = { err ->
                    Log.w("TellmeFriends", "refreshFriendsAndRequests failed: ${err.message}")
                    _uiState.update { it.copy(isLoadingFriends = false) }
                    evaluateConnectivityState("friends_fetch_failed")
                }
            )
        } finally {
            _uiState.update { if (it.isLoadingFriends) it.copy(isLoadingFriends = false) else it }
        }
    }

    fun refreshHomeData() {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.isRefreshingHome) return
        _uiState.update { it.copy(isRefreshingHome = true) }
        viewModelScope.launch {
            try {
                withTimeoutOrNull(10_000L) {
                    coroutineScope {
                        val fDef = async { refreshFriendsAndRequests(user.uid) }
                        val gDef = async { refreshGroupsAndInvites(user.uid) }
                        fDef.await()
                        gDef.await()
                    }
                }
            } finally {
                _uiState.update { it.copy(isRefreshingHome = false) }
            }
        }
    }

    private suspend fun refreshGroupsAndInvites(myUid: String) {
        val (groupsRes, invitesRes) = coroutineScope {
            val gDef = async { repository.fetchUserGroups(myUid) }
            val iDef = async { repository.fetchIncomingGroupInvites(myUid) }
            gDef.await() to iDef.await()
        }
        groupsRes.onSuccess { list ->
            offlineCache.saveGroups(myUid, list)
            _uiState.value.currentUser?.let { activeUser ->
                syncGroupChatObservers(activeUser, list)
            }
            val activeUpdated = _uiState.value.activeGroup?.let { cur ->
                list.firstOrNull { it.groupId == cur.groupId }
            }
            _uiState.update { state ->
                state.copy(
                    groups = list,
                    activeGroup = activeUpdated ?: state.activeGroup,
                    isOnline = true,
                    isOfflineMode = false
                )
            }
        }
        invitesRes.onSuccess { invites ->
            handleGroupInvitesNotification(invites)
            _uiState.update { it.copy(incomingGroupInvites = invites) }
        }
    }

    private fun handleGroupInvitesNotification(invites: List<GroupInvite>) {
        if (!groupInvitesInitialized) {
            groupInvitesInitialized = true
            seenGroupInviteIds.addAll(invites.map { it.groupId })
            return
        }
        val unseen = invites.firstOrNull { it.groupId !in seenGroupInviteIds }
        seenGroupInviteIds.addAll(invites.map { it.groupId })
        if (unseen != null) {
            val appCtx = getApplication<Application>().applicationContext
            val msgTone = _uiState.value.selectedRingtone
            val title = "Undangan Grup: ${unseen.groupName}"
            val body = "${unseen.inviterName} mengundang Anda bergabung ke grup. Terima undangan untuk masuk."
            TellmeNotificationHelper.showIncomingMessageNotification(
                context = appCtx,
                title = title,
                body = body,
                notificationId = 5000 + unseen.groupId.hashCode(),
                ringtone = msgTone,
                silentInNotification = isAppInForeground,
                vibrateEnabled = _uiState.value.vibrateEnabled
            )
            if (isAppInForeground) {
                TellmeSoundPlayer.playIncomingMessageTone(
                    context = appCtx,
                    ringtone = msgTone,
                    customFilePath = activeCustomMessageRingtonePath()
                )
            }
            showTopBanner(
                InAppBannerAlert(
                    id = "ginv_${unseen.groupId}_${unseen.createdAt}",
                    kind = BannerKind.GROUP_INVITE,
                    title = title,
                    body = body
                )
            )
        }
    }

    // =====================================================================
    // MEDIA SAVE, MESSAGE FORWARD & DELETE
    // =====================================================================

    fun saveAttachmentToDevice(messageId: String, attachment: ChatAttachment) {
        val currentUser = _uiState.value.currentUser
        val activeFriend = _uiState.value.activePrivateFriend
        val activeGroup = _uiState.value.activeGroup
        val appCtx = getApplication<Application>().applicationContext
        viewModelScope.launch {
            val res = if (attachment.hasRemoteUrl) {
                val existingLocal = TellmeLocalMediaStore.findLocalFile(appCtx, messageId, attachment)
                val localFile = if (existingLocal != null) {
                    Result.success(existingLocal)
                } else {
                    _uiState.update {
                        it.copy(
                            toastFeedback = if (attachment.type == AttachmentType.VIDEO) {
                                "Menyiapkan video untuk disimpan..."
                            } else {
                                "Menyiapkan file untuk disimpan..."
                            }
                        )
                    }
                    TellmeLocalMediaStore.ensureRemoteDownloaded(
                        context = appCtx,
                        messageId = messageId,
                        attachment = attachment
                    )
                }
                localFile.fold(
                    onSuccess = { file ->
                        MediaAttachmentHelper.saveLocalFileToDeviceWithUri(appCtx, file, attachment)
                    },
                    onFailure = { err -> Result.failure(err) }
                )
            } else if (attachment.dataBase64.isNotBlank()) {
                MediaAttachmentHelper.decodeBase64Bytes(attachment.dataBase64)?.let { raw ->
                    TellmeLocalMediaStore.saveBytesCopy(appCtx, raw, messageId, attachment)
                }
                MediaAttachmentHelper.saveAttachmentToDeviceWithUri(appCtx, messageId, attachment)
            } else if (attachment.type == AttachmentType.VIDEO || attachment.isChunkedMedia) {
                val roomId = attachment.chunkRoomId.ifBlank {
                    when {
                        currentUser != null && activeFriend != null ->
                            PinGenerator.buildPrivateRoomId(currentUser.uid, activeFriend.uid)
                        activeGroup != null -> "grp_${activeGroup.groupId}"
                        else -> ""
                    }
                }
                val chunkMsgId = attachment.chunkMsgId.ifBlank { messageId }
                val cachedCandidate = TellmeLocalMediaStore.findLocalFile(appCtx, messageId, attachment)

                val localFile = when {
                    cachedCandidate != null && cachedCandidate.exists() && cachedCandidate.length() > 0L ->
                        Result.success(cachedCandidate)
                    roomId.isNotBlank() && chunkMsgId.isNotBlank() -> {
                        _uiState.update { it.copy(toastFeedback = "Menyiapkan video untuk disimpan...") }
                        repository.downloadChunkedMediaToCache(
                            context = appCtx,
                            roomId = roomId,
                            msgId = chunkMsgId,
                            chunkCount = attachment.chunkCount,
                            fileName = attachment.fileName
                        ).onSuccess { downloaded ->
                            TellmeLocalMediaStore.saveLocalCopy(appCtx, downloaded, messageId, attachment)
                        }
                    }
                    else -> Result.failure(IllegalStateException("Data file kosong"))
                }
                localFile.fold(
                    onSuccess = { file ->
                        MediaAttachmentHelper.saveLocalFileToDeviceWithUri(appCtx, file, attachment)
                    },
                    onFailure = { err -> Result.failure(err) }
                )
            } else {
                MediaAttachmentHelper.saveAttachmentToDeviceWithUri(appCtx, messageId, attachment)
            }
            res.fold(
                onSuccess = { (msg, savedUri) ->
                    if (currentUser != null && activeFriend != null && !savedUri.isNullOrBlank()) {
                        preferences.recordSavedMediaUri(currentUser.uid, activeFriend.uid, savedUri)
                    }
                    _uiState.update { it.copy(toastFeedback = msg) }
                },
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
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal meneruskan pesan"
                            )
                        )
                    }
                }
            )
        }
    }

    fun forwardToGroup(group: TellmeGroup) {
        val payload = _uiState.value.pendingForwardPayload ?: return
        val user = _uiState.value.currentUser ?: return
        _uiState.update { it.copy(pendingForwardPayload = null) }
        viewModelScope.launch {
            val res = repository.sendGroupMessage(
                groupId = group.groupId,
                sender = user,
                text = payload.text,
                attachment = payload.attachment
            )
            res.fold(
                onSuccess = {
                    TellmeSoundPlayer.playOutgoingSentPing(getApplication<Application>().applicationContext)
                    _uiState.update {
                        it.copy(toastFeedback = "Pesan diteruskan ke grup ${group.name}")
                    }
                    if (_uiState.value.activeGroup?.groupId == group.groupId) {
                        refreshGroupMessages(user, group)
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal meneruskan pesan ke grup"
                            )
                        )
                    }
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
                    groupMessages = it.groupMessages.filterNot { m -> m.id == messageId },
                    privateMessages = it.privateMessages.filterNot { m -> m.id == messageId },
                    toastFeedback = "Pesan dihapus untuk Anda"
                )
            }
        }
    }

    fun deletePrivateMessageForEveryone(messageId: String) {
        val user = _uiState.value.currentUser ?: return
        val friend = _uiState.value.activePrivateFriend ?: return
        val removedBackup = activePrivateMessagesMap.remove(messageId)
        activePrivateDeletedIds = activePrivateDeletedIds + messageId
        _uiState.update {
            it.copy(
                hiddenMessageIds = it.hiddenMessageIds + messageId,
                privateMessages = it.privateMessages.filterNot { m -> m.id == messageId },
                toastFeedback = "Pesan dihapus untuk semua orang"
            )
        }
        publishActivePrivateMessages(user, friend)
        viewModelScope.launch {
            launch { preferences.hideMessageForUser(user.uid, messageId) }
            val res = repository.deletePrivateMessage(user.uid, friend.uid, messageId)
            if (res.isFailure) {
                val err = res.exceptionOrNull()
                if (removedBackup != null && _uiState.value.activePrivateFriend?.uid == friend.uid) {
                    activePrivateMessagesMap[messageId] = removedBackup
                    activePrivateDeletedIds = activePrivateDeletedIds - messageId
                    _uiState.update {
                        it.copy(
                            hiddenMessageIds = it.hiddenMessageIds - messageId,
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err ?: IllegalStateException("Gagal menghapus pesan"),
                                "Gagal menghapus pesan"
                            )
                        )
                    }
                    publishActivePrivateMessages(user, friend)
                }
            }
        }
    }

    fun deleteGroupMessageForEveryone(messageId: String) {
        val user = _uiState.value.currentUser ?: return
        val group = _uiState.value.activeGroup ?: return
        viewModelScope.launch {
            preferences.hideMessageForUser(user.uid, messageId)
            val res = repository.deleteGroupMessageForEveryone(user.uid, group.groupId, messageId)
            res.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            hiddenMessageIds = it.hiddenMessageIds + messageId,
                            groupMessages = it.groupMessages.filterNot { m -> m.id == messageId },
                            toastFeedback = "Pesan grup dihapus untuk semua anggota"
                        )
                    }
                    refreshGroupMessages(user, group)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal menghapus pesan grup"
                            )
                        )
                    }
                }
            )
        }
    }

    fun deleteMultipleMessagesForMe(messageIds: Set<String>) {
        val user = _uiState.value.currentUser ?: return
        val cleanIds = messageIds.filter { it.isNotBlank() }.toSet()
        if (cleanIds.isEmpty()) return
        viewModelScope.launch {
            preferences.hideMessagesForUser(user.uid, cleanIds)
            repository.hideMessagesForUser(user.uid, cleanIds)
            _uiState.update {
                it.copy(
                    hiddenMessageIds = it.hiddenMessageIds + cleanIds,
                    groupMessages = it.groupMessages.filterNot { m -> m.id in cleanIds },
                    privateMessages = it.privateMessages.filterNot { m -> m.id in cleanIds },
                    toastFeedback = "${cleanIds.size} pesan dihapus untuk Anda"
                )
            }
        }
    }

    fun deleteMultiplePrivateMessagesForEveryone(messageIds: Set<String>) {
        val user = _uiState.value.currentUser ?: return
        val friend = _uiState.value.activePrivateFriend ?: return
        val cleanIds = messageIds.filter { it.isNotBlank() }.toSet()
        if (cleanIds.isEmpty()) return
        val currentMsgs = _uiState.value.privateMessages
        val (mineIds, otherIds) = cleanIds.partition { id ->
            val m = currentMsgs.firstOrNull { it.id == id }
            m != null && (m.senderUid == user.uid || (m.senderUid.isBlank() && m.senderName.equals(user.username, ignoreCase = true)))
        }
        val backups = mineIds.mapNotNull { id -> activePrivateMessagesMap[id]?.let { id to it } }
        cleanIds.forEach { activePrivateMessagesMap.remove(it) }
        activePrivateDeletedIds = activePrivateDeletedIds + mineIds
        _uiState.update {
            it.copy(
                hiddenMessageIds = it.hiddenMessageIds + cleanIds,
                privateMessages = it.privateMessages.filterNot { m -> m.id in cleanIds },
                toastFeedback = when {
                    otherIds.isNotEmpty() -> "${mineIds.size} pesan dihapus untuk semua orang, ${otherIds.size} disembunyikan untuk Anda"
                    else -> "${mineIds.size} pesan dihapus untuk semua orang"
                }
            )
        }
        publishActivePrivateMessages(user, friend)
        viewModelScope.launch {
            launch { preferences.hideMessagesForUser(user.uid, cleanIds) }
            if (otherIds.isNotEmpty()) {
                launch { repository.hideMessagesForUser(user.uid, otherIds) }
            }
            if (mineIds.isNotEmpty()) {
                val res = repository.deletePrivateMessagesBatch(user.uid, friend.uid, mineIds.toSet())
                if (res.isFailure && _uiState.value.activePrivateFriend?.uid == friend.uid) {
                    backups.forEach { (id, msg) -> activePrivateMessagesMap[id] = msg }
                    activePrivateDeletedIds = activePrivateDeletedIds - mineIds.toSet()
                    _uiState.update {
                        it.copy(
                            hiddenMessageIds = it.hiddenMessageIds - mineIds.toSet(),
                            toastFeedback = "Gagal menghapus ${mineIds.size} pesan"
                        )
                    }
                    publishActivePrivateMessages(user, friend)
                }
            }
        }
    }

    fun deleteMultipleGroupMessagesForEveryone(messageIds: Set<String>) {
        val user = _uiState.value.currentUser ?: return
        val group = _uiState.value.activeGroup ?: return
        val cleanIds = messageIds.filter { it.isNotBlank() }.toSet()
        if (cleanIds.isEmpty()) return
        val currentMsgs = _uiState.value.groupMessages
        val (mineIds, otherIds) = cleanIds.partition { id ->
            val m = currentMsgs.firstOrNull { it.id == id }
            m != null && (m.senderUid == user.uid || (m.senderUid.isBlank() && m.senderName.equals(user.username, ignoreCase = true)))
        }
        viewModelScope.launch {
            preferences.hideMessagesForUser(user.uid, cleanIds)
            if (otherIds.isNotEmpty()) {
                repository.hideMessagesForUser(user.uid, otherIds)
            }
            var failed = 0
            mineIds.forEach { msgId ->
                val res = repository.deleteGroupMessageForEveryone(user.uid, group.groupId, msgId)
                if (res.isFailure) failed++
            }
            _uiState.update {
                it.copy(
                    hiddenMessageIds = it.hiddenMessageIds + cleanIds,
                    groupMessages = it.groupMessages.filterNot { m -> m.id in cleanIds },
                    toastFeedback = when {
                        failed > 0 -> "${mineIds.size - failed} pesan grup dihapus, $failed gagal"
                        otherIds.isNotEmpty() -> "${mineIds.size} pesan dihapus untuk semua anggota, ${otherIds.size} disembunyikan untuk Anda"
                        else -> "${mineIds.size} pesan grup dihapus untuk semua anggota"
                    }
                )
            }
            refreshGroupMessages(user, group)
        }
    }

    fun pinOrUnpinRecentChat(friendUid: String) {
        val user = _uiState.value.currentUser ?: return
        if (friendUid.isBlank()) return
        val currentOrder = _uiState.value.pinnedChatOrder
        val isPinned = friendUid in currentOrder
        val nextOrder = if (isPinned) {
            currentOrder.filterNot { it == friendUid }
        } else {
            currentOrder + friendUid
        }
        // Optimistic 0ms UI update
        _uiState.update {
            it.copy(
                pinnedChatOrder = nextOrder,
                toastFeedback = if (isPinned) "Sematkan dilepas" else "Chat disematkan"
            )
        }
        viewModelScope.launch {
            preferences.savePinnedChatOrder(user.uid, nextOrder)
        }
    }

    fun deleteRecentChats(friendUids: Set<String>, deleteSavedMedia: Boolean = false) {
        val user = _uiState.value.currentUser ?: return
        val clean = friendUids.filter { it.isNotBlank() }.toSet()
        if (clean.isEmpty()) return
        val nextPinned = _uiState.value.pinnedChatOrder.filterNot { it in clean }
        val nextUnread = _uiState.value.privateChatUnreadCounts.filterKeys { it !in clean }
        val nextTimestamps = _uiState.value.privateChatLastTimestamp.filterKeys { it !in clean }

        val clearedNow = System.currentTimeMillis()
        val nextClearedBefore = _uiState.value.privateChatClearedBeforeTs.toMutableMap().apply {
            clean.forEach { put(it, clearedNow) }
        }

        // Optimistic 0ms UI update: NEVER removes friendship in friends/*
        _uiState.update {
            it.copy(
                hiddenRecentChatUids = it.hiddenRecentChatUids + clean,
                pinnedChatOrder = nextPinned,
                privateChatUnreadCounts = nextUnread,
                privateChatLastTimestamp = nextTimestamps,
                privateChatClearedBeforeTs = nextClearedBefore,
                toastFeedback = when {
                    deleteSavedMedia && clean.size == 1 -> "Chat & media tersimpan dihapus"
                    deleteSavedMedia -> "${clean.size} chat & media tersimpan dihapus"
                    clean.size == 1 -> "Chat dihapus (media tersimpan aman)"
                    else -> "${clean.size} chat dihapus (media tersimpan aman)"
                }
            )
        }
        viewModelScope.launch {
            preferences.hideRecentChatsForUser(user.uid, clean)
            preferences.savePinnedChatOrder(user.uid, nextPinned)
            offlineCache.savePrivateChatUnreadCounts(user.uid, nextUnread)
            offlineCache.saveClearedBeforeTimestamps(user.uid, nextClearedBefore)
            val appCtx = getApplication<Application>().applicationContext
            val snapshot = offlineCache.loadSnapshot(user.uid)
            clean.forEach { friendUid ->
                val roomId = PinGenerator.buildPrivateRoomId(user.uid, friendUid)
                val cachedMsgIds = snapshot?.privateChats?.get(roomId)?.map { it.id }.orEmpty()
                offlineCache.deletePrivateChat(user.uid, friendUid, roomId, clearedAtTs = clearedNow)
                TellmeMediaCacheManager.deleteRoomMediaCache(appCtx, roomId, cachedMsgIds)
                if (deleteSavedMedia) {
                    val savedUris = preferences.getAndClearSavedMediaUris(user.uid, friendUid)
                    if (savedUris.isNotEmpty()) {
                        MediaAttachmentHelper.deleteSavedMediaUris(appCtx, savedUris)
                    }
                }
            }
            if (_uiState.value.showSettings) refreshStorageStats()
        }
    }

    // =====================================================================
    // GROUPS: CREATE, INVITE ALL/SELECTED FRIENDS, ACCEPTANCE GATE & CHAT
    // =====================================================================

    fun createGroup(groupName: String, invitedFriendUids: List<String>) {
        val user = _uiState.value.currentUser ?: return
        val cleanName = groupName.trim()
        if (cleanName.isEmpty()) {
            _uiState.update { it.copy(toastFeedback = "Nama grup wajib diisi") }
            return
        }
        if (_uiState.value.isCreatingGroup) return
        _uiState.update { it.copy(isCreatingGroup = true) }
        viewModelScope.launch {
            val res = repository.createGroup(user, cleanName, invitedFriendUids)
            res.fold(
                onSuccess = { created ->
                    val invitedCount = created.pendingInviteUids.size
                    val updatedGroups = listOf(created) + _uiState.value.groups
                    offlineCache.saveGroups(user.uid, updatedGroups)
                    _uiState.update {
                        it.copy(
                            isCreatingGroup = false,
                            groups = updatedGroups,
                            toastFeedback = if (invitedCount > 0) {
                                "Grup \"${created.name}\" dibuat & $invitedCount undangan dikirim"
                            } else {
                                "Grup \"${created.name}\" berhasil dibuat"
                            }
                        )
                    }
                    syncGroupChatObservers(user, updatedGroups)
                    refreshGroupsAndInvites(user.uid)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isCreatingGroup = false,
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal membuat grup"
                            )
                        )
                    }
                }
            )
        }
    }

    fun inviteFriendsToGroup(group: TellmeGroup, friendUids: List<String>) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val res = repository.inviteFriendsToGroup(user, group, friendUids)
            res.fold(
                onSuccess = { count ->
                    _uiState.update {
                        it.copy(
                            toastFeedback = if (count > 0) {
                                "$count undangan grup dikirim"
                            } else {
                                "Semua teman terpilih sudah diundang atau bergabung"
                            }
                        )
                    }
                    refreshGroupsAndInvites(user.uid)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal mengundang teman ke grup"
                            )
                        )
                    }
                }
            )
        }
    }

    fun acceptGroupInvite(invite: GroupInvite) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val res = repository.acceptGroupInvite(user.uid, invite.groupId)
            res.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            incomingGroupInvites = it.incomingGroupInvites.filterNot { g ->
                                g.groupId == invite.groupId
                            },
                            toastFeedback = "Anda telah bergabung ke grup ${invite.groupName}"
                        )
                    }
                    refreshGroupsAndInvites(user.uid)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal menerima undangan grup"
                            )
                        )
                    }
                }
            )
        }
    }

    fun declineGroupInvite(invite: GroupInvite) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.declineGroupInvite(user.uid, invite.groupId)
            _uiState.update {
                it.copy(
                    incomingGroupInvites = it.incomingGroupInvites.filterNot { g ->
                        g.groupId == invite.groupId
                    },
                    toastFeedback = "Undangan grup ${invite.groupName} ditolak"
                )
            }
        }
    }

    fun leaveGroup(group: TellmeGroup) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val res = repository.leaveGroup(user.uid, group.groupId)
            res.fold(
                onSuccess = {
                    val remaining = _uiState.value.groups.filterNot { it.groupId == group.groupId }
                    offlineCache.saveGroups(user.uid, remaining)
                    _uiState.update { state ->
                        state.copy(
                            groups = remaining,
                            activeGroup = if (state.activeGroup?.groupId == group.groupId) {
                                null
                            } else {
                                state.activeGroup
                            },
                            groupMessages = if (state.activeGroup?.groupId == group.groupId) {
                                emptyList()
                            } else {
                                state.groupMessages
                            },
                            toastFeedback = "Keluar dari grup ${group.name}"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal keluar dari grup"
                            )
                        )
                    }
                }
            )
        }
    }

    fun openGroupChat(group: TellmeGroup) {
        val user = _uiState.value.currentUser ?: return
        // Strict access check: user can only enter if officially a member
        if (user.uid !in group.memberUids) {
            _uiState.update {
                it.copy(toastFeedback = "Anda harus menerima undangan sebelum masuk ke grup ini")
            }
            return
        }
        pendingGroupMessages = emptyList()
        groupCallObserverJob?.cancel()
        groupCallObserverJob = viewModelScope.launch {
            repository.observeGroupCallParticipants(group.groupId).collect { participants ->
                _uiState.update { state ->
                    if (state.activeGroup?.groupId != group.groupId) return@update state
                    state.copy(
                        groupCallParticipants = participants,
                        isInGroupCall = participants.any { it.uid == user.uid }
                    )
                }
            }
        }
        _uiState.update {
            it.copy(
                activeGroup = group,
                activePrivateFriend = null,
                showSettings = false,
                showMyProfile = false,
                groupMessages = emptyList(),
                groupMessageInput = "",
                replyingToGroupMessage = null,
                editingGroupMessage = null,
                groupCallParticipants = emptyList(),
                isInGroupCall = false,
                isInitialGroupLoading = true,
                isLoadingOlderGroupMessages = false,
                hasMoreOlderGroupMessages = false,
                groupChatError = null
            )
        }
        viewModelScope.launch {
            val cachedMsgs = offlineCache.loadSnapshot(user.uid)?.groupChats?.get(group.groupId)
            val hiddenSet = _uiState.value.hiddenMessageIds
            if (!cachedMsgs.isNullOrEmpty()) {
                val filteredCached = cachedMsgs.filterNot { it.id in hiddenSet }
                seenGroupMessageIds.getOrPut(group.groupId) { mutableSetOf() }
                    .addAll(filteredCached.map { it.id })
                initializedGroupChats.add(group.groupId)
                _uiState.update { state ->
                    if (state.activeGroup?.groupId != group.groupId) return@update state
                    state.copy(
                        groupMessages = filteredCached,
                        isInitialGroupLoading = false
                    )
                }
            }
            refreshGroupMessages(user, group)
        }
    }

    fun closeGroupChat() {
        val user = _uiState.value.currentUser
        val group = _uiState.value.activeGroup
        val wasInCall = _uiState.value.isInGroupCall
        groupCallObserverJob?.cancel()
        groupCallObserverJob = null
        if (wasInCall && user != null && group != null) {
            viewModelScope.launch { repository.leaveGroupCall(group.groupId, user.uid) }
        }
        pendingGroupMessages = emptyList()
        _uiState.update {
            it.copy(
                activeGroup = null,
                groupMessages = emptyList(),
                groupMessageInput = "",
                replyingToGroupMessage = null,
                editingGroupMessage = null,
                groupCallParticipants = emptyList(),
                isInGroupCall = false,
                groupChatError = null
            )
        }
    }

    fun onGroupMessageInputChanged(text: String) {
        _uiState.update { it.copy(groupMessageInput = text, groupChatError = null) }
    }

    fun appendEmojiToGroupInput(emoji: String) {
        _uiState.update {
            it.copy(groupMessageInput = it.groupMessageInput + emoji, groupChatError = null)
        }
    }

    fun backspaceGroupInput() {
        _uiState.update { state ->
            val current = state.groupMessageInput
            if (current.isEmpty()) return@update state
            val lastCodePoint = Character.codePointBefore(current, current.length)
            val charCount = Character.charCount(lastCodePoint)
            state.copy(groupMessageInput = current.dropLast(charCount))
        }
    }

    fun clearGroupChatError() {
        _uiState.update { it.copy(groupChatError = null) }
    }

    fun startReplyGroup(message: PrivateMessage) {
        _uiState.update { it.copy(replyingToGroupMessage = message, editingGroupMessage = null) }
    }

    fun cancelReplyGroup() {
        _uiState.update { it.copy(replyingToGroupMessage = null) }
    }

    fun startEditGroup(message: PrivateMessage) {
        _uiState.update {
            it.copy(
                editingGroupMessage = message,
                replyingToGroupMessage = null,
                groupMessageInput = message.text
            )
        }
    }

    fun cancelEditGroup() {
        _uiState.update { it.copy(editingGroupMessage = null, groupMessageInput = "") }
    }

    fun sendGroupSticker(sticker: CartoonSticker) {
        val attachment = ChatAttachment(
            type = AttachmentType.STICKER,
            fileName = "${sticker.id}.sticker",
            mimeType = "application/x-tellme-sticker",
            stickerId = sticker.id
        )
        sendGroupMessage(attachment = attachment)
    }

    fun sendGroupCustomSticker(sticker: CustomStickerItem) {
        val attachment = ChatAttachment(
            type = AttachmentType.STICKER,
            fileName = "${sticker.label}.sticker",
            mimeType = if (sticker.isAnimated) "image/gif" else "image/png",
            stickerId = sticker.id,
            mediaUrl = sticker.mediaUrl
        )
        sendGroupMessage(attachment = attachment)
    }

    fun sendGroupTrimmedVideo(uri: Uri, startMs: Long, endMs: Long) {
        val context = getApplication<Application>().applicationContext
        val user = _uiState.value.currentUser ?: return
        val group = _uiState.value.activeGroup ?: return
        val caption = _uiState.value.groupMessageInput.trim()
        val reply = _uiState.value.replyingToGroupMessage
        val chunkRoomId = "grp_${group.groupId}"
        val chunkMsgId = "vid_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val optimisticId = "pending_$chunkMsgId"

        _uiState.update {
            it.copy(
                groupMessageInput = "",
                replyingToGroupMessage = null,
                groupChatError = null
            )
        }
        viewModelScope.launch {
            val prepRes = VideoCompressor.trimAndPrepareVideo(context, uri, startMs, endMs)
            prepRes.fold(
                onSuccess = { prepared ->
                    val now = System.currentTimeMillis()
                    val baseAtt = ChatAttachment(
                        type = AttachmentType.VIDEO,
                        fileName = prepared.fileName,
                        mimeType = "video/mp4",
                        sizeBytes = prepared.sizeBytes,
                        durationSec = prepared.durationSec,
                        thumbnailBase64 = prepared.thumbnailBase64,
                        chunkRoomId = chunkRoomId,
                        chunkMsgId = chunkMsgId,
                        uploadProgress = 0,
                        isUploadPaused = false
                    )
                    val optimistic = PrivateMessage(
                        id = optimisticId,
                        senderUid = user.uid,
                        senderName = user.username.ifBlank { user.nama },
                        text = caption.ifBlank { attachmentSummary(baseAtt) },
                        timestampMillis = now,
                        formattedTime = FirebasePushIdDecoder.formatHourMinute(now),
                        isPending = true,
                        attachment = baseAtt,
                        replyToMessageId = reply?.id.orEmpty(),
                        replyToText = reply?.let { it.text.ifBlank { attachmentSummary(it.attachment) } }.orEmpty(),
                        replyToSender = reply?.senderName.orEmpty()
                    )
                    pendingGroupMessages = pendingGroupMessages + optimistic
                    _uiState.update { s ->
                        if (s.activeGroup?.groupId != group.groupId) s
                        else s.copy(groupMessages = s.groupMessages + optimistic)
                    }
                    startChunkedGroupVideoUpload(
                        user = user,
                        group = group,
                        optimisticId = optimisticId,
                        chunkRoomId = chunkRoomId,
                        chunkMsgId = chunkMsgId,
                        file = prepared.file,
                        caption = caption,
                        baseAttachment = baseAtt,
                        replyToMessageId = optimistic.replyToMessageId,
                        replyToText = optimistic.replyToText,
                        replyToSender = optimistic.replyToSender,
                        startChunkIndex = 0
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal memproses video"
                            )
                        )
                    }
                }
            )
        }
    }

    private fun startChunkedGroupVideoUpload(
        user: TellmeUser,
        group: TellmeGroup,
        optimisticId: String,
        chunkRoomId: String,
        chunkMsgId: String,
        file: File,
        caption: String,
        baseAttachment: ChatAttachment,
        replyToMessageId: String,
        replyToText: String,
        replyToSender: String,
        startChunkIndex: Int
    ) {
        val stateEntry = PausedVideoUploadState(
            file = file,
            roomId = chunkRoomId,
            chunkMsgId = chunkMsgId,
            lastChunkIndex = startChunkIndex,
            isGroup = true,
            group = group,
            friend = null,
            caption = caption,
            baseAttachment = baseAttachment,
            replyToMessageId = replyToMessageId,
            replyToText = replyToText,
            replyToSender = replyToSender,
            optimisticId = optimisticId
        )
        pausedVideoUploads[optimisticId] = stateEntry
        pausedUploadMsgIds.remove(optimisticId)
        cancelledUploadMsgIds.remove(optimisticId)
        activeMediaTempFiles[optimisticId] = file
        activeMediaUploadJobs[optimisticId]?.cancel()
        val job = viewModelScope.launch {
            val uploadRes = CloudinaryUploader.uploadFile(
                file = file,
                fileName = baseAttachment.fileName.ifBlank { file.name },
                mimeType = baseAttachment.mimeType.ifBlank { "video/mp4" },
                uploadId = optimisticId,
                isCancelled = { optimisticId in pausedUploadMsgIds || optimisticId in cancelledUploadMsgIds },
                onProgress = { pct ->
                    if (optimisticId in cancelledUploadMsgIds) return@uploadFile
                    val updatedList = pendingGroupMessages.map { m ->
                        if (m.id == optimisticId) {
                            m.copy(attachment = m.attachment?.copy(uploadProgress = pct, isUploadPaused = false))
                        } else m
                    }
                    pendingGroupMessages = updatedList
                    _uiState.update { s ->
                        if (s.activeGroup?.groupId != group.groupId) s
                        else s.copy(
                            groupMessages = s.groupMessages.map { m ->
                                if (m.id == optimisticId) {
                                    m.copy(attachment = m.attachment?.copy(uploadProgress = pct, isUploadPaused = false))
                                } else m
                            }
                        )
                    }
                }
            )
            activeMediaUploadJobs.remove(optimisticId)
            uploadRes.fold(
                onSuccess = { secureUrl ->
                    if (optimisticId in cancelledUploadMsgIds) {
                        runCatching { file.delete() }
                        return@fold
                    }
                    pausedVideoUploads.remove(optimisticId)
                    pausedUploadMsgIds.remove(optimisticId)
                    activeMediaTempFiles.remove(optimisticId)
                    val finalAtt = baseAttachment.copy(
                        dataBase64 = "",
                        chunkCount = 0,
                        mediaUrl = secureUrl,
                        uploadProgress = -1,
                        isUploadPaused = false
                    )
                    val sendRes = repository.sendGroupMessage(
                        groupId = group.groupId,
                        sender = user,
                        text = caption,
                        attachment = finalAtt,
                        replyToMessageId = replyToMessageId,
                        replyToText = replyToText,
                        replyToSender = replyToSender
                    )
                    pendingGroupMessages = pendingGroupMessages.filterNot { it.id == optimisticId }
                    sendRes.fold(
                        onSuccess = { createdKey ->
                            val appCtx = getApplication<Application>().applicationContext
                            runCatching {
                                if (file.exists() && file.length() > 0L) {
                                    TellmeLocalMediaStore.saveLocalCopy(
                                        context = appCtx,
                                        sourceFile = file,
                                        messageId = createdKey.ifBlank { chunkMsgId },
                                        attachment = finalAtt
                                    )
                                }
                                file.delete()
                            }
                            if (createdKey.isNotBlank()) {
                                seenGroupMessageIds.getOrPut(group.groupId) { mutableSetOf() }.add(createdKey)
                            }
                            TellmeSoundPlayer.playOutgoingSentPing(appCtx)
                            refreshGroupMessages(user, group)
                        },
                        onFailure = { err ->
                            _uiState.update { s ->
                                s.copy(
                                    groupMessages = s.groupMessages.filterNot { it.id == optimisticId },
                                    toastFeedback = TellmeRepository.friendlyNetworkMessage(err, "Gagal mengirim video ke grup")
                                )
                            }
                        }
                    )
                },
                onFailure = { err ->
                    val msg = err.message.orEmpty()
                    if (optimisticId in cancelledUploadMsgIds) {
                        runCatching { file.delete() }
                        return@fold
                    } else if (msg == "UPLOAD_PAUSED" || optimisticId in pausedUploadMsgIds) {
                        pausedVideoUploads[optimisticId]?.lastChunkIndex = 0
                        pendingGroupMessages = pendingGroupMessages.map { m ->
                            if (m.id == optimisticId) m.copy(attachment = m.attachment?.copy(uploadProgress = 0, isUploadPaused = true)) else m
                        }
                        _uiState.update { s ->
                            s.copy(
                                groupMessages = s.groupMessages.map { m ->
                                    if (m.id == optimisticId) m.copy(attachment = m.attachment?.copy(uploadProgress = 0, isUploadPaused = true)) else m
                                }
                            )
                        }
                    } else {
                        pausedVideoUploads.remove(optimisticId)
                        pausedUploadMsgIds.remove(optimisticId)
                        activeMediaTempFiles.remove(optimisticId)
                        runCatching { file.delete() }
                        pendingGroupMessages = pendingGroupMessages.filterNot { it.id == optimisticId }
                        _uiState.update { s ->
                            s.copy(
                                groupMessages = s.groupMessages.filterNot { it.id == optimisticId },
                                toastFeedback = TellmeRepository.friendlyNetworkMessage(err, "Gagal mengunggah video")
                            )
                        }
                    }
                }
            )
        }
        activeMediaUploadJobs[optimisticId] = job
    }

    fun toggleGroupAdmin(group: TellmeGroup, targetUid: String, makeAdmin: Boolean) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val res = repository.toggleGroupAdmin(user.uid, group, targetUid, makeAdmin)
            res.fold(
                onSuccess = {
                    val updatedAdmins = if (makeAdmin) {
                        (group.adminUids + targetUid).distinct()
                    } else {
                        group.adminUids.filterNot { it == targetUid }
                    }
                    val updatedGroup = group.copy(adminUids = updatedAdmins)
                    _uiState.update { s ->
                        s.copy(
                            activeGroup = if (s.activeGroup?.groupId == group.groupId) updatedGroup else s.activeGroup,
                            groups = s.groups.map { if (it.groupId == group.groupId) updatedGroup else it },
                            toastFeedback = if (makeAdmin) "Anggota dijadikan admin" else "Peran admin dicabut"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(toastFeedback = TellmeRepository.friendlyNetworkMessage(err, "Gagal mengubah peran admin"))
                    }
                }
            )
        }
    }

    fun removeGroupMember(group: TellmeGroup, targetUid: String) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val res = repository.removeGroupMember(user.uid, group, targetUid)
            res.fold(
                onSuccess = {
                    val updatedGroup = group.copy(
                        memberUids = group.memberUids.filterNot { it == targetUid },
                        adminUids = group.adminUids.filterNot { it == targetUid }
                    )
                    _uiState.update { s ->
                        s.copy(
                            activeGroup = if (s.activeGroup?.groupId == group.groupId) updatedGroup else s.activeGroup,
                            groups = s.groups.map { if (it.groupId == group.groupId) updatedGroup else it },
                            toastFeedback = "Anggota dikeluarkan dari grup"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(toastFeedback = TellmeRepository.friendlyNetworkMessage(err, "Gagal mengeluarkan anggota"))
                    }
                }
            )
        }
    }

    fun joinGroupCall(group: TellmeGroup, callType: VoipCallType) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val res = repository.joinGroupCall(group.groupId, user, callType)
            res.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isInGroupCall = true,
                            toastFeedback = if (callType == VoipCallType.VIDEO) "Bergabung ke konferensi video" else "Bergabung ke konferensi suara"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(toastFeedback = TellmeRepository.friendlyNetworkMessage(err, "Gagal bergabung ke panggilan grup"))
                    }
                }
            )
        }
    }

    fun leaveGroupCall(group: TellmeGroup) {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.leaveGroupCall(group.groupId, user.uid)
            _uiState.update { it.copy(isInGroupCall = false, toastFeedback = "Keluar dari panggilan grup") }
        }
    }

    fun sendGroupMessage(attachment: ChatAttachment? = null) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        val group = state.activeGroup ?: return
        val text = state.groupMessageInput.trim()
        val editing = state.editingGroupMessage
        if (editing != null && attachment == null) {
            if (text.isEmpty()) return
            val prevText = editing.text
            val nowEdit = System.currentTimeMillis()
            _uiState.update { s ->
                s.copy(
                    groupMessageInput = "",
                    editingGroupMessage = null,
                    groupChatError = null,
                    groupMessages = s.groupMessages.map { m ->
                        if (m.id == editing.id) m.copy(text = text, isEdited = true, editedAt = nowEdit) else m
                    }
                )
            }
            viewModelScope.launch {
                val res = repository.editGroupMessageText(user.uid, group.groupId, editing, text)
                res.fold(
                    onSuccess = { editedAt ->
                        _uiState.update { s ->
                            s.copy(
                                groupMessages = s.groupMessages.map { m ->
                                    if (m.id == editing.id) m.copy(text = text, isEdited = true, editedAt = editedAt) else m
                                }
                            )
                        }
                    },
                    onFailure = { err ->
                        _uiState.update { s ->
                            s.copy(
                                groupMessages = s.groupMessages.map { m ->
                                    if (m.id == editing.id) m.copy(text = prevText, isEdited = editing.isEdited, editedAt = editing.editedAt) else m
                                },
                                toastFeedback = TellmeRepository.friendlyNetworkMessage(err, "Gagal mengedit pesan")
                            )
                        }
                    }
                )
            }
            return
        }

        if (text.isEmpty() && attachment == null) return
        if (state.isSendingGroup) return

        val reply = state.replyingToGroupMessage
        val replyId = reply?.id.orEmpty()
        val replyText = reply?.let { it.text.ifBlank { attachmentSummary(it.attachment) } }.orEmpty()
        val replySender = reply?.senderName.orEmpty()
        val now = System.currentTimeMillis()
        val displayText = text.ifBlank { attachmentSummary(attachment) }
        val optimistic = PrivateMessage(
            id = "pending_grp_$now",
            senderUid = user.uid,
            senderName = user.username.ifBlank { user.nama },
            text = displayText,
            timestampMillis = now,
            formattedTime = FirebasePushIdDecoder.formatHourMinute(now),
            isPending = true,
            attachment = attachment,
            replyToMessageId = replyId,
            replyToText = replyText,
            replyToSender = replySender
        )
        pendingGroupMessages = pendingGroupMessages + optimistic

        _uiState.update {
            it.copy(
                groupMessageInput = if (attachment == null) "" else it.groupMessageInput,
                replyingToGroupMessage = null,
                isSendingGroup = true,
                groupChatError = null,
                groupMessages = it.groupMessages + optimistic
            )
        }

        viewModelScope.launch {
            val result = repository.sendGroupMessage(
                groupId = group.groupId,
                sender = user,
                text = text,
                attachment = attachment,
                replyToMessageId = replyId,
                replyToText = replyText,
                replyToSender = replySender
            )
            pendingGroupMessages = pendingGroupMessages.filterNot { it.id == optimistic.id }

            result.fold(
                onSuccess = { createdKey ->
                    if (createdKey.isNotBlank()) {
                        seenGroupMessageIds.getOrPut(group.groupId) { mutableSetOf() }.add(createdKey)
                    }
                    TellmeSoundPlayer.playOutgoingSentPing(getApplication<Application>().applicationContext)
                    _uiState.update { it.copy(isSendingGroup = false, isOnline = true, isOfflineMode = false) }
                    refreshGroupMessages(user, group)
                },
                onFailure = { err ->
                    _uiState.update { s ->
                        s.copy(
                            isSendingGroup = false,
                            isOnline = false,
                            groupMessageInput = if (attachment == null) {
                                s.groupMessageInput.ifBlank { text }
                            } else {
                                s.groupMessageInput
                            },
                            groupMessages = s.groupMessages.filterNot { it.id == optimistic.id },
                            groupChatError = TellmeRepository.friendlyNetworkMessage(
                                err,
                                TellmeRepository.NO_CONNECTION_TEXT
                            )
                        )
                    }
                }
            )
        }
    }

    fun sendGroupMediaAttachment(uri: Uri, type: AttachmentType) {
        val context = getApplication<Application>().applicationContext
        val user = _uiState.value.currentUser ?: return
        val group = _uiState.value.activeGroup ?: return
        val caption = _uiState.value.groupMessageInput.trim()
        _uiState.update { it.copy(groupMessageInput = "", isSendingGroup = true, groupChatError = null) }
        if (type == AttachmentType.IMAGE || type == AttachmentType.VIDEO ||
            type == AttachmentType.OFFICE || type == AttachmentType.AUDIO || type == AttachmentType.FILE
        ) {
            val chunkRoomId = "grp_${group.groupId}"
            val chunkMsgId = "med_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
            val optimisticId = "pending_$chunkMsgId"
            val typeLabel = when (type) {
                AttachmentType.IMAGE -> "foto"
                AttachmentType.VIDEO -> "video"
                AttachmentType.AUDIO -> "audio"
                AttachmentType.OFFICE -> "dokumen"
                else -> "file"
            }
            TellmeTransferService.launchTask(
                context = context,
                title = "Mengirim $typeLabel ke ${group.name}",
                initialDetail = "Memproses media…"
            ) { reportProgress ->
                reportProgress(0.08f, "Menyiapkan file…")
                val prepRes = if (type == AttachmentType.IMAGE) {
                    MediaAttachmentHelper.prepareImageFileForUpload(context, uri)
                } else {
                    MediaAttachmentHelper.copyUriToTempFile(context, uri, type)
                }
                prepRes.fold(
                    onSuccess = { prepared ->
                        val effectiveType = if (type == AttachmentType.FILE || type == AttachmentType.OFFICE) {
                            MediaAttachmentHelper.resolveAttachmentTypeByFileName(
                                prepared.fileName,
                                prepared.mimeType,
                                fallback = type
                            )
                        } else type
                        val now = System.currentTimeMillis()
                        val baseAtt = ChatAttachment(
                            type = effectiveType,
                            fileName = prepared.fileName,
                            mimeType = prepared.mimeType,
                            sizeBytes = prepared.sizeBytes,
                            chunkRoomId = chunkRoomId,
                            chunkMsgId = chunkMsgId,
                            uploadProgress = 0,
                            isUploadPaused = false
                        )
                        val optimistic = PrivateMessage(
                            id = optimisticId,
                            senderUid = user.uid,
                            senderName = user.username.ifBlank { user.nama },
                            text = caption.ifBlank { attachmentSummary(baseAtt) },
                            timestampMillis = now,
                            formattedTime = FirebasePushIdDecoder.formatHourMinute(now),
                            isPending = true,
                            attachment = baseAtt
                        )
                        pendingGroupMessages = pendingGroupMessages + optimistic
                        _uiState.update { s ->
                            if (s.activeGroup?.groupId != group.groupId) s.copy(isSendingGroup = false)
                            else s.copy(isSendingGroup = false, groupMessages = s.groupMessages + optimistic)
                        }
                        if (type == AttachmentType.VIDEO) {
                            startChunkedGroupVideoUpload(
                                user = user,
                                group = group,
                                optimisticId = optimisticId,
                                chunkRoomId = chunkRoomId,
                                chunkMsgId = chunkMsgId,
                                file = prepared.file,
                                caption = caption,
                                baseAttachment = baseAtt,
                                replyToMessageId = "",
                                replyToText = "",
                                replyToSender = "",
                                startChunkIndex = 0
                            )
                            return@fold
                        }
                        cancelledUploadMsgIds.remove(optimisticId)
                        activeMediaTempFiles[optimisticId] = prepared.file
                        val currentJob = kotlinx.coroutines.currentCoroutineContext()[Job]
                        if (currentJob != null) {
                            activeMediaUploadJobs[optimisticId] = currentJob
                        }
                        val uploadRes = CloudinaryUploader.uploadFile(
                            file = prepared.file,
                            fileName = prepared.fileName,
                            mimeType = prepared.mimeType,
                            uploadId = optimisticId,
                            isCancelled = { optimisticId in cancelledUploadMsgIds },
                            onProgress = { pct ->
                                if (optimisticId in cancelledUploadMsgIds) return@uploadFile
                                reportProgress(pct / 100f, "Mengunggah $typeLabel $pct%…")
                                pendingGroupMessages = pendingGroupMessages.map { m ->
                                    if (m.id == optimisticId) {
                                        m.copy(attachment = m.attachment?.copy(uploadProgress = pct))
                                    } else m
                                }
                                _uiState.update { s ->
                                    if (s.activeGroup?.groupId != group.groupId) s
                                    else s.copy(
                                        groupMessages = s.groupMessages.map { m ->
                                            if (m.id == optimisticId) {
                                                m.copy(attachment = m.attachment?.copy(uploadProgress = pct))
                                            } else m
                                        }
                                    )
                                }
                            }
                        )
                        activeMediaUploadJobs.remove(optimisticId)
                        activeMediaTempFiles.remove(optimisticId)
                        if (optimisticId in cancelledUploadMsgIds) {
                            runCatching { prepared.file.delete() }
                            return@fold
                        }
                        uploadRes.fold(
                            onSuccess = { secureUrl ->
                                if (optimisticId in cancelledUploadMsgIds) {
                                    runCatching { prepared.file.delete() }
                                    return@fold
                                }
                                val finalAtt = baseAtt.copy(
                                    mediaUrl = secureUrl,
                                    uploadProgress = -1
                                )
                                val sendRes = repository.sendGroupMessage(group.groupId, user, caption, finalAtt)
                                pendingGroupMessages = pendingGroupMessages.filterNot { it.id == optimisticId }
                                sendRes.fold(
                                    onSuccess = { createdKey ->
                                        runCatching {
                                            TellmeLocalMediaStore.saveLocalCopy(
                                                context = context,
                                                sourceFile = prepared.file,
                                                messageId = createdKey.ifBlank { optimisticId },
                                                attachment = finalAtt
                                            )
                                            prepared.file.delete()
                                        }
                                        reportProgress(1f, "Terkirim")
                                        if (createdKey.isNotBlank()) {
                                            seenGroupMessageIds.getOrPut(group.groupId) { mutableSetOf() }.add(createdKey)
                                        }
                                        TellmeSoundPlayer.playOutgoingSentPing(context)
                                        refreshGroupMessages(user, group)
                                    },
                                    onFailure = { err ->
                                        val errText = TellmeRepository.friendlyNetworkMessage(err, TellmeRepository.NO_CONNECTION_TEXT)
                                        _uiState.update { s ->
                                            s.copy(
                                                groupMessages = s.groupMessages.filterNot { it.id == optimisticId },
                                                groupChatError = errText,
                                                toastFeedback = errText
                                            )
                                        }
                                    }
                                )
                            },
                            onFailure = { err ->
                                runCatching { prepared.file.delete() }
                                if (optimisticId in cancelledUploadMsgIds || err.message == "UPLOAD_PAUSED") {
                                    return@fold
                                }
                                val errText = TellmeRepository.friendlyNetworkMessage(err, "Gagal mengunggah $typeLabel")
                                pendingGroupMessages = pendingGroupMessages.filterNot { it.id == optimisticId }
                                _uiState.update { s ->
                                    s.copy(
                                        groupMessages = s.groupMessages.filterNot { it.id == optimisticId },
                                        groupChatError = errText,
                                        toastFeedback = errText
                                    )
                                }
                            }
                        )
                    },
                    onFailure = { err ->
                        val errText = err.message ?: "Gagal memproses file"
                        _uiState.update {
                            it.copy(
                                isSendingGroup = false,
                                groupChatError = errText,
                                toastFeedback = errText
                            )
                        }
                    }
                )
            }
            return
        }
        TellmeTransferService.launchTask(
            context = context,
            title = "Mengirim media ke ${group.name}",
            initialDetail = "Memproses lampiran…"
        ) { reportProgress ->
            reportProgress(0.25f, "Mengompresi media…")
            val encoded = when (type) {
                AttachmentType.OFFICE, AttachmentType.AUDIO, AttachmentType.FILE ->
                    MediaAttachmentHelper.encodeFileAttachment(context, uri, type)
                else -> Result.failure(IllegalArgumentException("Tipe lampiran tidak didukung"))
            }
            encoded.fold(
                onSuccess = { attachment ->
                    reportProgress(0.65f, "Mengunggah ke grup…")
                    val sendRes = repository.sendGroupMessage(group.groupId, user, caption, attachment)
                    _uiState.update { it.copy(isSendingGroup = false) }
                    sendRes.fold(
                        onSuccess = { createdKey ->
                            runCatching {
                                MediaAttachmentHelper.decodeBase64Bytes(attachment.dataBase64)?.let { raw ->
                                    TellmeLocalMediaStore.saveBytesCopy(
                                        context = context,
                                        bytes = raw,
                                        messageId = createdKey,
                                        attachment = attachment
                                    )
                                }
                            }
                            reportProgress(1f, "Terkirim")
                            if (createdKey.isNotBlank()) {
                                seenGroupMessageIds.getOrPut(group.groupId) { mutableSetOf() }.add(createdKey)
                            }
                            TellmeSoundPlayer.playOutgoingSentPing(context)
                            refreshGroupMessages(user, group)
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    groupChatError = TellmeRepository.friendlyNetworkMessage(
                                        err,
                                        TellmeRepository.NO_CONNECTION_TEXT
                                    )
                                )
                            }
                        }
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSendingGroup = false,
                            groupChatError = err.message ?: "Gagal melampirkan file"
                        )
                    }
                }
            )
        }
    }

    fun sendGroupVoiceNote(file: File, durationSec: Int) {
        val context = getApplication<Application>().applicationContext
        val user = _uiState.value.currentUser ?: return
        val group = _uiState.value.activeGroup ?: return
        _uiState.update { it.copy(isSendingGroup = true, groupChatError = null) }
        TellmeTransferService.launchTask(
            context = context,
            title = "Mengirim voice note",
            initialDetail = "Memproses audio…"
        ) { reportProgress ->
            reportProgress(0.3f, "Mengenkripsi audio…")
            val encoded = MediaAttachmentHelper.encodeVoiceAttachment(file, durationSec)
            encoded.fold(
                onSuccess = { attachment ->
                    reportProgress(0.7f, "Mengunggah ke grup…")
                    val sendRes = repository.sendGroupMessage(group.groupId, user, "", attachment)
                    _uiState.update { it.copy(isSendingGroup = false) }
                    sendRes.fold(
                        onSuccess = { createdKey ->
                            runCatching {
                                TellmeLocalMediaStore.saveLocalCopy(context, file, createdKey, attachment)
                                file.delete()
                            }
                            reportProgress(1f, "Terkirim")
                            if (createdKey.isNotBlank()) {
                                seenGroupMessageIds.getOrPut(group.groupId) { mutableSetOf() }.add(createdKey)
                            }
                            TellmeSoundPlayer.playOutgoingSentPing(context)
                            refreshGroupMessages(user, group)
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    groupChatError = TellmeRepository.friendlyNetworkMessage(
                                        err,
                                        TellmeRepository.NO_CONNECTION_TEXT
                                    )
                                )
                            }
                        }
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSendingGroup = false,
                            groupChatError = err.message ?: "Gagal memproses voice note"
                        )
                    }
                }
            )
        }
    }

    private suspend fun refreshGroupMessages(user: TellmeUser, group: TellmeGroup) {
        val res = repository.fetchGroupMessages(user.uid, group.groupId, limit = 50)
        res.fold(
            onSuccess = { serverMessages ->
                val hiddenSet = _uiState.value.hiddenMessageIds
                val filtered = if (hiddenSet.isEmpty()) {
                    serverMessages
                } else {
                    serverMessages.filterNot { it.id in hiddenSet }
                }
                val seenSet = seenGroupMessageIds.getOrPut(group.groupId) { mutableSetOf() }
                if (!initializedGroupChats.contains(group.groupId)) {
                    initializedGroupChats.add(group.groupId)
                    seenSet.addAll(filtered.map { it.id })
                } else {
                    val incomingWhileOpen = filtered.filter {
                        it.id !in seenSet && it.senderUid != user.uid
                    }
                    seenSet.addAll(filtered.map { it.id })
                    if (incomingWhileOpen.isNotEmpty()) {
                        val appCtx = getApplication<Application>().applicationContext
                        if (isAppInForeground) {
                            TellmeSoundPlayer.playIncomingMessageTone(
                                context = appCtx,
                                ringtone = _uiState.value.selectedRingtone,
                                volume = 0.58f,
                                customFilePath = activeCustomMessageRingtonePath()
                            )
                        } else {
                            val latest = incomingWhileOpen.last()
                            val notifTitle = "${group.name} • ${latest.senderName}"
                            val notifBody = latest.text.ifBlank { attachmentSummary(latest.attachment) }
                            TellmeNotificationHelper.showIncomingMessageNotification(
                                context = appCtx,
                                title = notifTitle,
                                body = notifBody,
                                notificationId = 6000 + group.groupId.hashCode(),
                                ringtone = _uiState.value.selectedRingtone,
                                silentInNotification = false
                            )
                        }
                    }
                }

                offlineCache.saveGroupChat(user.uid, group.groupId, filtered)

                _uiState.update { state ->
                    if (state.activeGroup?.groupId != group.groupId) return@update state
                    val existingOlder = state.groupMessages
                        .filter { !it.isPending && it.id !in hiddenSet }
                        .associateBy { it.id }
                    val mergedById = LinkedHashMap<String, PrivateMessage>()
                    existingOlder.forEach { (id, m) -> mergedById[id] = m }
                    filtered.forEach { m -> mergedById[m.id] = m }
                    val merged = mergedById.values.sortedBy { it.id }
                    val shouldAllowMore = if (state.groupMessages.none { !it.isPending }) {
                        serverMessages.size >= 50
                    } else {
                        state.hasMoreOlderGroupMessages || serverMessages.size >= 50
                    }
                    state.copy(
                        groupMessages = merged + pendingGroupMessages,
                        isOnline = true,
                        isOfflineMode = false,
                        isInitialGroupLoading = false,
                        hasMoreOlderGroupMessages = shouldAllowMore
                    )
                }
            },
            onFailure = {
                _uiState.update { state ->
                    state.copy(
                        isOnline = false,
                        isOfflineMode = true,
                        isInitialGroupLoading = false
                    )
                }
            }
        )
    }

    fun loadOlderGroupMessages() {
        val state = _uiState.value
        val user = state.currentUser ?: return
        val group = state.activeGroup ?: return
        if (state.isLoadingOlderGroupMessages || !state.hasMoreOlderGroupMessages) return
        val oldestId = state.groupMessages
            .firstOrNull { !it.isPending && !it.isFailed && it.id.isNotBlank() }
            ?.id ?: return
        _uiState.update { it.copy(isLoadingOlderGroupMessages = true) }
        viewModelScope.launch {
            val res = repository.loadOlderGroupMessages(
                myUid = user.uid,
                groupId = group.groupId,
                beforeMessageId = oldestId,
                limit = 50
            )
            res.fold(
                onSuccess = { older ->
                    val hiddenSet = _uiState.value.hiddenMessageIds
                    val filteredOlder = if (hiddenSet.isEmpty()) older else older.filterNot { it.id in hiddenSet }
                    _uiState.update { cur ->
                        if (cur.activeGroup?.groupId != group.groupId) {
                            return@update cur.copy(isLoadingOlderGroupMessages = false)
                        }
                        val byId = LinkedHashMap<String, PrivateMessage>()
                        filteredOlder.forEach { byId[it.id] = it }
                        cur.groupMessages.filterNot { it.isPending }.forEach { byId[it.id] = it }
                        val merged = byId.values.sortedBy { it.id }
                        cur.copy(
                            groupMessages = merged + pendingGroupMessages,
                            isLoadingOlderGroupMessages = false,
                            hasMoreOlderGroupMessages = older.size >= 50
                        )
                    }
                },
                onFailure = {
                    _uiState.update { it.copy(isLoadingOlderGroupMessages = false) }
                }
            )
        }
    }

    private suspend fun checkGroupChatNotifications(user: TellmeUser, group: TellmeGroup) {
        val msgs = repository.fetchGroupMessages(user.uid, group.groupId, limit = 15).getOrNull() ?: return
        val seenSet = seenGroupMessageIds.getOrPut(group.groupId) { mutableSetOf() }
        if (!initializedGroupChats.contains(group.groupId)) {
            initializedGroupChats.add(group.groupId)
            seenSet.addAll(msgs.map { it.id })
            return
        }
        val incoming = msgs.filter { it.id !in seenSet && it.senderUid != user.uid }
        seenSet.addAll(msgs.map { it.id })
        val latest = incoming.lastOrNull() ?: return

        val appCtx = getApplication<Application>().applicationContext
        val ringtone = _uiState.value.selectedRingtone
        val notifTitle = "${group.name} • ${latest.senderName}"
        val notifBody = latest.text.ifBlank { attachmentSummary(latest.attachment) }
        TellmeNotificationHelper.showIncomingMessageNotification(
            context = appCtx,
            title = notifTitle,
            body = notifBody,
            notificationId = 6000 + group.groupId.hashCode(),
            ringtone = ringtone,
            silentInNotification = isAppInForeground
        )
        if (isAppInForeground) {
            TellmeSoundPlayer.playIncomingMessageTone(
                context = appCtx,
                ringtone = ringtone,
                customFilePath = activeCustomMessageRingtonePath()
            )
        }
        showTopBanner(
            InAppBannerAlert(
                id = "grp_${latest.id}",
                kind = BannerKind.GROUP_MESSAGE,
                title = notifTitle,
                body = notifBody,
                targetGroup = group
            )
        )
    }

    // =====================================================================
    // PRIVATE 1-ON-1 CHAT + ATTACHMENTS + VOICE NOTES
    // =====================================================================

    fun handleNotificationChatIntent(chatId: String?, senderUid: String?) {
        val cleanChatId = chatId?.trim().orEmpty()
        val cleanSenderUid = senderUid?.trim().orEmpty()
        if (cleanChatId.isBlank() && cleanSenderUid.isBlank()) return
        val user = _uiState.value.currentUser
        if (user == null) {
            pendingNotificationChatId = cleanChatId
            pendingNotificationSenderUid = cleanSenderUid
            return
        }
        val targetFriend = _uiState.value.friends.firstOrNull { f ->
            (cleanSenderUid.isNotBlank() && f.uid == cleanSenderUid) ||
                (cleanChatId.isNotBlank() && PinGenerator.buildPrivateRoomId(user.uid, f.uid) == cleanChatId)
        }
        if (targetFriend != null) {
            pendingNotificationChatId = null
            pendingNotificationSenderUid = null
            openPrivateChat(targetFriend)
        } else {
            pendingNotificationChatId = cleanChatId
            pendingNotificationSenderUid = cleanSenderUid
        }
    }

    fun handleNotificationTabIntent(targetTab: String?, openRequests: Boolean) {
        val cleanTab = targetTab?.trim()?.lowercase().orEmpty()
        if (cleanTab.isBlank() && !openRequests) return
        val user = _uiState.value.currentUser
        if (user == null) {
            pendingNotificationTab = cleanTab
            pendingOpenRequests = openRequests
            return
        }
        pendingNotificationTab = null
        pendingOpenRequests = false
        val destination = when {
            openRequests || cleanTab == "friends" || cleanTab == "requests" -> MainTab.FRIENDS
            cleanTab == "status" -> MainTab.STATUS
            cleanTab == "groups" -> MainTab.GROUPS
            else -> MainTab.CHATS
        }
        detachActivePrivateChatListeners()
        _uiState.update {
            it.copy(
                selectedTab = destination,
                showSettings = false,
                showMyProfile = false,
                activePrivateFriend = null,
                activeGroup = null
            )
        }
    }

    private fun detachActivePrivateChatListeners() {
        activePrivateChatJob?.cancel()
        activePrivateChatJob = null
        activePrivateMetaJob?.cancel()
        activePrivateMetaJob = null
        deliveryFallbackTickerJob?.cancel()
        deliveryFallbackTickerJob = null
        activePrivateRoomId = null
    }

    private fun publishActivePrivateMessages(user: TellmeUser, friend: TellmeUser) {
        val hiddenSet = _uiState.value.hiddenMessageIds
        val clearedBeforeTs = _uiState.value.privateChatClearedBeforeTs[friend.uid] ?: 0L
        val latestFriend = _uiState.value.friends.firstOrNull { it.uid == friend.uid } ?: friend
        val serverNow = repository.serverNowMillis()
        val currentRoomId = PinGenerator.buildPrivateRoomId(user.uid, friend.uid)
        val merged = activePrivateMessagesMap.values
            .filterNot {
                it.id in hiddenSet ||
                    it.id in activePrivateDeletedIds ||
                    (clearedBeforeTs > 0L && it.timestampMillis <= clearedBeforeTs)
            }
            .map { rawMsg ->
                val msg = rawMsg.attachment?.let { att ->
                    if (att.type == AttachmentType.VIDEO && att.dataBase64.isBlank() &&
                        (att.chunkRoomId.isBlank() || att.chunkMsgId.isBlank())
                    ) {
                        rawMsg.copy(
                            attachment = att.copy(
                                chunkRoomId = att.chunkRoomId.ifBlank { currentRoomId },
                                chunkMsgId = att.chunkMsgId.ifBlank { rawMsg.id }
                            )
                        )
                    } else rawMsg
                } ?: rawMsg
                if (msg.isFailed || msg.isPending) {
                    msg
                } else {
                    val state = resolveMessageDeliveryState(
                        isPending = false,
                        messageTs = msg.timestampMillis,
                        recipientVisibleOnline = latestFriend.isVisibleOnline,
                        recipientLastDeliveredTs = activePrivatePeerDeliveredTs,
                        recipientLastReadTs = activePrivatePeerReadTs,
                        isFailed = false,
                        recipientLastSeenTs = latestFriend.lastSeen,
                        nowMillis = serverNow,
                        onFallbackDelivered = {
                            if (msg.senderUid == user.uid && fallbackLoggedMsgIds.add(msg.id)) {
                                Log.d("TellmeDelivery", "delivered via fallback presence msgId=${msg.id} peer=${friend.uid}")
                            }
                        }
                    )
                    if (msg.deliveryState == state) msg else msg.copy(deliveryState = state)
                }
            }
            .sortedWith(compareBy<PrivateMessage> { it.timestampMillis }.thenBy { it.id })

        val latestTs = merged.maxOfOrNull { it.timestampMillis } ?: 0L
        var updatedTimestamps: Map<String, Long> = emptyMap()
        _uiState.update { state ->
            if (state.activePrivateFriend?.uid != friend.uid) return@update state
            val nextTimestamps = if (latestTs > 0L) {
                val prev = state.privateChatLastTimestamp[friend.uid] ?: 0L
                val maxTs = maxOf(prev, latestTs)
                updatedTimestamps = mapOf(friend.uid to maxTs)
                state.privateChatLastTimestamp + (friend.uid to maxTs)
            } else {
                state.privateChatLastTimestamp
            }
            state.copy(
                privateMessages = merged,
                privateChatLastTimestamp = nextTimestamps,
                isInitialPrivateLoading = false
            )
        }
        // Persist messages (including offline pending ceklis 1) & Recent Chats timestamp immediately
        val roomId = PinGenerator.buildPrivateRoomId(user.uid, friend.uid)
        privateCacheSaveJob?.cancel()
        privateCacheSaveJob = viewModelScope.launch {
            offlineCache.savePrivateChat(user.uid, roomId, merged)
            if (updatedTimestamps.isNotEmpty()) {
                offlineCache.savePrivateChatTimestamps(user.uid, updatedTimestamps)
            }
        }
    }

    private fun attachActivePrivateChatListeners(user: TellmeUser, friend: TellmeUser) {
        val roomId = PinGenerator.buildPrivateRoomId(user.uid, friend.uid)
        if (activePrivateRoomId == roomId && activePrivateChatJob != null) return
        detachActivePrivateChatListeners()
        activePrivateRoomId = roomId
        activePrivateInitialBatchDone = false
        repository.setPrivateChatKeepSynced(roomId, true)

        // 1. Real-time ChildEventListener on private_chat/{roomId} orderByChild("timestamp").limitToLast(50)
        val listenerAttachedAt = repository.serverNowMillis()
        activePrivateChatJob = viewModelScope.launch {
            var initialAddedCount = 0
            var lastAckedDeliveredTs = 0L
            var lastAckedReadTs = 0L
            repository.observePrivateChatMessages(roomId = roomId, limit = 50).collect { event ->
                if (_uiState.value.activePrivateFriend?.uid != friend.uid) return@collect
                when (event) {
                    is TellmeRepository.PrivateChatChildEvent.Added -> {
                        val msg = event.message
                        initialAddedCount++
                        val seenSet = seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }
                        val alreadySeen = !seenSet.add(msg.id)
                        val existing = activePrivateMessagesMap[msg.id]
                        if (existing == null || existing.isPending || existing.isFailed || existing.timestampMillis != msg.timestampMillis || existing.text != msg.text) {
                            activePrivateMessagesMap[msg.id] = msg.copy(isPending = false, isFailed = false)
                        }
                        if (msg.senderUid != user.uid && msg.timestampMillis > 0L) {
                            if (msg.timestampMillis > lastAckedDeliveredTs) {
                                lastAckedDeliveredTs = msg.timestampMillis
                                val ackTs = msg.timestampMillis
                                launch { repository.markPrivateChatDelivered(user.uid, friend.uid, ackTs) }
                            }
                            if (!user.stealthMode && isAppInForeground && msg.timestampMillis > lastAckedReadTs) {
                                lastAckedReadTs = msg.timestampMillis
                                val ackTs = msg.timestampMillis
                                launch { repository.markPrivateChatRead(user.uid, friend.uid, ackTs) }
                            }
                        }
                        val isFreshIncoming = msg.timestampMillis >= listenerAttachedAt - 15_000L
                        if (isFreshIncoming && !alreadySeen && msg.senderUid != user.uid) {
                            val appCtx = getApplication<Application>().applicationContext
                            if (isAppInForeground) {
                                TellmeSoundPlayer.playIncomingMessageTone(
                                    context = appCtx,
                                    ringtone = _uiState.value.selectedRingtone,
                                    volume = 0.58f,
                                    customFilePath = activeCustomMessageRingtonePath()
                                )
                            } else {
                                TellmeNotificationHelper.showIncomingMessageNotification(
                                    context = appCtx,
                                    title = "Pesan dari ${friend.username}",
                                    body = msg.text.ifBlank { attachmentSummary(msg.attachment) },
                                    notificationId = 2000 + friend.uid.hashCode(),
                                    ringtone = _uiState.value.selectedRingtone,
                                    chatId = roomId,
                                    senderUid = friend.uid,
                                    useTellmeChatChannel = true,
                                    vibrateEnabled = _uiState.value.vibrateEnabled
                                )
                            }
                        }
                        if (initialAddedCount >= 50) {
                            _uiState.update { it.copy(hasMoreOlderPrivateMessages = true) }
                        }
                        publishActivePrivateMessages(user, friend)
                        activePrivateInitialBatchDone = true
                    }

                    is TellmeRepository.PrivateChatChildEvent.Changed -> {
                        val msg = event.message
                        activePrivateMessagesMap[msg.id] = msg.copy(isPending = false, isFailed = false)
                        publishActivePrivateMessages(user, friend)
                    }

                    is TellmeRepository.PrivateChatChildEvent.Removed -> {
                        if (activePrivateMessagesMap.remove(event.messageId) != null) {
                            publishActivePrivateMessages(user, friend)
                        }
                    }
                }
            }
        }

        // 2. Real-time ChildEventListener on private_chat_meta/{roomId} (typing, delivered, read, deletes)
        activePrivateMetaJob = viewModelScope.launch {
            repository.observePrivateChatMeta(roomId = roomId, friendUid = friend.uid).collect { meta ->
                if (_uiState.value.activePrivateFriend?.uid != friend.uid) return@collect
                val now = System.currentTimeMillis()
                val isTyping = meta.friendTypingTs > 0L && (now - meta.friendTypingTs) in 0L..6_000L
                activePrivatePeerDeliveredTs = meta.peerLastDeliveredTs
                activePrivatePeerReadTs = meta.peerLastReadTs
                activePrivateDeletedIds = meta.deletedForEveryoneIds
                _uiState.update { state ->
                    if (state.activePrivateFriend?.uid != friend.uid) state
                    else state.copy(isPrivateFriendTyping = isTyping)
                }
                publishActivePrivateMessages(user, friend)
            }
        }

        // 3. Periodic tick so backward-compatible fallback delivery flips ceklis 1 -> ceklis 2 at 3s/10s automatically
        deliveryFallbackTickerJob = viewModelScope.launch {
            while (isActive && _uiState.value.activePrivateFriend?.uid == friend.uid) {
                delay(2_500L)
                val hasSingleTickMine = _uiState.value.privateMessages.any {
                    it.senderUid == user.uid && it.deliveryState == MessageDeliveryState.SENT_OFFLINE_SINGLE
                }
                if (hasSingleTickMine) {
                    publishActivePrivateMessages(user, friend)
                }
            }
        }
    }

    fun openPrivateChat(friend: TellmeUser) {
        val user = _uiState.value.currentUser ?: return
        detachActivePrivateChatListeners()
        activePrivateMessagesMap.clear()
        activePrivatePeerDeliveredTs = 0L
        activePrivatePeerReadTs = 0L
        activePrivateDeletedIds = emptySet()
        pendingPrivateMessages = emptyList()
        typingIdleJob?.cancel()
        lastTypingSentMillis = 0L
        _uiState.update {
            it.copy(
                activePrivateFriend = friend,
                activeGroup = null,
                showSettings = false,
                showMyProfile = false,
                hiddenRecentChatUids = it.hiddenRecentChatUids - friend.uid,
                privateChatUnreadCounts = it.privateChatUnreadCounts - friend.uid,
                privateMessages = emptyList(),
                privateMessageInput = "",
                isInitialPrivateLoading = true,
                isLoadingOlderPrivateMessages = false,
                hasMoreOlderPrivateMessages = false,
                isPrivateFriendTyping = false,
                privateChatError = null
            )
        }
        // Attach ChildEventListener immediately (1x per open) so messages stream instantly!
        attachActivePrivateChatListeners(user, friend)
        refreshPresenceSubscription()
        viewModelScope.launch {
            preferences.unhideRecentChatForUser(user.uid, friend.uid)
            offlineCache.savePrivateChatUnreadCounts(user.uid, _uiState.value.privateChatUnreadCounts)
            // Always update lastRead immediately when opening the chat so badge stays 0 even for empty/deleted chats!
            val openReadTs = maxOf(
                _uiState.value.privateChatLastTimestamp[friend.uid] ?: 0L,
                repository.serverNowMillis()
            )
            repository.markPrivateChatRead(user.uid, friend.uid, openReadTs)
            val roomId = PinGenerator.buildPrivateRoomId(user.uid, friend.uid)
            val cachedMsgs = offlineCache.loadSnapshot(user.uid)?.privateChats?.get(roomId)
            val hiddenSet = _uiState.value.hiddenMessageIds
            if (!cachedMsgs.isNullOrEmpty() && _uiState.value.activePrivateFriend?.uid == friend.uid) {
                val filteredCached = cachedMsgs.filterNot { it.id in hiddenSet }.takeLast(50)
                filteredCached.forEach { msg ->
                    if (!activePrivateMessagesMap.containsKey(msg.id)) {
                        activePrivateMessagesMap[msg.id] = msg
                    }
                }
                seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }
                    .addAll(filteredCached.map { it.id })
                initializedPrivateRooms.add(friend.uid)
                publishActivePrivateMessages(user, friend)
            } else {
                _uiState.update { state ->
                    if (state.activePrivateFriend?.uid != friend.uid) state
                    else state.copy(isInitialPrivateLoading = false)
                }
            }
        }
    }

    fun loadOlderPrivateMessages() {
        val state = _uiState.value
        val user = state.currentUser ?: return
        val friend = state.activePrivateFriend ?: return
        if (state.isLoadingOlderPrivateMessages || !state.hasMoreOlderPrivateMessages) return
        val oldestTs = activePrivateMessagesMap.values
            .filter { !it.isPending && !it.isFailed && it.timestampMillis > 0L }
            .minOfOrNull { it.timestampMillis } ?: return

        _uiState.update { it.copy(isLoadingOlderPrivateMessages = true) }
        viewModelScope.launch {
            val result = repository.loadOlderPrivateMessages(
                myUid = user.uid,
                friendUid = friend.uid,
                beforeTimestamp = oldestTs,
                limit = 50
            )
            result.fold(
                onSuccess = { older ->
                    var addedAny = false
                    older.forEach { msg ->
                        if (!activePrivateMessagesMap.containsKey(msg.id)) {
                            activePrivateMessagesMap[msg.id] = msg
                            addedAny = true
                        }
                    }
                    _uiState.update {
                        it.copy(
                            isLoadingOlderPrivateMessages = false,
                            hasMoreOlderPrivateMessages = older.size >= 50 && addedAny
                        )
                    }
                    if (addedAny) publishActivePrivateMessages(user, friend)
                },
                onFailure = {
                    _uiState.update { it.copy(isLoadingOlderPrivateMessages = false) }
                }
            )
        }
    }

    fun closePrivateChat() {
        val user = _uiState.value.currentUser
        val friend = _uiState.value.activePrivateFriend
        detachActivePrivateChatListeners()
        activePrivateMessagesMap.clear()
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
                isLoadingOlderPrivateMessages = false,
                hasMoreOlderPrivateMessages = false,
                isPrivateFriendTyping = false,
                replyingToPrivateMessage = null,
                editingPrivateMessage = null,
                privateChatError = null
            )
        }
        // Recompute real unread badges from actual messages when returning to Recent Chats
        val activeUser = _uiState.value.currentUser
        if (activeUser != null) {
            viewModelScope.launch {
                checkFriendsPrivateNotifications(
                    user = activeUser,
                    friends = _uiState.value.friends,
                    openFriendUid = null
                )
            }
        }
    }

    fun markActiveChatReadAtBottom() {
        val user = _uiState.value.currentUser ?: return
        val friend = _uiState.value.activePrivateFriend ?: return
        val currentBadge = _uiState.value.privateChatUnreadCounts[friend.uid] ?: 0
        if (currentBadge <= 0) return
        val nextUnread = _uiState.value.privateChatUnreadCounts - friend.uid
        _uiState.update { it.copy(privateChatUnreadCounts = nextUnread) }
        val latestMsgTs = _uiState.value.privateMessages.maxOfOrNull { it.timestampMillis } ?: 0L
        val resetTs = maxOf(latestMsgTs, repository.serverNowMillis())
        viewModelScope.launch {
            offlineCache.savePrivateChatUnreadCounts(user.uid, nextUnread)
            repository.markPrivateChatRead(user.uid, friend.uid, resetTs)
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

    fun startReplyPrivate(message: PrivateMessage) {
        _uiState.update { it.copy(replyingToPrivateMessage = message, editingPrivateMessage = null) }
    }

    fun cancelReplyPrivate() {
        _uiState.update { it.copy(replyingToPrivateMessage = null) }
    }

    fun startEditPrivate(message: PrivateMessage) {
        _uiState.update {
            it.copy(
                editingPrivateMessage = message,
                replyingToPrivateMessage = null,
                privateMessageInput = message.text
            )
        }
    }

    fun cancelEditPrivate() {
        _uiState.update { it.copy(editingPrivateMessage = null, privateMessageInput = "") }
    }

    fun sendPrivateSticker(sticker: CartoonSticker) {
        val attachment = ChatAttachment(
            type = AttachmentType.STICKER,
            fileName = "${sticker.id}.sticker",
            mimeType = "application/x-tellme-sticker",
            stickerId = sticker.id
        )
        sendPrivateMessage(attachment = attachment)
    }

    fun sendPrivateCustomSticker(sticker: CustomStickerItem) {
        val attachment = ChatAttachment(
            type = AttachmentType.STICKER,
            fileName = "${sticker.label}.sticker",
            mimeType = if (sticker.isAnimated) "image/gif" else "image/png",
            stickerId = sticker.id,
            mediaUrl = sticker.mediaUrl
        )
        sendPrivateMessage(attachment = attachment)
    }

    fun sendPrivateTrimmedVideo(uri: Uri, startMs: Long, endMs: Long) {
        val context = getApplication<Application>().applicationContext
        val user = _uiState.value.currentUser ?: return
        val friend = _uiState.value.activePrivateFriend ?: return
        val caption = _uiState.value.privateMessageInput.trim()
        val reply = _uiState.value.replyingToPrivateMessage
        val roomId = PinGenerator.buildPrivateRoomId(user.uid, friend.uid)
        val messageKey = repository.preGeneratePrivateMessageId(user.uid, friend.uid)

        _uiState.update {
            it.copy(
                privateMessageInput = "",
                replyingToPrivateMessage = null,
                privateChatError = null
            )
        }
        viewModelScope.launch {
            val prepRes = VideoCompressor.trimAndPrepareVideo(context, uri, startMs, endMs)
            prepRes.fold(
                onSuccess = { prepared ->
                    val now = System.currentTimeMillis()
                    val baseAtt = ChatAttachment(
                        type = AttachmentType.VIDEO,
                        fileName = prepared.fileName,
                        mimeType = "video/mp4",
                        sizeBytes = prepared.sizeBytes,
                        durationSec = prepared.durationSec,
                        thumbnailBase64 = prepared.thumbnailBase64,
                        chunkRoomId = roomId,
                        chunkMsgId = messageKey,
                        uploadProgress = 0,
                        isUploadPaused = false
                    )
                    val pending = PrivateMessage(
                        id = messageKey,
                        senderUid = user.uid,
                        senderName = user.username,
                        text = caption.ifBlank { attachmentSummary(baseAtt) },
                        timestampMillis = now,
                        formattedTime = FirebasePushIdDecoder.formatHourMinute(now),
                        isPending = true,
                        isFailed = false,
                        attachment = baseAtt,
                        deliveryState = MessageDeliveryState.PENDING,
                        replyToMessageId = reply?.id.orEmpty(),
                        replyToText = reply?.let { it.text.ifBlank { attachmentSummary(it.attachment) } }.orEmpty(),
                        replyToSender = reply?.senderName.orEmpty()
                    )
                    activePrivateMessagesMap[messageKey] = pending
                    seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }.add(messageKey)
                    publishActivePrivateMessages(user, friend)
                    startChunkedPrivateVideoUpload(
                        user = user,
                        friend = friend,
                        roomId = roomId,
                        messageKey = messageKey,
                        file = prepared.file,
                        caption = caption,
                        baseAttachment = baseAtt,
                        replyToMessageId = pending.replyToMessageId,
                        replyToText = pending.replyToText,
                        replyToSender = pending.replyToSender,
                        startChunkIndex = 0
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            toastFeedback = TellmeRepository.friendlyNetworkMessage(
                                err,
                                "Gagal memproses video"
                            )
                        )
                    }
                }
            )
        }
    }

    private fun startChunkedPrivateVideoUpload(
        user: TellmeUser,
        friend: TellmeUser,
        roomId: String,
        messageKey: String,
        file: File,
        caption: String,
        baseAttachment: ChatAttachment,
        replyToMessageId: String,
        replyToText: String,
        replyToSender: String,
        startChunkIndex: Int
    ) {
        val stateEntry = PausedVideoUploadState(
            file = file,
            roomId = roomId,
            chunkMsgId = messageKey,
            lastChunkIndex = startChunkIndex,
            isGroup = false,
            group = null,
            friend = friend,
            caption = caption,
            baseAttachment = baseAttachment,
            replyToMessageId = replyToMessageId,
            replyToText = replyToText,
            replyToSender = replyToSender,
            optimisticId = messageKey
        )
        pausedVideoUploads[messageKey] = stateEntry
        pausedUploadMsgIds.remove(messageKey)
        cancelledUploadMsgIds.remove(messageKey)
        activeMediaTempFiles[messageKey] = file
        activeMediaUploadJobs[messageKey]?.cancel()
        val job = viewModelScope.launch {
            val uploadRes = CloudinaryUploader.uploadFile(
                file = file,
                fileName = baseAttachment.fileName.ifBlank { file.name },
                mimeType = baseAttachment.mimeType.ifBlank { "video/mp4" },
                uploadId = messageKey,
                isCancelled = { messageKey in pausedUploadMsgIds || messageKey in cancelledUploadMsgIds },
                onProgress = { pct ->
                    if (messageKey in cancelledUploadMsgIds) return@uploadFile
                    activePrivateMessagesMap[messageKey]?.let { cur ->
                        activePrivateMessagesMap[messageKey] = cur.copy(
                            attachment = cur.attachment?.copy(uploadProgress = pct, isUploadPaused = false)
                        )
                        if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                            publishActivePrivateMessages(user, friend)
                        }
                    }
                }
            )
            activeMediaUploadJobs.remove(messageKey)
            uploadRes.fold(
                onSuccess = { secureUrl ->
                    if (messageKey in cancelledUploadMsgIds) {
                        runCatching { file.delete() }
                        return@fold
                    }
                    // Persist sender's trimmed MP4 permanently inside TellmeMedia/videos/ so the sender
                    // can play and save immediately with 0 KB re-download!
                    val appCtx = getApplication<Application>().applicationContext
                    val finalAtt = baseAttachment.copy(
                        dataBase64 = "",
                        chunkCount = 0,
                        mediaUrl = secureUrl,
                        uploadProgress = -1,
                        isUploadPaused = false
                    )
                    runCatching {
                        if (file.exists() && file.length() > 0L) {
                            TellmeLocalMediaStore.saveLocalCopy(
                                context = appCtx,
                                sourceFile = file,
                                messageId = messageKey,
                                attachment = finalAtt
                            )
                        }
                        file.delete()
                    }
                    activePrivateMessagesMap[messageKey]?.let { cur ->
                        activePrivateMessagesMap[messageKey] = cur.copy(attachment = finalAtt)
                        if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                            publishActivePrivateMessages(user, friend)
                        }
                    }
                    pausedVideoUploads.remove(messageKey)
                    pausedUploadMsgIds.remove(messageKey)
                    activeMediaTempFiles.remove(messageKey)
                    dispatchPrivateMessageSend(
                        user = user,
                        friend = friend,
                        messageKey = messageKey,
                        text = caption,
                        attachment = finalAtt,
                        replyToMessageId = replyToMessageId,
                        replyToText = replyToText,
                        replyToSender = replyToSender
                    )
                },
                onFailure = { err ->
                    val msg = err.message.orEmpty()
                    if (messageKey in cancelledUploadMsgIds) {
                        runCatching { file.delete() }
                        return@fold
                    } else if (msg == "UPLOAD_PAUSED" || messageKey in pausedUploadMsgIds) {
                        pausedVideoUploads[messageKey]?.lastChunkIndex = 0
                        activePrivateMessagesMap[messageKey]?.let { cur ->
                            activePrivateMessagesMap[messageKey] = cur.copy(
                                attachment = cur.attachment?.copy(uploadProgress = 0, isUploadPaused = true)
                            )
                            if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                                publishActivePrivateMessages(user, friend)
                            }
                        }
                    } else {
                        pausedVideoUploads.remove(messageKey)
                        pausedUploadMsgIds.remove(messageKey)
                        activeMediaTempFiles.remove(messageKey)
                        runCatching { file.delete() }
                        activePrivateMessagesMap[messageKey]?.let { cur ->
                            activePrivateMessagesMap[messageKey] = cur.copy(
                                isPending = false,
                                isFailed = true,
                                deliveryState = MessageDeliveryState.FAILED
                            )
                            if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                                publishActivePrivateMessages(user, friend)
                            }
                        }
                        _uiState.update {
                            it.copy(
                                toastFeedback = TellmeRepository.friendlyNetworkMessage(err, "Gagal mengunggah video")
                            )
                        }
                    }
                }
            )
        }
        activeMediaUploadJobs[messageKey] = job
    }

    fun cancelMediaUpload(messageId: String) {
        cancelledUploadMsgIds.add(messageId)
        pausedUploadMsgIds.remove(messageId)
        CloudinaryUploader.cancelUpload(messageId)
        activeMediaUploadJobs.remove(messageId)?.cancel()
        pausedVideoUploads.remove(messageId)?.let { state ->
            runCatching { state.file.delete() }
        }
        activeMediaTempFiles.remove(messageId)?.let { tmp ->
            runCatching { tmp.delete() }
        }
        val removedFromPrivate = activePrivateMessagesMap.remove(messageId) != null
        pendingGroupMessages = pendingGroupMessages.filterNot { it.id == messageId }
        val user = _uiState.value.currentUser
        val friend = _uiState.value.activePrivateFriend
        if (removedFromPrivate && user != null && friend != null) {
            publishActivePrivateMessages(user, friend)
        }
        _uiState.update { s ->
            s.copy(
                groupMessages = s.groupMessages.filterNot { it.id == messageId },
                isSendingPrivate = false,
                isSendingGroup = false,
                toastFeedback = "Pengiriman dibatalkan"
            )
        }
    }

    fun togglePauseVideoUpload(messageId: String) {
        val state = pausedVideoUploads[messageId] ?: return
        val user = _uiState.value.currentUser ?: return
        if (messageId in pausedUploadMsgIds) {
            // Resume upload from last uploaded chunk index
            pausedUploadMsgIds.remove(messageId)
            if (state.isGroup && state.group != null) {
                pendingGroupMessages = pendingGroupMessages.map { m ->
                    if (m.id == messageId) m.copy(attachment = m.attachment?.copy(isUploadPaused = false)) else m
                }
                _uiState.update { s ->
                    s.copy(
                        groupMessages = s.groupMessages.map { m ->
                            if (m.id == messageId) m.copy(attachment = m.attachment?.copy(isUploadPaused = false)) else m
                        }
                    )
                }
                startChunkedGroupVideoUpload(
                    user = user,
                    group = state.group,
                    optimisticId = state.optimisticId,
                    chunkRoomId = state.roomId,
                    chunkMsgId = state.chunkMsgId,
                    file = state.file,
                    caption = state.caption,
                    baseAttachment = state.baseAttachment,
                    replyToMessageId = state.replyToMessageId,
                    replyToText = state.replyToText,
                    replyToSender = state.replyToSender,
                    startChunkIndex = state.lastChunkIndex
                )
            } else if (!state.isGroup && state.friend != null) {
                activePrivateMessagesMap[messageId]?.let { cur ->
                    activePrivateMessagesMap[messageId] = cur.copy(
                        attachment = cur.attachment?.copy(isUploadPaused = false)
                    )
                    if (_uiState.value.activePrivateFriend?.uid == state.friend.uid) {
                        publishActivePrivateMessages(user, state.friend)
                    }
                }
                startChunkedPrivateVideoUpload(
                    user = user,
                    friend = state.friend,
                    roomId = state.roomId,
                    messageKey = state.chunkMsgId,
                    file = state.file,
                    caption = state.caption,
                    baseAttachment = state.baseAttachment,
                    replyToMessageId = state.replyToMessageId,
                    replyToText = state.replyToText,
                    replyToSender = state.replyToSender,
                    startChunkIndex = state.lastChunkIndex
                )
            }
        } else {
            // Pause upload cleanly between chunks
            pausedUploadMsgIds.add(messageId)
            if (state.isGroup) {
                pendingGroupMessages = pendingGroupMessages.map { m ->
                    if (m.id == messageId) m.copy(attachment = m.attachment?.copy(isUploadPaused = true)) else m
                }
                _uiState.update { s ->
                    s.copy(
                        groupMessages = s.groupMessages.map { m ->
                            if (m.id == messageId) m.copy(attachment = m.attachment?.copy(isUploadPaused = true)) else m
                        }
                    )
                }
            } else if (state.friend != null) {
                activePrivateMessagesMap[messageId]?.let { cur ->
                    activePrivateMessagesMap[messageId] = cur.copy(
                        attachment = cur.attachment?.copy(isUploadPaused = true)
                    )
                    if (_uiState.value.activePrivateFriend?.uid == state.friend.uid) {
                        publishActivePrivateMessages(user, state.friend)
                    }
                }
            }
        }
    }

    fun sendPrivateMessage(attachment: ChatAttachment? = null) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        val friend = state.activePrivateFriend ?: return
        val text = state.privateMessageInput.trim()
        val editing = state.editingPrivateMessage
        if (editing != null && attachment == null) {
            if (text.isEmpty()) return
            val prevMsg = activePrivateMessagesMap[editing.id] ?: editing
            val nowEdit = System.currentTimeMillis()
            activePrivateMessagesMap[editing.id] = prevMsg.copy(
                text = text,
                isEdited = true,
                editedAt = nowEdit
            )
            _uiState.update {
                it.copy(privateMessageInput = "", editingPrivateMessage = null, privateChatError = null)
            }
            publishActivePrivateMessages(user, friend)
            viewModelScope.launch {
                val res = repository.editPrivateMessageText(user.uid, friend.uid, editing, text)
                res.fold(
                    onSuccess = { editedAt ->
                        activePrivateMessagesMap[editing.id]?.let { cur ->
                            activePrivateMessagesMap[editing.id] = cur.copy(text = text, isEdited = true, editedAt = editedAt)
                            publishActivePrivateMessages(user, friend)
                        }
                    },
                    onFailure = { err ->
                        activePrivateMessagesMap[editing.id] = prevMsg
                        publishActivePrivateMessages(user, friend)
                        _uiState.update {
                            it.copy(toastFeedback = TellmeRepository.friendlyNetworkMessage(err, "Gagal mengedit pesan"))
                        }
                    }
                )
            }
            return
        }

        if (text.isEmpty() && attachment == null) return

        val isBlockedLocally = state.blockedUsers.any { it.uid == friend.uid }
        if (isBlockedLocally) return

        val reply = state.replyingToPrivateMessage
        val replyId = reply?.id.orEmpty()
        val replyText = reply?.let { it.text.ifBlank { attachmentSummary(it.attachment) } }.orEmpty()
        val replySender = reply?.senderName.orEmpty()
        val now = System.currentTimeMillis()
        val displayText = text.ifBlank { attachmentSummary(attachment) }
        val messageKey = repository.preGeneratePrivateMessageId(user.uid, friend.uid)
        val optimistic = PrivateMessage(
            id = messageKey,
            senderUid = user.uid,
            senderName = user.username,
            text = displayText,
            timestampMillis = now,
            formattedTime = FirebasePushIdDecoder.formatHourMinute(now),
            isPending = true,
            isFailed = false,
            attachment = attachment,
            // Honest status: clock icon (PENDING) until Firebase server confirms write.
            deliveryState = MessageDeliveryState.PENDING,
            replyToMessageId = replyId,
            replyToText = replyText,
            replyToSender = replySender
        )
        // Optimistic UI: appear in <10ms and persist immediately so offline messages never vanish on exit
        activePrivateMessagesMap[messageKey] = optimistic
        seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }.add(messageKey)
        typingIdleJob?.cancel()
        lastTypingSentMillis = 0L

        _uiState.update {
            it.copy(
                privateMessageInput = if (attachment == null) "" else it.privateMessageInput,
                replyingToPrivateMessage = null,
                privateChatError = null,
                privateChatLastTimestamp = it.privateChatLastTimestamp + (friend.uid to now)
            )
        }
        publishActivePrivateMessages(user, friend)

        dispatchPrivateMessageSend(
            user = user,
            friend = friend,
            messageKey = messageKey,
            text = text,
            attachment = attachment,
            replyToMessageId = replyId,
            replyToText = replyText,
            replyToSender = replySender
        )
    }

    fun retryPrivateMessage(messageId: String) {
        val state = _uiState.value
        val user = state.currentUser ?: return
        val friend = state.activePrivateFriend ?: return
        val failed = activePrivateMessagesMap[messageId] ?: return
        if (!failed.isFailed) return

        val retried = failed.copy(
            isPending = true,
            isFailed = false,
            deliveryState = MessageDeliveryState.PENDING
        )
        activePrivateMessagesMap[messageId] = retried
        publishActivePrivateMessages(user, friend)

        dispatchPrivateMessageSend(
            user = user,
            friend = friend,
            messageKey = messageId,
            text = failed.text,
            attachment = failed.attachment,
            replyToMessageId = failed.replyToMessageId,
            replyToText = failed.replyToText,
            replyToSender = failed.replyToSender
        )
    }

    private fun dispatchPrivateMessageSend(
        user: TellmeUser,
        friend: TellmeUser,
        messageKey: String,
        text: String,
        attachment: ChatAttachment?,
        replyToMessageId: String = "",
        replyToText: String = "",
        replyToSender: String = ""
    ) {
        if (!inFlightSendIds.add(messageKey)) return
        val latestFriend = _uiState.value.friends.firstOrNull { it.uid == friend.uid } ?: friend
        viewModelScope.launch {
            launch { repository.setPrivateTypingStatus(user.uid, friend.uid, false) }
        }
        // Honest status contract:
        //   PENDING (clock)  = still queued locally / waiting server ACK
        //   SENT_OFFLINE_SINGLE (ceklis 1) = confirmed written to Firebase server
        //   DELIVERED_DOUBLE_GRAY (ceklis 2) = recipient device wrote lastDelivered >= msgTs
        //   READ_DOUBLE_BLUE (biru) = recipient device wrote lastRead >= msgTs
        //   FAILED (red icon + retry) = server rejected or write failed after retries
        repository.enqueuePrivateMessageOfflineSafe(
            myUid = user.uid,
            myUsername = user.username,
            friendUid = friend.uid,
            text = text,
            attachment = attachment,
            friendVisibleOnline = latestFriend.isVisibleOnline,
            presetMessageId = messageKey,
            replyToMessageId = replyToMessageId,
            replyToText = replyToText,
            replyToSender = replyToSender,
            onServerAck = { },
            onServerResult = { success, errMsg ->
                inFlightSendIds.remove(messageKey)
                viewModelScope.launch {
                    val cur = activePrivateMessagesMap[messageKey] ?: return@launch
                    if (success) {
                        activePrivateMessagesMap[messageKey] = cur.copy(
                            isPending = false,
                            isFailed = false,
                            deliveryState = MessageDeliveryState.SENT_OFFLINE_SINGLE
                        )
                        publishActivePrivateMessages(user, friend)
                        TellmeSoundPlayer.playOutgoingSentPing(getApplication<Application>().applicationContext)
                    } else {
                        Log.e("TellmeChat", "Message send failed msgId=$messageKey: $errMsg")
                        activePrivateMessagesMap[messageKey] = cur.copy(
                            isPending = false,
                            isFailed = true,
                            deliveryState = MessageDeliveryState.FAILED
                        )
                        publishActivePrivateMessages(user, friend)
                        _uiState.update {
                            it.copy(
                                toastFeedback = "Gagal mengirim pesan: ${errMsg?.takeIf { m -> m.isNotBlank() } ?: "periksa koneksi"}"
                            )
                        }
                    }
                }
            }
        )
    }

    private fun flushPendingPrivateMessages(user: TellmeUser, friend: TellmeUser) {
        val pendingList = activePrivateMessagesMap.values
            .filter { msg ->
                val att = msg.attachment
                val isUploadingMedia = att != null &&
                    (att.type == AttachmentType.VIDEO || att.type == AttachmentType.IMAGE) &&
                    (att.uploadProgress in 0..99 || att.isUploadPaused ||
                        (att.dataBase64.isBlank() && att.mediaUrl.isBlank() && att.chunkCount <= 0))
                msg.isPending && msg.senderUid == user.uid && msg.id !in pausedVideoUploads.keys && !isUploadingMedia
            }
            .toList()
        pendingList.forEach { pending ->
            dispatchPrivateMessageSend(
                user = user,
                friend = friend,
                messageKey = pending.id,
                text = pending.text,
                attachment = pending.attachment,
                replyToMessageId = pending.replyToMessageId,
                replyToText = pending.replyToText,
                replyToSender = pending.replyToSender
            )
        }
    }

    fun sendPrivateMediaAttachment(uri: Uri, type: AttachmentType) {
        val context = getApplication<Application>().applicationContext
        val user = _uiState.value.currentUser ?: return
        val friend = _uiState.value.activePrivateFriend ?: return
        val caption = _uiState.value.privateMessageInput.trim()
        _uiState.update { it.copy(privateMessageInput = "", isSendingPrivate = true, privateChatError = null) }
        if (type == AttachmentType.IMAGE || type == AttachmentType.VIDEO ||
            type == AttachmentType.OFFICE || type == AttachmentType.AUDIO || type == AttachmentType.FILE
        ) {
            val roomId = PinGenerator.buildPrivateRoomId(user.uid, friend.uid)
            val messageKey = repository.preGeneratePrivateMessageId(user.uid, friend.uid)
            val typeLabel = when (type) {
                AttachmentType.IMAGE -> "foto"
                AttachmentType.VIDEO -> "video"
                AttachmentType.AUDIO -> "audio"
                AttachmentType.OFFICE -> "dokumen"
                else -> "file"
            }
            TellmeTransferService.launchTask(
                context = context,
                title = "Mengirim $typeLabel ke ${friend.username.ifBlank { friend.nama }}",
                initialDetail = "Memproses media…"
            ) { reportProgress ->
                reportProgress(0.08f, "Menyiapkan file…")
                val prepRes = if (type == AttachmentType.IMAGE) {
                    MediaAttachmentHelper.prepareImageFileForUpload(context, uri)
                } else {
                    MediaAttachmentHelper.copyUriToTempFile(context, uri, type)
                }
                prepRes.fold(
                    onSuccess = { prepared ->
                        val effectiveType = if (type == AttachmentType.FILE || type == AttachmentType.OFFICE) {
                            MediaAttachmentHelper.resolveAttachmentTypeByFileName(
                                prepared.fileName,
                                prepared.mimeType,
                                fallback = type
                            )
                        } else type
                        val now = System.currentTimeMillis()
                        val baseAtt = ChatAttachment(
                            type = effectiveType,
                            fileName = prepared.fileName,
                            mimeType = prepared.mimeType,
                            sizeBytes = prepared.sizeBytes,
                            chunkRoomId = roomId,
                            chunkMsgId = messageKey,
                            uploadProgress = 0,
                            isUploadPaused = false
                        )
                        val pending = PrivateMessage(
                            id = messageKey,
                            senderUid = user.uid,
                            senderName = user.username,
                            text = caption.ifBlank { attachmentSummary(baseAtt) },
                            timestampMillis = now,
                            formattedTime = FirebasePushIdDecoder.formatHourMinute(now),
                            isPending = true,
                            isFailed = false,
                            attachment = baseAtt,
                            deliveryState = MessageDeliveryState.PENDING
                        )
                        if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                            activePrivateMessagesMap[messageKey] = pending
                            seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }.add(messageKey)
                            publishActivePrivateMessages(user, friend)
                        }
                        _uiState.update { state ->
                            state.copy(
                                isSendingPrivate = false,
                                privateChatLastTimestamp = state.privateChatLastTimestamp + (friend.uid to now)
                            )
                        }
                        if (type == AttachmentType.VIDEO) {
                            startChunkedPrivateVideoUpload(
                                user = user,
                                friend = friend,
                                roomId = roomId,
                                messageKey = messageKey,
                                file = prepared.file,
                                caption = caption,
                                baseAttachment = baseAtt,
                                replyToMessageId = "",
                                replyToText = "",
                                replyToSender = "",
                                startChunkIndex = 0
                            )
                            return@fold
                        }
                        cancelledUploadMsgIds.remove(messageKey)
                        activeMediaTempFiles[messageKey] = prepared.file
                        val currentJob = kotlinx.coroutines.currentCoroutineContext()[Job]
                        if (currentJob != null) {
                            activeMediaUploadJobs[messageKey] = currentJob
                        }
                        val uploadRes = CloudinaryUploader.uploadFile(
                            file = prepared.file,
                            fileName = prepared.fileName,
                            mimeType = prepared.mimeType,
                            uploadId = messageKey,
                            isCancelled = { messageKey in cancelledUploadMsgIds },
                            onProgress = { pct ->
                                if (messageKey in cancelledUploadMsgIds) return@uploadFile
                                reportProgress(pct / 100f, "Mengunggah $typeLabel $pct%…")
                                activePrivateMessagesMap[messageKey]?.let { cur ->
                                    activePrivateMessagesMap[messageKey] = cur.copy(
                                        attachment = cur.attachment?.copy(uploadProgress = pct)
                                    )
                                    if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                                        publishActivePrivateMessages(user, friend)
                                    }
                                }
                            }
                        )
                        activeMediaUploadJobs.remove(messageKey)
                        activeMediaTempFiles.remove(messageKey)
                        if (messageKey in cancelledUploadMsgIds) {
                            runCatching { prepared.file.delete() }
                            return@fold
                        }
                        uploadRes.fold(
                            onSuccess = { secureUrl ->
                                if (messageKey in cancelledUploadMsgIds) {
                                    runCatching { prepared.file.delete() }
                                    return@fold
                                }
                                val finalAtt = baseAtt.copy(
                                    mediaUrl = secureUrl,
                                    uploadProgress = -1
                                )
                                runCatching {
                                    TellmeLocalMediaStore.saveLocalCopy(
                                        context = context,
                                        sourceFile = prepared.file,
                                        messageId = messageKey,
                                        attachment = finalAtt
                                    )
                                    prepared.file.delete()
                                }
                                activePrivateMessagesMap[messageKey]?.let { cur ->
                                    activePrivateMessagesMap[messageKey] = cur.copy(attachment = finalAtt)
                                    if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                                        publishActivePrivateMessages(user, friend)
                                    }
                                }
                                dispatchPrivateMessageSend(
                                    user = user,
                                    friend = friend,
                                    messageKey = messageKey,
                                    text = caption,
                                    attachment = finalAtt
                                )
                                reportProgress(1f, "Terkirim")
                            },
                            onFailure = { err ->
                                runCatching { prepared.file.delete() }
                                if (messageKey in cancelledUploadMsgIds || err.message == "UPLOAD_PAUSED") {
                                    return@fold
                                }
                                val errText = TellmeRepository.friendlyNetworkMessage(err, "Gagal mengunggah $typeLabel")
                                activePrivateMessagesMap[messageKey]?.let { cur ->
                                    activePrivateMessagesMap[messageKey] = cur.copy(
                                        isPending = false,
                                        isFailed = true,
                                        deliveryState = MessageDeliveryState.FAILED
                                    )
                                    if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                                        publishActivePrivateMessages(user, friend)
                                    }
                                }
                                _uiState.update {
                                    it.copy(
                                        privateChatError = errText,
                                        toastFeedback = errText
                                    )
                                }
                            }
                        )
                    },
                    onFailure = { err ->
                        val errText = err.message ?: "Gagal memproses file"
                        _uiState.update {
                            it.copy(
                                isSendingPrivate = false,
                                privateChatError = errText,
                                toastFeedback = errText
                            )
                        }
                    }
                )
            }
            return
        }
        TellmeTransferService.launchTask(
            context = context,
            title = "Mengirim media ke ${friend.username.ifBlank { friend.nama }}",
            initialDetail = "Memproses lampiran…"
        ) { reportProgress ->
            reportProgress(0.25f, "Mengompresi media…")
            val encoded = when (type) {
                AttachmentType.OFFICE, AttachmentType.AUDIO, AttachmentType.FILE ->
                    MediaAttachmentHelper.encodeFileAttachment(context, uri, type)
                else -> Result.failure(IllegalArgumentException("Tipe lampiran tidak didukung"))
            }
            encoded.fold(
                onSuccess = { attachment ->
                    reportProgress(0.68f, "Mengunggah media…")
                    val now = System.currentTimeMillis()
                    val messageKey = repository.preGeneratePrivateMessageId(user.uid, friend.uid)
                    runCatching {
                        MediaAttachmentHelper.decodeBase64Bytes(attachment.dataBase64)?.let { raw ->
                            TellmeLocalMediaStore.saveBytesCopy(context, raw, messageKey, attachment)
                        }
                    }
                    val summary = caption.ifBlank { attachmentSummary(attachment) }
                    val pending = PrivateMessage(
                        id = messageKey,
                        senderUid = user.uid,
                        senderName = user.username,
                        text = summary,
                        timestampMillis = now,
                        formattedTime = FirebasePushIdDecoder.formatHourMinute(now),
                        isPending = true,
                        isFailed = false,
                        attachment = attachment,
                        deliveryState = MessageDeliveryState.PENDING
                    )
                    if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                        activePrivateMessagesMap[messageKey] = pending
                        seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }.add(messageKey)
                        publishActivePrivateMessages(user, friend)
                    }
                    _uiState.update { state ->
                        state.copy(
                            isSendingPrivate = false,
                            privateChatLastTimestamp = state.privateChatLastTimestamp + (friend.uid to now)
                        )
                    }
                    dispatchPrivateMessageSend(
                        user = user,
                        friend = friend,
                        messageKey = messageKey,
                        text = caption,
                        attachment = attachment
                    )
                    reportProgress(1f, "Terkirim")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSendingPrivate = false,
                            privateChatError = err.message ?: "Gagal melampirkan file"
                        )
                    }
                }
            )
        }
    }

    fun sendPrivateVoiceNote(file: File, durationSec: Int) {
        val context = getApplication<Application>().applicationContext
        val user = _uiState.value.currentUser ?: return
        val friend = _uiState.value.activePrivateFriend ?: return
        _uiState.update { it.copy(isSendingPrivate = true, privateChatError = null) }
        TellmeTransferService.launchTask(
            context = context,
            title = "Mengirim voice note",
            initialDetail = "Memproses audio…"
        ) { reportProgress ->
            reportProgress(0.3f, "Mengenkripsi audio…")
            val encoded = MediaAttachmentHelper.encodeVoiceAttachment(file, durationSec)
            encoded.fold(
                onSuccess = { attachment ->
                    reportProgress(0.7f, "Mengunggah audio…")
                    val now = System.currentTimeMillis()
                    val messageKey = repository.preGeneratePrivateMessageId(user.uid, friend.uid)
                    runCatching {
                        TellmeLocalMediaStore.saveLocalCopy(context, file, messageKey, attachment)
                        file.delete()
                    }
                    val summary = attachmentSummary(attachment)
                    val pending = PrivateMessage(
                        id = messageKey,
                        senderUid = user.uid,
                        senderName = user.username,
                        text = summary,
                        timestampMillis = now,
                        formattedTime = FirebasePushIdDecoder.formatHourMinute(now),
                        isPending = true,
                        isFailed = false,
                        attachment = attachment,
                        deliveryState = MessageDeliveryState.PENDING
                    )
                    if (_uiState.value.activePrivateFriend?.uid == friend.uid) {
                        activePrivateMessagesMap[messageKey] = pending
                        seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }.add(messageKey)
                        publishActivePrivateMessages(user, friend)
                    }
                    _uiState.update { state ->
                        state.copy(
                            isSendingPrivate = false,
                            privateChatLastTimestamp = state.privateChatLastTimestamp + (friend.uid to now)
                        )
                    }
                    dispatchPrivateMessageSend(
                        user = user,
                        friend = friend,
                        messageKey = messageKey,
                        text = "",
                        attachment = attachment
                    )
                    reportProgress(1f, "Terkirim")
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSendingPrivate = false,
                            privateChatError = err.message ?: "Gagal memproses voice note"
                        )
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
                                volume = 0.58f,
                                customFilePath = activeCustomMessageRingtonePath()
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
                                silentInNotification = false,
                                chatId = PinGenerator.buildPrivateRoomId(user.uid, friend.uid),
                                senderUid = friend.uid,
                                useTellmeChatChannel = true,
                                vibrateEnabled = _uiState.value.vibrateEnabled
                            )
                        }
                    }
                }

                val updatedSearchChunk = buildSearchBlobForMessages(serverMessages)
                val latestAnyTs = serverMessages.maxOfOrNull { it.timestampMillis } ?: 0L

                _uiState.update { state ->
                    if (state.activePrivateFriend?.uid != friend.uid) return@update state
                    val nextTimestamps = if (latestAnyTs > 0L) {
                        val prev = state.privateChatLastTimestamp[friend.uid] ?: 0L
                        state.privateChatLastTimestamp + (friend.uid to maxOf(prev, latestAnyTs))
                    } else {
                        state.privateChatLastTimestamp
                    }
                    state.copy(
                        privateMessages = serverMessages + pendingPrivateMessages,
                        privateChatSearchIndex = state.privateChatSearchIndex + (friend.uid to updatedSearchChunk),
                        privateChatLastTimestamp = nextTimestamps,
                        isPrivateFriendTyping = snapshot.isFriendTyping,
                        isOnline = true,
                        isOfflineMode = false,
                        isInitialPrivateLoading = false
                    )
                }

                // Persist cache and mark read asynchronously so incoming messages render with zero lag
                val roomId = PinGenerator.buildPrivateRoomId(user.uid, friend.uid)
                val latestPeerMsgTs = serverMessages
                    .filter { it.senderUid == friend.uid }
                    .maxOfOrNull { it.timestampMillis } ?: 0L
                viewModelScope.launch {
                    offlineCache.savePrivateChat(user.uid, roomId, serverMessages)
                    if (latestPeerMsgTs > 0L && !user.stealthMode) {
                        repository.markPrivateChatRead(user.uid, friend.uid, latestPeerMsgTs)
                    }
                }
            },
            onFailure = {
                _uiState.update { state ->
                    state.copy(isInitialPrivateLoading = false)
                }
                evaluateConnectivityState("private_chat_fetch_failed")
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
                friendVisibleOnline = friend.isVisibleOnline,
                friendLastSeenTs = friend.lastSeen
            )
            val msgs = result.getOrNull() ?: return@forEach
            val hiddenSet = _uiState.value.hiddenMessageIds
            val visibleMsgs = if (hiddenSet.isEmpty()) msgs else msgs.filterNot { it.id in hiddenSet }
            val latestAnyTs = visibleMsgs.maxOfOrNull { it.timestampMillis } ?: 0L
            if (latestAnyTs > 0L) {
                val prev = _uiState.value.privateChatLastTimestamp[friend.uid] ?: 0L
                if (latestAnyTs > prev) {
                    _uiState.update { s ->
                        s.copy(privateChatLastTimestamp = s.privateChatLastTimestamp + (friend.uid to latestAnyTs))
                    }
                }
            }
            // ALWAYS recompute true unread count from actual non-deleted/non-hidden messages & lastRead!
            val myLastReadTs = repository.fetchMyLastReadTs(user.uid, friend.uid)
            val realUnreadMsgs = visibleMsgs.filter {
                it.senderUid != user.uid && it.timestampMillis > myLastReadTs
            }
            val realCount = realUnreadMsgs.size
            var updatedUnreadCounts: Map<String, Int>? = null
            _uiState.update { state ->
                val current = state.privateChatUnreadCounts[friend.uid] ?: 0
                if (current == realCount) state
                else {
                    val next = if (realCount > 0) {
                        state.privateChatUnreadCounts + (friend.uid to realCount)
                    } else {
                        state.privateChatUnreadCounts - friend.uid
                    }
                    updatedUnreadCounts = next
                    state.copy(privateChatUnreadCounts = next)
                }
            }
            updatedUnreadCounts?.let { offlineCache.savePrivateChatUnreadCounts(user.uid, it) }

            val seenSet = seenPrivateIds.getOrPut(friend.uid) { mutableSetOf() }
            if (!initializedPrivateRooms.contains(friend.uid)) {
                initializedPrivateRooms.add(friend.uid)
                seenSet.addAll(visibleMsgs.map { it.id })
                val maxTs = realUnreadMsgs.maxOfOrNull { it.timestampMillis } ?: 0L
                if (maxTs > 0L) {
                    repository.markPrivateChatDelivered(user.uid, friend.uid, maxTs)
                }
            } else {
                val incoming = visibleMsgs.filter {
                    it.id !in seenSet && it.senderUid != user.uid
                }
                seenSet.addAll(visibleMsgs.map { it.id })
                val latest = incoming.lastOrNull()
                if (latest != null) {
                    if (friend.uid in _uiState.value.hiddenRecentChatUids) {
                        preferences.unhideRecentChatForUser(user.uid, friend.uid)
                        _uiState.update { it.copy(hiddenRecentChatUids = it.hiddenRecentChatUids - friend.uid) }
                    }
                    val maxTs = incoming.maxOfOrNull { it.timestampMillis } ?: repository.serverNowMillis()
                    // Always send real recipient-side delivered ACK when User B's device receives the message
                    repository.markPrivateChatDelivered(user.uid, friend.uid, maxTs)
                    val notifTitle = "Pesan dari ${friend.username}"
                    val notifBody = latest.text.ifBlank { attachmentSummary(latest.attachment) }
                    val roomId = PinGenerator.buildPrivateRoomId(user.uid, friend.uid)
                    TellmeNotificationHelper.showIncomingMessageNotification(
                        context = appCtx,
                        title = notifTitle,
                        body = notifBody,
                        notificationId = 2000 + friend.uid.hashCode(),
                        ringtone = ringtone,
                        silentInNotification = isAppInForeground,
                        chatId = roomId,
                        senderUid = friend.uid,
                        useTellmeChatChannel = true,
                        vibrateEnabled = _uiState.value.vibrateEnabled
                    )
                    if (isAppInForeground) {
                        TellmeSoundPlayer.playIncomingMessageTone(
                            context = appCtx,
                            ringtone = ringtone,
                            customFilePath = activeCustomMessageRingtonePath()
                        )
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

    fun deleteCallLogs(logIds: Set<String>) {
        val user = _uiState.value.currentUser ?: return
        if (logIds.isEmpty()) return
        viewModelScope.launch {
            repository.deleteCallLogs(user.uid, logIds)
            _uiState.update { state ->
                state.copy(
                    callLogs = state.callLogs.filterNot { it.id in logIds },
                    toastFeedback = "${logIds.size} log panggilan dihapus"
                )
            }
        }
    }

    fun deleteAllCallLogs() {
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.deleteAllCallLogs(user.uid)
            _uiState.update { state ->
                state.copy(
                    callLogs = emptyList(),
                    toastFeedback = "Semua log panggilan dihapus"
                )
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
        val cleanCalleeUid = friend.uid.trim()
        if (cleanCalleeUid.isBlank() || cleanCalleeUid == user.uid || cleanCalleeUid.any { it.isWhitespace() }) {
            Log.e("TellmeCall", "startCall aborted: invalid calleeId='$cleanCalleeUid' callerUid='${user.uid}'")
            _uiState.update { it.copy(toastFeedback = "UID penerima panggilan tidak valid") }
            return
        }
        if (_uiState.value.activeCall != null) return
        if (_uiState.value.blockedUsers.any { it.uid == cleanCalleeUid }) {
            _uiState.update { it.copy(blockedCallTarget = friend) }
            return
        }

        val targetFriend = if (friend.uid == cleanCalleeUid) friend else friend.copy(uid = cleanCalleeUid)
        val roomId = PinGenerator.buildPrivateRoomId(user.uid, cleanCalleeUid)
        val callId = "call_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val optimisticSession = VoipCallSession(
            callId = callId,
            roomId = roomId,
            callerUid = user.uid,
            callerName = user.username.ifBlank { user.nama },
            callerFoto = user.foto,
            calleeUid = friend.uid,
            calleeName = friend.username.ifBlank { friend.nama },
            calleeFoto = friend.foto,
            callType = callType,
            status = VoipCallStatus.RINGING,
            createdAt = System.currentTimeMillis()
        )

        // Show outgoing phone/video call popup INSTANTLY (<50ms).
        // Guard against remote==null race condition until initiateVoipCall finishes writing to RTDB.
        outgoingCallTimeoutJob?.cancel()
        outgoingCallWriteCompleted = false
        outgoingRingbackStartedCallId = null
        voipStartedCallId = null
        callConnectedAtMillis = 0L
        val isVideo = callType == VoipCallType.VIDEO
        _uiState.update {
            it.copy(
                activeCall = optimisticSession,
                isCallMuted = false,
                isCallSpeakerOn = isVideo,
                isVideoCallCameraOn = true,
                useFrontCamera = true,
                isCallMinimized = false
            )
        }
        startActiveCallObserver(user, callId)
        // Ringback tone is started only once the callee confirms receipt (isRinging == true)

        // Start WebRTC camera/offer immediately in parallel with RTDB write (zero roundtrip delay!)
        startVoipEngineIfNeeded(optimisticSession, user.uid)

        // Signal call to Firebase RTDB in parallel without blocking the popup.
        // Skip redundant 2x server block reads because blockedUsers was checked locally above.
        viewModelScope.launch {
            repository.initiateVoipCall(
                caller = user,
                callee = targetFriend,
                callType = callType,
                presetCallId = callId,
                skipServerBlockCheck = true
            )
                .onSuccess { createdSession ->
                    outgoingCallWriteCompleted = true
                    if (TellmeRepository.isCallCancelledLocally(callId)) return@onSuccess
                    if (_uiState.value.activeCall?.callId == callId) {
                        startVoipEngineIfNeeded(createdSession, user.uid)
                        voipEngine.onCallDocumentReady(createdSession.callId)
                    }
                    if (_uiState.value.activeCall?.callId == callId &&
                        _uiState.value.activeCall?.status == VoipCallStatus.RINGING
                    ) {
                        outgoingCallTimeoutJob?.cancel()
                        outgoingCallTimeoutJob = viewModelScope.launch {
                            delay(30_000L)
                            val active = _uiState.value.activeCall
                            if (active != null && active.callId == callId && active.status == VoipCallStatus.RINGING) {
                                activeCallObserverJob?.cancel()
                                activeCallObserverJob = null
                                TellmeSoundPlayer.stopCallRingTone()
                                TellmeNotificationHelper.cancelNotification(
                                    getApplication<Application>().applicationContext,
                                    9001
                                )
                                recordCallLogIfNeeded(active, user.uid, VoipCallStatus.ENDED)
                                voipEngine.stop()
                                voipStartedCallId = null
                                outgoingRingbackStartedCallId = null
                                callConnectedAtMillis = 0L
                                _uiState.update {
                                    it.copy(
                                        activeCall = null,
                                        isCallMuted = false,
                                        isCallSpeakerOn = false,
                                        isVideoCallCameraOn = true,
                                        isCallMinimized = false,
                                        toastFeedback = if (it.isOnline) "Tidak dijawab" else "Tidak terhubung"
                                    )
                                }
                                repository.updateCallStatus(active, VoipCallStatus.ENDED, endReason = "TIMEOUT")
                            }
                        }
                    }
                }
                .onFailure { err ->
                    outgoingCallWriteCompleted = true
                    Log.e("TellmeCall", "initiateVoipCall FAILED callId=$callId: ${err.message}", err)
                    val active = _uiState.value.activeCall
                    if (active != null && active.callId == callId && active.status == VoipCallStatus.RINGING) {
                        outgoingCallTimeoutJob?.cancel()
                        outgoingCallTimeoutJob = null
                        activeCallObserverJob?.cancel()
                        activeCallObserverJob = null
                        TellmeSoundPlayer.stopCallRingTone()
                        TellmeNotificationHelper.cancelNotification(
                            getApplication<Application>().applicationContext,
                            9001
                        )
                        recordCallLogIfNeeded(active, user.uid, VoipCallStatus.ENDED)
                        voipEngine.stop()
                        voipStartedCallId = null
                        callConnectedAtMillis = 0L
                        val friendlyErr = TellmeRepository.friendlyNetworkMessage(err, "periksa koneksi internet")
                        _uiState.update {
                            it.copy(
                                activeCall = null,
                                isCallMuted = false,
                                isCallSpeakerOn = false,
                                isVideoCallCameraOn = true,
                                isCallMinimized = false,
                                toastFeedback = "Tidak Terhubung: $friendlyErr"
                            )
                        }
                    }
                }
        }
    }

    fun handleIncomingCallIntent(callId: String) {
        val cleanId = callId.trim()
        if (cleanId.isBlank()) return
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            val remote = repository.fetchCallSession(cleanId).getOrNull()
            if (remote != null && remote.status == VoipCallStatus.RINGING && remote.calleeUid == user.uid) {
                handleIncomingCallSession(user, remote)
            }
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
        val connected = session.copy(status = VoipCallStatus.CONNECTED)
        val isVideo = connected.callType == VoipCallType.VIDEO
        _uiState.update {
            it.copy(
                activeCall = connected,
                isCallMuted = false,
                isCallSpeakerOn = isVideo || it.isCallSpeakerOn,
                isVideoCallCameraOn = true,
                useFrontCamera = true,
                isCallMinimized = false
            )
        }
        startActiveCallObserver(user, connected.callId)
        // Start WebRTC engine IMMEDIATELY in parallel with CONNECTED status write (saves 1-3s!)
        startVoipEngineIfNeeded(connected, user.uid)
        viewModelScope.launch {
            repository.updateCallStatus(session, VoipCallStatus.CONNECTED)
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
        outgoingRingbackStartedCallId = null
        callConnectedAtMillis = 0L
        TellmeRepository.markCallCancelledLocally(session.callId)
        _uiState.update {
            it.copy(
                activeCall = null,
                isCallMuted = false,
                isCallSpeakerOn = false,
                isVideoCallCameraOn = true,
                isCallMinimized = false
            )
        }
        TellmeTransferService.ioScope.launch {
            repository.updateCallStatus(session, VoipCallStatus.DECLINED)
        }
    }

    fun endActiveCall() {
        val session = _uiState.value.activeCall ?: return
        val user = _uiState.value.currentUser
        // Mark cancelled synchronously BEFORE any async work so an in-flight initiateVoipCall
        // can NEVER finish writing incoming_call and cause ghost ringing on the callee!
        TellmeRepository.markCallCancelledLocally(session.callId)
        outgoingCallTimeoutJob?.cancel()
        outgoingCallTimeoutJob = null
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
        outgoingRingbackStartedCallId = null
        callConnectedAtMillis = 0L
        _uiState.update {
            it.copy(
                activeCall = null,
                isCallMuted = false,
                isCallSpeakerOn = false,
                isVideoCallCameraOn = true,
                isCallMinimized = false
            )
        }
        TellmeTransferService.ioScope.launch {
            repository.updateCallStatus(session, VoipCallStatus.ENDED, endReason = "HANGUP")
        }
    }

    fun minimizeActiveCall() {
        if (_uiState.value.activeCall != null) {
            _uiState.update { it.copy(isCallMinimized = true) }
        }
    }

    fun expandActiveCall() {
        _uiState.update { it.copy(isCallMinimized = false) }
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
        voipEngine.setCameraEnabled(next)
    }

    fun flipCallCamera() {
        _uiState.update { it.copy(useFrontCamera = !it.useFrontCamera) }
        voipEngine.switchCamera()
    }

    fun sendLocalVideoFrame(jpegBytes: ByteArray) {
        // Legacy no-op: media now streams P2P directly via WebRTC DTLS-SRTP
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
        if (TellmeRepository.isCallCancelledLocally(incoming.callId)) return
        if (CallNotificationDismissReceiver.isDismissed(incoming.callId)) return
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
                useFrontCamera = true,
                isCallMinimized = false
            )
        }
        voipEngine.warmUp()
        startActiveCallObserver(user, incoming.callId)
        // Acknowledge receipt immediately so caller transitions from "Menghubungi..." to "Berdering..."
        viewModelScope.launch {
            runCatching { repository.markCallRinging(incoming.callId) }
        }
        val appCtx = getApplication<Application>().applicationContext
        val callRingtone = _uiState.value.selectedCallRingtone
        val vibrateEnabled = _uiState.value.vibrateEnabled
        TellmeNotificationHelper.showIncomingCallNotification(
            context = appCtx,
            callerName = incoming.callerName,
            callRingtone = callRingtone,
            isVideoCall = isVideo,
            silentInNotification = true,
            callId = incoming.callId,
            vibrateEnabled = vibrateEnabled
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
            isIncoming = true,
            customFilePath = activeCustomCallRingtonePath(),
            vibrateEnabled = vibrateEnabled
        )
    }

    private fun applyRemoteCallSessionUpdate(
        user: TellmeUser,
        currentCall: VoipCallSession,
        remote: VoipCallSession?
    ) {
        // Ignore initial null snapshot while the caller is still writing voip_calls/{callId}
        if (remote == null && currentCall.callerUid == user.uid && !outgoingCallWriteCompleted) {
            Log.d("TellmeCall", "Ignoring transient null call snapshot before write completes callId=${currentCall.callId}")
            return
        }
        if (remote == null ||
            remote.status == VoipCallStatus.ENDED ||
            remote.status == VoipCallStatus.DECLINED
        ) {
            outgoingCallTimeoutJob?.cancel()
            outgoingCallTimeoutJob = null
            activeCallObserverJob?.cancel()
            activeCallObserverJob = null
            TellmeSoundPlayer.stopCallRingTone()
            TellmeNotificationHelper.cancelNotification(
                getApplication<Application>().applicationContext,
                9001
            )
            CallNotificationDismissReceiver.clearDismissed(currentCall.callId)
            dismissTopBannerAlert()
            recordCallLogIfNeeded(currentCall, user.uid, remote?.status)
            voipEngine.stop()
            voipStartedCallId = null
            outgoingRingbackStartedCallId = null
            callConnectedAtMillis = 0L
            val reason = when {
                remote?.status == VoipCallStatus.DECLINED || remote?.endReason.equals("DECLINED", ignoreCase = true) ->
                    "Panggilan ditolak"
                remote?.endReason.equals("TIMEOUT", ignoreCase = true) ->
                    "Tidak dijawab"
                remote?.endReason.equals("FAILED", ignoreCase = true) ->
                    "Tidak terhubung"
                else ->
                    "Panggilan berakhir"
            }
            _uiState.update {
                it.copy(
                    activeCall = null,
                    isCallMuted = false,
                    isCallSpeakerOn = false,
                    isVideoCallCameraOn = true,
                    isCallMinimized = false,
                    toastFeedback = reason
                )
            }
        } else if (remote.status == VoipCallStatus.CONNECTED) {
            outgoingCallTimeoutJob?.cancel()
            outgoingCallTimeoutJob = null
            outgoingRingbackStartedCallId = null
            TellmeSoundPlayer.stopCallRingTone()
            TellmeNotificationHelper.cancelNotification(
                getApplication<Application>().applicationContext,
                9001
            )
            dismissTopBannerAlert()
            _uiState.update { it.copy(activeCall = remote) }
            startVoipEngineIfNeeded(remote, user.uid)
        } else if (remote.status == VoipCallStatus.RINGING) {
            _uiState.update { it.copy(activeCall = remote) }
            if (currentCall.callerUid == user.uid &&
                remote.isRinging &&
                outgoingRingbackStartedCallId != remote.callId
            ) {
                outgoingRingbackStartedCallId = remote.callId
                TellmeSoundPlayer.startCallRingTone(
                    getApplication<Application>().applicationContext,
                    _uiState.value.selectedCallRingtone,
                    isIncoming = false
                )
            }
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
        val isCaller = session.callerUid == myUid
        voipEngine.start(
            scope = viewModelScope,
            callId = session.callId,
            isCaller = isCaller,
            isVideoCall = isVideo,
            speakerOn = _uiState.value.isCallSpeakerOn || isVideo,
            useFrontCamera = _uiState.value.useFrontCamera,
            isMuted = _uiState.value.isCallMuted,
            isCameraEnabled = _uiState.value.isVideoCallCameraOn
        )
    }

    private fun attachmentSummary(attachment: ChatAttachment?): String {
        return when (attachment?.type) {
            AttachmentType.VOICE -> "🎤 Voice Note (${attachment.durationSec}d)"
            AttachmentType.IMAGE -> "📷 Gambar"
            AttachmentType.VIDEO -> "🎬 Video"
            AttachmentType.AUDIO -> "🎵 ${attachment.fileName.ifBlank { "Audio" }}"
            AttachmentType.OFFICE -> "📄 ${attachment.fileName}"
            AttachmentType.FILE -> "📎 ${attachment.fileName.ifBlank { "File" }}"
            AttachmentType.STICKER -> "😊 Stiker"
            else -> ""
        }
    }

    private fun buildSearchBlobForMessages(messages: List<PrivateMessage>): String {
        if (messages.isEmpty()) return ""
        return messages.takeLast(80).joinToString(" ") { m ->
            buildString {
                if (m.text.isNotBlank()) append(m.text)
                m.attachment?.fileName?.takeIf { it.isNotBlank() }?.let {
                    if (isNotEmpty()) append(' ')
                    append(it)
                }
            }
        }.lowercase()
    }

    private fun buildSearchIndexFromCache(
        myUid: String,
        privateChats: Map<String, List<PrivateMessage>>
    ): Map<String, String> {
        if (privateChats.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, String>()
        privateChats.forEach { (roomId, msgs) ->
            val peerUid = PinGenerator.extractPeerUid(myUid, roomId) ?: return@forEach
            result[peerUid] = buildSearchBlobForMessages(msgs)
        }
        return result
    }

    private fun buildLastTimestampFromCache(
        myUid: String,
        privateChats: Map<String, List<PrivateMessage>>
    ): Map<String, Long> {
        if (privateChats.isEmpty()) return emptyMap()
        val result = mutableMapOf<String, Long>()
        privateChats.forEach { (roomId, msgs) ->
            val peerUid = PinGenerator.extractPeerUid(myUid, roomId) ?: return@forEach
            val latest = msgs.maxOfOrNull { it.timestampMillis } ?: 0L
            if (latest > 0L) result[peerUid] = latest
        }
        return result
    }

    // =====================================================================
    // WHATSAPP-STYLE STATUS UPDATES (PHOTO / VIDEO + OPTIONAL MP3 MUSIC)
    // =====================================================================

    private fun syncStatusObservers(force: Boolean = false) {
        val state = _uiState.value
        val myUid = state.currentUser?.uid ?: return
        val friendUids = state.friends.map { it.uid }.filter { it.isNotBlank() && it != myUid }.toSet()
        val key = (friendUids + myUid).sorted().joinToString(",")
        if (!force && key == observedStatusUidsKey && statusesObserverJob?.isActive == true) {
            return
        }
        statusesObserverJob?.cancel()
        observedStatusUidsKey = key
        statusesObserverJob = viewModelScope.launch {
            TellmeStatusRepository.observeStatusesForUsers(
                myUid = myUid,
                targetUids = friendUids
            ).collect { rawMap ->
                latestRawStatusesByUser = rawMap
                publishStatusListFromRaw()
            }
        }
    }

    private fun publishStatusListFromRaw() {
        val state = _uiState.value
        val myUid = state.currentUser?.uid ?: return
        val viewedIds = state.viewedStatusIds
        val friendsByUid = state.friends.associateBy { it.uid }
        val now = System.currentTimeMillis()

        val mine = latestRawStatusesByUser[myUid]
            .orEmpty()
            .filter { it.isActive(now) }
            .sortedBy { it.createdAt }

        val friendGroups = latestRawStatusesByUser
            .filterKeys { it != myUid }
            .mapNotNull { (uid, items) ->
                val active = items.filter { it.isActive(now) }.sortedBy { it.createdAt }
                if (active.isEmpty()) return@mapNotNull null
                val friend = friendsByUid[uid]
                val latest = active.last()
                val ownerName = friend?.nama?.ifBlank { friend.username }
                    ?.ifBlank { latest.ownerName }
                    ?: latest.ownerName.ifBlank { "Tellme User" }
                val ownerFoto = friend?.foto?.ifBlank { latest.ownerFoto } ?: latest.ownerFoto
                UserStatusGroup(
                    ownerUid = uid,
                    ownerName = ownerName,
                    ownerFoto = ownerFoto,
                    statuses = active.map { it.copy(ownerName = ownerName, ownerFoto = ownerFoto) },
                    latestAt = latest.createdAt,
                    hasUnviewed = active.any { it.statusId !in viewedIds }
                )
            }
            .sortedWith(
                compareByDescending<UserStatusGroup> { it.hasUnviewed }
                    .thenByDescending { it.latestAt }
            )

        _uiState.update {
            it.copy(
                myStatuses = mine,
                friendStatusGroups = friendGroups
            )
        }
    }

    fun openStatusComposer() {
        _uiState.update {
            it.copy(
                showStatusComposer = true,
                statusUploadError = null,
                statusUploadProgress = 0,
                statusUploadLabel = ""
            )
        }
    }

    fun closeStatusComposer() {
        if (_uiState.value.isUploadingStatus) return
        _uiState.update {
            it.copy(
                showStatusComposer = false,
                statusUploadError = null,
                statusUploadProgress = 0,
                statusUploadLabel = ""
            )
        }
    }

    fun publishStatus(
        mediaUri: Uri?,
        mediaType: StatusMediaType,
        caption: String,
        trimStartMs: Long,
        trimEndMs: Long,
        musicUri: Uri?,
        musicTitle: String,
        fitMode: String = "FULL",
        muteVideoAudio: Boolean = false
    ) {
        val owner = _uiState.value.currentUser ?: return
        if (_uiState.value.isUploadingStatus) return
        if (mediaUri == null && musicUri == null) {
            _uiState.update {
                it.copy(statusUploadError = "Pilih foto, video, atau musik MP3 terlebih dahulu.")
            }
            return
        }
        val appCtx = getApplication<Application>().applicationContext
        val effectiveType = when {
            mediaUri == null && musicUri != null -> StatusMediaType.AUDIO
            else -> mediaType
        }
        val safeFitMode = if (fitMode.equals("CROP", ignoreCase = true)) "CROP" else "FULL"

        _uiState.update {
            it.copy(
                isUploadingStatus = true,
                statusUploadProgress = 5,
                statusUploadLabel = when (effectiveType) {
                    StatusMediaType.VIDEO -> "Menyiapkan video…"
                    StatusMediaType.AUDIO -> "Menyiapkan musik MP3…"
                    StatusMediaType.PHOTO -> "Mengompres foto…"
                },
                statusUploadError = null
            )
        }

        viewModelScope.launch {
            var tempMediaFile: File? = null
            var tempMusicFile: File? = null
            try {
                val hasMusic = musicUri != null
                var durationSec = if (hasMusic) 30 else 6
                var mediaUrl = ""

                if (mediaUri != null && effectiveType == StatusMediaType.VIDEO) {
                    val prepRes = VideoCompressor.trimAndPrepareVideo(
                        context = appCtx,
                        uri = mediaUri,
                        startMs = trimStartMs,
                        endMs = trimEndMs,
                        onProgress = { pct ->
                            val mapped = (5 + pct * 0.30f).toInt().coerceIn(5, 35)
                            _uiState.update {
                                it.copy(statusUploadProgress = mapped, statusUploadLabel = "Memotong & mengompres video…")
                            }
                        }
                    )
                    val prep = prepRes.getOrElse { err ->
                        throw IllegalStateException(err.message ?: "Gagal menyiapkan video status")
                    }
                    tempMediaFile = prep.file
                    durationSec = prep.durationSec.coerceIn(3, 60)

                    val upRes = CloudinaryUploader.uploadFile(
                        file = prep.file,
                        fileName = prep.fileName,
                        mimeType = "video/mp4",
                        onProgress = { pct ->
                            val upper = if (hasMusic) 35f else 58f
                            val mapped = (35 + pct * (upper / 100f)).toInt().coerceIn(35, 93)
                            _uiState.update {
                                it.copy(statusUploadProgress = mapped, statusUploadLabel = "Mengunggah video status…")
                            }
                        }
                    )
                    mediaUrl = upRes.getOrElse { err ->
                        throw IllegalStateException(err.message ?: "Gagal mengunggah video status")
                    }
                } else if (mediaUri != null && effectiveType == StatusMediaType.PHOTO) {
                    val prepRes = MediaAttachmentHelper.prepareImageFileForUpload(appCtx, mediaUri)
                    val prep = prepRes.getOrElse { err ->
                        throw IllegalStateException(err.message ?: "Gagal memproses foto status")
                    }
                    tempMediaFile = prep.file
                    durationSec = if (hasMusic) 15 else 6

                    val upRes = CloudinaryUploader.uploadFile(
                        file = prep.file,
                        fileName = prep.fileName,
                        mimeType = prep.mimeType,
                        onProgress = { pct ->
                            val upper = if (hasMusic) 45f else 78f
                            val mapped = (15 + pct * (upper / 100f)).toInt().coerceIn(15, 93)
                            _uiState.update {
                                it.copy(statusUploadProgress = mapped, statusUploadLabel = "Mengunggah foto status…")
                            }
                        }
                    )
                    mediaUrl = upRes.getOrElse { err ->
                        throw IllegalStateException(err.message ?: "Gagal mengunggah foto status")
                    }
                }

                var uploadedMusicUrl = ""
                val cleanMusicTitle = musicTitle.trim().take(80)
                if (musicUri != null) {
                    val musicBase = if (effectiveType == StatusMediaType.AUDIO) 10 else 72
                    val musicSpan = if (effectiveType == StatusMediaType.AUDIO) 82f else 22f
                    _uiState.update {
                        it.copy(statusUploadProgress = musicBase, statusUploadLabel = "Menyiapkan musik MP3…")
                    }
                    val musicPrepRes = MediaAttachmentHelper.copyUriToTempFile(appCtx, musicUri, AttachmentType.AUDIO)
                    val musicPrep = musicPrepRes.getOrElse { err ->
                        throw IllegalStateException(err.message ?: "Gagal membaca file musik MP3")
                    }
                    tempMusicFile = musicPrep.file
                    val safeAudioName = musicPrep.fileName.ifBlank { "status_music.mp3" }.let { raw ->
                        if (raw.contains('.')) raw else "$raw.mp3"
                    }
                    val safeAudioMime = musicPrep.mimeType.takeIf { it.startsWith("audio/", ignoreCase = true) }
                        ?: "audio/mpeg"
                    val musicUpRes = CloudinaryUploader.uploadFile(
                        file = musicPrep.file,
                        fileName = safeAudioName,
                        mimeType = safeAudioMime,
                        onProgress = { pct ->
                            val mapped = (musicBase + pct * (musicSpan / 100f)).toInt().coerceIn(musicBase, 94)
                            _uiState.update {
                                it.copy(statusUploadProgress = mapped, statusUploadLabel = "Mengunggah musik MP3…")
                            }
                        }
                    )
                    uploadedMusicUrl = musicUpRes.getOrElse { err ->
                        throw IllegalStateException(err.message ?: "Gagal mengunggah musik MP3")
                    }
                    if (effectiveType == StatusMediaType.AUDIO) {
                        val realAudioSec = runCatching {
                            val retriever = MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(musicPrep.file.absolutePath)
                                val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                    ?.toLongOrNull() ?: 0L
                                if (durMs > 0L) ((durMs + 500L) / 1000L).toInt() else 30
                            } finally {
                                runCatching { retriever.release() }
                            }
                        }.getOrDefault(30)
                        durationSec = realAudioSec.coerceIn(3, 1800)
                    }
                }

                _uiState.update {
                    it.copy(statusUploadProgress = 96, statusUploadLabel = "Menyimpan status…")
                }

                val saveRes = TellmeStatusRepository.publishStatus(
                    owner = owner,
                    mediaType = effectiveType,
                    mediaUrl = mediaUrl,
                    caption = caption,
                    musicUrl = uploadedMusicUrl,
                    musicTitle = cleanMusicTitle,
                    fitMode = safeFitMode,
                    durationSec = durationSec,
                    muteVideoAudio = if (effectiveType == StatusMediaType.VIDEO) muteVideoAudio else false
                )
                saveRes.getOrElse { err ->
                    throw IllegalStateException(err.message ?: "Gagal menyimpan status")
                }

                _uiState.update {
                    it.copy(
                        isUploadingStatus = false,
                        showStatusComposer = false,
                        statusUploadProgress = 0,
                        statusUploadLabel = "",
                        statusUploadError = null,
                        toastFeedback = "Status berhasil dibagikan!"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isUploadingStatus = false,
                        statusUploadError = e.message ?: "Gagal mengunggah status",
                        statusUploadProgress = 0,
                        statusUploadLabel = ""
                    )
                }
            } finally {
                runCatching { tempMediaFile?.delete() }
                runCatching { tempMusicFile?.delete() }
            }
        }
    }

    fun replyToStatus(statusItem: TellmeStatusItem, replyText: String) {
        val me = _uiState.value.currentUser ?: return
        val cleanReply = replyText.trim()
        if (cleanReply.isEmpty()) return
        if (statusItem.ownerUid.isBlank() || statusItem.ownerUid == me.uid) return

        val friend = _uiState.value.friends.firstOrNull { it.uid == statusItem.ownerUid }
        val statusSummary = when (statusItem.mediaType) {
            StatusMediaType.AUDIO -> buildString {
                append("Status MP3")
                if (statusItem.musicTitle.isNotBlank()) append(": ").append(statusItem.musicTitle)
                if (statusItem.caption.isNotBlank()) append(" — ").append(statusItem.caption)
            }
            StatusMediaType.VIDEO -> buildString {
                append("Status Video")
                if (statusItem.caption.isNotBlank()) append(": ").append(statusItem.caption)
                else if (statusItem.musicTitle.isNotBlank()) append(" • ").append(statusItem.musicTitle)
            }
            StatusMediaType.PHOTO -> buildString {
                append("Status Foto")
                if (statusItem.caption.isNotBlank()) append(": ").append(statusItem.caption)
                else if (statusItem.musicTitle.isNotBlank()) append(" • ").append(statusItem.musicTitle)
            }
        }.take(120)

        val ownerLabel = statusItem.ownerName.ifBlank {
            friend?.nama?.ifBlank { friend.username } ?: "Teman"
        }
        val thumbUrl = when (statusItem.mediaType) {
            StatusMediaType.PHOTO -> statusItem.mediaUrl.trim()
            StatusMediaType.VIDEO -> CloudinaryUploader.videoThumbnailUrl(statusItem.mediaUrl).orEmpty()
            StatusMediaType.AUDIO -> ""
        }
        val msgId = "msg_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"

        repository.enqueuePrivateMessageOfflineSafe(
            myUid = me.uid,
            myUsername = me.nama.ifBlank { me.username },
            friendUid = statusItem.ownerUid,
            text = cleanReply,
            attachment = null,
            friendVisibleOnline = friend?.isVisibleOnline == true,
            presetMessageId = msgId,
            replyToMessageId = statusItem.statusId,
            replyToText = statusSummary,
            replyToSender = "$ownerLabel • Status",
            replyToStatusOwnerUid = statusItem.ownerUid,
            replyToStatusMediaType = statusItem.mediaType.name,
            replyToStatusThumbUrl = thumbUrl,
            onServerAck = { },
            onServerResult = { ok, err ->
                if (ok) {
                    _uiState.update {
                        it.copy(toastFeedback = "Balasan status terkirim ke $ownerLabel")
                    }
                } else {
                    _uiState.update {
                        it.copy(toastFeedback = err ?: "Gagal mengirim balasan status")
                    }
                }
            }
        )
    }

    fun deleteStatus(item: TellmeStatusItem) {
        val myUid = _uiState.value.currentUser?.uid ?: return
        if (item.ownerUid != myUid) return
        viewModelScope.launch {
            val res = TellmeStatusRepository.deleteStatus(myUid, item.statusId)
            res.onSuccess {
                _uiState.update { it.copy(toastFeedback = "Status dihapus") }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(toastFeedback = err.message ?: "Gagal menghapus status")
                }
            }
        }
    }

    fun markStatusViewed(statusId: String) {
        val myUid = _uiState.value.currentUser?.uid ?: return
        if (statusId.isBlank() || statusId in _uiState.value.viewedStatusIds) return
        _uiState.update { it.copy(viewedStatusIds = it.viewedStatusIds + statusId) }
        publishStatusListFromRaw()
        viewModelScope.launch {
            TellmeStatusRepository.markStatusViewed(myUid, statusId)
        }
    }
}

private data class Tuple5<A, B, C, D, E>(
    val a: A,
    val b: B,
    val c: C,
    val d: D,
    val e: E
)

private data class PausedVideoUploadState(
    val file: File,
    val roomId: String,
    val chunkMsgId: String,
    @Volatile var lastChunkIndex: Int,
    val isGroup: Boolean,
    val group: TellmeGroup?,
    val friend: TellmeUser?,
    val caption: String,
    val baseAttachment: ChatAttachment,
    val replyToMessageId: String,
    val replyToText: String,
    val replyToSender: String,
    val optimisticId: String
)
