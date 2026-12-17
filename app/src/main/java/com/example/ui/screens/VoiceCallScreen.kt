package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.tellme.kqmtxz.R
import com.example.data.VoipCallSession
import com.example.data.VoipCallStatus
import com.example.ui.components.TellmeUserAvatar
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeTealGreen
import kotlinx.coroutines.delay

@Composable
fun VoiceCallScreen(
    session: VoipCallSession,
    myUid: String,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    onAcceptCall: () -> Unit,
    onDeclineCall: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isIncoming = session.calleeUid == myUid && session.status == VoipCallStatus.RINGING
    val peerName = session.peerName(myUid)
    val peerFoto = session.peerFoto(myUid)

    var connectedSeconds by remember(session.callId, session.status) { mutableIntStateOf(0) }
    LaunchedEffect(session.callId, session.status) {
        if (session.status == VoipCallStatus.CONNECTED) {
            while (true) {
                delay(1000L)
                connectedSeconds++
            }
        }
    }

    val pulse = rememberInfiniteTransition(label = "voip_pulse")
    val ringScale by pulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voip_ring_scale"
    )

    val statusText = when {
        session.status == VoipCallStatus.CONNECTED -> {
            val mm = connectedSeconds / 60
            val ss = connectedSeconds % 60
            String.format("%02d:%02d • Terenkripsi AES-256", mm, ss)
        }
        isIncoming -> stringResource(id = R.string.voip_incoming_title)
        else -> stringResource(id = R.string.voip_outgoing_status)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF032C21), TellmeDarkGreen, Color(0xFF064036))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
            .testTag("voip_call_screen")
    ) {
        // Encrypted VoIP Pill
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White.copy(alpha = 0.14f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
                .border(1.dp, TellmeGlassHighlight, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color(0xFF6EE7B7),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Tellme Voice Call (VoIP)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White
                )
            }
        }

        // Peer Avatar + Name + Status
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(154.dp)
                        .scale(if (session.status == VoipCallStatus.RINGING) ringScale else 1f)
                        .clip(CircleShape)
                        .background(TellmeSendGreen.copy(alpha = 0.22f))
                )
                TellmeUserAvatar(
                    photoUrl = peerFoto,
                    displayName = peerName,
                    size = 124.dp,
                    containerColor = TellmeTealGreen,
                    textColor = Color.White
                )
            }
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = peerName,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFA7F3D0)
            )
        }

        // Call Controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isIncoming) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallCircleAction(
                        icon = Icons.Rounded.CallEnd,
                        label = stringResource(id = R.string.voip_decline),
                        bgColor = TellmeErrorRed,
                        onClick = onDeclineCall,
                        testTag = "voip_decline_button"
                    )
                    CallCircleAction(
                        icon = Icons.Rounded.Call,
                        label = stringResource(id = R.string.voip_accept),
                        bgColor = TellmeSendGreen,
                        onClick = onAcceptCall,
                        testTag = "voip_accept_button"
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallCircleAction(
                        icon = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = stringResource(id = R.string.voip_mute),
                        bgColor = if (isMuted) Color.White else Color.White.copy(alpha = 0.2f),
                        iconTint = if (isMuted) TellmeDarkGreen else Color.White,
                        onClick = onToggleMute,
                        testTag = "voip_mute_button"
                    )
                    CallCircleAction(
                        icon = Icons.Rounded.CallEnd,
                        label = stringResource(id = R.string.voip_end_call),
                        bgColor = TellmeErrorRed,
                        onClick = onEndCall,
                        testTag = "voip_end_button"
                    )
                    CallCircleAction(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        label = stringResource(id = R.string.voip_speaker),
                        bgColor = if (isSpeakerOn) Color.White else Color.White.copy(alpha = 0.2f),
                        iconTint = if (isSpeakerOn) TellmeDarkGreen else Color.White,
                        onClick = onToggleSpeaker,
                        testTag = "voip_speaker_button"
                    )
                }
            }
        }
    }
}

@Composable
private fun CallCircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    bgColor: Color,
    iconTint: Color = Color.White,
    onClick: () -> Unit,
    testTag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = bgColor,
            shadowElevation = 6.dp,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White
        )
    }
}
