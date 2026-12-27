package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aistudio.tellme.kqmtxz.R
import com.example.auth.GoogleAuthHelper
import com.example.data.AppThemeMode
import com.example.data.TellmeRepository
import com.example.data.UserStatusGroup
import com.example.data.VoipCallStatus
import com.example.data.VoipCallType
import com.example.notifications.TellmeBackgroundSyncService
import com.example.ui.BannerKind
import com.example.ui.ChatViewModel
import com.example.ui.MainTab
import com.example.ui.components.ForwardMessageDialog
import com.example.ui.components.FriendProfilePhotoDialog
import com.example.ui.components.StatusComposerDialog
import com.example.ui.components.StatusViewerDialog
import com.example.ui.components.TellmeUserAvatar
import com.example.ui.screens.AppLockGateScreen
import com.example.ui.screens.WebRtcVideoSurface
import com.example.ui.screens.CreateProfileScreen
import com.example.ui.screens.GroupChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MyProfileScreen
import com.example.ui.screens.PrivateChatScreen
import com.example.ui.screens.ProfileCreatedScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.VoiceCallScreen
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeTheme
import com.example.ui.theme.TellmeThemeColors
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels()
    private val isInPipModeState = mutableStateOf(false)
    private val pipChangedListener = Consumer<PictureInPictureModeChangedInfo> { info ->
        isInPipModeState.value = info.isInPictureInPictureMode
        if (info.isInPictureInPictureMode) {
            viewModel.expandActiveCall()
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppForeground(true)
        TellmeBackgroundSyncService.stop(this)
    }

    override fun onStop() {
        super.onStop()
        viewModel.setAppForeground(false)
        if (!isInPipModeState.value) {
            viewModel.onAppBackgrounded()
        }
        val uid = viewModel.uiState.value.currentUser?.uid
        if (!uid.isNullOrBlank()) {
            TellmeBackgroundSyncService.start(this, uid)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val call = viewModel.uiState.value.activeCall
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            call != null &&
            call.callType == VoipCallType.VIDEO &&
            call.status == VoipCallStatus.CONNECTED
        ) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(9, 16))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onDestroy() {
        runCatching { removeOnPictureInPictureModeChangedListener(pipChangedListener) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingNotificationIntent(intent)
    }

    private fun handleIncomingNotificationIntent(intent: android.content.Intent?) {
        val chatId = intent?.getStringExtra("chatId")
        val senderUid = intent?.getStringExtra("senderUid")
        val callId = intent?.getStringExtra("callId")
        val targetTab = intent?.getStringExtra("target_tab")
        val openRequests = intent?.getBooleanExtra("open_requests", false) == true
        val wakeForCall = intent?.getBooleanExtra("wake_for_call", false) == true
        if (wakeForCall) {
            applyLockscreenWakeFlags()
            if (!callId.isNullOrBlank()) {
                viewModel.handleIncomingCallIntent(callId)
            }
        }
        if (!chatId.isNullOrBlank() || !senderUid.isNullOrBlank()) {
            viewModel.handleNotificationChatIntent(chatId, senderUid)
        } else if (!targetTab.isNullOrBlank() || openRequests) {
            viewModel.handleNotificationTabIntent(targetTab, openRequests)
        }
    }

    private fun applyLockscreenWakeFlags() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun clearLockscreenWakeFlags() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(false)
                setTurnScreenOn(false)
            } else {
                @Suppress("DEPRECATION")
                window.clearFlags(
                    android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        addOnPictureInPictureModeChangedListener(pipChangedListener)
        val initialFirebaseReady = TellmeFirebaseBootstrap.ensureInitialized(this)
        com.example.notifications.TellmeNotificationHelper.ensureChannels(this)
        handleIncomingNotificationIntent(intent)
        if (intent?.getBooleanExtra("wake_for_call", false) == true) {
            applyLockscreenWakeFlags()
        } else if (savedInstanceState == null) {
            com.example.notifications.TellmeSoundPlayer.playWelcomeNarration(this)
        }
        runCatching {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            )
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val eglContext by viewModel.eglContext.collectAsStateWithLifecycle()
            val localVideoTrack by viewModel.localVideoTrack.collectAsStateWithLifecycle()
            val remoteVideoTrack by viewModel.remoteVideoTrack.collectAsStateWithLifecycle()
            val iceConnected by viewModel.iceConnected.collectAsStateWithLifecycle()
            val voipNetworkQuality by viewModel.voipNetworkQuality.collectAsStateWithLifecycle()
            val webrtcDebugInfo by viewModel.webrtcDebugInfo.collectAsStateWithLifecycle()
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
                var isCheckingAutoSignIn by remember {
                    mutableStateOf(initialFirebaseReady && firebaseUser == null)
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

                val voipAcceptVideoLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { results ->
                    val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    val camOk = results[Manifest.permission.CAMERA] == true ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (micOk && camOk) {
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

                var statusViewerGroups by remember { mutableStateOf<List<UserStatusGroup>?>(null) }
                var statusViewerStartIndex by remember { mutableIntStateOf(0) }
                var statusViewerInitialItemId by remember { mutableStateOf<String?>(null) }
                val openMyStatusViewer = {
                    val me = uiState.currentUser
                    if (me != null && uiState.myStatuses.isNotEmpty()) {
                        val myGroup = UserStatusGroup(
                            ownerUid = me.uid,
                            ownerName = me.nama.ifBlank { me.username }.ifBlank { "Status Saya" },
                            ownerFoto = me.foto,
                            statuses = uiState.myStatuses,
                            latestAt = uiState.myStatuses.maxOfOrNull { it.createdAt } ?: 0L,
                            hasUnviewed = false
                        )
                        statusViewerInitialItemId = null
                        statusViewerGroups = listOf(myGroup)
                        statusViewerStartIndex = 0
                    }
                }
                val openFriendStatusViewer: (UserStatusGroup) -> Unit = { clicked ->
                    val recent = uiState.friendStatusGroups.filter { it.hasUnviewed }.sortedByDescending { it.latestAt }
                    val viewed = uiState.friendStatusGroups.filterNot { it.hasUnviewed }.sortedByDescending { it.latestAt }
                    val ordered = recent + viewed
                    val idx = ordered.indexOfFirst { it.ownerUid == clicked.ownerUid }.coerceAtLeast(0)
                    if (ordered.isNotEmpty()) {
                        statusViewerInitialItemId = null
                        statusViewerGroups = ordered
                        statusViewerStartIndex = idx
                    }
                }
                val openStatusByOwnerAndId: (String, String) -> Unit = { ownerUid, statusId ->
                    val me = uiState.currentUser
                    if (me != null && ownerUid == me.uid) {
                        val found = uiState.myStatuses.firstOrNull { it.statusId == statusId }
                        if (found != null) {
                            val myGroup = UserStatusGroup(
                                ownerUid = me.uid,
                                ownerName = me.nama.ifBlank { me.username }.ifBlank { "Status Saya" },
                                ownerFoto = me.foto,
                                statuses = uiState.myStatuses,
                                latestAt = uiState.myStatuses.maxOfOrNull { it.createdAt } ?: 0L,
                                hasUnviewed = false
                            )
                            statusViewerInitialItemId = statusId
                            statusViewerGroups = listOf(myGroup)
                            statusViewerStartIndex = 0
                        } else {
                            Toast.makeText(context, "Status sudah berakhir atau dihapus", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        val group = uiState.friendStatusGroups.firstOrNull { it.ownerUid == ownerUid }
                        val found = group?.statuses?.firstOrNull { it.statusId == statusId }
                        if (group != null && found != null) {
                            statusViewerInitialItemId = statusId
                            statusViewerGroups = listOf(group)
                            statusViewerStartIndex = 0
                        } else {
                            Toast.makeText(context, "Status sudah berakhir atau dihapus", Toast.LENGTH_SHORT).show()
                        }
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
                            if (auth.currentUser != null) {
                                isCheckingAutoSignIn = false
                            }
                            viewModel.onAuthUserChanged(auth.currentUser)
                        }
                        authInstance.addAuthStateListener(listener)
                        onDispose { authInstance.removeAuthStateListener(listener) }
                    }
                }

                LaunchedEffect(isFirebaseReady) {
                    if (!isFirebaseReady) {
                        isCheckingAutoSignIn = false
                        return@LaunchedEffect
                    }
                    val authInstance = TellmeFirebaseBootstrap.safeAuth(context) ?: run {
                        isCheckingAutoSignIn = false
                        return@LaunchedEffect
                    }
                    if (authInstance.currentUser == null) {
                        val prefs = com.example.data.TellmePreferences(context)
                        val shouldAttemptAuto = !prefs.isExplicitlySignedOut() && prefs.getLastActiveUid().isNotBlank()
                        if (shouldAttemptAuto) {
                            val autoUser = GoogleAuthHelper.attemptAutoSignIn(context)
                            if (autoUser != null) {
                                firebaseUser = autoUser
                                viewModel.onAuthUserChanged(autoUser)
                            }
                        }
                        isCheckingAutoSignIn = false
                    } else {
                        firebaseUser = authInstance.currentUser
                        isCheckingAutoSignIn = false
                        viewModel.onAuthUserChanged(authInstance.currentUser)
                    }
                }

                // Keep screen awake and visible over lockscreen while an incoming/active call is live
                LaunchedEffect(uiState.activeCall?.callId, uiState.activeCall?.status) {
                    if (uiState.activeCall != null) {
                        applyLockscreenWakeFlags()
                    } else {
                        clearLockscreenWakeFlags()
                    }
                }

                // Request POST_NOTIFICATIONS on first open (Android 13+)
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                // Register FCM v1 device token in Realtime Database at /userTokens/{uid}
                LaunchedEffect(uiState.currentUser?.uid, firebaseUser?.uid) {
                    val activeUid = uiState.currentUser?.uid ?: firebaseUser?.uid
                    if (!activeUid.isNullOrBlank()) {
                        scope.launch {
                            TellmeRepository().refreshAndSaveUserFcmToken(activeUid)
                        }
                    }
                }

                val isInPipMode by isInPipModeState
                val screenKey = when {
                    uiState.showSplash || isCheckingAutoSignIn -> "splash"
                    !isFirebaseReady -> "firebase_init_error"
                    firebaseUser == null -> "login"
                    uiState.activeCall != null && (!uiState.isCallMinimized || isInPipMode) -> "voice_call"
                    uiState.isProfileLoading && uiState.currentUser == null -> "loading_profile"
                    uiState.profileLoadError != null -> "profile_error"
                    uiState.currentUser == null -> "create_profile"
                    uiState.showProfileCreatedBanner -> "profile_created"
                    uiState.appLockConfig.enabled && uiState.isAppLocked -> "app_lock"
                    uiState.showSettings -> "settings"
                    uiState.showMyProfile -> "my_profile"
                    uiState.activePrivateFriend != null -> "private_chat"
                    uiState.activeGroup != null -> "group_chat"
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
                                    val rawErr = TellmeFirebaseBootstrap.getLastError()
                                    val displayErr = if (rawErr != null && TellmeRepository.isConnectionError(IllegalStateException(rawErr))) {
                                        TellmeRepository.NO_CONNECTION_TEXT
                                    } else {
                                        rawErr ?: TellmeRepository.NO_CONNECTION_TEXT
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.WifiOff,
                                        contentDescription = displayErr,
                                        tint = TellmeThemeColors.textSecondary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = displayErr,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TellmeThemeColors.textPrimary,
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
                                    val rawProfileErr = uiState.profileLoadError.orEmpty()
                                    val displayProfileErr = if (rawProfileErr.isBlank() ||
                                        TellmeRepository.isConnectionError(IllegalStateException(rawProfileErr))
                                    ) {
                                        TellmeRepository.NO_CONNECTION_TEXT
                                    } else {
                                        rawProfileErr
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.WifiOff,
                                        contentDescription = displayProfileErr,
                                        tint = TellmeThemeColors.textSecondary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = displayProfileErr,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TellmeThemeColors.textPrimary,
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
                                val activeUid = uiState.currentUser?.uid ?: firebaseUser?.uid.orEmpty()
                                if (call != null && activeUid.isNotBlank()) {
                                    VoiceCallScreen(
                                        session = call,
                                        myUid = activeUid,
                                        isMuted = uiState.isCallMuted,
                                        isSpeakerOn = uiState.isCallSpeakerOn,
                                        eglContext = eglContext,
                                        localVideoTrack = localVideoTrack,
                                        remoteVideoTrack = remoteVideoTrack,
                                        iceConnected = iceConnected,
                                        isCameraEnabled = uiState.isVideoCallCameraOn,
                                        useFrontCamera = uiState.useFrontCamera,
                                        isInPipMode = isInPipMode,
                                        networkQuality = voipNetworkQuality,
                                        debugInfo = webrtcDebugInfo,
                                        onMinimizeToPip = viewModel::minimizeActiveCall,
                                        onAcceptCall = {
                                            val micGranted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (call.callType == VoipCallType.VIDEO) {
                                                val camGranted = ContextCompat.checkSelfPermission(
                                                    context,
                                                    Manifest.permission.CAMERA
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (micGranted && camGranted) {
                                                    viewModel.acceptIncomingCall()
                                                } else {
                                                    voipAcceptVideoLauncher.launch(
                                                        arrayOf(
                                                            Manifest.permission.RECORD_AUDIO,
                                                            Manifest.permission.CAMERA
                                                        )
                                                    )
                                                }
                                            } else if (micGranted) {
                                                viewModel.acceptIncomingCall()
                                            } else {
                                                voipAcceptMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        onDeclineCall = viewModel::declineIncomingCall,
                                        onEndCall = viewModel::endActiveCall,
                                        onToggleMute = viewModel::toggleCallMute,
                                        onToggleSpeaker = viewModel::toggleCallSpeaker,
                                        onToggleCamera = viewModel::toggleCallCamera,
                                        onFlipCamera = viewModel::flipCallCamera
                                    )
                                }
                            }

                            "settings" -> SettingsScreen(
                                selectedRingtone = uiState.selectedRingtone,
                                selectedCallRingtone = uiState.selectedCallRingtone,
                                customRingtones = uiState.customRingtones,
                                selectedCustomMessageRingtoneId = uiState.selectedCustomMessageRingtoneId,
                                selectedCustomCallRingtoneId = uiState.selectedCustomCallRingtoneId,
                                vibrateEnabled = uiState.vibrateEnabled,
                                themeMode = uiState.themeMode,
                                chatBackground = uiState.chatBackground,
                                sparkleModeEnabled = uiState.sparkleModeEnabled,
                                appLockConfig = uiState.appLockConfig,
                                blockedUsers = uiState.blockedUsers,
                                isDriveBusy = uiState.isDriveBusy,
                                driveProgress = uiState.driveProgress,
                                driveProgressLabel = uiState.driveProgressLabel,
                                driveStatusMessage = uiState.driveStatusMessage,
                                lastBackupMillis = uiState.lastBackupMillis,
                                onSelectRingtone = viewModel::selectRingtone,
                                onSelectCallRingtone = viewModel::selectCallRingtone,
                                onSelectCustomMessageRingtone = viewModel::selectCustomMessageRingtone,
                                onSelectCustomCallRingtone = viewModel::selectCustomCallRingtone,
                                onImportCustomRingtone = viewModel::importCustomRingtone,
                                onDeleteCustomRingtone = viewModel::deleteCustomRingtone,
                                onToggleVibrate = viewModel::setVibrateEnabled,
                                onSelectThemeMode = viewModel::selectThemeMode,
                                onSelectChatBackground = viewModel::selectChatBackground,
                                onToggleSparkleMode = viewModel::setSparkleMode,
                                onSaveAppLock = viewModel::saveAppLock,
                                onDisableAppLock = viewModel::disableAppLock,
                                onRunDriveBackup = viewModel::backupChatsToGoogleDrive,
                                onRunDriveRestore = viewModel::restoreChatsFromGoogleDrive,
                                onDriveAuthError = viewModel::setDriveStatusError,
                                onUnblockUser = viewModel::unblockUser,
                                onBeforeExternalDriveAuth = viewModel::suppressNextBackgroundLockOnce,
                                storageCacheBytes = uiState.storageCacheBytes,
                                storageDbBytes = uiState.storageDbBytes,
                                isClearingCache = uiState.isClearingCache,
                                onClearCache = viewModel::clearAppCache,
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
                                        isUpdatingStatus = uiState.isUpdatingStatus,
                                        actionMessage = uiState.profileActionMessage,
                                        onBackClick = viewModel::closeMyProfile,
                                        onUpdateName = viewModel::updateProfileName,
                                        onUpdateStatus = viewModel::updateProfileStatus,
                                        onChangePhoto = viewModel::updateProfilePhoto,
                                        onToggleStealth = viewModel::toggleStealthMode,
                                        activeStatusCount = uiState.myStatuses.size,
                                        onOpenStatusComposer = viewModel::openStatusComposer,
                                        onOpenMyStatuses = openMyStatusViewer,
                                        onLogoutClick = {
                                            TellmeBackgroundSyncService.stop(context)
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
                                        isLoadingOlderMessages = uiState.isLoadingOlderPrivateMessages,
                                        hasMoreOlderMessages = uiState.hasMoreOlderPrivateMessages,
                                        isFriendTyping = uiState.isPrivateFriendTyping,
                                        isOnline = uiState.isOnline,
                                        chatBackground = uiState.chatBackground,
                                        errorMessage = uiState.privateChatError,
                                        onBackClick = viewModel::closePrivateChat,
                                        onMessageInputChanged = viewModel::onPrivateMessageInputChanged,
                                        onAppendEmoji = viewModel::appendEmojiToPrivateInput,
                                        onBackspaceEmoji = viewModel::backspacePrivateInput,
                                        onSendClick = { viewModel.sendPrivateMessage() },
                                        onRetryMessage = viewModel::retryPrivateMessage,
                                        onLoadOlderMessages = viewModel::loadOlderPrivateMessages,
                                        onSendMediaAttachment = viewModel::sendPrivateMediaAttachment,
                                        onSendVoiceNote = viewModel::sendPrivateVoiceNote,
                                        onSaveAttachment = viewModel::saveAttachmentToDevice,
                                        onForwardMessage = viewModel::openForwardPicker,
                                        onDeleteForMe = viewModel::deleteMessageForMe,
                                        onDeleteForEveryone = viewModel::deletePrivateMessageForEveryone,
                                        onDeleteMultipleForMe = viewModel::deleteMultipleMessagesForMe,
                                        onDeleteMultipleForEveryone = viewModel::deleteMultiplePrivateMessagesForEveryone,
                                        onInspectFriendProfile = viewModel::inspectFriendProfile,
                                        onStartVoiceCall = viewModel::startVoiceCall,
                                        onStartVideoCall = viewModel::startVideoCall,
                                        onBlockFriend = viewModel::blockUser,
                                        onDismissError = viewModel::clearPrivateChatError,
                                        unreadCount = uiState.privateChatUnreadCounts[friend.uid] ?: 0,
                                        onScrolledToBottomWithUnread = viewModel::markActiveChatReadAtBottom,
                                        replyingToMessage = uiState.replyingToPrivateMessage,
                                        editingMessage = uiState.editingPrivateMessage,
                                        onStartReply = viewModel::startReplyPrivate,
                                        onCancelReply = viewModel::cancelReplyPrivate,
                                        onStartEdit = viewModel::startEditPrivate,
                                        onCancelEdit = viewModel::cancelEditPrivate,
                                        onSendSticker = viewModel::sendPrivateSticker,
                                        customStickers = uiState.customStickers,
                                        onSendCustomSticker = viewModel::sendPrivateCustomSticker,
                                        onCustomStickerCreated = viewModel::onCustomStickerCreated,
                                        onDeleteCustomSticker = viewModel::deleteCustomSticker,
                                        onSendTrimmedVideo = viewModel::sendPrivateTrimmedVideo,
                                        onTogglePauseVideoUpload = viewModel::togglePauseVideoUpload,
                                        onCancelMediaUpload = viewModel::cancelMediaUpload,
                                        onOpenStatusById = openStatusByOwnerAndId
                                    )
                                }
                            }

                            "group_chat" -> {
                                val me = uiState.currentUser
                                val group = uiState.activeGroup
                                if (me != null && group != null) {
                                    GroupChatScreen(
                                        myUser = me,
                                        group = group,
                                        allFriends = uiState.friends,
                                        messages = uiState.groupMessages,
                                        hiddenMessageIds = uiState.hiddenMessageIds,
                                        messageInput = uiState.groupMessageInput,
                                        isSending = uiState.isSendingGroup,
                                        isInitialLoading = uiState.isInitialGroupLoading,
                                        isLoadingOlderMessages = uiState.isLoadingOlderGroupMessages,
                                        hasMoreOlderMessages = uiState.hasMoreOlderGroupMessages,
                                        isOnline = uiState.isOnline,
                                        chatBackground = uiState.chatBackground,
                                        errorMessage = uiState.groupChatError,
                                        onBackClick = viewModel::closeGroupChat,
                                        onMessageInputChanged = viewModel::onGroupMessageInputChanged,
                                        onAppendEmoji = viewModel::appendEmojiToGroupInput,
                                        onBackspaceEmoji = viewModel::backspaceGroupInput,
                                        onSendClick = { viewModel.sendGroupMessage() },
                                        onSendMediaAttachment = viewModel::sendGroupMediaAttachment,
                                        onSendVoiceNote = viewModel::sendGroupVoiceNote,
                                        onSaveAttachment = viewModel::saveAttachmentToDevice,
                                        onForwardMessage = viewModel::openForwardPicker,
                                        onDeleteForMe = viewModel::deleteMessageForMe,
                                        onDeleteForEveryone = viewModel::deleteGroupMessageForEveryone,
                                        onDeleteMultipleForMe = viewModel::deleteMultipleMessagesForMe,
                                        onDeleteMultipleForEveryone = viewModel::deleteMultipleGroupMessagesForEveryone,
                                        onInviteFriendsToGroup = viewModel::inviteFriendsToGroup,
                                        onLeaveGroup = viewModel::leaveGroup,
                                        onDismissError = viewModel::clearGroupChatError,
                                        replyingToMessage = uiState.replyingToGroupMessage,
                                        editingMessage = uiState.editingGroupMessage,
                                        onStartReply = viewModel::startReplyGroup,
                                        onCancelReply = viewModel::cancelReplyGroup,
                                        onStartEdit = viewModel::startEditGroup,
                                        onCancelEdit = viewModel::cancelEditGroup,
                                        onSendSticker = viewModel::sendGroupSticker,
                                        customStickers = uiState.customStickers,
                                        onSendCustomSticker = viewModel::sendGroupCustomSticker,
                                        onCustomStickerCreated = viewModel::onCustomStickerCreated,
                                        onDeleteCustomSticker = viewModel::deleteCustomSticker,
                                        onSendTrimmedVideo = viewModel::sendGroupTrimmedVideo,
                                        onTogglePauseVideoUpload = viewModel::togglePauseVideoUpload,
                                        onCancelMediaUpload = viewModel::cancelMediaUpload,
                                        onLoadOlderMessages = viewModel::loadOlderGroupMessages,
                                        onToggleGroupAdmin = viewModel::toggleGroupAdmin,
                                        onRemoveGroupMember = viewModel::removeGroupMember,
                                        groupCallParticipants = uiState.groupCallParticipants,
                                        isInGroupCall = uiState.isInGroupCall,
                                        onJoinGroupCall = viewModel::joinGroupCall,
                                        onLeaveGroupCall = viewModel::leaveGroupCall
                                    )
                                }
                            }

                            "home" -> HomeScreen(
                                uiState = uiState,
                                onSelectTab = viewModel::selectTab,
                                onOpenMyProfile = viewModel::openMyProfile,
                                onOpenSettings = viewModel::openSettings,
                                onOpenPrivateChat = viewModel::openPrivateChat,
                                onOpenGroupChat = viewModel::openGroupChat,
                                onInspectFriendProfile = viewModel::inspectFriendProfile,
                                onAddFriendInputChanged = viewModel::onAddFriendInputChanged,
                                onAddFriendClick = viewModel::addFriend,
                                onAcceptFriendRequest = viewModel::acceptFriendRequest,
                                onDeclineFriendRequest = viewModel::declineFriendRequest,
                                onCancelOutgoingFriendRequest = viewModel::cancelOutgoingFriendRequest,
                                onBlockFriend = viewModel::blockUser,
                                onUnfriendFriend = viewModel::unfriendUser,
                                onUnblockUser = viewModel::unblockUser,
                                onCreateGroup = viewModel::createGroup,
                                onAcceptGroupInvite = viewModel::acceptGroupInvite,
                                onDeclineGroupInvite = viewModel::declineGroupInvite,
                                onStartVoiceCallFromLog = viewModel::startVoiceCall,
                                onStartVideoCallFromLog = viewModel::startVideoCall,
                                onDeleteCallLog = viewModel::deleteCallLog,
                                onDeleteCallLogs = viewModel::deleteCallLogs,
                                onDeleteAllCallLogs = viewModel::deleteAllCallLogs,
                                onDeleteRecentChats = { uids -> viewModel.deleteRecentChats(uids, false) },
                                onPinOrUnpinChat = viewModel::pinOrUnpinRecentChat,
                                onDeleteRecentChatsWithOption = viewModel::deleteRecentChats,
                                onBlockedCallAttempt = viewModel::showBlockedCallDialog,
                                onRefresh = viewModel::refreshHomeData,
                                onOpenStatusComposer = viewModel::openStatusComposer,
                                onOpenMyStatuses = openMyStatusViewer,
                                onOpenGroupStatus = openFriendStatusViewer
                            )
                        }

                        // Floating Top-of-Screen Heads-Up Notification Banner
                        val topBanner = uiState.topBannerAlert
                        AnimatedVisibility(
                            visible = topBanner != null && target != "app_lock" && target != "splash" && target != "voice_call",
                            enter = slideInVertically { -it } + fadeIn(),
                            exit = slideOutVertically { -it } + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            if (topBanner != null) {
                                val bannerIcon = when (topBanner.kind) {
                                    BannerKind.MESSAGE -> Icons.Rounded.NotificationsActive
                                    BannerKind.GROUP_MESSAGE -> Icons.Rounded.Group
                                    BannerKind.GROUP_INVITE -> Icons.Rounded.GroupAdd
                                    BannerKind.FRIEND_REQUEST -> Icons.Rounded.PersonAdd
                                    BannerKind.FRIEND_CONFIRMED -> Icons.Rounded.HowToReg
                                    BannerKind.VOICE_CALL -> Icons.Rounded.Call
                                    BannerKind.VIDEO_CALL -> Icons.Rounded.Videocam
                                }
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = TellmeDarkGreen,
                                    shadowElevation = 10.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, TellmeGlassHighlight, RoundedCornerShape(18.dp))
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            viewModel.dismissTopBannerAlert()
                                            when (topBanner.kind) {
                                                BannerKind.MESSAGE -> {
                                                    val targetFriend = topBanner.targetFriend
                                                    if (targetFriend != null) {
                                                        viewModel.openPrivateChat(targetFriend)
                                                    } else {
                                                        viewModel.closeMyProfile()
                                                        viewModel.closeSettings()
                                                        viewModel.selectTab(MainTab.CHATS)
                                                    }
                                                }
                                                BannerKind.GROUP_MESSAGE -> {
                                                    val targetGroup = topBanner.targetGroup
                                                    if (targetGroup != null) {
                                                        viewModel.openGroupChat(targetGroup)
                                                    } else {
                                                        viewModel.closeMyProfile()
                                                        viewModel.closeSettings()
                                                        viewModel.selectTab(MainTab.GROUPS)
                                                    }
                                                }
                                                BannerKind.GROUP_INVITE -> {
                                                    viewModel.closeMyProfile()
                                                    viewModel.closeSettings()
                                                    viewModel.closePrivateChat()
                                                    viewModel.closeGroupChat()
                                                    viewModel.selectTab(MainTab.GROUPS)
                                                }
                                                BannerKind.FRIEND_REQUEST -> {
                                                    viewModel.closeMyProfile()
                                                    viewModel.closeSettings()
                                                    viewModel.closePrivateChat()
                                                    viewModel.closeGroupChat()
                                                    viewModel.selectTab(MainTab.FRIENDS)
                                                }
                                                BannerKind.FRIEND_CONFIRMED -> {
                                                    val targetFriend = topBanner.targetFriend
                                                    if (targetFriend != null) {
                                                        viewModel.openPrivateChat(targetFriend)
                                                    } else {
                                                        viewModel.closeMyProfile()
                                                        viewModel.closeSettings()
                                                        viewModel.closePrivateChat()
                                                        viewModel.closeGroupChat()
                                                        viewModel.selectTab(MainTab.FRIENDS)
                                                    }
                                                }
                                                BannerKind.VOICE_CALL, BannerKind.VIDEO_CALL -> Unit
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = TellmeTealGreen,
                                            modifier = Modifier.size(38.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = bannerIcon,
                                                    contentDescription = null,
                                                    tint = androidx.compose.ui.graphics.Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = topBanner.title,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = androidx.compose.ui.graphics.Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = topBanner.body,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.88f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = viewModel::dismissTopBannerAlert) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Tutup notifikasi",
                                                tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f)
                                            )
                                        }
                                    }
                                }
                            }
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
                                groups = uiState.groups,
                                onDismiss = viewModel::dismissForwardPicker,
                                onForwardToGroup = viewModel::forwardToGroup,
                                onForwardToFriend = viewModel::forwardToFriend
                            )
                        }

                        // WhatsApp-style Status Composer (Photo / Video with trim preview + optional MP3)
                        if (uiState.showStatusComposer) {
                            StatusComposerDialog(
                                isUploading = uiState.isUploadingStatus,
                                uploadProgress = uiState.statusUploadProgress,
                                uploadLabel = uiState.statusUploadLabel,
                                errorMessage = uiState.statusUploadError,
                                onDismiss = viewModel::closeStatusComposer,
                                onPublish = viewModel::publishStatus
                            )
                        }

                        // WhatsApp-style Full-Screen Status Viewer
                        val viewerGroups = statusViewerGroups
                        if (viewerGroups != null && viewerGroups.isNotEmpty()) {
                            val meUid = uiState.currentUser?.uid.orEmpty()
                            // Refresh viewer groups live if user deletes one of their own statuses
                            val liveGroups = viewerGroups.mapNotNull { g ->
                                if (g.ownerUid == meUid) {
                                    val fresh = uiState.myStatuses
                                    if (fresh.isEmpty()) null else g.copy(statuses = fresh)
                                } else {
                                    uiState.friendStatusGroups.firstOrNull { it.ownerUid == g.ownerUid } ?: g
                                }
                            }
                            if (liveGroups.isEmpty()) {
                                LaunchedEffect(Unit) { statusViewerGroups = null }
                            } else {
                                StatusViewerDialog(
                                    groups = liveGroups,
                                    initialGroupIndex = statusViewerStartIndex,
                                    initialItemId = statusViewerInitialItemId,
                                    myUid = meUid,
                                    onMarkViewed = viewModel::markStatusViewed,
                                    onDeleteStatus = viewModel::deleteStatus,
                                    onReplyStatus = viewModel::replyToStatus,
                                    onDismiss = {
                                        statusViewerGroups = null
                                        statusViewerInitialItemId = null
                                    }
                                )
                            }
                        }

                        // Blocked-peer call guard dialog
                        val blockedCallPeer = uiState.blockedCallTarget
                        if (blockedCallPeer != null) {
                            AlertDialog(
                                onDismissRequest = viewModel::dismissBlockedCallDialog,
                                title = {
                                    Text(
                                        text = "Unblock dulu",
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                text = {
                                    Text(
                                        text = "Kamu sedang memblokir ${blockedCallPeer.username.ifBlank { blockedCallPeer.nama }}. Unblock dulu untuk melakukan panggilan atau Video Call."
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = { viewModel.unblockUser(blockedCallPeer) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = TellmeSendGreen,
                                            contentColor = androidx.compose.ui.graphics.Color.White
                                        ),
                                        modifier = Modifier.testTag("blocked_call_unblock_button")
                                    ) {
                                        Text("Unblock", fontWeight = FontWeight.Bold)
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = viewModel::dismissBlockedCallDialog) {
                                        Text(stringResource(id = R.string.confirm_cancel))
                                    }
                                }
                            )
                        }

                        // Draggable In-App Picture-in-Picture Call Overlay while chatting or browsing Tellme
                        val minCall = uiState.activeCall
                        val minMe = uiState.currentUser
                        if (minCall != null && minMe != null && uiState.isCallMinimized && !isInPipMode) {
                            var pipOffsetX by remember { mutableFloatStateOf(0f) }
                            var pipOffsetY by remember { mutableFloatStateOf(0f) }
                            val peerName = minCall.peerName(minMe.uid)
                            val peerFoto = minCall.peerFoto(minMe.uid)
                            val isVideo = minCall.callType == VoipCallType.VIDEO

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = TellmeDarkGreen,
                                shadowElevation = 12.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .statusBarsPadding()
                                    .padding(top = 64.dp, end = 12.dp)
                                    .offset { IntOffset(pipOffsetX.roundToInt(), pipOffsetY.roundToInt()) }
                                    .size(
                                        width = if (isVideo) 124.dp else 172.dp,
                                        height = if (isVideo) 176.dp else 74.dp
                                    )
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(1.5.dp, TellmeGlassHighlight, RoundedCornerShape(18.dp))
                                    .pointerInput(minCall.callId) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            pipOffsetX += dragAmount.x
                                            pipOffsetY += dragAmount.y
                                        }
                                    }
                                    .clickable(onClick = viewModel::expandActiveCall)
                                    .testTag("voip_inapp_pip_overlay")
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    if (isVideo && remoteVideoTrack != null && eglContext != null) {
                                        WebRtcVideoSurface(
                                            track = remoteVideoTrack,
                                            eglContext = eglContext,
                                            mirror = false,
                                            isOverlay = true,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .padding(horizontal = 10.dp)
                                        ) {
                                            TellmeUserAvatar(
                                                photoUrl = peerFoto,
                                                displayName = peerName,
                                                size = 38.dp,
                                                containerColor = TellmeTealGreen,
                                                textColor = androidx.compose.ui.graphics.Color.White
                                            )
                                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                                Text(
                                                    text = peerName,
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = androidx.compose.ui.graphics.Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = stringResource(id = R.string.voip_connected_status),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = androidx.compose.ui.graphics.Color(0xFFA7F3D0),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        IconButton(
                                            onClick = viewModel::expandActiveCall,
                                            modifier = Modifier.testTag("voip_pip_expand_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.OpenInFull,
                                                contentDescription = stringResource(id = R.string.voip_expand_cd),
                                                tint = androidx.compose.ui.graphics.Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = viewModel::endActiveCall,
                                            modifier = Modifier.testTag("voip_pip_end_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CallEnd,
                                                contentDescription = stringResource(id = R.string.voip_end_call),
                                                tint = TellmeErrorRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
