package com.example.voip

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.aistudio.tellme.kqmtxz.BuildConfig
import com.aistudio.tellme.kqmtxz.R
import com.example.data.TellmeRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Modern P2P WebRTC calling engine (UDP + DTLS-SRTP).
 * - ICE order: HOST/LAN first -> STUN -> Metered TURN (primary from BuildConfig).
 * - OpenRelay TURN is backup-only (activated automatically if not connected after 10s).
 * - Auto ICE restart every 5s while CHECKING (max 2x).
 * - Trickle ICE candidates sent & observed in parallel over RTDB + Firestore, buffered until setRemoteDescription.
 * - Video codec priority: H.264 primary, VP8 fallback.
 * - Logging strictly to Firebase Crashlytics only (no UI logs).
 */
class TellmeWebRtcEngine(
    private val context: Context,
    private val repository: TellmeRepository
) {
    companion object {
        private const val TAG = "TellmeWebRTC"
        private const val AUDIO_TRACK_ID = "tellme_audio_0"
        private const val VIDEO_TRACK_ID = "tellme_video_0"
        private const val STREAM_ID = "tellme_stream_0"
        private const val MAX_AUTO_ICE_RESTARTS = 2
        private const val CHECKING_RESTART_DELAY_MS = 5_000L
        private const val BACKUP_TURN_FALLBACK_DELAY_MS = 10_000L
        private const val PLACEHOLDER_SECRET = "ISI_NANTI"

        val AUDIO_CODEC_PRIORITY = listOf("opus")
        // H.264 primary (hardware accelerated), VP8 fallback
        val VIDEO_CODEC_PRIORITY = listOf("H264", "VP8")

        val FREE_STUN_URLS = listOf(
            "stun:stun.l.google.com:19302",
            "stun:stun1.l.google.com:19302",
            "stun:stun2.l.google.com:19302",
            "stun:stun3.l.google.com:19302",
            "stun:stun4.l.google.com:19302",
            "stun:stun.cloudflare.com:3478",
            "stun:global.stun.twilio.com:3478"
        )

        val DEFAULT_METERED_TURN_URLS = listOf(
            "turn:a.relay.metered.ca:80",
            "turn:a.relay.metered.ca:443",
            "turns:a.relay.metered.ca:443?transport=tcp"
        )

        // Backup-only TURN fallback (NOT included in primary ICE server list)
        val BACKUP_OPENRELAY_TURN_URLS = listOf(
            "turn:openrelay.metered.ca:80",
            "turn:openrelay.metered.ca:443",
            "turn:openrelay.metered.ca:80?transport=tcp",
            "turn:openrelay.metered.ca:443?transport=tcp",
            "turns:openrelay.metered.ca:443?transport=tcp"
        )
        const val BACKUP_OPENRELAY_USERNAME = "8e24ff6222810b812dd4836c"
        const val BACKUP_OPENRELAY_CREDENTIAL = "/yxc6ZQnh1cG3882"

        internal data class TurnConfig(
            val urls: List<String>,
            val username: String,
            val credential: String,
            val hasValidCredentials: Boolean
        )

        /**
         * Resolves primary Metered TURN config from BuildConfig.
         * Leaves credentials unfilled when placeholder "ISI_NANTI" is still present.
         */
        internal fun resolvePrimaryTurnConfig(
            configuredUrlsRaw: String,
            configuredUsername: String,
            configuredCredential: String
        ): TurnConfig {
            val urls = configuredUrlsRaw.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .ifEmpty { DEFAULT_METERED_TURN_URLS }
            val user = configuredUsername.trim()
            val cred = configuredCredential.trim()
            val isConfigured = user.isNotBlank() &&
                cred.isNotBlank() &&
                !user.equals(PLACEHOLDER_SECRET, ignoreCase = true) &&
                !cred.equals(PLACEHOLDER_SECRET, ignoreCase = true)
            return TurnConfig(
                urls = urls,
                username = user,
                credential = cred,
                hasValidCredentials = isConfigured
            )
        }

        internal fun prioritizeSdpCodecs(
            sdp: String,
            mediaType: String,
            preferredCodecs: List<String>
        ): String {
            if (sdp.isBlank() || preferredCodecs.isEmpty()) return sdp
            val lineEnding = if (sdp.contains("\r\n")) "\r\n" else "\n"
            val lines = sdp.split(Regex("\r?\n")).toMutableList()
            val mLineIndex = lines.indexOfFirst { it.startsWith("m=$mediaType ") }
            if (mLineIndex < 0) return sdp

            val codecToPayloads = mutableMapOf<String, MutableList<String>>()
            val rtpmapRegex = Regex("^a=rtpmap:(\\d+)\\s+([^/\\s]+)/.*$", RegexOption.IGNORE_CASE)
            var idx = mLineIndex + 1
            while (idx < lines.size && !lines[idx].startsWith("m=")) {
                val match = rtpmapRegex.matchEntire(lines[idx])
                if (match != null) {
                    val pt = match.groupValues[1]
                    val name = match.groupValues[2].uppercase()
                    codecToPayloads.getOrPut(name) { mutableListOf() }.add(pt)
                }
                idx++
            }

            val mParts = lines[mLineIndex].split(" ").toMutableList()
            if (mParts.size <= 3) return sdp
            val header = mParts.subList(0, 3)
            val existingPayloads = mParts.subList(3, mParts.size)
            val ordered = mutableListOf<String>()

            preferredCodecs.forEach { codec ->
                val pts = codecToPayloads[codec.uppercase()].orEmpty()
                pts.forEach { pt ->
                    if (pt in existingPayloads && pt !in ordered) {
                        ordered.add(pt)
                    }
                }
            }
            existingPayloads.forEach { pt ->
                if (pt !in ordered) ordered.add(pt)
            }
            lines[mLineIndex] = (header + ordered).joinToString(" ")

            if (mediaType.equals("audio", ignoreCase = true)) {
                val opusPts = codecToPayloads["OPUS"].orEmpty()
                if (opusPts.isNotEmpty()) {
                    val opusPt = opusPts.first()
                    val fmtpPrefix = "a=fmtp:$opusPt "
                    val fmtpIndex = lines.indexOfFirst { it.startsWith(fmtpPrefix) }
                    if (fmtpIndex >= 0) {
                        var fmtp = lines[fmtpIndex]
                        if (!fmtp.contains("useinbandfec=")) fmtp += ";useinbandfec=1"
                        if (!fmtp.contains("usedtx=")) fmtp += ";usedtx=1"
                        if (!fmtp.contains("maxaveragebitrate=")) fmtp += ";maxaveragebitrate=32000"
                        lines[fmtpIndex] = fmtp
                    } else {
                        val rtpIdx = lines.indexOfFirst { it.startsWith("a=rtpmap:$opusPt ") }
                        if (rtpIdx >= 0) {
                            lines.add(rtpIdx + 1, "a=fmtp:$opusPt minptime=10;useinbandfec=1;usedtx=1;maxaveragebitrate=32000")
                        }
                    }
                }
            }

            return lines.joinToString(lineEnding)
        }
    }

    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var videoSource: VideoSource? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var audioTrack: AudioTrack? = null
    private var localVideoTrackInternal: VideoTrack? = null
    private var videoSender: RtpSender? = null

    private val _eglContext = MutableStateFlow<EglBase.Context?>(null)
    val eglContext: StateFlow<EglBase.Context?> = _eglContext.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private val _networkQuality = MutableStateFlow(VoipNetworkQuality.GOOD)
    val networkQuality: StateFlow<VoipNetworkQuality> = _networkQuality.asStateFlow()

    private val _iceConnected = MutableStateFlow(false)
    val iceConnected: StateFlow<Boolean> = _iceConnected.asStateFlow()

    @Volatile
    private var isRunning = false

    @Volatile
    private var isCallerRole = false

    @Volatile
    private var isVideoCallActive = false

    @Volatile
    private var userMuted = false

    @Volatile
    private var userCameraEnabled = true

    @Volatile
    private var autoPausedVideoForNetwork = false

    @Volatile
    private var activeCallId: String? = null

    @Volatile
    private var currentSpeakerOn = false

    private var audioFocusRequest: AudioFocusRequest? = null

    private var activeScope: CoroutineScope? = null
    private var offerObserverJob: Job? = null
    private var answerObserverJob: Job? = null
    private var iceObserverJob: Job? = null
    private var firestoreIceListener: ListenerRegistration? = null
    private var statsJob: Job? = null
    private var iceRestartJob: Job? = null
    private var checkingWatchdogJob: Job? = null
    private var backupTurnFallbackJob: Job? = null
    private val signalingExecutor = Executors.newSingleThreadExecutor()

    private val offerVersion = AtomicLong(0L)
    private val lastHandledOfferVersion = AtomicLong(0L)
    private val lastHandledAnswerVersion = AtomicLong(0L)
    private val iceRestartCount = AtomicInteger(0)
    private val usingBackupOpenRelay = AtomicBoolean(false)
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val seenCandidateKeys = mutableSetOf<String>()
    private val remoteDescSet = AtomicBoolean(false)
    private val isRestartingIce = AtomicBoolean(false)

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastNetworkId: String? = null

    private var prevPacketsLost: Long = 0L
    private var prevPacketsReceived: Long = 0L
    private var poorStreak = 0
    private var goodStreak = 0

    private fun logCrashlytics(message: String, error: Throwable? = null) {
        runCatching {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.log("TellmeWebRTC: $message")
            if (error != null) {
                crashlytics.recordException(error)
            }
        }
    }

    private fun firestoreOrNull(): FirebaseFirestore? {
        return runCatching {
            val app = FirebaseApp.getInstance()
            val dbId = context.getString(R.string.firestore_database_id).trim()
            if (dbId.isBlank()) {
                return null
            }
            FirebaseFirestore.getInstance(app, dbId)
        }.onFailure { err ->
            logCrashlytics("Firestore init unavailable: ${err.message}", err)
        }.getOrNull()
    }

    @Synchronized
    private fun ensureFactoryInitialized(): Pair<EglBase, PeerConnectionFactory>? {
        val existingEgl = eglBase
        val existingFactory = factory
        if (existingEgl != null && existingFactory != null) {
            return existingEgl to existingFactory
        }
        return runCatching {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
            val createdEgl = EglBase.create()
            val encoderFactory = DefaultVideoEncoderFactory(
                createdEgl.eglBaseContext,
                true,  // enableIntelVp8Encoder
                true   // enableH264HighProfile
            )
            val decoderFactory = DefaultVideoDecoderFactory(createdEgl.eglBaseContext)
            val useHwAec = runCatching { JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported() }
                .getOrDefault(false)
            val useHwNs = runCatching { JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported() }
                .getOrDefault(false)
            val audioDeviceModule = JavaAudioDeviceModule.builder(context.applicationContext)
                .setUseHardwareAcousticEchoCanceler(useHwAec)
                .setUseHardwareNoiseSuppressor(useHwNs)
                .setAudioRecordErrorCallback(object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                    override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                        Log.e(TAG, "AudioRecord init error: $errorMessage")
                        logCrashlytics("AudioRecord init error: $errorMessage")
                    }
                    override fun onWebRtcAudioRecordStartError(
                        errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                        errorMessage: String?
                    ) {
                        Log.e(TAG, "AudioRecord start error ($errorCode): $errorMessage")
                        logCrashlytics("AudioRecord start error ($errorCode): $errorMessage")
                    }
                    override fun onWebRtcAudioRecordError(errorMessage: String?) {
                        Log.e(TAG, "AudioRecord error: $errorMessage")
                        logCrashlytics("AudioRecord error: $errorMessage")
                    }
                })
                .setAudioTrackErrorCallback(object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                    override fun onWebRtcAudioTrackInitError(errorMessage: String?) {
                        Log.e(TAG, "AudioTrack init error: $errorMessage")
                        logCrashlytics("AudioTrack init error: $errorMessage")
                    }
                    override fun onWebRtcAudioTrackStartError(
                        errorCode: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                        errorMessage: String?
                    ) {
                        Log.e(TAG, "AudioTrack start error ($errorCode): $errorMessage")
                        logCrashlytics("AudioTrack start error ($errorCode): $errorMessage")
                    }
                    override fun onWebRtcAudioTrackError(errorMessage: String?) {
                        Log.e(TAG, "AudioTrack error: $errorMessage")
                        logCrashlytics("AudioTrack error: $errorMessage")
                    }
                })
                .createAudioDeviceModule()
            val createdFactory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(audioDeviceModule)
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
            audioDeviceModule.release()

            eglBase = createdEgl
            factory = createdFactory
            _eglContext.value = createdEgl.eglBaseContext
            createdEgl to createdFactory
        }.onFailure { err ->
            logCrashlytics("PeerConnectionFactory init failed: ${err.message}", err)
        }.getOrNull()
    }

    fun warmUp() {
        signalingExecutor.execute {
            ensureFactoryInitialized()
        }
    }

    /**
     * ICE server ordering:
     * 1. HOST/LAN candidates (gathered first automatically with iceTransportsType = ALL).
     * 2. STUN servers (server-reflexive direct P2P).
     * 3. Primary TURN (Metered via BuildConfig — skipped if placeholder ISI_NANTI is not replaced).
     * 4. Backup TURN (OpenRelay) ONLY when includeBackupOpenRelay == true (10s unconnected fallback).
     */
    private fun buildIceServers(includeBackupOpenRelay: Boolean): List<PeerConnection.IceServer> {
        val servers = mutableListOf<PeerConnection.IceServer>()

        // 1. STUN servers (after local HOST/LAN)
        FREE_STUN_URLS.forEach { stunUrl ->
            servers.add(PeerConnection.IceServer.builder(stunUrl).createIceServer())
        }

        // 2. Primary TURN: Metered from BuildConfig
        val primaryTurn = resolvePrimaryTurnConfig(
            configuredUrlsRaw = runCatching { BuildConfig.TURN_URLS }.getOrNull().orEmpty(),
            configuredUsername = runCatching { BuildConfig.TURN_USERNAME }.getOrNull().orEmpty(),
            configuredCredential = runCatching { BuildConfig.TURN_CREDENTIAL }.getOrNull().orEmpty()
        )
        if (primaryTurn.hasValidCredentials) {
            primaryTurn.urls.forEach { turnUrl ->
                servers.add(
                    PeerConnection.IceServer.builder(turnUrl)
                        .setUsername(primaryTurn.username)
                        .setPassword(primaryTurn.credential)
                        .createIceServer()
                )
            }
            logCrashlytics("Configured STUN(${FREE_STUN_URLS.size}) + Metered TURN(${primaryTurn.urls.size})")
        } else {
            logCrashlytics("Metered TURN credentials placeholder active — using HOST/LAN + STUN first")
        }

        // 3. Backup-only OpenRelay TURN (activated only on 10s fallback)
        if (includeBackupOpenRelay) {
            BACKUP_OPENRELAY_TURN_URLS.forEach { backupUrl ->
                servers.add(
                    PeerConnection.IceServer.builder(backupUrl)
                        .setUsername(BACKUP_OPENRELAY_USERNAME)
                        .setPassword(BACKUP_OPENRELAY_CREDENTIAL)
                        .createIceServer()
                )
            }
            logCrashlytics("Backup OpenRelay TURN appended (${BACKUP_OPENRELAY_TURN_URLS.size})")
        }

        return servers
    }

    private fun buildRtcConfig(includeBackupOpenRelay: Boolean): PeerConnection.RTCConfiguration {
        return PeerConnection.RTCConfiguration(buildIceServers(includeBackupOpenRelay)).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            candidateNetworkPolicy = PeerConnection.CandidateNetworkPolicy.ALL
            iceCandidatePoolSize = 4
            keyType = PeerConnection.KeyType.ECDSA
        }
    }

    fun start(
        scope: CoroutineScope,
        callId: String,
        isCaller: Boolean,
        isVideoCall: Boolean,
        speakerOn: Boolean = false,
        useFrontCamera: Boolean = true,
        isMuted: Boolean = false,
        isCameraEnabled: Boolean = true
    ) {
        if (isRunning && activeCallId == callId) return
        stop()

        val initialized = ensureFactoryInitialized() ?: return
        val activeEgl = initialized.first
        val activeFactory = initialized.second

        activeCallId = callId
        activeScope = scope
        isCallerRole = isCaller
        isVideoCallActive = isVideoCall
        userMuted = isMuted
        userCameraEnabled = isCameraEnabled
        autoPausedVideoForNetwork = false
        offerVersion.set(0L)
        lastHandledOfferVersion.set(0L)
        lastHandledAnswerVersion.set(0L)
        iceRestartCount.set(0)
        usingBackupOpenRelay.set(false)
        synchronized(pendingRemoteCandidates) { pendingRemoteCandidates.clear() }
        synchronized(seenCandidateKeys) { seenCandidateKeys.clear() }
        remoteDescSet.set(false)
        isRestartingIce.set(false)
        prevPacketsLost = 0L
        prevPacketsReceived = 0L
        poorStreak = 0
        goodStreak = 0
        _networkQuality.value = VoipNetworkQuality.GOOD
        _iceConnected.value = false
        isRunning = true

        currentSpeakerOn = speakerOn || isVideoCall
        configureAudioRouting(currentSpeakerOn)

        val rtcConfig = buildRtcConfig(includeBackupOpenRelay = false)

        val pc = activeFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {
                logCrashlytics("signalingState=$state callId=$callId")
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                Log.d(TAG, "iceConnectionState=$state callId=$callId isCaller=$isCallerRole")
                logCrashlytics("iceConnectionState=$state callId=$callId backupOpenRelay=${usingBackupOpenRelay.get()}")
                when (state) {
                    PeerConnection.IceConnectionState.CHECKING -> {
                        scheduleCheckingWatchdog(callId)
                        scheduleBackupOpenRelayFallback(callId)
                    }
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        checkingWatchdogJob?.cancel()
                        checkingWatchdogJob = null
                        backupTurnFallbackJob?.cancel()
                        backupTurnFallbackJob = null
                        iceRestartCount.set(0)
                        _iceConnected.value = true
                        isRestartingIce.set(false)
                        if (poorStreak == 0) _networkQuality.value = VoipNetworkQuality.GOOD
                        // Re-apply audio routing & ensure all local/remote tracks are enabled
                        configureAudioRouting(currentSpeakerOn)
                        if (!userMuted) {
                            runCatching { audioTrack?.setEnabled(true) }
                        }
                        if (isVideoCallActive && userCameraEnabled && !autoPausedVideoForNetwork) {
                            runCatching { localVideoTrackInternal?.setEnabled(true) }
                        }
                        syncRemoteTracks(peerConnection)
                        if (isVideoCallActive) {
                            applyVideoQualityParams(scaleDown = 1.0, maxFps = 24, maxBitrateBps = 900_000, minBitrateBps = 150_000)
                        }
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        _networkQuality.value = VoipNetworkQuality.WEAK
                        if (isCallerRole && iceRestartCount.get() < MAX_AUTO_ICE_RESTARTS) {
                            scheduleIceRestart(delayMs = 1_200L, countAsAutoRestart = true)
                        }
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        checkingWatchdogJob?.cancel()
                        checkingWatchdogJob = null
                        _iceConnected.value = false
                        _networkQuality.value = VoipNetworkQuality.WEAK
                        if (!usingBackupOpenRelay.get()) {
                            activateBackupOpenRelayFallback(callId)
                        } else if (isCallerRole && iceRestartCount.get() < MAX_AUTO_ICE_RESTARTS) {
                            scheduleIceRestart(delayMs = 300L, countAsAutoRestart = true)
                        }
                    }
                    PeerConnection.IceConnectionState.CLOSED -> {
                        checkingWatchdogJob?.cancel()
                        checkingWatchdogJob = null
                        backupTurnFallbackJob?.cancel()
                        backupTurnFallbackJob = null
                        _iceConnected.value = false
                    }
                    else -> Unit
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                logCrashlytics("iceGatheringState=$state callId=$callId")
            }

            override fun onIceCandidate(candidate: IceCandidate?) {
                // Trickle ICE: send every candidate immediately without waiting for COMPLETE
                if (candidate == null || !isRunning) return
                repository.pushIceCandidate(
                    callId = callId,
                    isCaller = isCallerRole,
                    sdpMid = candidate.sdpMid,
                    sdpMLineIndex = candidate.sdpMLineIndex,
                    candidate = candidate.sdp
                )
                pushIceCandidateToFirestore(
                    callId = callId,
                    isCaller = isCallerRole,
                    sdpMid = candidate.sdpMid,
                    sdpMLineIndex = candidate.sdpMLineIndex,
                    candidate = candidate.sdp
                )
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

            override fun onAddStream(stream: MediaStream?) = Unit

            override fun onRemoveStream(stream: MediaStream?) = Unit

            override fun onDataChannel(channel: DataChannel?) = Unit

            override fun onRenegotiationNeeded() = Unit

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track() ?: return
                handleRemoteTrackReceived(callId, track, source = "onAddTrack")
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track() ?: return
                handleRemoteTrackReceived(callId, track, source = "onTrack")
            }
        })

        if (pc == null) {
            logCrashlytics("createPeerConnection returned null callId=$callId")
            stop()
            return
        }
        peerConnection = pc

        // 1. ALWAYS add local AUDIO track BEFORE createOffer / createAnswer (when RECORD_AUDIO is granted)
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudioPermission) {
            val audioConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            }
            val aSource = activeFactory.createAudioSource(audioConstraints)
            val aTrack = activeFactory.createAudioTrack(AUDIO_TRACK_ID, aSource).apply {
                setEnabled(!userMuted)
            }
            audioSource = aSource
            audioTrack = aTrack
            pc.addTrack(aTrack, listOf(STREAM_ID))
            Log.d(TAG, "LOCAL_TRACK_ADDED_AUDIO callId=$callId isCaller=$isCaller enabled=${aTrack.enabled()}")
            logCrashlytics("LOCAL_TRACK_ADDED_AUDIO callId=$callId isCaller=$isCaller enabled=${aTrack.enabled()}")
        } else {
            Log.e(TAG, "RECORD_AUDIO permission NOT granted before addTrack callId=$callId")
            logCrashlytics("RECORD_AUDIO permission missing callId=$callId")
        }

        // 2. For VIDEO CALL ONLY: ALWAYS add local VIDEO track BEFORE createOffer / createAnswer
        if (isVideoCall) {
            val hasCameraPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            val capturer = if (hasCameraPermission) {
                runCatching { createCameraCapturer(useFrontCamera) }.getOrNull()
            } else {
                Log.e(TAG, "CAMERA permission NOT granted before addTrack callId=$callId")
                null
            }
            if (capturer != null) {
                val attached = runCatching {
                    val vSource = activeFactory.createVideoSource(capturer.isScreencast)
                    val helper = SurfaceTextureHelper.create("TellmeCaptureThread", activeEgl.eglBaseContext)
                    capturer.initialize(helper, context.applicationContext, vSource.capturerObserver)
                    runCatching { capturer.startCapture(640, 480, 24) }
                        .onFailure {
                            logCrashlytics("480p capture failed, fallback 480x360@20: ${it.message}", it)
                            runCatching { capturer.startCapture(480, 360, 20) }
                        }
                    val vTrack = activeFactory.createVideoTrack(VIDEO_TRACK_ID, vSource).apply {
                        setEnabled(userCameraEnabled)
                    }
                    videoCapturer = capturer
                    surfaceTextureHelper = helper
                    videoSource = vSource
                    localVideoTrackInternal = vTrack
                    _localVideoTrack.value = vTrack
                    videoSender = pc.addTrack(vTrack, listOf(STREAM_ID))
                    Log.d(TAG, "LOCAL_TRACK_ADDED_VIDEO callId=$callId isCaller=$isCaller enabled=${vTrack.enabled()}")
                    logCrashlytics("LOCAL_TRACK_ADDED_VIDEO callId=$callId isCaller=$isCaller enabled=${vTrack.enabled()}")
                }.onFailure { err ->
                    Log.e(TAG, "Local video setup failed callId=$callId: ${err.message}", err)
                    logCrashlytics("Local video setup failed: ${err.message}", err)
                }.isSuccess
                if (!attached) {
                    runCatching {
                        pc.addTransceiver(
                            MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
                        )
                    }
                }
            } else {
                logCrashlytics("No camera capturer available — adding recvonly video transceiver")
                runCatching {
                    pc.addTransceiver(
                        MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                        RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
                    )
                }
            }
        }

        // Enforce SEND_RECV direction on all active media transceivers before SDP creation
        ensureTransceiversSendRecv(pc)

        startSignalingObservers(scope, callId)
        startFirestoreIceObserver(callId)
        registerNetworkSwitchCallback()
        startAdaptiveStatsMonitor(scope)
        // Start 10s fallback timer immediately upon call start in case ICE never enters CONNECTED
        scheduleBackupOpenRelayFallback(callId)

        if (isCaller) {
            signalingExecutor.execute {
                if (isRunning && activeCallId == callId) {
                    createAndSendOffer(iceRestart = false)
                }
            }
        }
    }

    private fun handleRemoteTrackReceived(callId: String, track: MediaStreamTrack, source: String) {
        when {
            track is VideoTrack || track.kind() == MediaStreamTrack.VIDEO_TRACK_KIND -> {
                val vTrack = track as? VideoTrack ?: return
                runCatching { vTrack.setEnabled(true) }
                _remoteVideoTrack.value = vTrack
                Log.d(TAG, "ON_TRACK_RECEIVED_VIDEO callId=$callId source=$source trackId=${vTrack.id()} isCaller=$isCallerRole")
                logCrashlytics("ON_TRACK_RECEIVED_VIDEO callId=$callId source=$source")
            }
            track is AudioTrack || track.kind() == MediaStreamTrack.AUDIO_TRACK_KIND -> {
                val aTrack = track as? AudioTrack ?: return
                runCatching { aTrack.setEnabled(true) }
                configureAudioRouting(currentSpeakerOn)
                Log.d(TAG, "ON_TRACK_RECEIVED_AUDIO callId=$callId source=$source trackId=${aTrack.id()} isCaller=$isCallerRole")
                logCrashlytics("ON_TRACK_RECEIVED_AUDIO callId=$callId source=$source")
            }
        }
    }

    private fun ensureTransceiversSendRecv(pc: PeerConnection) {
        runCatching {
            pc.transceivers.forEach { tr ->
                val mediaType = tr.mediaType
                val hasLocalSenderTrack = tr.sender?.track() != null
                if ((mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO && hasLocalSenderTrack) ||
                    (isVideoCallActive && mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO && hasLocalSenderTrack)
                ) {
                    if (tr.direction != RtpTransceiver.RtpTransceiverDirection.SEND_RECV) {
                        tr.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
                    }
                }
            }
        }
    }

    private fun handleIncomingRemoteCandidate(sdpMid: String, sdpMLineIndex: Int, candidateSdp: String) {
        if (candidateSdp.isBlank()) return
        val fingerprint = "$sdpMid|$sdpMLineIndex|$candidateSdp"
        synchronized(seenCandidateKeys) {
            if (!seenCandidateKeys.add(fingerprint)) return
        }
        val candidate = IceCandidate(sdpMid, sdpMLineIndex, candidateSdp)
        signalingExecutor.execute {
            if (!isRunning) return@execute
            if (remoteDescSet.get()) {
                runCatching { peerConnection?.addIceCandidate(candidate) }
                    .onFailure { err -> logCrashlytics("addIceCandidate failed: ${err.message}", err) }
            } else {
                // Buffer remote candidates arriving before setRemoteDescription
                synchronized(pendingRemoteCandidates) {
                    pendingRemoteCandidates.add(candidate)
                }
            }
        }
    }

    private fun pushIceCandidateToFirestore(
        callId: String,
        isCaller: Boolean,
        sdpMid: String?,
        sdpMLineIndex: Int,
        candidate: String,
        attempt: Int = 0
    ) {
        val fs = firestoreOrNull() ?: return
        // Caller ALWAYS sends to callerCandidates; Callee ALWAYS sends to calleeCandidates
        val bucket = if (isCaller) "callerCandidates" else "calleeCandidates"
        val doc = hashMapOf<String, Any>(
            "sdpMid" to (sdpMid ?: ""),
            "sdpMLineIndex" to sdpMLineIndex,
            "candidate" to candidate,
            "createdAt" to System.currentTimeMillis()
        )
        runCatching {
            fs.collection("calls")
                .document(callId)
                .collection(bucket)
                .add(doc)
                .addOnFailureListener { err ->
                    val isPerm = err.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true
                    if (isPerm && attempt < 3 && isRunning && activeCallId == callId) {
                        val backoffMs = (attempt + 1) * 450L
                        activeScope?.launch(Dispatchers.IO) {
                            delay(backoffMs)
                            if (isRunning && activeCallId == callId) {
                                pushIceCandidateToFirestore(callId, isCaller, sdpMid, sdpMLineIndex, candidate, attempt + 1)
                            }
                        }
                    } else {
                        logCrashlytics("Firestore pushIceCandidate failed ($bucket): ${err.message}", err)
                    }
                }
        }.onFailure { err ->
            logCrashlytics("Firestore pushIceCandidate exception: ${err.message}", err)
        }
    }

    private fun startFirestoreIceObserver(callId: String, attempt: Int = 0) {
        firestoreIceListener?.remove()
        firestoreIceListener = null
        val fs = firestoreOrNull() ?: return
        // Callee ALWAYS listens to callerCandidates; Caller ALWAYS listens to calleeCandidates
        val bucket = if (!isCallerRole) "callerCandidates" else "calleeCandidates"
        runCatching {
            firestoreIceListener = fs.collection("calls")
                .document(callId)
                .collection(bucket)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        val isPerm = error.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
                        if (isPerm && attempt < 4 && isRunning && activeCallId == callId) {
                            val backoffMs = (attempt + 1) * 450L
                            firestoreIceListener?.remove()
                            firestoreIceListener = null
                            activeScope?.launch(Dispatchers.IO) {
                                delay(backoffMs)
                                if (isRunning && activeCallId == callId) {
                                    startFirestoreIceObserver(callId, attempt + 1)
                                }
                            }
                        } else {
                            logCrashlytics("Firestore ICE observer error ($bucket): ${error.message}", error)
                        }
                        return@addSnapshotListener
                    }
                    if (!isRunning || activeCallId != callId || snapshot == null) return@addSnapshotListener
                    for (change in snapshot.documentChanges) {
                        if (change.type == DocumentChange.Type.ADDED) {
                            val d = change.document
                            val sdpMid = d.getString("sdpMid").orEmpty()
                            val idx = (d.getLong("sdpMLineIndex") ?: 0L).toInt()
                            val cand = d.getString("candidate").orEmpty()
                            handleIncomingRemoteCandidate(sdpMid, idx, cand)
                        }
                    }
                }
        }.onFailure { err ->
            logCrashlytics("Firestore ICE listener setup failed: ${err.message}", err)
        }
    }

    private fun startSignalingObservers(scope: CoroutineScope, callId: String) {
        iceObserverJob = scope.launch(Dispatchers.IO) {
            repository.observeIceCandidates(callId = callId, fromCaller = !isCallerRole).collect { ice ->
                if (!isRunning || activeCallId != callId) return@collect
                handleIncomingRemoteCandidate(ice.sdpMid, ice.sdpMLineIndex, ice.candidate)
            }
        }

        if (isCallerRole) {
            answerObserverJob = scope.launch(Dispatchers.IO) {
                repository.observeCallAnswer(callId).collect { answer ->
                    if (!isRunning || activeCallId != callId) return@collect
                    if (answer.version <= lastHandledAnswerVersion.get()) return@collect
                    lastHandledAnswerVersion.set(answer.version)
                    signalingExecutor.execute {
                        if (isRunning && activeCallId == callId) {
                            handleRemoteAnswer(answer.sdp)
                        }
                    }
                }
            }
        } else {
            offerObserverJob = scope.launch(Dispatchers.IO) {
                repository.observeCallOffer(callId).collect { offer ->
                    if (!isRunning || activeCallId != callId) return@collect
                    if (offer.version <= lastHandledOfferVersion.get()) return@collect
                    lastHandledOfferVersion.set(offer.version)
                    signalingExecutor.execute {
                        if (isRunning && activeCallId == callId) {
                            handleRemoteOfferAndSendAnswer(offer.sdp, offer.version)
                        }
                    }
                }
            }
        }
    }

    private fun createAndSendOffer(iceRestart: Boolean) {
        val pc = peerConnection ?: return
        val callId = activeCallId ?: return
        ensureTransceiversSendRecv(pc)
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCallActive) "true" else "false"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null || !isRunning) return
                var tuned = prioritizeSdpCodecs(desc.description, "audio", AUDIO_CODEC_PRIORITY)
                if (isVideoCallActive) {
                    tuned = prioritizeSdpCodecs(tuned, "video", VIDEO_CODEC_PRIORITY)
                }
                val hasAudio = tuned.contains("\nm=audio ") || tuned.startsWith("m=audio ")
                val hasVideo = tuned.contains("\nm=video ") || tuned.startsWith("m=video ")
                Log.d(TAG, "Offer created callId=$callId hasAudio=$hasAudio hasVideo=$hasVideo iceRestart=$iceRestart")
                val finalDesc = SessionDescription(desc.type, tuned)
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        val ver = offerVersion.incrementAndGet()
                        activeScope?.launch(Dispatchers.IO) {
                            repository.saveCallOffer(
                                callId = callId,
                                type = finalDesc.type.canonicalForm(),
                                sdp = finalDesc.description,
                                version = ver
                            )
                        }
                    }

                    override fun onSetFailure(error: String?) {
                        Log.e(TAG, "setLocalDescription(offer) failed: $error")
                        logCrashlytics("setLocalDescription(offer) failed: $error")
                    }
                }, finalDesc)
            }

            override fun onCreateFailure(error: String?) {
                Log.e(TAG, "createOffer failed (iceRestart=$iceRestart): $error")
                logCrashlytics("createOffer failed (iceRestart=$iceRestart): $error")
                isRestartingIce.set(false)
            }
        }, constraints)
    }

    private fun handleRemoteOfferAndSendAnswer(rawSdp: String, version: Long) {
        val pc = peerConnection ?: return
        val callId = activeCallId ?: return
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, rawSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescSet.set(true)
                drainPendingCandidates()
                // Guarantee our pre-added local tracks are matched as SEND_RECV BEFORE createAnswer
                ensureTransceiversSendRecv(pc)
                syncRemoteTracks(pc)
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCallActive) "true" else "false"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (desc == null || !isRunning) return
                        var tuned = prioritizeSdpCodecs(desc.description, "audio", AUDIO_CODEC_PRIORITY)
                        if (isVideoCallActive) {
                            tuned = prioritizeSdpCodecs(tuned, "video", VIDEO_CODEC_PRIORITY)
                        }
                        val hasAudio = tuned.contains("\nm=audio ") || tuned.startsWith("m=audio ")
                        val hasVideo = tuned.contains("\nm=video ") || tuned.startsWith("m=video ")
                        Log.d(TAG, "Answer created callId=$callId hasAudio=$hasAudio hasVideo=$hasVideo")
                        val finalAnswer = SessionDescription(desc.type, tuned)
                        pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                activeScope?.launch(Dispatchers.IO) {
                                    repository.saveCallAnswer(
                                        callId = callId,
                                        type = finalAnswer.type.canonicalForm(),
                                        sdp = finalAnswer.description,
                                        version = version
                                    )
                                }
                            }

                            override fun onSetFailure(error: String?) {
                                Log.e(TAG, "setLocalDescription(answer) failed: $error")
                                logCrashlytics("setLocalDescription(answer) failed: $error")
                            }
                        }, finalAnswer)
                    }

                    override fun onCreateFailure(error: String?) {
                        Log.e(TAG, "createAnswer failed: $error")
                        logCrashlytics("createAnswer failed: $error")
                    }
                }, constraints)
            }

            override fun onSetFailure(error: String?) {
                Log.e(TAG, "setRemoteDescription(offer) failed: $error")
                logCrashlytics("setRemoteDescription(offer) failed: $error")
            }
        }, remoteOffer)
    }

    private fun handleRemoteAnswer(rawSdp: String) {
        val pc = peerConnection ?: return
        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, rawSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescSet.set(true)
                drainPendingCandidates()
                syncRemoteTracks(pc)
                isRestartingIce.set(false)
                logCrashlytics("Remote Answer applied")
            }

            override fun onSetFailure(error: String?) {
                Log.e(TAG, "setRemoteDescription(answer) failed: $error")
                logCrashlytics("setRemoteDescription(answer) failed: $error")
            }
        }, remoteAnswer)
    }

    private fun drainPendingCandidates() {
        val copy: List<IceCandidate>
        synchronized(pendingRemoteCandidates) {
            copy = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
        }
        copy.forEach { cand ->
            runCatching { peerConnection?.addIceCandidate(cand) }
                .onFailure { err -> logCrashlytics("drain addIceCandidate failed: ${err.message}", err) }
        }
    }

    private fun syncRemoteTracks(pc: PeerConnection?) {
        if (pc == null) return
        val callId = activeCallId.orEmpty()
        runCatching {
            val allTracks = (pc.transceivers.mapNotNull { it.receiver?.track() } +
                pc.receivers.mapNotNull { it.track() }).distinct()
            allTracks.forEach { track ->
                when {
                    track is AudioTrack || track.kind() == MediaStreamTrack.AUDIO_TRACK_KIND -> {
                        val aTrack = track as? AudioTrack ?: return@forEach
                        runCatching { aTrack.setEnabled(true) }
                    }
                    isVideoCallActive && (track is VideoTrack || track.kind() == MediaStreamTrack.VIDEO_TRACK_KIND) -> {
                        val vTrack = track as? VideoTrack ?: return@forEach
                        runCatching { vTrack.setEnabled(true) }
                        if (_remoteVideoTrack.value !== vTrack) {
                            _remoteVideoTrack.value = vTrack
                            Log.d(TAG, "ON_TRACK_RECEIVED_VIDEO callId=$callId source=sync trackId=${vTrack.id()}")
                        }
                    }
                }
            }
        }
    }

    private fun scheduleCheckingWatchdog(callId: String) {
        if (!isRunning || !isCallerRole) return
        if (checkingWatchdogJob?.isActive == true) return
        checkingWatchdogJob = activeScope?.launch(Dispatchers.IO) {
            while (isActive && isRunning && activeCallId == callId && !_iceConnected.value) {
                delay(CHECKING_RESTART_DELAY_MS)
                if (!isRunning || activeCallId != callId || _iceConnected.value) break
                val attempt = iceRestartCount.get()
                if (attempt >= MAX_AUTO_ICE_RESTARTS) {
                    logCrashlytics("Max auto ICE restarts ($MAX_AUTO_ICE_RESTARTS) reached callId=$callId")
                    break
                }
                scheduleIceRestart(delayMs = 0L, countAsAutoRestart = true)
            }
        }
    }

    private fun scheduleBackupOpenRelayFallback(callId: String) {
        if (!isRunning || usingBackupOpenRelay.get()) return
        if (backupTurnFallbackJob?.isActive == true) return
        backupTurnFallbackJob = activeScope?.launch(Dispatchers.IO) {
            delay(BACKUP_TURN_FALLBACK_DELAY_MS)
            if (!isRunning || activeCallId != callId || _iceConnected.value) return@launch
            activateBackupOpenRelayFallback(callId)
        }
    }

    private fun activateBackupOpenRelayFallback(callId: String) {
        if (!isRunning || activeCallId != callId || _iceConnected.value) return
        if (!usingBackupOpenRelay.compareAndSet(false, true)) return
        logCrashlytics("Not connected after 10s — falling back to backup OpenRelay TURN callId=$callId")
        signalingExecutor.execute {
            if (!isRunning || activeCallId != callId) return@execute
            val pc = peerConnection ?: return@execute
            runCatching {
                pc.setConfiguration(buildRtcConfig(includeBackupOpenRelay = true))
            }.onFailure { err ->
                logCrashlytics("setConfiguration(backup OpenRelay) failed: ${err.message}", err)
            }
            if (isCallerRole) {
                isRestartingIce.set(true)
                createAndSendOffer(iceRestart = true)
            }
        }
    }

    private fun scheduleIceRestart(delayMs: Long, countAsAutoRestart: Boolean) {
        if (!isRunning || !isCallerRole) return
        if (countAsAutoRestart && iceRestartCount.get() >= MAX_AUTO_ICE_RESTARTS) return
        if (!isRestartingIce.compareAndSet(false, true)) return
        iceRestartJob?.cancel()
        iceRestartJob = activeScope?.launch(Dispatchers.IO) {
            if (delayMs > 0L) delay(delayMs)
            if (!isRunning) {
                isRestartingIce.set(false)
                return@launch
            }
            if (countAsAutoRestart) {
                val n = iceRestartCount.incrementAndGet()
                if (n > MAX_AUTO_ICE_RESTARTS) {
                    isRestartingIce.set(false)
                    return@launch
                }
                logCrashlytics("Auto ICE restart #$n/$MAX_AUTO_ICE_RESTARTS callId=$activeCallId")
            } else {
                logCrashlytics("Network handoff ICE restart callId=$activeCallId")
            }
            signalingExecutor.execute {
                if (isRunning) createAndSendOffer(iceRestart = true)
            }
        }
    }

    private fun registerNetworkSwitchCallback() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val id = network.toString()
                val prev = lastNetworkId
                lastNetworkId = id
                if (prev != null && prev != id && isRunning && isCallerRole) {
                    scheduleIceRestart(delayMs = 300L, countAsAutoRestart = false)
                }
            }
        }
        networkCallback = cb
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, cb)
        }.onFailure { err ->
            logCrashlytics("NetworkCallback registration failed: ${err.message}", err)
        }
    }

    private fun startAdaptiveStatsMonitor(scope: CoroutineScope) {
        statsJob = scope.launch(Dispatchers.IO) {
            while (isActive && isRunning) {
                delay(2_500L)
                val pc = peerConnection ?: continue
                pc.getStats { report ->
                    var lost = 0L
                    var received = 0L
                    var rttMs = 0.0
                    report.statsMap.values.forEach { stats ->
                        if (stats.type == "inbound-rtp") {
                            lost += (stats.members["packetsLost"] as? Number)?.toLong() ?: 0L
                            received += (stats.members["packetsReceived"] as? Number)?.toLong() ?: 0L
                        } else if (stats.type == "candidate-pair" && stats.members["state"] == "succeeded") {
                            val rttSec = (stats.members["currentRoundTripTime"] as? Number)?.toDouble() ?: 0.0
                            if (rttSec > 0.0) rttMs = rttSec * 1000.0
                        }
                    }
                    val dLost = (lost - prevPacketsLost).coerceAtLeast(0L)
                    val dRecv = (received - prevPacketsReceived).coerceAtLeast(0L)
                    prevPacketsLost = lost
                    prevPacketsReceived = received
                    val total = dLost + dRecv
                    val lossRatio = if (total > 10) dLost.toDouble() / total.toDouble() else 0.0

                    val isSevere = lossRatio > 0.18 || rttMs > 900.0
                    val isModerate = lossRatio > 0.06 || rttMs > 400.0

                    if (isSevere) {
                        poorStreak = (poorStreak + 2).coerceAtMost(8)
                        goodStreak = 0
                    } else if (isModerate) {
                        poorStreak = (poorStreak + 1).coerceAtMost(8)
                        goodStreak = 0
                    } else {
                        poorStreak = (poorStreak - 1).coerceAtLeast(0)
                        goodStreak = (goodStreak + 1).coerceAtMost(6)
                    }

                    if (isVideoCallActive && _iceConnected.value && total > 30) {
                        when {
                            poorStreak >= 4 -> {
                                _networkQuality.value = VoipNetworkQuality.AUDIO_ONLY
                                applyVideoQualityParams(scaleDown = 4.0, maxFps = 10, maxBitrateBps = 200_000, minBitrateBps = 60_000)
                                if (userCameraEnabled && !autoPausedVideoForNetwork) {
                                    autoPausedVideoForNetwork = true
                                    localVideoTrackInternal?.setEnabled(false)
                                }
                            }
                            poorStreak >= 2 -> {
                                _networkQuality.value = VoipNetworkQuality.WEAK
                                applyVideoQualityParams(scaleDown = 2.0, maxFps = 15, maxBitrateBps = 450_000, minBitrateBps = 100_000)
                                if (userCameraEnabled && autoPausedVideoForNetwork) {
                                    autoPausedVideoForNetwork = false
                                    localVideoTrackInternal?.setEnabled(true)
                                }
                            }
                            goodStreak >= 2 -> {
                                _networkQuality.value = VoipNetworkQuality.GOOD
                                applyVideoQualityParams(scaleDown = 1.0, maxFps = 24, maxBitrateBps = 900_000, minBitrateBps = 150_000)
                                if (userCameraEnabled && autoPausedVideoForNetwork) {
                                    autoPausedVideoForNetwork = false
                                    localVideoTrackInternal?.setEnabled(true)
                                }
                            }
                        }
                    } else {
                        _networkQuality.value = if (poorStreak >= 2) VoipNetworkQuality.WEAK else VoipNetworkQuality.GOOD
                    }
                }
            }
        }
    }

    private fun applyVideoQualityParams(
        scaleDown: Double,
        maxFps: Int,
        maxBitrateBps: Int = 900_000,
        minBitrateBps: Int = 150_000
    ) {
        val sender = videoSender ?: return
        runCatching {
            val params: RtpParameters = sender.parameters
            if (params.encodings.isNotEmpty()) {
                params.degradationPreference = RtpParameters.DegradationPreference.BALANCED
                params.encodings.forEach { enc ->
                    enc.scaleResolutionDownBy = scaleDown
                    enc.maxFramerate = maxFps
                    enc.maxBitrateBps = maxBitrateBps
                    enc.minBitrateBps = minBitrateBps
                }
                sender.parameters = params
            }
        }
    }

    private fun createCameraCapturer(preferFront: Boolean): CameraVideoCapturer? {
        val enumerator = if (Camera2Enumerator.isSupported(context)) {
            Camera2Enumerator(context)
        } else {
            Camera1Enumerator(true)
        }
        val names = enumerator.deviceNames
        val primary = names.firstOrNull { if (preferFront) enumerator.isFrontFacing(it) else enumerator.isBackFacing(it) }
        val secondary = names.firstOrNull { it != primary }
        val ordered = listOfNotNull(primary, secondary)
        ordered.forEach { name ->
            val cap = enumerator.createCapturer(name, null)
            if (cap != null) return cap
        }
        return null
    }

    private fun configureAudioRouting(speakerOn: Boolean) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (audioFocusRequest == null) {
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                        .setAudioAttributes(attrs)
                        .setOnAudioFocusChangeListener { }
                        .build()
                    audioFocusRequest = req
                    audioManager.requestAudioFocus(req)
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = false
            applySpeakerDevice(audioManager, speakerOn)
        }
    }

    private fun applySpeakerDevice(audioManager: AudioManager, speakerOn: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val targetType = if (speakerOn) {
                AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            } else {
                AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            }
            val devices = audioManager.availableCommunicationDevices
            val target = devices.firstOrNull { it.type == targetType }
                ?: if (!speakerOn) devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } else null
            if (target != null) {
                audioManager.setCommunicationDevice(target)
            }
        }
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = speakerOn
    }

    fun setMuted(muted: Boolean) {
        userMuted = muted
        runCatching { audioTrack?.setEnabled(!muted) }
    }

    fun setCameraEnabled(enabled: Boolean) {
        userCameraEnabled = enabled
        autoPausedVideoForNetwork = false
        runCatching { localVideoTrackInternal?.setEnabled(enabled) }
    }

    fun switchCamera() {
        runCatching { videoCapturer?.switchCamera(null) }
    }

    fun setSpeakerphone(speakerOn: Boolean) {
        currentSpeakerOn = speakerOn
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            applySpeakerDevice(audioManager, speakerOn)
        }
    }

    fun stop() {
        isRunning = false
        activeCallId = null
        activeScope = null
        offerObserverJob?.cancel()
        answerObserverJob?.cancel()
        iceObserverJob?.cancel()
        statsJob?.cancel()
        iceRestartJob?.cancel()
        checkingWatchdogJob?.cancel()
        backupTurnFallbackJob?.cancel()
        offerObserverJob = null
        answerObserverJob = null
        iceObserverJob = null
        statsJob = null
        iceRestartJob = null
        checkingWatchdogJob = null
        backupTurnFallbackJob = null
        runCatching { firestoreIceListener?.remove() }
        firestoreIceListener = null

        networkCallback?.let { cb ->
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        lastNetworkId = null

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null

        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { localVideoTrackInternal?.dispose() }
        localVideoTrackInternal = null
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null

        runCatching { audioTrack?.dispose() }
        audioTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        videoSender = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null

        _iceConnected.value = false
        _networkQuality.value = VoipNetworkQuality.GOOD
        iceRestartCount.set(0)
        usingBackupOpenRelay.set(false)

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager?.clearCommunicationDevice()
            }
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = false
            audioManager?.isMicrophoneMute = false
            audioManager?.mode = AudioManager.MODE_NORMAL
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { req ->
                    audioManager?.abandonAudioFocusRequest(req)
                }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager?.abandonAudioFocus(null)
            }
        }
        currentSpeakerOn = false
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
