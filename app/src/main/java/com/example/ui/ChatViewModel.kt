package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AttachmentType
import com.example.data.ChatAttachment
import com.example.data.ChatMessage
import com.example.data.FirebasePushIdDecoder
import com.example.data.MediaAttachmentHelper
import com.example.data.PrivateMessage
import com.example.data.TellmeRepository
import com.example.data.TellmeUser
import com.example.notifications.TellmeNotificationHelper
import com.google.firebase.auth.FirebaseUser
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
    val activePrivateFriend: TellmeUser? = null,

    // Create profile form
    val isCreatingProfile: Boolean = false,
    val createProfileError: String? = null,

    // Profile actions (PIN regen, photo upload, stealth toggle)
    val isRegeneratingPin: Boolean = false,
    val isUpdatingPhoto: Boolean = false,
    val isUpdatingStealth: Boolean = false,
    val profileActionMessage: String? = null,

    // Friends
    val friends: List<TellmeUser> = emptyList(),
    val isLoadingFriends: Boolean = false,
    val addFriendInput: String = "",
    val isAddingFriend: Boolean = false,
    val addFriendFeedback: String? = null,
    val addFriendIsError: Boolean = false,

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
    private val repository: TellmeRepository = TellmeRepository()
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(TellmeUiState())
    val uiState: StateFlow<TellmeUiState> = _uiState.asStateFlow()

    private var pendingPublicMessages = listOf<ChatMessage>()
    private var pendingPrivateMessages = listOf<PrivateMessage>()
    private var activeAuthUid: String? = null

    // Notification tracking sets (seeded on first fetch so old history does not notify)
    private var publicInitialized = false
    private val seenPublicIds = mutableSetOf<String>()
    private val initializedPrivateRooms = mutableSetOf<String>()
    private val seenPrivateIds = mutableMapOf<String, MutableSet<String>>()
    private var pollTick = 0

    init {
        TellmeNotificationHelper.ensureChannel(application.applicationContext)

        viewModelScope.launch {
            delay(2000L)
            _uiState.update { it.copy(showSplash = false) }
        }

        // 2-second auto-refresh loop for chat-umum, private chat, friends, and push notifications
        viewModelScope.launch {
            while (isActive) {
                val state = _uiState.value
                val user = state.currentUser
                if (user != null && !state.showProfileCreatedBanner) {
                    pollTick++
                    // Always poll public chat so notifications fire even from other tabs
                    refreshPublicMessages(user)

                    val privateFriend = state.activePrivateFriend
                    if (privateFriend != null) {
                        refreshPrivateMessages(user, privateFriend)
                    } else if (pollTick % 2 == 0) {
                        // Refresh friends & check private rooms for background message notifications
                        refreshFriends(user.uid)
                        checkFriendsPrivateNotifications(user, state.friends)
                    }
                }
                delay(2000L)
            }
        }
    }

    fun onAuthUserChanged(firebaseUser: FirebaseUser?) {
        val newUid = firebaseUser?.uid
        if (newUid == null) {
            activeAuthUid = null
            pendingPublicMessages = emptyList()
            pendingPrivateMessages = emptyList()
            publicInitialized = false
            seenPublicIds.clear()
            initializedPrivateRooms.clear()
            seenPrivateIds.clear()
            _uiState.update { state ->
                TellmeUiState(showSplash = state.showSplash)
            }
            return
        }

        if (newUid == activeAuthUid && _uiState.value.currentUser != null) {
            return
        }
        activeAuthUid = newUid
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
                        refreshFriends(profile.uid)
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
                refreshFriends(user.uid)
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
                MainTab.CHATS, MainTab.FRIENDS -> refreshFriends(user.uid)
            }
        }
    }

    fun openMyProfile() {
        _uiState.update { it.copy(showMyProfile = true, profileActionMessage = null) }
    }

    fun closeMyProfile() {
        _uiState.update { it.copy(showMyProfile = false, profileActionMessage = null) }
    }

    fun regeneratePin() {
        val user = _uiState.value.currentUser ?: return
        if (_uiState.value.isRegeneratingPin) return
        _uiState.update { it.copy(isRegeneratingPin = true, profileActionMessage = null) }

        viewModelScope.launch {
            val result = repository.regeneratePin(user.uid, user.pin)
            result.fold(
                onSuccess = { newPin ->
                    _uiState.update { state ->
                        state.copy(
                            isRegeneratingPin = false,
                            currentUser = state.currentUser?.copy(pin = newPin),
                            profileActionMessage = "PIN baru berhasil dibuat: $newPin"
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isRegeneratingPin = false,
                            profileActionMessage = error.localizedMessage ?: "Gagal mengganti PIN"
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
        runCatching {
            repository.updateStealthAndPresence(
                uid = user.uid,
                isOnline = false,
                stealthMode = user.stealthMode
            )
        }
    }

    // =====================================================================
    // ADD FRIEND
    // =====================================================================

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
            val result = repository.addFriendByPinOrUsername(user.uid, query)
            result.fold(
                onSuccess = { friend ->
                    _uiState.update {
                        it.copy(
                            isAddingFriend = false,
                            addFriendInput = "",
                            addFriendFeedback = "Berhasil berteman dengan ${friend.username}",
                            addFriendIsError = false
                        )
                    }
                    refreshFriends(user.uid)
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

    private suspend fun refreshFriends(myUid: String) {
        if (_uiState.value.friends.isEmpty()) {
            _uiState.update { it.copy(isLoadingFriends = true) }
        }
        val result = repository.fetchFriends(myUid)
        result.fold(
            onSuccess = { list ->
                val activeFriendUid = _uiState.value.activePrivateFriend?.uid
                val updatedActiveFriend = activeFriendUid?.let { uid ->
                    list.firstOrNull { it.uid == uid }
                }
                _uiState.update { state ->
                    state.copy(
                        friends = list,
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
                if (!publicInitialized) {
                    publicInitialized = true
                    seenPublicIds.addAll(serverMessages.map { it.id })
                } else {
                    val newOnes = serverMessages.filter {
                        it.id !in seenPublicIds &&
                            !it.sender.equals(user.username, ignoreCase = true)
                    }
                    seenPublicIds.addAll(serverMessages.map { it.id })
                    val latest = newOnes.lastOrNull()
                    if (latest != null) {
                        val state = _uiState.value
                        val isWatchingPublic = state.activePrivateFriend == null &&
                            !state.showMyProfile &&
                            state.selectedTab == MainTab.PUBLIC_CHAT
                        if (!isWatchingPublic) {
                            TellmeNotificationHelper.showIncomingMessageNotification(
                                context = getApplication<Application>().applicationContext,
                                title = "Chat Umum • ${latest.sender}",
                                body = latest.text.ifBlank { attachmentSummary(latest.attachment) },
                                notificationId = 1001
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
                    _uiState.update { it.copy(isSendingPrivate = false, isOnline = true) }
                    refreshPrivateMessages(user, friend)
                },
                onFailure = {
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
                            privateChatError = "Gagal mengirim pesan pribadi."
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
                        notificationId = 2000 + friend.uid.hashCode()
                    )
                }
            }
        }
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
