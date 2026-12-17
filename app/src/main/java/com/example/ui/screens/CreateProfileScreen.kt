package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.tellme.kqmtxz.R
import com.example.ui.components.TellmeUserAvatar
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
fun CreateProfileScreen(
    firebaseUser: FirebaseUser,
    isSaving: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onSaveProfile: (String) -> Unit,
    onCancelToLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    var usernameInput by remember { mutableStateOf("") }
    val gmailPhoto = firebaseUser.photoUrl?.toString()
    val gmailName = firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: "Pengguna Tellme"
    val gmailEmail = firebaseUser.email.orEmpty()

    BackHandler(enabled = !isSaving) {
        onCancelToLogin()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(TellmeChatWallpaper, Color.White)
                )
            )
            .imePadding()
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .background(
                    TellmeGlossyHeaderBrush,
                    shape = RoundedCornerShape(bottomStart = 38.dp, bottomEnd = 38.dp)
                )
        )

        // Top-left Back / Cancel button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (!isSaving) onCancelToLogin() },
                enabled = !isSaving,
                modifier = Modifier.testTag("create_profile_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(id = R.string.chat_back_cd),
                    tint = Color.White
                )
            }
            Text(
                text = "Kembali ke Login",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.92f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 56.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 480.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    shadowElevation = 8.dp,
                    modifier = Modifier.padding(4.dp)
                ) {
                    TellmeUserAvatar(
                        photoUrl = gmailPhoto,
                        displayName = gmailName,
                        size = 98.dp,
                        modifier = Modifier.padding(4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = TellmeGlassCard,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeGlassBorderGreen, RoundedCornerShape(26.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(id = R.string.create_profile_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TellmeDarkGreen
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = gmailName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TellmeTextPrimary
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = TellmeSoftMintBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Email,
                                    contentDescription = null,
                                    tint = TellmeDarkGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = gmailEmail,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeDarkGreen
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = stringResource(id = R.string.create_profile_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TellmeTextSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        OutlinedTextField(
                            value = usernameInput,
                            onValueChange = {
                                usernameInput = it
                                if (errorMessage != null) onClearError()
                            },
                            label = {
                                Text(stringResource(id = R.string.create_profile_username_label))
                            },
                            placeholder = {
                                Text(stringResource(id = R.string.create_profile_username_placeholder))
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.AlternateEmail,
                                    contentDescription = null,
                                    tint = TellmeDarkGreen
                                )
                            },
                            singleLine = true,
                            enabled = !isSaving,
                            isError = errorMessage != null,
                            supportingText = if (errorMessage != null) {
                                {
                                    Text(
                                        text = errorMessage,
                                        color = TellmeErrorRed
                                    )
                                }
                            } else null,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (!isSaving) onSaveProfile(usernameInput)
                                }
                            ),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TellmeDarkGreen,
                                focusedLabelColor = TellmeDarkGreen,
                                cursorColor = TellmeDarkGreen
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_username_input")
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        Surface(
                            onClick = { if (!isSaving) onSaveProfile(usernameInput) },
                            enabled = !isSaving,
                            shape = RoundedCornerShape(26.dp),
                            color = Color.Transparent,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .background(TellmeGlossyActionBrush)
                                .border(1.dp, TellmeGlassHighlight, RoundedCornerShape(26.dp))
                                .testTag("save_profile_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 14.dp)
                            ) {
                                if (isSaving) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Membuat PIN unik…",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                    }
                                } else {
                                    Text(
                                        text = stringResource(id = R.string.create_profile_save_button),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        TextButton(
                            onClick = { if (!isSaving) onCancelToLogin() },
                            enabled = !isSaving,
                            modifier = Modifier.testTag("cancel_create_profile_button")
                        ) {
                            Text(
                                text = stringResource(id = R.string.create_profile_cancel_button),
                                color = TellmeTextSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
