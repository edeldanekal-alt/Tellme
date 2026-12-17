package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.tellme.kqmtxz.R
import com.example.auth.GoogleAuthHelper
import com.example.ui.theme.TellmeChatWallpaper
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassBorderGreen
import com.example.ui.theme.TellmeGlassCard
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeGlossyActionBrush
import com.example.ui.theme.TellmeGlossyHeaderBrush
import com.example.ui.theme.TellmeSoftMintBg
import com.example.ui.theme.TellmeTextPrimary
import com.example.ui.theme.TellmeTextSecondary
import com.google.firebase.auth.FirebaseUser

@Composable
fun LoginScreen(
    onLoginSuccess: (FirebaseUser) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var loginAttemptId by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val legacyGoogleSignInLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        val attempt = loginAttemptId
        GoogleAuthHelper.handleLegacySignInResult(
            context = context,
            data = activityResult.data,
            scope = scope,
            onSuccess = { user ->
                if (attempt == loginAttemptId) {
                    isLoading = false
                    onLoginSuccess(user)
                }
            },
            onCancelled = {
                if (attempt == loginAttemptId) {
                    isLoading = false
                }
            },
            onError = { msg ->
                if (attempt == loginAttemptId) {
                    isLoading = false
                    errorMessage = msg
                }
            }
        )
    }

    // Allow Back press to cancel an active Gmail login attempt cleanly
    BackHandler(enabled = isLoading) {
        loginAttemptId++
        isLoading = false
        errorMessage = null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(TellmeChatWallpaper, Color.White)
                )
            )
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .background(
                    TellmeGlossyHeaderBrush,
                    shape = RoundedCornerShape(bottomStart = 42.dp, bottomEnd = 42.dp)
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 480.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier
                        .size(114.dp)
                        .border(2.dp, TellmeGlassHighlight, CircleShape),
                    shape = CircleShape,
                    color = TellmeSoftMintBg,
                    shadowElevation = 10.dp
                ) {
                    Image(
                        painter = painterResource(
                            id = R.drawable.tellme_dove_icon_1797451215531
                        ),
                        contentDescription = stringResource(id = R.string.chat_dove_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }

                Spacer(modifier = Modifier.height(26.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeGlassBorderGreen, RoundedCornerShape(26.dp)),
                    shape = RoundedCornerShape(26.dp),
                    color = TellmeGlassCard,
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(id = R.string.login_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TellmeDarkGreen,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = stringResource(id = R.string.login_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeTextSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(28.dp))

                        // Glossy green button
                        Surface(
                            onClick = {
                                if (!isLoading) {
                                    isLoading = true
                                    errorMessage = null
                                    val attempt = ++loginAttemptId
                                    GoogleAuthHelper.signInWithGoogle(
                                        context = context,
                                        scope = scope,
                                        onSuccess = { user ->
                                            if (attempt == loginAttemptId) {
                                                isLoading = false
                                                onLoginSuccess(user)
                                            }
                                        },
                                        onCancelled = {
                                            if (attempt == loginAttemptId) {
                                                isLoading = false
                                            }
                                        },
                                        onNeedsLegacyPicker = { intent ->
                                            if (attempt == loginAttemptId) {
                                                legacyGoogleSignInLauncher.launch(intent)
                                            }
                                        },
                                        onError = { msg ->
                                            if (attempt == loginAttemptId) {
                                                isLoading = false
                                                errorMessage = msg
                                            }
                                        }
                                    )
                                }
                            },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(28.dp),
                            color = Color.Transparent,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .background(TellmeGlossyActionBrush)
                                .border(1.dp, TellmeGlassHighlight, RoundedCornerShape(28.dp))
                                .testTag("google_login_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                if (isLoading) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Menghubungkan…",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                    }
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AccountCircle,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = stringResource(id = R.string.login_google_button),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        if (isLoading) {
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = {
                                    loginAttemptId++
                                    isLoading = false
                                    errorMessage = null
                                },
                                modifier = Modifier.testTag("cancel_login_button")
                            ) {
                                Text(
                                    text = stringResource(id = R.string.login_cancel_button),
                                    color = TellmeDarkGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (!errorMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TellmeErrorRed.copy(alpha = 0.1f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeErrorRed,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = stringResource(id = R.string.login_dev_credit),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp
                    ),
                    color = TellmeTextPrimary.copy(alpha = 0.65f)
                )
            }
        }
    }
}
