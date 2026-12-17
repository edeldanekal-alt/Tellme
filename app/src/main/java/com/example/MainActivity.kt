package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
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
import com.example.ui.ChatViewModel
import com.example.ui.screens.CreateProfileScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MyProfileScreen
import com.example.ui.screens.PrivateChatScreen
import com.example.ui.screens.ProfileCreatedScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeTextSecondary
import com.example.ui.theme.TellmeTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )

        setContent {
            TellmeTheme {
                val context = LocalContext.current
                val view = LocalView.current
                val scope = rememberCoroutineScope()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                var firebaseUser by remember { mutableStateOf(Firebase.auth.currentUser) }

                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { _ -> }

                DisposableEffect(Unit) {
                    val listener = FirebaseAuth.AuthStateListener { auth ->
                        firebaseUser = auth.currentUser
                        viewModel.onAuthUserChanged(auth.currentUser)
                    }
                    Firebase.auth.addAuthStateListener(listener)
                    onDispose { Firebase.auth.removeAuthStateListener(listener) }
                }

                LaunchedEffect(Unit) {
                    if (Firebase.auth.currentUser == null) {
                        val autoUser = GoogleAuthHelper.attemptAutoSignIn(context)
                        if (autoUser != null) {
                            firebaseUser = autoUser
                            viewModel.onAuthUserChanged(autoUser)
                        }
                    } else {
                        viewModel.onAuthUserChanged(Firebase.auth.currentUser)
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
                    firebaseUser == null -> "login"
                    uiState.isProfileLoading -> "loading_profile"
                    uiState.profileLoadError != null -> "profile_error"
                    uiState.currentUser == null -> "create_profile"
                    uiState.showProfileCreatedBanner -> "profile_created"
                    uiState.showMyProfile -> "my_profile"
                    uiState.activePrivateFriend != null -> "private_chat"
                    else -> "home"
                }

                SideEffect {
                    val window = (view.context as? android.app.Activity)?.window
                    if (window != null) {
                        val controller = WindowCompat.getInsetsController(window, view)
                        controller.isAppearanceLightStatusBars =
                            (screenKey == "splash" || screenKey == "loading_profile" || screenKey == "profile_error")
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

                            "login" -> LoginScreen(
                                onLoginSuccess = { signedInUser ->
                                    firebaseUser = signedInUser
                                    viewModel.onAuthUserChanged(signedInUser)
                                }
                            )

                            "loading_profile" -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(androidx.compose.ui.graphics.Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(color = TellmeDarkGreen)
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = stringResource(id = R.string.login_checking_profile),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TellmeTextSecondary
                                    )
                                }
                            }

                            "profile_error" -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(androidx.compose.ui.graphics.Color.White)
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
                                        color = TellmeTextSecondary,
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

                            "my_profile" -> {
                                val profile = uiState.currentUser
                                if (profile != null) {
                                    MyProfileScreen(
                                        user = profile,
                                        isRegeneratingPin = uiState.isRegeneratingPin,
                                        isUpdatingPhoto = uiState.isUpdatingPhoto,
                                        isUpdatingStealth = uiState.isUpdatingStealth,
                                        actionMessage = uiState.profileActionMessage,
                                        onBackClick = viewModel::closeMyProfile,
                                        onChangePhoto = viewModel::updateProfilePhoto,
                                        onToggleStealth = viewModel::toggleStealthMode,
                                        onRegeneratePin = viewModel::regeneratePin,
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
                                        onDismissError = viewModel::clearPrivateChatError
                                    )
                                }
                            }

                            "home" -> HomeScreen(
                                uiState = uiState,
                                onSelectTab = viewModel::selectTab,
                                onOpenMyProfile = viewModel::openMyProfile,
                                onOpenPrivateChat = viewModel::openPrivateChat,
                                onAddFriendInputChanged = viewModel::onAddFriendInputChanged,
                                onAddFriendClick = viewModel::addFriend,
                                onPublicMessageInputChanged = viewModel::onPublicMessageInputChanged,
                                onAppendPublicEmoji = viewModel::appendEmojiToPublicInput,
                                onBackspacePublicEmoji = viewModel::backspacePublicInput,
                                onSendPublicClick = { viewModel.sendPublicMessage() },
                                onSendPublicMediaAttachment = viewModel::sendPublicMediaAttachment,
                                onSendPublicVoiceNote = viewModel::sendPublicVoiceNote,
                                onDismissPublicError = viewModel::clearPublicChatError
                            )
                        }
                    }
                }
            }
        }
    }
}
