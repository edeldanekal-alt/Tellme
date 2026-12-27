package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.tellme.kqmtxz.R
import com.example.data.TellmeUser
import com.example.ui.components.OwnProfilePhotoPreviewDialog
import com.example.ui.components.ProfilePhotoEditorDialog
import com.example.ui.components.TellmeUserAvatar
import com.example.ui.components.copyPinToClipboard
import com.example.ui.components.sharePinIntent
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeThemeColors

@Composable
fun MyProfileScreen(
    user: TellmeUser,
    isUpdatingName: Boolean,
    isUpdatingPhoto: Boolean,
    isUpdatingStealth: Boolean,
    isUpdatingStatus: Boolean = false,
    actionMessage: String?,
    onBackClick: () -> Unit,
    onUpdateName: (String) -> Unit,
    onUpdateStatus: (String) -> Unit = {},
    onChangePhoto: (Uri, Boolean, Float, Float, Float) -> Unit,
    onToggleStealth: (Boolean) -> Unit,
    onLogoutClick: () -> Unit,
    activeStatusCount: Int = 0,
    onOpenStatusComposer: () -> Unit = {},
    onOpenMyStatuses: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var localCopied by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showEditStatusDialog by remember { mutableStateOf(false) }
    var showLogoutConfirmDialog by remember { mutableStateOf(false) }
    var showOwnPhotoPreview by remember { mutableStateOf(false) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var editedName by remember(user.nama) { mutableStateOf(user.nama) }
    var editedStatus by remember(user.statusText) { mutableStateOf(user.statusText) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCropUri = uri
        }
    }

    val openPhotoPicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    BackHandler(onBack = onBackClick)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TellmeThemeColors.listBgBrush)
            .navigationBarsPadding()
    ) {
        Surface(
            color = Color.Transparent,
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .background(TellmeThemeColors.headerBrush)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.testTag("profile_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(id = R.string.chat_back_cd),
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(id = R.string.my_profile_title),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Clickable Avatar (Full Display Preview) + Camera Badge (Direct Picker)
                Box(
                    contentAlignment = Alignment.BottomEnd,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !isUpdatingPhoto) { showOwnPhotoPreview = true }
                        .testTag("change_profile_photo_avatar")
                ) {
                    TellmeUserAvatar(
                        photoUrl = user.foto,
                        displayName = user.nama.ifBlank { user.username },
                        size = 108.dp
                    )
                    Surface(
                        shape = CircleShape,
                        color = TellmeSendGreen,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(34.dp)
                            .border(2.dp, Color.White, CircleShape)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isUpdatingPhoto) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = stringResource(id = R.string.my_profile_change_photo),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    onClick = { if (!isUpdatingPhoto) openPhotoPicker() },
                    shape = RoundedCornerShape(16.dp),
                    color = TellmeThemeColors.softMint,
                    modifier = Modifier
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(16.dp))
                        .testTag("change_profile_photo_button")
                ) {
                    Text(
                        text = if (isUpdatingPhoto) {
                            "Mengunggah foto…"
                        } else {
                            stringResource(id = R.string.my_profile_change_photo)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = TellmeThemeColors.accentDarkOrMint,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = user.nama.ifBlank { user.username },
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = TellmeThemeColors.textPrimary
                    )
                    IconButton(
                        onClick = {
                            editedName = user.nama
                            showEditNameDialog = true
                        },
                        enabled = !isUpdatingName,
                        modifier = Modifier.testTag("edit_profile_name_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(id = R.string.my_profile_edit_name),
                            tint = TellmeTealGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = "@${user.username}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TellmeTealGreen,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(modifier = Modifier.height(16.dp))

                // WhatsApp-style Status / Info Glass Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                        .testTag("my_profile_status_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(id = R.string.status_info_title),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = TellmeTealGreen
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = user.statusText.ifBlank { stringResource(id = R.string.status_info_default) },
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = TellmeThemeColors.textPrimary
                            )
                        }
                        TextButton(
                            onClick = {
                                editedStatus = user.statusText
                                showEditStatusDialog = true
                            },
                            enabled = !isUpdatingStatus,
                            modifier = Modifier.testTag("edit_profile_status_button")
                        ) {
                            Text(
                                text = if (isUpdatingStatus) "…" else "Ubah",
                                color = TellmeSendGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // WhatsApp-style Photo / Video / MP3 Story Status Update Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                        .clip(RoundedCornerShape(22.dp))
                        .clickable {
                            if (activeStatusCount > 0) onOpenMyStatuses() else onOpenStatusComposer()
                        }
                        .testTag("my_profile_story_status_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = TellmeSendGreen,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Update Status (24 Jam)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = TellmeTealGreen
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (activeStatusCount > 0) {
                                    "$activeStatusCount status aktif • Ketuk untuk lihat"
                                } else {
                                    "Bagikan foto, video, atau musik MP3"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TellmeThemeColors.textPrimary
                            )
                        }
                        TextButton(
                            onClick = onOpenStatusComposer,
                            modifier = Modifier.testTag("my_profile_add_story_button")
                        ) {
                            Text(
                                text = "Buat",
                                color = TellmeSendGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Stealth Mode Glass Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (user.stealthMode) Color(0xFFFEF3C7) else TellmeThemeColors.softMint,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    tint = if (user.stealthMode) {
                                        Color(0xFFD97706)
                                    } else {
                                        TellmeThemeColors.accentDarkOrMint
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(id = R.string.stealth_mode_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                ),
                                color = TellmeThemeColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(id = R.string.stealth_mode_desc),
                                style = MaterialTheme.typography.labelMedium,
                                color = TellmeThemeColors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = user.stealthMode,
                            onCheckedChange = onToggleStealth,
                            enabled = !isUpdatingStealth,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = TellmeSendGreen
                            ),
                            modifier = Modifier.testTag("stealth_mode_switch")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Profile Details Glass Card (Editable Nama + Username + Email)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                ProfileInfoRow(
                                    icon = Icons.Rounded.Person,
                                    label = stringResource(id = R.string.my_profile_label_name),
                                    value = user.nama.ifBlank { "-" }
                                )
                            }
                            TextButton(
                                onClick = {
                                    editedName = user.nama
                                    showEditNameDialog = true
                                },
                                enabled = !isUpdatingName
                            ) {
                                Text(
                                    text = "Ubah",
                                    color = TellmeSendGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        HorizontalDivider(
                            color = TellmeThemeColors.divider,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                        ProfileInfoRow(
                            icon = Icons.Rounded.AlternateEmail,
                            label = stringResource(id = R.string.my_profile_label_username),
                            value = user.username
                        )
                        HorizontalDivider(
                            color = TellmeThemeColors.divider,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                        ProfileInfoRow(
                            icon = Icons.Rounded.Email,
                            label = stringResource(id = R.string.my_profile_label_email),
                            value = user.email.ifBlank { "-" }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // One-Time Permanent PIN Card (Copy & Share only — no regenerate button)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${stringResource(id = R.string.my_profile_label_pin)} (Permanen)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = TellmeThemeColors.textSecondary
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(14.dp))
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 14.dp)
                            ) {
                                Text(
                                    text = user.pin,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 5.sp
                                    ),
                                    color = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.testTag("my_profile_pin_text")
                                )
                            }
                        }

                        if (localCopied) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(id = R.string.pin_copied_message),
                                style = MaterialTheme.typography.labelMedium,
                                color = TellmeSendGreen
                            )
                        }

                        if (!actionMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = actionMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = TellmeTealGreen
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    copyPinToClipboard(context, user.pin)
                                    localCopied = true
                                },
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("my_profile_copy_pin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Salin",
                                    color = TellmeThemeColors.accentDarkOrMint,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Button(
                                onClick = {
                                    sharePinIntent(context, user.username, user.pin)
                                },
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TellmeSendGreen,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .border(1.dp, TellmeGlassHighlight, RoundedCornerShape(24.dp))
                                    .testTag("my_profile_share_pin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Bagikan",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = { showLogoutConfirmDialog = true },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TellmeErrorRed.copy(alpha = 0.12f),
                        contentColor = TellmeErrorRed
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("logout_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = TellmeErrorRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(id = R.string.my_profile_logout),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = TellmeErrorRed
                    )
                }
            }
        }
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text(stringResource(id = R.string.my_profile_edit_name)) },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text(stringResource(id = R.string.my_profile_label_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = editedName.trim()
                        if (cleaned.isNotEmpty()) {
                            showEditNameDialog = false
                            onUpdateName(cleaned)
                        }
                    },
                    enabled = editedName.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen)
                ) {
                    Text("Simpan", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }

    if (showEditStatusDialog) {
        val statusPresets = listOf(
            "Ada di Tellme 💬",
            "Lagi sibuk 💼",
            "Santai ☕",
            "Di jalan 🚗",
            "Meeting 📊",
            "Jangan ganggu 🌙"
        )
        AlertDialog(
            onDismissRequest = { showEditStatusDialog = false },
            title = { Text(stringResource(id = R.string.status_info_edit_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editedStatus,
                        onValueChange = { editedStatus = it.take(140) },
                        label = { Text(stringResource(id = R.string.status_info_title)) },
                        placeholder = { Text(stringResource(id = R.string.status_info_placeholder)) },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_status_input")
                    )
                    Text(
                        text = "Pilihan cepat:",
                        style = MaterialTheme.typography.labelSmall,
                        color = TellmeThemeColors.textSecondary
                    )
                    statusPresets.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pair.forEach { preset ->
                                Surface(
                                    onClick = { editedStatus = preset },
                                    shape = RoundedCornerShape(12.dp),
                                    color = TellmeThemeColors.softMint,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(12.dp))
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = preset,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TellmeThemeColors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEditStatusDialog = false
                        onUpdateStatus(editedStatus.trim())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen),
                    modifier = Modifier.testTag("save_status_button")
                ) {
                    Text("Simpan", color = Color.White)
                }
            },
            dismissButton = {
                Row {
                    if (user.statusText.isNotBlank()) {
                        TextButton(
                            onClick = {
                                showEditStatusDialog = false
                                onUpdateStatus("")
                            }
                        ) {
                            Text("Kosongkan", color = TellmeErrorRed)
                        }
                    }
                    TextButton(onClick = { showEditStatusDialog = false }) {
                        Text(stringResource(id = R.string.confirm_cancel))
                    }
                }
            }
        )
    }

    if (showLogoutConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirmDialog = false },
            title = { Text(stringResource(id = R.string.logout_confirm_title)) },
            text = { Text(stringResource(id = R.string.logout_confirm_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutConfirmDialog = false
                        onLogoutClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed),
                    modifier = Modifier.testTag("logout_confirm_yes_button")
                ) {
                    Text(stringResource(id = R.string.confirm_yes), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLogoutConfirmDialog = false },
                    modifier = Modifier.testTag("logout_confirm_cancel_button")
                ) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }

    if (showOwnPhotoPreview) {
        OwnProfilePhotoPreviewDialog(
            user = user,
            onDismiss = { showOwnPhotoPreview = false },
            onChangePhotoClick = openPhotoPicker
        )
    }

    val pickedUri = pendingCropUri
    if (pickedUri != null) {
        ProfilePhotoEditorDialog(
            uri = pickedUri,
            onDismiss = { pendingCropUri = null },
            onConfirmUpload = { cropSquare, zoom, panX, panY ->
                pendingCropUri = null
                onChangePhoto(pickedUri, cropSquare, zoom, panX, panY)
            }
        )
    }
}

@Composable
private fun ProfileInfoRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = TellmeThemeColors.softMint,
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = TellmeThemeColors.accentDarkOrMint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TellmeThemeColors.textSecondary
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = TellmeThemeColors.textPrimary
            )
        }
    }
}
