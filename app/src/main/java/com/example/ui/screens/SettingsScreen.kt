package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.tellme.kqmtxz.R
import com.example.auth.findActivity
import com.example.data.AppLockConfig
import com.example.data.AppLockMode
import com.example.data.AppThemeMode
import androidx.compose.ui.text.style.TextAlign
import com.example.data.ChatBackgroundStyle
import com.example.data.CustomRingtoneItem
import com.example.data.DriveAuthOutcome
import com.example.data.GoogleDriveBackupHelper
import com.example.data.TellmeCrypto
import com.example.data.TellmeRingtone
import com.example.data.TellmeUser
import com.example.notifications.TellmeSoundPlayer
import com.example.ui.components.chatBackgroundDrawableRes
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeThemeColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PendingDriveAction {
    BACKUP,
    RESTORE
}

@Composable
fun SettingsScreen(
    selectedRingtone: TellmeRingtone,
    selectedCallRingtone: TellmeRingtone,
    customRingtones: List<CustomRingtoneItem> = emptyList(),
    selectedCustomMessageRingtoneId: String = "",
    selectedCustomCallRingtoneId: String = "",
    vibrateEnabled: Boolean = true,
    themeMode: AppThemeMode,
    chatBackground: ChatBackgroundStyle,
    sparkleModeEnabled: Boolean = false,
    appLockConfig: AppLockConfig,
    blockedUsers: List<TellmeUser>,
    isDriveBusy: Boolean,
    driveProgress: Float = 0f,
    driveProgressLabel: String = "",
    driveStatusMessage: String?,
    lastBackupMillis: Long,
    onSelectRingtone: (TellmeRingtone) -> Unit,
    onSelectCallRingtone: (TellmeRingtone) -> Unit,
    onSelectCustomMessageRingtone: (CustomRingtoneItem) -> Unit = {},
    onSelectCustomCallRingtone: (CustomRingtoneItem) -> Unit = {},
    onImportCustomRingtone: (Uri, Boolean) -> Unit = { _, _ -> },
    onDeleteCustomRingtone: (CustomRingtoneItem) -> Unit = {},
    onToggleVibrate: (Boolean) -> Unit = {},
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectChatBackground: (ChatBackgroundStyle) -> Unit,
    onToggleSparkleMode: (Boolean) -> Unit = {},
    onSaveAppLock: (AppLockMode, String) -> Unit,
    onDisableAppLock: () -> Unit,
    onRunDriveBackup: (String) -> Unit,
    onRunDriveRestore: (String) -> Unit,
    onDriveAuthError: (String) -> Unit,
    onUnblockUser: (TellmeUser) -> Unit,
    onBeforeExternalDriveAuth: () -> Unit = {},
    storageCacheBytes: Long = 0L,
    storageDbBytes: Long = 0L,
    isClearingCache: Boolean = false,
    onClearCache: () -> Unit = {},
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showAppLockSetupDialog by remember { mutableStateOf(false) }
    var showVerifyDisableLockDialog by remember { mutableStateOf(false) }
    var verifySecretInput by remember { mutableStateOf("") }
    var verifySecretError by remember { mutableStateOf<String?>(null) }
    var pendingDriveAction by remember { mutableStateOf<PendingDriveAction?>(null) }
    var lastDriveAccessToken by remember { mutableStateOf<String?>(null) }

    val customMsgRingtonePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportCustomRingtone(uri, false)
    }

    val customCallRingtonePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportCustomRingtone(uri, true)
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val action = pendingDriveAction
        pendingDriveAction = null
        val activity = context.findActivity()
        if (activity == null || action == null) return@rememberLauncherForActivityResult

        val tokenRes = GoogleDriveBackupHelper.extractAccessTokenFromIntent(activity, activityResult.data)
        tokenRes.fold(
            onSuccess = { token ->
                lastDriveAccessToken = token
                when (action) {
                    PendingDriveAction.BACKUP -> onRunDriveBackup(token)
                    PendingDriveAction.RESTORE -> onRunDriveRestore(token)
                }
            },
            onFailure = { err ->
                onDriveAuthError(err.message ?: "Izin Google Drive dibatalkan")
            }
        )
    }

    val startDriveFlow: (PendingDriveAction) -> Unit = { action ->
        val activity = context.findActivity()
        if (activity == null) {
            onDriveAuthError("Activity tidak tersedia untuk otorisasi Google Drive")
        } else {
            scope.launch {
                val res = GoogleDriveBackupHelper.requestDriveAuthorization(activity)
                res.fold(
                    onSuccess = { outcome ->
                        when (outcome) {
                            is DriveAuthOutcome.Authorized -> {
                                lastDriveAccessToken = outcome.accessToken
                                when (action) {
                                    PendingDriveAction.BACKUP -> onRunDriveBackup(outcome.accessToken)
                                    PendingDriveAction.RESTORE -> onRunDriveRestore(outcome.accessToken)
                                }
                            }
                            is DriveAuthOutcome.NeedsResolution -> {
                                pendingDriveAction = action
                                onBeforeExternalDriveAuth()
                                driveAuthLauncher.launch(
                                    IntentSenderRequest.Builder(outcome.pendingIntent.intentSender).build()
                                )
                            }
                        }
                    },
                    onFailure = { err ->
                        onDriveAuthError(
                            err.localizedMessage ?: "Gagal terhubung ke layanan otorisasi Google Drive"
                        )
                    }
                )
            }
        }
    }

    val reloginAndRetryDrive: (PendingDriveAction) -> Unit = { action ->
        val oldToken = lastDriveAccessToken
        lastDriveAccessToken = null
        scope.launch {
            GoogleDriveBackupHelper.clearAccessToken(context, oldToken)
            startDriveFlow(action)
        }
    }

    BackHandler(onBack = {
        TellmeSoundPlayer.stopPreview()
        onBackClick()
    })

    DisposableEffect(Unit) {
        onDispose { TellmeSoundPlayer.stopPreview() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TellmeThemeColors.listBgBrush)
            .navigationBarsPadding()
    ) {
        Surface(
            color = Color.Transparent,
            shadowElevation = 5.dp,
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
                    onClick = {
                        TellmeSoundPlayer.stopPreview()
                        onBackClick()
                    },
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(id = R.string.chat_back_cd),
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(id = R.string.settings_title),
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
                .padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 540.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Theme Card: Default vs Dark
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = stringResource(id = R.string.settings_theme_title),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = TellmeThemeColors.accentDarkOrMint
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ThemeOptionTile(
                                title = "Default",
                                subtitle = "Glass Green",
                                icon = Icons.Rounded.LightMode,
                                selected = themeMode == AppThemeMode.DEFAULT,
                                onClick = { onSelectThemeMode(AppThemeMode.DEFAULT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_default_option")
                            )
                            ThemeOptionTile(
                                title = "Dark Crystal",
                                subtitle = "Glossy Modern",
                                icon = Icons.Rounded.DarkMode,
                                selected = themeMode == AppThemeMode.DARK,
                                onClick = { onSelectThemeMode(AppThemeMode.DARK) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_dark_option")
                            )
                        }
                    }
                }

                // 1b. Chat Column Background Selector (Default + 5 Curated Non-Clashing Wallpapers)
                ChatBackgroundPickerCard(
                    selected = chatBackground,
                    onSelect = onSelectChatBackground
                )

                // 1c. Sparkle Mode ON/OFF toggle for frontpage twinkling stars
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                        .testTag("settings_sparkle_mode_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleSparkleMode(!sparkleModeEnabled) }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TellmeThemeColors.softMint,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (sparkleModeEnabled) TellmeSendGreen else TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(id = R.string.settings_sparkle_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TellmeThemeColors.textPrimary
                            )
                            Text(
                                text = stringResource(id = R.string.settings_sparkle_desc),
                                style = MaterialTheme.typography.labelMedium,
                                color = TellmeThemeColors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = sparkleModeEnabled,
                            onCheckedChange = onToggleSparkleMode,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = TellmeSendGreen
                            ),
                            modifier = Modifier.testTag("settings_sparkle_mode_switch")
                        )
                    }
                }

                // 2. App Lock Card (PIN 6 Digit / Password)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TellmeThemeColors.softMint,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = TellmeThemeColors.accentDarkOrMint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(id = R.string.settings_applock_title),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Text(
                                    text = if (appLockConfig.enabled) {
                                        "Aktif (${appLockConfig.mode.label})"
                                    } else {
                                        stringResource(id = R.string.settings_applock_desc)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (appLockConfig.enabled) TellmeSendGreen else TellmeThemeColors.textSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showAppLockSetupDialog = true },
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_applock_setup_button")
                            ) {
                                Text(
                                    text = if (appLockConfig.enabled) "Ubah PIN / Password" else "Aktifkan Kunci",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (appLockConfig.enabled) {
                                OutlinedButton(
                                    onClick = {
                                        verifySecretInput = ""
                                        verifySecretError = null
                                        showVerifyDisableLockDialog = true
                                    },
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_applock_disable_button")
                                ) {
                                    Text(
                                        text = "Matikan",
                                        color = TellmeErrorRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Google Drive Cloud Backup & Restore Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TellmeThemeColors.softMint,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        tint = TellmeThemeColors.accentDarkOrMint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(id = R.string.settings_backup_title),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Text(
                                    text = stringResource(id = R.string.settings_backup_desc),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                        }

                        if (lastBackupMillis > 0L) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val formattedDate = remember(lastBackupMillis) {
                                SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                                    .format(Date(lastBackupMillis))
                            }
                            Text(
                                text = "Backup terakhir: $formattedDate",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TellmeSendGreen
                            )
                        }

                        if (isDriveBusy || (driveProgress >= 1f && !driveStatusMessage.isNullOrBlank())) {
                            val targetProgress = if (driveProgress > 0f) driveProgress.coerceIn(0f, 1f) else 0.04f
                            val animatedProgress by animateFloatAsState(
                                targetValue = targetProgress,
                                animationSpec = tween(durationMillis = 220),
                                label = "drive_progress_anim"
                            )
                            val pct = (animatedProgress * 100f).toInt().coerceIn(0, 100)
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TellmeThemeColors.softMint.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_drive_progress_container")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = driveProgressLabel.ifBlank { "Memproses backup Google Drive…" },
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = TellmeThemeColors.textPrimary,
                                            maxLines = 1,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "$pct%",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = TellmeSendGreen,
                                            modifier = Modifier.testTag("settings_drive_progress_percent")
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { animatedProgress },
                                        color = TellmeSendGreen,
                                        trackColor = TellmeSendGreen.copy(alpha = 0.20f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .testTag("settings_drive_progress_bar")
                                    )
                                }
                            }
                        }

                        if (!driveStatusMessage.isNullOrBlank()) {
                            val isDriveError = driveStatusMessage.contains("403", ignoreCase = true) ||
                                driveStatusMessage.contains("Gagal", ignoreCase = true) ||
                                driveStatusMessage.contains("error", ignoreCase = true) ||
                                driveStatusMessage.contains("ditolak", ignoreCase = true) ||
                                driveStatusMessage.contains("kosong", ignoreCase = true)
                            val is403 = driveStatusMessage.contains("403", ignoreCase = true)
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDriveError) {
                                    TellmeErrorRed.copy(alpha = 0.12f)
                                } else {
                                    TellmeThemeColors.softMint
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isDriveError) {
                                            Modifier.border(
                                                1.dp,
                                                TellmeErrorRed.copy(alpha = 0.35f),
                                                RoundedCornerShape(12.dp)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = driveStatusMessage,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isDriveError) TellmeErrorRed else TellmeThemeColors.textPrimary
                                    )
                                    if (is403) {
                                        Text(
                                            text = "Pastikan Google Drive API aktif & SHA-1 APK terdaftar di OAuth Client Android (project tellme-a51e3).",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TellmeThemeColors.textSecondary
                                        )
                                    }
                                    if (isDriveError) {
                                        OutlinedButton(
                                            onClick = { reloginAndRetryDrive(PendingDriveAction.BACKUP) },
                                            enabled = !isDriveBusy,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("settings_drive_relogin_button")
                                        ) {
                                            Text(
                                                text = "Login ulang Google",
                                                color = TellmeErrorRed,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { startDriveFlow(PendingDriveAction.BACKUP) },
                                enabled = !isDriveBusy,
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = TellmeSendGreen),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_drive_backup_button")
                            ) {
                                if (isDriveBusy) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudUpload,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Backup", color = Color.White, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { startDriveFlow(PendingDriveAction.RESTORE) },
                                enabled = !isDriveBusy,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_drive_restore_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDownload,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Restore",
                                    color = TellmeThemeColors.accentDarkOrMint,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // 4. Incoming Message Ringtone Card (Compact Scrollable Square Grid + Custom Audio)
                RingtonePickerCard(
                    title = stringResource(id = R.string.settings_ringtone_title),
                    subtitle = "Geser untuk memilih • dukung MP3, OGG, WAV",
                    headerIcon = Icons.Rounded.NotificationsActive,
                    options = TellmeRingtone.MESSAGE_OPTIONS,
                    customOptions = remember(customRingtones) { customRingtones.filterNot { it.isForCall } },
                    selected = selectedRingtone,
                    selectedCustomId = selectedCustomMessageRingtoneId,
                    testTagPrefix = "ringtone_option",
                    onSelect = { ringtone ->
                        onSelectRingtone(ringtone)
                        TellmeSoundPlayer.previewRingtone(context, ringtone)
                    },
                    onSelectCustom = onSelectCustomMessageRingtone,
                    onAddCustomClick = {
                        customMsgRingtonePicker.launch(
                            arrayOf("audio/mpeg", "audio/mp3", "audio/ogg", "audio/wav", "audio/x-wav", "application/ogg")
                        )
                    },
                    onDeleteCustom = onDeleteCustomRingtone
                )

                // 5. Incoming Call Ringtone Card (Compact Scrollable Square Grid + Custom Audio)
                RingtonePickerCard(
                    title = stringResource(id = R.string.settings_call_ringtone_title),
                    subtitle = "Geser untuk memilih • dukung MP3, OGG, WAV",
                    headerIcon = Icons.Rounded.Call,
                    options = TellmeRingtone.CALL_OPTIONS,
                    customOptions = remember(customRingtones) { customRingtones.filter { it.isForCall } },
                    selected = selectedCallRingtone,
                    selectedCustomId = selectedCustomCallRingtoneId,
                    testTagPrefix = "call_ringtone_option",
                    onSelect = { ringtone ->
                        onSelectCallRingtone(ringtone)
                        TellmeSoundPlayer.previewRingtone(context, ringtone)
                    },
                    onSelectCustom = onSelectCustomCallRingtone,
                    onAddCustomClick = {
                        customCallRingtonePicker.launch(
                            arrayOf("audio/mpeg", "audio/mp3", "audio/ogg", "audio/wav", "audio/x-wav", "application/ogg")
                        )
                    },
                    onDeleteCustom = onDeleteCustomRingtone
                )

                // 5b. Notification Vibration Toggle + Battery Optimization Shortcut
                val powerManager = remember(context) {
                    context.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager
                }
                val isIgnoringBatteryOpt = remember(context, powerManager) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && powerManager != null) {
                        runCatching { powerManager.isIgnoringBatteryOptimizations(context.packageName) }
                            .getOrDefault(true)
                    } else {
                        true
                    }
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                        .testTag("settings_vibrate_card")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleVibrate(!vibrateEnabled) }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TellmeThemeColors.softMint,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Vibration,
                                        contentDescription = null,
                                        tint = if (vibrateEnabled) TellmeSendGreen else TellmeThemeColors.accentDarkOrMint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Getar Notifikasi",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Text(
                                    text = "Getarkan HP saat ada pesan, permintaan, atau panggilan masuk",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = vibrateEnabled,
                                onCheckedChange = onToggleVibrate,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = TellmeSendGreen
                                ),
                                modifier = Modifier.testTag("settings_vibrate_switch")
                            )
                        }

                        if (!isIgnoringBatteryOpt && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            HorizontalDivider(
                                color = TellmeThemeColors.divider,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BatteryChargingFull,
                                    contentDescription = null,
                                    tint = TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        val directIntent = Intent(
                                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                        val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        runCatching {
                                            context.startActivity(directIntent)
                                        }.onFailure {
                                            runCatching { context.startActivity(fallbackIntent) }
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_battery_optimization_button")
                                ) {
                                    Text(
                                        text = "Izinkan Tanpa Batas Baterai",
                                        color = TellmeThemeColors.accentDarkOrMint,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // 5c. Storage & Cache Manager ("Kelola Penyimpanan", max 20 MB media cache)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                        .testTag("settings_storage_card")
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TellmeThemeColors.softMint,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Storage,
                                        contentDescription = null,
                                        tint = TellmeThemeColors.accentDarkOrMint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Kelola Penyimpanan",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Text(
                                    text = "Cache media dibatasi otomatis maks 20 MB",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = TellmeThemeColors.softMint.copy(alpha = 0.65f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Ukuran Cache",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TellmeThemeColors.textSecondary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = com.example.data.TellmeMediaCacheManager.formatBytes(storageCacheBytes),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TellmeThemeColors.textPrimary,
                                        modifier = Modifier.testTag("settings_storage_cache_value")
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = TellmeThemeColors.softMint.copy(alpha = 0.65f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Data / Database",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TellmeThemeColors.textSecondary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = com.example.data.TellmeMediaCacheManager.formatBytes(storageDbBytes),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TellmeThemeColors.textPrimary,
                                        modifier = Modifier.testTag("settings_storage_db_value")
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onClearCache,
                            enabled = !isClearingCache,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_clear_cache_button")
                        ) {
                            if (isClearingCache) {
                                CircularProgressIndicator(
                                    color = TellmeSendGreen,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = null,
                                    tint = TellmeErrorRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Hapus Cache",
                                color = TellmeErrorRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 6. Blocked Users Management inside Settings (alongside Friends tab)
                if (blockedUsers.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = TellmeThemeColors.glassCard,
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, TellmeErrorRed.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Block,
                                    contentDescription = null,
                                    tint = TellmeErrorRed,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${stringResource(id = R.string.blocked_users_title)} (${blockedUsers.size})",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TellmeErrorRed
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            blockedUsers.forEachIndexed { idx, blocked ->
                                if (idx > 0) {
                                    HorizontalDivider(
                                        color = TellmeThemeColors.divider,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = blocked.username.ifBlank { blocked.nama },
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = TellmeThemeColors.textPrimary
                                        )
                                        Text(
                                            text = "Diblokir",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TellmeErrorRed
                                        )
                                    }
                                    TextButton(
                                        onClick = { onUnblockUser(blocked) },
                                        modifier = Modifier.testTag("settings_unblock_${blocked.username}")
                                    ) {
                                        Text(
                                            text = stringResource(id = R.string.unblock_user_action),
                                            color = TellmeSendGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 7. About Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = TellmeThemeColors.glassCard,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
                        .testTag("settings_about_card")
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = TellmeThemeColors.softMint,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = TellmeThemeColors.accentDarkOrMint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(id = R.string.settings_about_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = TellmeThemeColors.accentDarkOrMint
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = TellmeThemeColors.softMint.copy(alpha = 0.7f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(14.dp))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_dove_logo),
                                        contentDescription = null,
                                        tint = TellmeThemeColors.accentDarkOrMint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Tellme",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = TellmeThemeColors.textPrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(id = R.string.settings_about_body),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        lineHeight = 21.sp
                                    ),
                                    color = TellmeThemeColors.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAppLockSetupDialog) {
        AppLockSetupDialog(
            initialMode = appLockConfig.mode,
            onDismiss = { showAppLockSetupDialog = false },
            onConfirmSave = { mode, secret ->
                showAppLockSetupDialog = false
                onSaveAppLock(mode, secret)
            }
        )
    }

    if (showVerifyDisableLockDialog) {
        AlertDialog(
            onDismissRequest = { showVerifyDisableLockDialog = false },
            title = { Text("Nonaktifkan Kunci Aplikasi?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (appLockConfig.mode == AppLockMode.PIN_6) {
                            "Masukkan PIN 6 digit saat ini untuk menonaktifkan kunci:"
                        } else {
                            "Masukkan Password saat ini untuk menonaktifkan kunci:"
                        }
                    )
                    OutlinedTextField(
                        value = verifySecretInput,
                        onValueChange = {
                            verifySecretError = null
                            verifySecretInput = it
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text(appLockConfig.mode.label) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!verifySecretError.isNullOrBlank()) {
                        Text(
                            text = verifySecretError.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = TellmeErrorRed
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val valid = TellmeCrypto.verifyAppLockSecret(
                            salt = appLockConfig.salt,
                            candidate = verifySecretInput,
                            expectedHash = appLockConfig.secretHash
                        )
                        if (valid) {
                            showVerifyDisableLockDialog = false
                            onDisableAppLock()
                        } else {
                            verifySecretError = "PIN / Password salah"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TellmeErrorRed)
                ) {
                    Text("Matikan", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVerifyDisableLockDialog = false }) {
                    Text(stringResource(id = R.string.confirm_cancel))
                }
            }
        )
    }
}

@Composable
private fun RingtonePickerCard(
    title: String,
    subtitle: String,
    headerIcon: androidx.compose.ui.graphics.vector.ImageVector,
    options: List<TellmeRingtone>,
    customOptions: List<CustomRingtoneItem>,
    selected: TellmeRingtone,
    selectedCustomId: String,
    testTagPrefix: String,
    onSelect: (TellmeRingtone) -> Unit,
    onSelectCustom: (CustomRingtoneItem) -> Unit,
    onAddCustomClick: () -> Unit,
    onDeleteCustom: (CustomRingtoneItem) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = TellmeThemeColors.glassCard,
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TellmeThemeColors.softMint,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = headerIcon,
                            contentDescription = null,
                            tint = TellmeThemeColors.accentDarkOrMint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = TellmeThemeColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = TellmeThemeColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyHorizontalGrid(
                rows = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(186.dp)
                    .testTag("${testTagPrefix}_grid")
            ) {
                // First square tile: Add custom MP3/OGG/WAV from device
                item(key = "${testTagPrefix}_add_custom") {
                    Surface(
                        onClick = onAddCustomClick,
                        shape = RoundedCornerShape(14.dp),
                        color = TellmeThemeColors.softMint,
                        modifier = Modifier
                            .size(88.dp)
                            .border(1.5.dp, TellmeSendGreen.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                            .testTag("${testTagPrefix}_add_custom_btn")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(TellmeSendGreen)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Tambah Ringtone",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = "Tambah",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                ),
                                color = TellmeThemeColors.accentDarkOrMint,
                                maxLines = 1
                            )
                            Text(
                                text = "MP3/OGG",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = TellmeThemeColors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Custom imported ringtones
                items(customOptions, key = { "custom_${it.id}" }) { custom ->
                    val isSelected = selectedCustomId == custom.id
                    Box(modifier = Modifier.size(88.dp)) {
                        Surface(
                            onClick = { onSelectCustom(custom) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                TellmeSendGreen.copy(alpha = 0.18f)
                            } else {
                                TellmeThemeColors.softMint.copy(alpha = 0.55f)
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) TellmeSendGreen else TellmeThemeColors.borderGreen,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .testTag("${testTagPrefix}_custom_${custom.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = custom.name,
                                    tint = if (isSelected) TellmeSendGreen else TellmeThemeColors.accentDarkOrMint,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = custom.name,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp
                                    ),
                                    color = TellmeThemeColors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Compact delete trigger on top-right with accessible minimum touch area
                        Box(
                            contentAlignment = Alignment.TopEnd,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable { onDeleteCustom(custom) }
                                .padding(4.dp)
                                .testTag("${testTagPrefix}_delete_custom_${custom.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(TellmeErrorRed.copy(alpha = 0.88f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hapus Ringtone",
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp)
                                )
                            }
                        }
                    }
                }

                // Built-in ringtone square tiles
                items(options, key = { "${testTagPrefix}_${it.id}" }) { ringtone ->
                    val isSelected = selectedCustomId.isBlank() && selected == ringtone
                    Surface(
                        onClick = { onSelect(ringtone) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            TellmeSendGreen.copy(alpha = 0.18f)
                        } else {
                            TellmeThemeColors.softMint.copy(alpha = 0.45f)
                        },
                        modifier = Modifier
                            .size(88.dp)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) TellmeSendGreen else TellmeThemeColors.borderGreen,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .testTag("${testTagPrefix}_${ringtone.id}")
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Terpilih",
                                    tint = TellmeSendGreen,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                        .size(15.dp)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (ringtone == TellmeRingtone.SILENT) {
                                        Icons.Rounded.VolumeOff
                                    } else {
                                        Icons.Rounded.MusicNote
                                    },
                                    contentDescription = ringtone.label,
                                    tint = if (isSelected) TellmeSendGreen else TellmeThemeColors.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(5.dp))
                                Text(
                                    text = ringtone.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp
                                    ),
                                    color = TellmeThemeColors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) TellmeSendGreen.copy(alpha = 0.16f) else TellmeThemeColors.softMint.copy(alpha = 0.5f),
        modifier = modifier.border(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) TellmeSendGreen else TellmeThemeColors.borderGreen,
            shape = RoundedCornerShape(16.dp)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) TellmeSendGreen else TellmeThemeColors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = TellmeThemeColors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TellmeThemeColors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun ChatBackgroundPickerCard(
    selected: ChatBackgroundStyle,
    onSelect: (ChatBackgroundStyle) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = TellmeThemeColors.glassCard,
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, TellmeThemeColors.borderGreen, RoundedCornerShape(22.dp))
            .testTag("settings_chat_bg_card")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TellmeThemeColors.softMint,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = TellmeThemeColors.accentDarkOrMint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(id = R.string.settings_chat_bg_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TellmeThemeColors.textPrimary
                    )
                    Text(
                        text = stringResource(id = R.string.settings_chat_bg_desc),
                        style = MaterialTheme.typography.labelMedium,
                        color = TellmeThemeColors.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChatBackgroundStyle.entries.forEach { style ->
                    val isSelected = selected == style
                    val drawableRes = chatBackgroundDrawableRes(style)
                    Surface(
                        onClick = { onSelect(style) },
                        shape = RoundedCornerShape(16.dp),
                        color = TellmeThemeColors.softMint.copy(alpha = 0.65f),
                        modifier = Modifier
                            .width(114.dp)
                            .height(138.dp)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) TellmeSendGreen else TellmeThemeColors.borderGreen,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .testTag("chat_bg_option_${style.id}")
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (drawableRes != null) {
                                Image(
                                    painter = painterResource(id = drawableRes),
                                    contentDescription = style.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (style == ChatBackgroundStyle.PLAIN_WHITE) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.White)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(TellmeThemeColors.canvasBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = style.label,
                                        tint = TellmeThemeColors.accentDarkOrMint,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            // Mini simulated bubble preview so user sees text contrast directly
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = TellmeThemeColors.incomingBubble,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "Halo!",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = TellmeThemeColors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Terpilih",
                                    tint = TellmeSendGreen,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(20.dp)
                                        .background(Color.White, CircleShape)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.56f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
