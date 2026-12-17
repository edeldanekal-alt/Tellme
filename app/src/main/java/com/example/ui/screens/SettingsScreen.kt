package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.tellme.kqmtxz.R
import com.example.data.AppThemeMode
import com.example.data.TellmeRingtone
import com.example.notifications.TellmeSoundPlayer
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeTealGreen
import com.example.ui.theme.TellmeThemeColors

@Composable
fun SettingsScreen(
    selectedRingtone: TellmeRingtone,
    themeMode: AppThemeMode,
    onSelectRingtone: (TellmeRingtone) -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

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
                // Theme Card: Default vs Dark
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
                                title = "Dark",
                                subtitle = "Mode Gelap",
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

                // Incoming Message Ringtone Card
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
                                        imageVector = Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = TellmeThemeColors.accentDarkOrMint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(id = R.string.settings_ringtone_title),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TellmeThemeColors.textPrimary
                                )
                                Text(
                                    text = stringResource(id = R.string.settings_ringtone_desc),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TellmeThemeColors.textSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        TellmeRingtone.entries.forEachIndexed { idx, ringtone ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = TellmeThemeColors.divider,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            }
                            val isSelected = selectedRingtone == ringtone
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        onSelectRingtone(ringtone)
                                        TellmeSoundPlayer.previewRingtone(context, ringtone)
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp)
                                    .testTag("ringtone_option_${ringtone.id}")
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        onSelectRingtone(ringtone)
                                        TellmeSoundPlayer.previewRingtone(context, ringtone)
                                    },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = TellmeSendGreen
                                    )
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ringtone.label,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = TellmeThemeColors.textPrimary
                                    )
                                    Text(
                                        text = ringtone.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TellmeThemeColors.textSecondary
                                    )
                                }
                                Icon(
                                    imageVector = if (ringtone == TellmeRingtone.SILENT) {
                                        Icons.Rounded.VolumeOff
                                    } else {
                                        Icons.Rounded.MusicNote
                                    },
                                    contentDescription = null,
                                    tint = if (isSelected) TellmeSendGreen else TellmeThemeColors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // About Card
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
                                        tint = TellmeTealGreen,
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
