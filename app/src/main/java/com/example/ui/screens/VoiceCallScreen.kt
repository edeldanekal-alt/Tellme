package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.SignalWifiStatusbarConnectedNoInternet4
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aistudio.tellme.kqmtxz.R
import com.example.data.VoipCallSession
import com.example.data.VoipCallStatus
import com.example.data.VoipCallType
import com.example.ui.components.TellmeUserAvatar
import com.example.ui.theme.TellmeDarkGreen
import com.example.ui.theme.TellmeErrorRed
import com.example.ui.theme.TellmeGlassHighlight
import com.example.ui.theme.TellmeSendGreen
import com.example.ui.theme.TellmeTealGreen
import com.example.voip.VoipNetworkQuality
import com.example.voip.WebRtcDebugInfo
import kotlinx.coroutines.delay
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class PipCorner {
    TOP_START,
    TOP_END,
    BOTTOM_START,
    BOTTOM_END
}

@Composable
fun VoiceCallScreen(
    session: VoipCallSession,
    myUid: String,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    eglContext: EglBase.Context? = null,
    localVideoTrack: VideoTrack? = null,
    remoteVideoTrack: VideoTrack? = null,
    iceConnected: Boolean = false,
    isCameraEnabled: Boolean = true,
    useFrontCamera: Boolean = true,
    isInPipMode: Boolean = false,
    networkQuality: VoipNetworkQuality = VoipNetworkQuality.GOOD,
    debugInfo: WebRtcDebugInfo = WebRtcDebugInfo(),
    onMinimizeToPip: () -> Unit = {},
    onAcceptCall: () -> Unit,
    onDeclineCall: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit = {},
    onFlipCamera: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isVideoCall = session.callType == VoipCallType.VIDEO
    val isIncoming = session.calleeUid == myUid && session.status == VoipCallStatus.RINGING
    val isCallerSide = myUid.isNotBlank() && session.callerUid == myUid
    val peerName = if (isCallerSide) {
        session.calleeName.ifBlank { session.calleeUid }
    } else {
        session.callerName.ifBlank { session.callerUid }
    }
    val peerFoto = if (isCallerSide) session.calleeFoto else session.callerFoto
    var showCallControls by remember(session.callId) { mutableStateOf(true) }
    var isLocalFullscreen by remember(session.callId) { mutableStateOf(false) }
    var pipCorner by remember(session.callId) { mutableStateOf(PipCorner.TOP_END) }
    var isDraggingPip by remember(session.callId) { mutableStateOf(false) }
    var dragPipOffset by remember(session.callId) { mutableStateOf(Offset.Zero) }
    var showHiddenDebugDialog by remember(session.callId) { mutableStateOf(false) }
    var secretTapCount by remember(session.callId) { mutableIntStateOf(0) }
    var lastSecretTapMs by remember(session.callId) { mutableStateOf(0L) }
    val onCenterSecretTap: () -> Unit = {
        val now = System.currentTimeMillis()
        if (now - lastSecretTapMs <= 1200L) {
            secretTapCount += 1
        } else {
            secretTapCount = 1
        }
        lastSecretTapMs = now
        if (secretTapCount >= 5) {
            secretTapCount = 0
            showHiddenDebugDialog = true
        }
    }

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
            String.format("%02d:%02d", mm, ss)
        }
        isIncoming && isVideoCall -> stringResource(id = R.string.voip_incoming_video_title)
        isIncoming -> stringResource(id = R.string.voip_incoming_title)
        session.isRinging -> "Berdering..."
        else -> "Menghubungi..."
    }

    val hasRemoteVideo = isVideoCall && remoteVideoTrack != null && eglContext != null
    val hasLocalVideo = isVideoCall && session.status == VoipCallStatus.CONNECTED &&
        isCameraEnabled && localVideoTrack != null && eglContext != null
    val hasFullscreenVideo = isVideoCall && (isLocalFullscreen || hasRemoteVideo)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF032C21), TellmeDarkGreen, Color(0xFF064036))
                )
            )
            .clickable(
                enabled = hasFullscreenVideo && !isInPipMode,
                onClick = { showCallControls = !showCallControls }
            )
            .testTag("voip_call_screen")
    ) {
        // Fullscreen Video Canvas: either remote peer (immediately on onTrack) or swapped local WebRTC video track
        if (!isInPipMode && isVideoCall && (session.status == VoipCallStatus.CONNECTED || hasRemoteVideo)) {
            if (isLocalFullscreen) {
                if (hasLocalVideo) {
                    WebRtcVideoSurface(
                        track = localVideoTrack,
                        eglContext = eglContext,
                        mirror = useFrontCamera,
                        isOverlay = false,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF041D16)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.VideocamOff,
                                contentDescription = "Kamera mati",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Kamera kamu dimatikan",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            } else if (hasRemoteVideo) {
                WebRtcVideoSurface(
                    track = remoteVideoTrack,
                    eglContext = eglContext,
                    mirror = false,
                    isOverlay = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("voip_remote_video")
                )
            }
            if (hasFullscreenVideo && showCallControls) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.42f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.52f)
                                )
                            )
                        )
                )
            }
        } else if (isInPipMode && hasRemoteVideo) {
            WebRtcVideoSurface(
                track = remoteVideoTrack,
                eglContext = eglContext,
                mirror = false,
                isOverlay = false,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("voip_remote_video")
            )
        }

        // Pure full-bleed video mode when inside Android System PiP
        if (isInPipMode) {
            if (!hasRemoteVideo) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isVideoCall && session.status == VoipCallStatus.CONNECTED) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(TellmeSendGreen.copy(alpha = 0.28f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = "On Progress...",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    } else {
                        TellmeUserAvatar(
                            photoUrl = peerFoto,
                            displayName = peerName,
                            size = 56.dp,
                            containerColor = TellmeTealGreen,
                            textColor = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = peerName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            return@Box
        }

        // Top Bar Minimize-to-PiP Button + Status Pill
        if (!hasFullscreenVideo || showCallControls) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 12.dp, end = 12.dp)
            ) {
                if (session.status == VoipCallStatus.CONNECTED) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.34f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .border(1.dp, TellmeGlassHighlight, CircleShape)
                    ) {
                        IconButton(
                            onClick = onMinimizeToPip,
                            modifier = Modifier.testTag("voip_pip_minimize_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = stringResource(id = R.string.voip_pip_cd),
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.align(Alignment.TopCenter),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Black.copy(alpha = 0.34f),
                        modifier = Modifier.border(1.dp, TellmeGlassHighlight, RoundedCornerShape(18.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isVideoCall) Icons.Rounded.Videocam else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color(0xFF6EE7B7),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isVideoCall) {
                                    "Tellme Video Call"
                                } else {
                                    "Tellme Voice Call (VoIP)"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                        }
                    }

                    if (hasFullscreenVideo) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isLocalFullscreen) "Kamu • $statusText" else "$peerName • $statusText",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Weak-network indicator pill (stays visible during call degradation without dropping call)
        if (session.status == VoipCallStatus.CONNECTED && networkQuality != VoipNetworkQuality.GOOD) {
            val weakLabel = if (networkQuality == VoipNetworkQuality.AUDIO_ONLY) {
                "Koneksi Lemah • Audio Saja"
            } else {
                "Koneksi Lemah"
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFD97706).copy(alpha = 0.92f),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = if (hasFullscreenVideo && showCallControls) 78.dp else 56.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .testTag("voip_weak_network_badge")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SignalWifiStatusbarConnectedNoInternet4,
                        contentDescription = weakLabel,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = weakLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            }
        }

        // Center content:
        // - Accepted video call waiting for remote track -> clean video placeholder (NO avatar!)
        // - Audio call or ringing call -> peer avatar + name + status
        if (!isVideoCall || (!isLocalFullscreen && !hasRemoteVideo)) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = onCenterSecretTap
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isVideoCall && session.status == VoipCallStatus.CONNECTED) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(132.dp)
                                .scale(ringScale)
                                .clip(CircleShape)
                                .background(TellmeSendGreen.copy(alpha = 0.20f))
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.34f))
                                .border(1.5.dp, TellmeGlassHighlight, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = "On Progress...",
                                tint = Color(0xFF6EE7B7),
                                modifier = Modifier.size(44.dp)
                            )
                        }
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
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "On Progress...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.testTag("voip_waiting_remote_video_text")
                    )
                } else {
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
            }
        }

        // Draggable, corner-snapping & tappable-to-swap Picture-in-Picture Preview for Video Calls
        if (isVideoCall && session.status == VoipCallStatus.CONNECTED) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                val density = LocalDensity.current
                val pipW = 112.dp
                val pipH = 158.dp
                val pipWPx = with(density) { pipW.toPx() }
                val pipHPx = with(density) { pipH.toPx() }
                val padHPx = with(density) { 14.dp.toPx() }
                val topSafePx = with(density) { 72.dp.toPx() }
                val bottomSafePx = with(density) { 126.dp.toPx() }
                val maxWPx = with(density) { maxWidth.toPx() }
                val maxHPx = with(density) { maxHeight.toPx() }

                val minX = padHPx
                val maxX = (maxWPx - pipWPx - padHPx).coerceAtLeast(minX)
                val minY = topSafePx
                val maxY = (maxHPx - pipHPx - bottomSafePx).coerceAtLeast(minY)

                val cornerTargets = remember(minX, maxX, minY, maxY) {
                    mapOf(
                        PipCorner.TOP_START to Offset(minX, minY),
                        PipCorner.TOP_END to Offset(maxX, minY),
                        PipCorner.BOTTOM_START to Offset(minX, maxY),
                        PipCorner.BOTTOM_END to Offset(maxX, maxY)
                    )
                }
                val targetCornerOffset = cornerTargets[pipCorner] ?: Offset(maxX, minY)
                val animatedCornerOffset by animateOffsetAsState(
                    targetValue = targetCornerOffset,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                    label = "voip_pip_snap"
                )
                val activeOffset = if (isDraggingPip) dragPipOffset else animatedCornerOffset

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .offset { IntOffset(activeOffset.x.roundToInt(), activeOffset.y.roundToInt()) }
                        .size(width = pipW, height = pipH)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.5.dp, TellmeGlassHighlight, RoundedCornerShape(18.dp))
                        .pointerInput(minX, maxX, minY, maxY) {
                            detectDragGestures(
                                onDragStart = {
                                    isDraggingPip = true
                                    dragPipOffset = animatedCornerOffset
                                },
                                onDragEnd = {
                                    val centerX = dragPipOffset.x
                                    val centerY = dragPipOffset.y
                                    val nearest = cornerTargets.minByOrNull { (_, pos) ->
                                        hypot(pos.x - centerX, pos.y - centerY)
                                    }?.key ?: PipCorner.TOP_END
                                    pipCorner = nearest
                                    isDraggingPip = false
                                },
                                onDragCancel = {
                                    isDraggingPip = false
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragPipOffset = Offset(
                                        x = (dragPipOffset.x + dragAmount.x).coerceIn(minX, maxX),
                                        y = (dragPipOffset.y + dragAmount.y).coerceIn(minY, maxY)
                                    )
                                }
                            )
                        }
                        .clickable { isLocalFullscreen = !isLocalFullscreen }
                        .testTag("voip_local_pip")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (!isLocalFullscreen) {
                            if (hasLocalVideo) {
                                WebRtcVideoSurface(
                                    track = localVideoTrack,
                                    eglContext = eglContext,
                                    mirror = useFrontCamera,
                                    isOverlay = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = Icons.Rounded.VideocamOff,
                                            contentDescription = "Kamera mati",
                                            tint = Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Kamera mati",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                            }
                        } else {
                            if (hasRemoteVideo) {
                                WebRtcVideoSurface(
                                    track = remoteVideoTrack,
                                    eglContext = eglContext,
                                    mirror = false,
                                    isOverlay = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(TellmeDarkGreen),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Videocam,
                                        contentDescription = "On Progress...",
                                        tint = Color(0xFF6EE7B7),
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }

                        // Subtle "Tukar" swap hint pill inside PIP
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.56f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = "Tukar tampilan video",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Tukar",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Call Controls (hidden only in immersive full-screen video toggle)
        if (!hasFullscreenVideo || showCallControls) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 24.dp),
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
                        icon = if (isVideoCall) Icons.Rounded.Videocam else Icons.Rounded.Call,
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
                        bgColor = if (isMuted) Color.White else Color.Black.copy(alpha = 0.36f),
                        iconTint = if (isMuted) TellmeDarkGreen else Color.White,
                        onClick = onToggleMute,
                        testTag = "voip_mute_button"
                    )
                    if (isVideoCall) {
                        CallCircleAction(
                            icon = if (isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = stringResource(id = R.string.voip_camera),
                            bgColor = if (!isCameraEnabled) Color.White else Color.Black.copy(alpha = 0.36f),
                            iconTint = if (!isCameraEnabled) TellmeDarkGreen else Color.White,
                            onClick = onToggleCamera,
                            testTag = "voip_camera_toggle_button"
                        )
                    }
                    CallCircleAction(
                        icon = Icons.Rounded.CallEnd,
                        label = stringResource(id = R.string.voip_end_call),
                        bgColor = TellmeErrorRed,
                        onClick = onEndCall,
                        testTag = "voip_end_button"
                    )
                    if (isVideoCall) {
                        CallCircleAction(
                            icon = Icons.Rounded.Cameraswitch,
                            label = stringResource(id = R.string.voip_flip_camera),
                            bgColor = Color.Black.copy(alpha = 0.36f),
                            iconTint = Color.White,
                            onClick = onFlipCamera,
                            testTag = "voip_flip_camera_button"
                        )
                    }
                    CallCircleAction(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        label = stringResource(id = R.string.voip_speaker),
                        bgColor = if (isSpeakerOn) Color.White else Color.Black.copy(alpha = 0.36f),
                        iconTint = if (isSpeakerOn) TellmeDarkGreen else Color.White,
                        onClick = onToggleSpeaker,
                        testTag = "voip_speaker_button"
                    )
                }
            }
        }
        }

        if (showHiddenDebugDialog) {
            val sdpAudioText = if (debugInfo.sdpHasAudio) "YA" else "TIDAK"
            val sdpVideoText = if (debugInfo.sdpHasVideo) "YA" else "TIDAK"
            val localAudioText = if (debugInfo.hasLocalAudio) "YA" else "TIDAK"
            val localVideoText = if (debugInfo.hasLocalVideo) "YA" else "TIDAK"
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showHiddenDebugDialog = false },
                title = {
                    Text(
                        text = "Debug Panggilan",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("PC: ${debugInfo.peerConnectionCount}", style = MaterialTheme.typography.bodyMedium)
                        Text("SDP: m=audio $sdpAudioText, m=video $sdpVideoText", style = MaterialTheme.typography.bodyMedium)
                        Text("ONTRACK: ${debugInfo.onTrackCount}", style = MaterialTheme.typography.bodyMedium)
                        Text("ICE: ${debugInfo.iceState}", style = MaterialTheme.typography.bodyMedium)
                        Text("TRACK: local audio $localAudioText, local video $localVideoText", style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(
                        onClick = { showHiddenDebugDialog = false },
                        modifier = Modifier.testTag("voip_debug_close_button")
                    ) {
                        Text("TUTUP", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}

@Composable
fun WebRtcVideoSurface(
    track: VideoTrack?,
    eglContext: EglBase.Context?,
    mirror: Boolean,
    modifier: Modifier = Modifier,
    isOverlay: Boolean = false
) {
    if (track == null || eglContext == null) return
    val context = LocalContext.current

    key(eglContext, isOverlay) {
        val renderer = remember(context, eglContext, isOverlay) {
            SurfaceViewRenderer(context).apply {
                init(eglContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                setZOrderOnTop(false)
                setZOrderMediaOverlay(isOverlay)
                setMirror(mirror)
            }
        }

        DisposableEffect(renderer, track) {
            runCatching {
                track.setEnabled(true)
                track.addSink(renderer)
                renderer.requestLayout()
            }
            onDispose {
                runCatching { track.removeSink(renderer) }
            }
        }

        DisposableEffect(renderer) {
            onDispose {
                runCatching { renderer.release() }
            }
        }

        AndroidView(
            factory = { renderer },
            update = { view ->
                view.setMirror(mirror)
            },
            modifier = modifier
        )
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
                .size(56.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White
        )
    }
}
