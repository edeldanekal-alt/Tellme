package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aistudio.tellme.kqmtxz.R
import com.example.auth.GoogleAuthHelper
import com.example.data.AppThemeMode
import com.example.ui.ChatViewModel
import com.example.ui.components.ForwardMessageDialog
import com.example.ui.components.FriendProfilePhotoDialog
import com.example.ui.screens.AppLockGateScreen
import com.example.ui.screens.CreateProfileScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MyProfileScreen
import com.example.ui.screens.PrivateChatScreen
import com.example.ui.screens.ProfileCreatedScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.VoiceCallScreen
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeTheme
import com.example.ui.theme.TellmeThemeColors
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels()

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialFirebaseReady = TellmeFirebaseBootstrap.ensureInitialized(this)
        runCatching {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            )
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val isDarkMode = uiState.themeMode == AppThemeMode.DARK

            TellmeTheme(darkTheme = isDarkMode) {
                val context = LocalContext.current
                val view = LocalView.current
                val scope = rememberCoroutineScope()

                var isFirebaseReady by remember { mutableStateOf(initialFirebaseReady) }
                var firebaseUser by remember {
                    mutableStateOf(
                        if (initialFirebaseReady) {
                            TellmeFirebaseBootstrap.safeAuth(context)?.currentUser
                        } else {
                            null
                        }
                    )
                }

                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }

                val voipAcceptMicLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        viewModel.acceptIncomingCall()
                    } else {
                        viewModel.declineIncomingCall()
                    }
                }

                LaunchedEffect(uiState.toastFeedback) {
                    val msg = uiState.toastFeedback
                    if (!msg.isNullOrBlank()) {
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        viewModel.clearToastFeedback()
                    }
                }

                DisposableEffect(isFirebaseReady) {
                    val authInstance = if (isFirebaseReady) {
                        TellmeFirebaseBootstrap.safeAuth(context)
                    } else {
                        null
                    }
                    if (authInstance == null) {
                        onDispose {}
                    } else {
                        val listener = FirebaseAuth.AuthStateListener { auth ->
                            firebaseUser = auth.currentUser
                            viewModel.onAuthUserChanged(auth.currentUser)
                        }
                        authInstance.addAuthStateListener(listener)
                        onDispose { authInstance.removeAuthStateListener(listener) }
                    }
                }

                LaunchedEffect(isFirebaseReady) {
                    if (!isFirebaseReady) return@LaunchedEffect
                    val authInstance = TellmeFirebaseBootstrap.safeAuth(context) ?: return@LaunchedEffect
                    if (authInstance.currentUser == null) {
                        val autoUser = GoogleAuthHelper.attemptAutoSignIn(context)
                        if (autoUser != null) {
                            firebaseUser = autoUser
                            viewModel.onAuthUserChanged(autoUser)
                        }
                    } else {
                        firebaseUser = authInstance.currentUser
                        viewModel.onAuthUserChanged(authInstance.currentUser)
                    }
                }

                // Request POST_NOTIFICATIONS on Android 13+ once user reaches authenticated home
                LaunchedEffect(uiState.currentUser?.uid) {
                    if (uiState.currentUser != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                val screenKey = when {
                    uiState.showSplash -> "splash"
                    !isFirebaseReady -> "firebase_init_error"
                    firebaseUser == null -> "login"
                    uiState.isProfileLoading -> "loading_profile"
                    uiState.profileLoadError != null -> "profile_error"
                    uiState.currentUser == null -> "create_profile"
                    uiState.showProfileCreatedBanner -> "profile_created"
                    uiState.appLockConfig.enabled && uiState.isAppLocked -> "app_lock"
                    uiState.activeCall != null -> "voice_call"
                    uiState.showSettings -> "settings"
                    uiState.showMyProfile -> "my_profile"
                    uiState.activePrivateFriend != null -> "private_chat"
                    else -> "home"
                }

                SideEffect {
                    runCatching {
                        val window = (view.context as? android.app.Activity)?.window
                        if (window != null) {
                            val controller = WindowCompat.getInsetsController(window, view)
                            controller.isAppearanceLightStatusBars =
                                !isDarkMode && (screenKey == "splash" || screenKey == "loading_profile" || screenKey == "profile_error")
                        }
                    }
                }

                Crossfade(
                    targetState = screenKey,
                    animationSpec = tween(durationMillis = 280),
                    label = "tellme_root_transition"
                ) { target ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (target) {
                            "splash" -> SplashScreen()

                            "firebase_init_error" -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(TellmeThemeColors.surfaceScreenBg)
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = TellmeFirebaseBootstrap.getLastError()
                                            ?: "Firebase belum terinisialisasi pada build ini.",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TellmeThemeColors.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = {
                                            val ready = TellmeFirebaseBootstrap.ensureInitialized(context)
                                            isFirebaseReady = ready
                                            if (ready) {
                                                firebaseUser = TellmeFirebaseBootstrap.safeAuth(context)?.currentUser
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = TellmeSendGreen
                                        )
                                    ) {
                                        Text("Coba Lagi")
                                    }
                                }
                            }

                            "login" -> LoginScreen(
                                onLoginSuccess = { signedInUser ->
                                    firebaseUser = signedInUser
                                    viewModel.onAuthUserChanged(signedInUser)
                                }
                            )

                            "loading_profile" -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(TellmeThemeColors.surfaceScreenBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = TellmeDarkGreen)
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = stringResource(id = R.string.login_checking_profile),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TellmeThemeColors.textSecondary
                                    )
                                }
                            }

                            "profile_error" -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(TellmeThemeColors.surfaceScreenBg)
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = uiState.profileLoadError ?: "Gagal memuat profil",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TellmeThemeColors.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = {
                                            firebaseUser?.uid?.let(viewModel::retryLoadProfile)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = TellmeSendGreen
                                        )
                                    ) {
                                        Text("Coba Lagi")
                                    }
                                }
                            }

                            "create_profile" -> {
                                val user = firebaseUser
                                if (user != null) {
                                    CreateProfileScreen(
                                        firebaseUser = user,
                                        isSaving = uiState.isCreatingProfile,
                                        errorMessage = uiState.createProfileError,
                                        onClearError = viewModel::clearCreateProfileError,
                                        onSaveProfile = { username ->
                                            viewModel.createProfile(user, username)
                                        },
                                        onCancelToLogin = {
                                            GoogleAuthHelper.signOut(
                                                context = context,
                                                scope = scope,
                                                onComplete = {
                                                    firebaseUser = null
                                                    viewModel.onAuthUserChanged(null)
                                                }
                                            )
                                        }
                                    )
                                }
                            }

                            "profile_created" -> {
                                val profile = uiState.currentUser
                                if (profile != null) {
                                    ProfileCreatedScreen(
                                        user = profile,
                                        onContinueClick = viewModel::completeProfileOnboarding
                                    )
                                }
                            }

                            "app_lock" -> AppLockGateScreen(
                                mode = uiState.appLockConfig.mode,
                                errorMessage = uiState.appLockError,
                                onClearError = viewModel::clearAppLockError,
                                onVerifySecret = viewModel::verifyUnlockSecret
                            )

                            "voice_call" -> {
                                val call = uiState.activeCall
                                val me = uiState.currentUser
                                if (call != null && me != null) {
                                    VoiceCallScreen(
                                        session = call,
                                        myUid = me.uid,
                                        isMuted = uiState.isCallMuted,
                                        isSpeakerOn = uiState.isCallSpeakerOn,
                                        onAcceptCall = {
                                            val micGranted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (micGranted) {
                                                viewModel.acceptIncomingCall()
                                            } else {
                                                voipAcceptMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        onDeclineCall = viewModel::declineIncomingCall,
                                        onEndCall = viewModel::endActiveCall,
                                        onToggleMute = viewModel::toggleCallMute,
                                        onToggleSpeaker = viewModel::toggleCallSpeaker
                                    )
                                }
                            }

                            "settings" -> SettingsScreen(
                                selectedRingtone = uiState.selectedRingtone,
                                selectedCallRingtone = uiState.selectedCallRingtone,
                                themeMode = uiState.themeMode,
                                appLockConfig = uiState.appLockConfig,
                                blockedUsers = uiState.blockedUsers,
                                isDriveBusy = uiState.isDriveBusy,
                                driveStatusMessage = uiState.driveStatusMessage,
                                lastBackupMillis = uiState.lastBackupMillis,
                                onSelectRingtone = viewModel::selectRingtone,
                                onSelectCallRingtone = viewModel::selectCallRingtone,
                                onSelectThemeMode = viewModel::selectThemeMode,
                                onSaveAppLock = viewModel::saveAppLock,
                                onDisableAppLock = viewModel::disableAppLock,
                                onRunDriveBackup = viewModel::backupChatsToGoogleDrive,
                                onRunDriveRestore = viewModel::restoreChatsFromGoogleDrive,
                                onDriveAuthError = viewModel::setDriveStatusError,
                                onUnblockUser = viewModel::unblockUser,
                                onBeforeExternalDriveAuth = viewModel::suppressNextBackgroundLockOnce,
                                onBackClick = viewModel::closeSettings
                            )

                            "my_profile" -> {
                                val profile = uiState.currentUser
                                if (profile != null) {
                                    MyProfileScreen(
                                        user = profile,
                                        isUpdatingName = uiState.isUpdatingName,
                                        isUpdatingPhoto = uiState.isUpdatingPhoto,
                                        isUpdatingStealth = uiState.isUpdatingStealth,
                                        actionMessage = uiState.profileActionMessage,
                                        onBackClick = viewModel::closeMyProfile,
                                        onUpdateName = viewModel::updateProfileName,
                                        onChangePhoto = viewModel::updateProfilePhoto,
                                        onToggleStealth = viewModel::toggleStealthMode,
                                        onLogoutClick = {
                                            scope.launch {
                                                viewModel.markOfflineBeforeSignOut()
                                                GoogleAuthHelper.signOut(
                                                    context = context,
                                                    scope = scope,
                                                    onComplete = {
                                                        firebaseUser = null
                                                        viewModel.onAuthUserChanged(null)
                                                    }
                                                )
                                            }
                                        }
                                    )
                                }
                            }

                            "private_chat" -> {
                                val me = uiState.currentUser
                                val friend = uiState.activePrivateFriend
                                if (me != null && friend != null) {
                                    PrivateChatScreen(
                                        myUser = me,
                                        friend = friend,
                                        messages = uiState.privateMessages,
                                        hiddenMessageIds = uiState.hiddenMessageIds,
                                        messageInput = uiState.privateMessageInput,
                                        isSending = uiState.isSendingPrivate,
                                        isInitialLoading = uiState.isInitialPrivateLoading,
                                        errorMessage = uiState.privateChatError,
                                        onBackClick = viewModel::closePrivateChat,
                                        onMessageInputChanged = viewModel::onPrivateMessageInputChanged,
                                        onAppendEmoji = viewModel::appendEmojiToPrivateInput,
                                        onBackspaceEmoji = viewModel::backspacePrivateInput,
                                        onSendClick = { viewModel.sendPrivateMessage() },
                                        onSendMediaAttachment = viewModel::sendPrivateMediaAttachment,
                                        onSendVoiceNote = viewModel::sendPrivateVoiceNote,
                                        onSaveAttachment = viewModel::saveAttachmentToDevice,
                                        onForwardMessage = viewModel::openForwardPicker,
                                        onDeleteForMe = viewModel::deleteMessageForMe,
                                        onDeleteForEveryone = viewModel::deletePrivateMessageForEveryone,
                                        onInspectFriendProfile = viewModel::inspectFriendProfile,
                                        onStartVoiceCall = viewModel::startVoiceCall,
                                        onBlockFriend = viewModel::blockUser,
                                        onDismissError = viewModel::clearPrivateChatError
                                    )
                                }
                            }

                            "home" -> HomeScreen(
                                uiState = uiState,
                                onSelectTab = viewModel::selectTab,
                                onOpenMyProfile = viewModel::openMyProfile,
                                onOpenSettings = viewModel::openSettings,
                                onOpenPrivateChat = viewModel::openPrivateChat,
                                onInspectFriendProfile = viewModel::inspectFriendProfile,
                                onAddFriendInputChanged = viewModel::onAddFriendInputChanged,
                                onAddFriendClick = viewModel::addFriend,
                                onAcceptFriendRequest = viewModel::acceptFriendRequest,
                                onDeclineFriendRequest = viewModel::declineFriendRequest,
                                onBlockFriend = viewModel::blockUser,
                                onBlockSenderByUsername = viewModel::blockUserByUsername,
                                onUnblockUser = viewModel::unblockUser,
                                onPublicMessageInputChanged = viewModel::onPublicMessageInputChanged,
                                onAppendPublicEmoji = viewModel::appendEmojiToPublicInput,
                                onBackspacePublicEmoji = viewModel::backspacePublicInput,
                                onSendPublicClick = { viewModel.sendPublicMessage() },
                                onSendPublicMediaAttachment = viewModel::sendPublicMediaAttachment,
                                onSendPublicVoiceNote = viewModel::sendPublicVoiceNote,
                                onSaveAttachment = viewModel::saveAttachmentToDevice,
                                onForwardMessage = viewModel::openForwardPicker,
                                onDeletePublicMessageForMe = viewModel::deleteMessageForMe,
                                onDeletePublicMessageForEveryone = viewModel::deletePublicMessageForEveryone,
                                onDismissPublicError = viewModel::clearPublicChatError
                            )
                        }

                        // Friend Full Photo + PIN Dialog
                        val inspected = uiState.inspectedFriendProfile
                        if (inspected != null) {
                            FriendProfilePhotoDialog(
                                friend = inspected,
                                onDismiss = viewModel::dismissInspectedFriendProfile,
                                onBlockUser = viewModel::blockUser,
                                onOpenChat = if (uiState.activePrivateFriend?.uid != inspected.uid) {
                                    viewModel::openPrivateChat
                                } else {
                                    null
                                }
                            )
                        }

                        // Forward Target Picker Dialog
                        if (uiState.pendingForwardPayload != null) {
                            ForwardMessageDialog(
                                friends = uiState.friends,
                                onDismiss = viewModel::dismissForwardPicker,
                                onForwardToPublic = viewModel::forwardToPublic,
                                onForwardToFriend = viewModel::forwardToFriend
                            )
                        }
                    }
                }
            }
        }
    }
}
