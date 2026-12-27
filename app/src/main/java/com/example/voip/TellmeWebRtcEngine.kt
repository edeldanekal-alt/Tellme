package com.example.voip

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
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
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
import org.webrtc.RtpReceiver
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

data class WebRtcDebugInfo(
    val peerConnectionCount: Int = 0,
    val sdpHasAudio: Boolean = false,
    val sdpHasVideo: Boolean = false,
    val onTrackCount: Int = 0,
    val iceState: String = "new",
    val hasLocalAudio: Boolean = false,
    val hasLocalVideo: Boolean = false
)

/**
 * Clean, single-PeerConnection WebRTC calling engine for Tellme.
 *
 * Strict call lifecycle (all PeerConnection operations serialized on signalingExecutor):
 * - PeerConnectionFactory and EglBase are created ONCE and reused across calls.
 * - Exactly ONE PeerConnection is created per call.
 * - Caller: create PC -> create local tracks -> addTrack -> createOffer -> setLocalDescription -> send offer
 *           -> receive answer -> setRemoteDescription(answer) -> flush buffered ICE candidates.
 * - Callee: create PC -> receive offer -> setRemoteDescription(offer) -> create local tracks -> attach to
 *           matched SEND_RECV transceivers (addTrack fallback) -> createAnswer -> setLocalDescription -> send answer
 *           -> flush buffered ICE candidates.
 * - ICE order: HOST/LAN -> STUN -> Metered TURN (primary from BuildConfig), OpenRelay TURN as 10s fallback.
 * - Trickle ICE sent/observed on opposite buckets: caller -> callerCandidates, callee -> calleeCandidates.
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
        private const val BACKUP_TURN_FALLBACK_DELAY_MS = 10_000L
        private const val PLACEHOLDER_SECRET = "ISI_NANTI"

        val AUDIO_CODEC_PRIORITY = listOf("opus")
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

        // Backup-only TURN fallback (NOT included in initial ICE server list)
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
                    if (pt in existingPayloads && pt !in ordered) ordered.add(pt)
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
                        fmtp = if (fmtp.contains("usedtx=")) {
                            fmtp.replace(Regex("usedtx=\\d"), "usedtx=0")
                        } else {
                            "$fmtp;usedtx=0"
                        }
                        fmtp = if (fmtp.contains("maxaveragebitrate=")) {
                            fmtp.replace(Regex("maxaveragebitrate=\\d+"), "maxaveragebitrate=48000")
                        } else {
                            "$fmtp;maxaveragebitrate=48000"
                        }
                        lines[fmtpIndex] = fmtp
                    } else {
                        val rtpIdx = lines.indexOfFirst { it.startsWith("a=rtpmap:$opusPt ") }
                        if (rtpIdx >= 0) {
                            lines.add(rtpIdx + 1, "a=fmtp:$opusPt minptime=10;useinbandfec=1;usedtx=0;maxaveragebitrate=48000")
                        }
                    }
                }
            }

            return lines.joinToString(lineEnding)
        }

        private fun sdpHasMedia(sdp: String, mediaType: String): Boolean {
            val needle = "m=$mediaType "
            return sdp.startsWith(needle) || sdp.contains("\n$needle") || sdp.contains("\r$needle")
        }
    }

    // Singleton factory + EGL shared for the entire process/engine lifetime
    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null

    // Per-call objects (ONLY accessed/mutated on signalingExecutor)
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrackInternal: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private val signalingExecutor = Executors.newSingleThreadExecutor()

    // Public UI/ViewModel state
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

    private val _debugInfo = MutableStateFlow(WebRtcDebugInfo())
    val debugInfo: StateFlow<WebRtcDebugInfo> = _debugInfo.asStateFlow()

    // Call flags
    @Volatile private var activeCallId: String? = null
    @Volatile private var activeScope: CoroutineScope? = null
    @Volatile private var isCallerRole = false
    @Volatile private var isVideoCallActive = false
    @Volatile private var userMuted = false
    @Volatile private var userCameraEnabled = true
    @Volatile private var useFrontCam = true
    @Volatile private var currentSpeakerOn = false

    private var offerObserverJob: Job? = null
    private var answerObserverJob: Job? = null
    private var rtdbIceObserverJob: Job? = null
    private var firestoreIceRetryJob: Job? = null
    private var backupTurnJob: Job? = null
    private var firestoreIceListener: ListenerRegistration? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private data class PendingLocalIce(
        val gen: Long,
        val callId: String,
        val isCaller: Boolean,
        val sdpMid: String?,
        val sdpMLineIndex: Int,
        val candidate: String
    )

    // Per-call signaling tracking
    private val callGeneration = AtomicLong(0L)
    private val pcCountForCall = AtomicInteger(0)
    private val onTrackCount = AtomicInteger(0)
    private val remoteDescApplied = AtomicBoolean(false)
    private val localOfferCreated = AtomicBoolean(false)
    private val offerProcessedByCallee = AtomicBoolean(false)
    private val answerProcessedByCaller = AtomicBoolean(false)
    private val usingBackupOpenRelay = AtomicBoolean(false)
    private val callVolumeBoosted = AtomicBoolean(false)
    private val firestoreCallDocReady = AtomicBoolean(false)
    private val firestoreIceListenerActive = AtomicBoolean(false)
    @Volatile private var firestoreReadyCallId: String? = null
    private val offerVersion = AtomicLong(0L)
    private val lastHandledOfferVersion = AtomicLong(0L)
    private val lastHandledAnswerVersion = AtomicLong(0L)
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val pendingLocalFirestoreCandidates = mutableListOf<PendingLocalIce>()
    private val seenCandidateKeys = mutableSetOf<String>()
    private val seenRemoteTrackIds = mutableSetOf<String>()

    private fun logCrashlytics(msg: String, error: Throwable? = null) {
        runCatching {
            val c = FirebaseCrashlytics.getInstance()
            c.log("TellmeWebRTC: $msg")
            if (error != null) c.recordException(error)
        }
    }

    private fun firestoreOrNull(): FirebaseFirestore? {
        return runCatching {
            val app = FirebaseApp.getInstance()
            val dbId = context.getString(R.string.firestore_database_id).trim()
            if (dbId.isBlank()) return null
            FirebaseFirestore.getInstance(app, dbId)
        }.onFailure { err ->
            Log.w(TAG, "Firestore unavailable: ${err.message}")
        }.getOrNull()
    }

    @Synchronized
    private fun ensureFactoryAndEgl(): Pair<EglBase, PeerConnectionFactory>? {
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
                true,
                true
            )
            val decoderFactory = DefaultVideoDecoderFactory(createdEgl.eglBaseContext)
            // Prefer WebRTC software AEC/NS + AGC over aggressive OEM hardware AEC/NS which
            // severely attenuates mic & speaker loudness on many Android phones during speakerphone calls.
            val adm = JavaAudioDeviceModule.builder(context.applicationContext)
                .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                .setUseHardwareAcousticEchoCanceler(false)
                .setUseHardwareNoiseSuppressor(false)
                .setUseStereoInput(false)
                .setUseStereoOutput(false)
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
                .setAudioDeviceModule(adm)
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
            adm.release()

            eglBase = createdEgl
            factory = createdFactory
            _eglContext.value = createdEgl.eglBaseContext
            Log.d(TAG, "PeerConnectionFactory & EglBase initialized once")
            createdEgl to createdFactory
        }.onFailure { err ->
            Log.e(TAG, "Factory/EGL init failed: ${err.message}", err)
            logCrashlytics("Factory/EGL init failed: ${err.message}", err)
        }.getOrNull()
    }

    fun warmUp() {
        signalingExecutor.execute { ensureFactoryAndEgl() }
    }

    private fun buildIceServers(includeBackupOpenRelay: Boolean): List<PeerConnection.IceServer> {
        val servers = mutableListOf<PeerConnection.IceServer>()
        FREE_STUN_URLS.forEach { url ->
            servers.add(PeerConnection.IceServer.builder(url).createIceServer())
        }
        val primaryTurn = resolvePrimaryTurnConfig(
            configuredUrlsRaw = runCatching { BuildConfig.TURN_URLS }.getOrNull().orEmpty(),
            configuredUsername = runCatching { BuildConfig.TURN_USERNAME }.getOrNull().orEmpty(),
            configuredCredential = runCatching { BuildConfig.TURN_CREDENTIAL }.getOrNull().orEmpty()
        )
        if (primaryTurn.hasValidCredentials) {
            primaryTurn.urls.forEach { url ->
                servers.add(
                    PeerConnection.IceServer.builder(url)
                        .setUsername(primaryTurn.username)
                        .setPassword(primaryTurn.credential)
                        .createIceServer()
                )
            }
        }
        if (includeBackupOpenRelay) {
            BACKUP_OPENRELAY_TURN_URLS.forEach { url ->
                servers.add(
                    PeerConnection.IceServer.builder(url)
                        .setUsername(BACKUP_OPENRELAY_USERNAME)
                        .setPassword(BACKUP_OPENRELAY_CREDENTIAL)
                        .createIceServer()
                )
            }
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
        if (activeCallId == callId) return
        val gen = callGeneration.incrementAndGet()

        activeCallId = callId
        activeScope = scope
        isCallerRole = isCaller
        isVideoCallActive = isVideoCall
        userMuted = isMuted
        userCameraEnabled = isCameraEnabled
        useFrontCam = useFrontCamera
        currentSpeakerOn = speakerOn || isVideoCall

        signalingExecutor.execute {
            if (callGeneration.get() != gen) return@execute
            // Tear down any previous call resources cleanly before creating the ONE new PC
            releaseCallResourcesOnExecutor()

            // Reset per-call state
            pcCountForCall.set(0)
            onTrackCount.set(0)
            remoteDescApplied.set(false)
            localOfferCreated.set(false)
            offerProcessedByCallee.set(false)
            answerProcessedByCaller.set(false)
            usingBackupOpenRelay.set(false)
            callVolumeBoosted.set(false)
            // Callee already received calls/{callId} from Firestore; caller waits for onCallDocumentReady or first snapshot/retry
            firestoreCallDocReady.set(!isCaller || firestoreReadyCallId == callId)
            firestoreIceListenerActive.set(false)
            offerVersion.set(0L)
            lastHandledOfferVersion.set(0L)
            lastHandledAnswerVersion.set(0L)
            synchronized(pendingRemoteCandidates) { pendingRemoteCandidates.clear() }
            synchronized(pendingLocalFirestoreCandidates) { pendingLocalFirestoreCandidates.clear() }
            synchronized(seenCandidateKeys) { seenCandidateKeys.clear() }
            synchronized(seenRemoteTrackIds) { seenRemoteTrackIds.clear() }
            _iceConnected.value = false
            _networkQuality.value = VoipNetworkQuality.GOOD
            _debugInfo.value = WebRtcDebugInfo()

            val initialized = ensureFactoryAndEgl() ?: return@execute
            val activeEgl = initialized.first
            val activeFactory = initialized.second

            // Configure audio routing immediately (MODE_IN_COMMUNICATION, unmuted mic, AudioFocus)
            configureAudioRouting(currentSpeakerOn)

            // Create the SINGLE PeerConnection for this call
            val pc = createSinglePeerConnection(activeFactory, gen, callId, isCaller) ?: return@execute
            peerConnection = pc
            val pcNum = pcCountForCall.incrementAndGet()
            Log.d(TAG, "PC_CREATED #$pcNum callId=$callId isCaller=$isCaller isVideo=$isVideoCall")
            updateDebugInfo(pcCount = pcNum, iceState = pc.iceConnectionState()?.name?.lowercase() ?: "new")

            if (isCaller) {
                // CALLER STRICT ORDER:
                // create PC -> create local tracks -> addTrack -> createOffer -> setLocalDescription -> send offer
                createAndAttachLocalTracks(activeFactory, activeEgl, pc, callId, isCaller = true, forCalleeAfterOffer = false)
                forceMediaTransceiversSendRecv(pc)
                startSignalingObservers(scope, gen, callId)
                startFirestoreIceObserver(gen, callId, isCaller)
                createAndSendOffer(gen, callId, iceRestart = false)
            } else {
                // CALLEE STRICT ORDER:
                // create PC -> receive offer -> setRemoteDescription(offer) -> create local tracks -> attach/addTrack -> createAnswer -> setLocalDescription -> send answer
                startSignalingObservers(scope, gen, callId)
                startFirestoreIceObserver(gen, callId, isCaller)
            }

            scheduleBackupOpenRelayFallback(scope, gen, callId)
        }
    }

    /**
     * Called by ChatViewModel as soon as Firestore confirms calls/{callId} exists.
     * Flushes any early caller host/LAN ICE candidates buffered while the call doc was being created
     * and guarantees the Firestore remote candidate listener is actively attached.
     */
    fun onCallDocumentReady(callId: String) {
        if (activeCallId != callId) return
        firestoreReadyCallId = callId
        val gen = callGeneration.get()
        val isCaller = isCallerRole
        if (firestoreCallDocReady.compareAndSet(false, true)) {
            Log.d(TAG, "CALL_DOC_READY callId=$callId isCaller=$isCaller -> flushing local ICE candidates")
        }
        flushPendingLocalFirestoreCandidates(gen)
        if (!firestoreIceListenerActive.get()) {
            Log.d(TAG, "CALL_DOC_READY callId=$callId -> re-attaching Firestore ICE listener")
            firestoreIceRetryJob?.cancel()
            firestoreIceRetryJob = null
            startFirestoreIceObserver(gen, callId, isCaller, attempt = 0)
        }
    }

    private fun createSinglePeerConnection(
        activeFactory: PeerConnectionFactory,
        gen: Long,
        callId: String,
        isCaller: Boolean
    ): PeerConnection? {
        return activeFactory.createPeerConnection(
            buildRtcConfig(includeBackupOpenRelay = false),
            object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState?) {
                    Log.d(TAG, "signalingState=$state callId=$callId")
                }

                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    if (callGeneration.get() != gen) return
                    val stateLabel = state?.name?.lowercase() ?: "unknown"
                    Log.d(TAG, "iceConnectionState=$stateLabel callId=$callId isCaller=$isCallerRole")
                    logCrashlytics("iceConnectionState=$stateLabel callId=$callId")
                    updateDebugInfo(iceState = stateLabel)

                    when (state) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED -> {
                            backupTurnJob?.cancel()
                            backupTurnJob = null
                            _iceConnected.value = true
                            _networkQuality.value = VoipNetworkQuality.GOOD
                            configureAudioRouting(currentSpeakerOn)
                            signalingExecutor.execute {
                                if (callGeneration.get() != gen) return@execute
                                if (!userMuted) runCatching { localAudioTrack?.setEnabled(true) }
                                if (isVideoCallActive && userCameraEnabled) {
                                    runCatching { localVideoTrackInternal?.setEnabled(true) }
                                }
                                syncRemoteTracks(peerConnection, callId)
                            }
                        }
                        PeerConnection.IceConnectionState.DISCONNECTED -> {
                            _networkQuality.value = VoipNetworkQuality.WEAK
                        }
                        PeerConnection.IceConnectionState.FAILED -> {
                            _iceConnected.value = false
                            _networkQuality.value = VoipNetworkQuality.WEAK
                            activateBackupOpenRelayFallback(gen, callId)
                        }
                        PeerConnection.IceConnectionState.CLOSED -> {
                            backupTurnJob?.cancel()
                            backupTurnJob = null
                            _iceConnected.value = false
                        }
                        else -> Unit
                    }
                }

                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit

                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                    Log.d(TAG, "iceGatheringState=$state callId=$callId")
                }

                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate == null || callGeneration.get() != gen) return
                    val candSdp = candidate.sdp.orEmpty()
                    if (candSdp.isBlank()) return
                    // Trickle ICE: never filter host/srflx/relay
                    Log.d(
                        TAG,
                        "ICE_LOCAL_GENERATED callId=$callId isCaller=$isCaller mid=${candidate.sdpMid} idx=${candidate.sdpMLineIndex} len=${candSdp.length}"
                    )
                    repository.pushIceCandidate(
                        callId = callId,
                        isCaller = isCaller,
                        sdpMid = candidate.sdpMid,
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candSdp
                    )
                    enqueueOrPushIceCandidateToFirestore(
                        gen = gen,
                        callId = callId,
                        isCaller = isCaller,
                        sdpMid = candidate.sdpMid,
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candSdp
                    )
                }

                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) = Unit
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onDataChannel(channel: DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit

                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    if (callGeneration.get() != gen) return
                    val track = receiver?.track() ?: return
                    handleRemoteTrack(callId, track, source = "onAddTrack")
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    if (callGeneration.get() != gen) return
                    val track = transceiver?.receiver?.track() ?: return
                    handleRemoteTrack(callId, track, source = "onTrack")
                }
            }
        )
    }

    private fun createAndAttachLocalTracks(
        activeFactory: PeerConnectionFactory,
        activeEgl: EglBase,
        pc: PeerConnection,
        callId: String,
        isCaller: Boolean,
        forCalleeAfterOffer: Boolean
    ) {
        // 1. Local AUDIO track (always for both voice and video calls)
        if (localAudioTrack == null) {
            val hasAudioPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasAudioPerm) {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl2", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googTypingNoiseDetection", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("googAudioMirroring", "false"))
                }
                val aSource = activeFactory.createAudioSource(constraints)
                val aTrack = activeFactory.createAudioTrack(AUDIO_TRACK_ID, aSource).apply {
                    setEnabled(!userMuted)
                    runCatching { setVolume(1.5) }
                }
                audioSource = aSource
                localAudioTrack = aTrack
                attachTrackToPc(pc, aTrack, MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, forCalleeAfterOffer)
                Log.d(TAG, "LOCAL_TRACK_ADDED_AUDIO callId=$callId isCaller=$isCaller enabled=${aTrack.enabled()}")
                logCrashlytics("LOCAL_TRACK_ADDED_AUDIO callId=$callId isCaller=$isCaller")
            } else {
                Log.e(TAG, "RECORD_AUDIO permission missing callId=$callId")
            }
        }

        // 2. Local VIDEO track (ONLY for video calls)
        if (isVideoCallActive && localVideoTrackInternal == null) {
            val hasCamPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            val capturer = if (hasCamPerm) {
                runCatching { createCameraCapturer(useFrontCam) }.getOrNull()
            } else {
                Log.e(TAG, "CAMERA permission missing callId=$callId")
                null
            }
            if (capturer != null) {
                runCatching {
                    val vSource = activeFactory.createVideoSource(capturer.isScreencast)
                    val helper = SurfaceTextureHelper.create("TellmeCaptureThread", activeEgl.eglBaseContext)
                    capturer.initialize(helper, context.applicationContext, vSource.capturerObserver)
                    runCatching { capturer.startCapture(640, 480, 24) }
                        .onFailure {
                            Log.w(TAG, "640x480 capture failed, trying 480x360: ${it.message}")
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
                    attachTrackToPc(pc, vTrack, MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO, forCalleeAfterOffer)
                    Log.d(TAG, "LOCAL_TRACK_ADDED_VIDEO callId=$callId isCaller=$isCaller enabled=${vTrack.enabled()}")
                    logCrashlytics("LOCAL_TRACK_ADDED_VIDEO callId=$callId isCaller=$isCaller")
                }.onFailure { err ->
                    Log.e(TAG, "Local video capture setup failed callId=$callId: ${err.message}", err)
                    logCrashlytics("Local video capture setup failed: ${err.message}", err)
                }
            } else {
                Log.w(TAG, "No camera capturer available callId=$callId")
            }
        }

        updateDebugInfo(
            hasLocalAudio = localAudioTrack != null,
            hasLocalVideo = localVideoTrackInternal != null
        )
    }

    /**
     * In Unified Plan:
     * - Caller calls pc.addTrack() before createOffer().
     * - Callee runs AFTER setRemoteDescription(offer): reuse the offer's matched transceiver via
     *   sender.setTrack(...) + direction = SEND_RECV so mid=0/mid=1 never turn into recvonly or
     *   duplicate m-lines. Falls back to pc.addTrack() if no transceiver matches.
     */
    private fun attachTrackToPc(
        pc: PeerConnection,
        track: MediaStreamTrack,
        mediaType: MediaStreamTrack.MediaType,
        matchExistingTransceiver: Boolean
    ) {
        if (matchExistingTransceiver) {
            val existing = pc.transceivers.firstOrNull { tr ->
                tr.mediaType == mediaType && tr.sender?.track() == null
            }
            if (existing != null) {
                val setOk = runCatching { existing.sender.setTrack(track, false) }.getOrDefault(false)
                if (setOk) {
                    runCatching { existing.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV }
                    return
                }
            }
        }
        pc.addTrack(track, listOf(STREAM_ID))
    }

    private fun forceMediaTransceiversSendRecv(pc: PeerConnection) {
        runCatching {
            pc.transceivers.forEach { tr ->
                val hasSender = tr.sender?.track() != null
                val shouldSendRecv = (tr.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO && hasSender) ||
                    (isVideoCallActive && tr.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO && hasSender)
                if (shouldSendRecv && tr.direction != RtpTransceiver.RtpTransceiverDirection.SEND_RECV) {
                    tr.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
                }
            }
        }
    }

    private fun handleRemoteTrack(callId: String, track: MediaStreamTrack, source: String) {
        val trackId = track.id().orEmpty().ifBlank { "${track.kind()}_${System.identityHashCode(track)}" }
        val isNewTrack = synchronized(seenRemoteTrackIds) { seenRemoteTrackIds.add(trackId) }
        if (isNewTrack) {
            val count = onTrackCount.incrementAndGet()
            updateDebugInfo(onTrackCount = count)
        }
        when {
            track is VideoTrack || track.kind() == MediaStreamTrack.VIDEO_TRACK_KIND -> {
                val vTrack = track as? VideoTrack ?: return
                runCatching { vTrack.setEnabled(true) }
                _remoteVideoTrack.value = vTrack
                Log.d(TAG, "ON_TRACK_RECEIVED_VIDEO callId=$callId source=$source trackId=$trackId isCaller=$isCallerRole")
                logCrashlytics("ON_TRACK_RECEIVED_VIDEO callId=$callId source=$source")
            }
            track is AudioTrack || track.kind() == MediaStreamTrack.AUDIO_TRACK_KIND -> {
                val aTrack = track as? AudioTrack ?: return
                runCatching {
                    aTrack.setEnabled(true)
                    aTrack.setVolume(4.0)
                }
                configureAudioRouting(currentSpeakerOn)
                Log.d(TAG, "ON_TRACK_RECEIVED_AUDIO callId=$callId source=$source trackId=$trackId isCaller=$isCallerRole")
                logCrashlytics("ON_TRACK_RECEIVED_AUDIO callId=$callId source=$source")
            }
        }
    }

    private fun syncRemoteTracks(pc: PeerConnection?, callId: String) {
        if (pc == null) return
        runCatching {
            val tracks = (pc.transceivers.mapNotNull { it.receiver?.track() } +
                pc.receivers.mapNotNull { it.track() }).distinct()
            tracks.forEach { t ->
                when {
                    t is AudioTrack || t.kind() == MediaStreamTrack.AUDIO_TRACK_KIND -> {
                        runCatching {
                            (t as? AudioTrack)?.setEnabled(true)
                            (t as? AudioTrack)?.setVolume(4.0)
                        }
                    }
                    isVideoCallActive && (t is VideoTrack || t.kind() == MediaStreamTrack.VIDEO_TRACK_KIND) -> {
                        val vTrack = t as? VideoTrack ?: return@forEach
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

    private fun createAndSendOffer(gen: Long, callId: String, iceRestart: Boolean) {
        val pc = peerConnection ?: return
        if (callGeneration.get() != gen) return
        if (!iceRestart && localOfferCreated.getAndSet(true)) return

        forceMediaTransceiversSendRecv(pc)
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCallActive) "true" else "false"))
            if (iceRestart) mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc == null || callGeneration.get() != gen) return
                var tuned = prioritizeSdpCodecs(desc.description, "audio", AUDIO_CODEC_PRIORITY)
                if (isVideoCallActive) {
                    tuned = prioritizeSdpCodecs(tuned, "video", VIDEO_CODEC_PRIORITY)
                }
                val hasAudio = sdpHasMedia(tuned, "audio")
                val hasVideo = sdpHasMedia(tuned, "video")
                updateDebugInfo(sdpHasAudio = hasAudio, sdpHasVideo = hasVideo)
                Log.d(TAG, "OFFER_CREATED callId=$callId hasAudio=$hasAudio hasVideo=$hasVideo iceRestart=$iceRestart")

                val finalDesc = SessionDescription(desc.type, tuned)
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        if (callGeneration.get() != gen) return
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
                Log.e(TAG, "createOffer failed: $error")
                logCrashlytics("createOffer failed: $error")
            }
        }, constraints)
    }

    private fun handleRemoteOfferAndSendAnswer(gen: Long, callId: String, rawSdp: String, version: Long) {
        val pc = peerConnection ?: return
        val activeFactory = factory ?: return
        val activeEgl = eglBase ?: return
        if (callGeneration.get() != gen) return
        if (version <= lastHandledOfferVersion.get()) return
        lastHandledOfferVersion.set(version)

        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, rawSdp)
        Log.d(TAG, "REMOTE_OFFER_RECEIVED callId=$callId v=$version hasAudio=${sdpHasMedia(rawSdp, "audio")} hasVideo=${sdpHasMedia(rawSdp, "video")}")

        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (callGeneration.get() != gen) return
                // On Callee: execute track attachment + createAnswer on signalingExecutor
                signalingExecutor.execute {
                    if (callGeneration.get() != gen) return@execute
                    remoteDescApplied.set(true)

                    // CALLEE STRICT ORDER:
                    // setRemoteDescription(offer) -> create local tracks -> attach/addTrack -> createAnswer -> setLocalDescription -> send answer
                    if (!offerProcessedByCallee.getAndSet(true) || localAudioTrack == null || (isVideoCallActive && localVideoTrackInternal == null)) {
                        createAndAttachLocalTracks(
                            activeFactory = activeFactory,
                            activeEgl = activeEgl,
                            pc = pc,
                            callId = callId,
                            isCaller = false,
                            forCalleeAfterOffer = true
                        )
                    }
                    forceMediaTransceiversSendRecv(pc)
                    syncRemoteTracks(pc, callId)

                    val constraints = MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCallActive) "true" else "false"))
                    }
                    pc.createAnswer(object : SimpleSdpObserver() {
                        override fun onCreateSuccess(desc: SessionDescription?) {
                            if (desc == null || callGeneration.get() != gen) return
                            var tuned = prioritizeSdpCodecs(desc.description, "audio", AUDIO_CODEC_PRIORITY)
                            if (isVideoCallActive) {
                                tuned = prioritizeSdpCodecs(tuned, "video", VIDEO_CODEC_PRIORITY)
                            }
                            val hasAudio = sdpHasMedia(tuned, "audio")
                            val hasVideo = sdpHasMedia(tuned, "video")
                            updateDebugInfo(sdpHasAudio = hasAudio, sdpHasVideo = hasVideo)
                            Log.d(TAG, "ANSWER_CREATED callId=$callId v=$version hasAudio=$hasAudio hasVideo=$hasVideo")

                            val finalAnswer = SessionDescription(desc.type, tuned)
                            pc.setLocalDescription(object : SimpleSdpObserver() {
                                override fun onSetSuccess() {
                                    if (callGeneration.get() != gen) return
                                    // Drain buffered remote ICE candidates AFTER local+remote description are ready
                                    signalingExecutor.execute {
                                        if (callGeneration.get() == gen) drainPendingCandidates()
                                    }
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
            }

            override fun onSetFailure(error: String?) {
                Log.e(TAG, "setRemoteDescription(offer) failed: $error")
                logCrashlytics("setRemoteDescription(offer) failed: $error")
            }
        }, remoteOffer)
    }

    private fun handleRemoteAnswer(gen: Long, callId: String, rawSdp: String, version: Long) {
        val pc = peerConnection ?: return
        if (callGeneration.get() != gen) return
        if (version <= lastHandledAnswerVersion.get()) return
        lastHandledAnswerVersion.set(version)
        answerProcessedByCaller.set(true)

        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, rawSdp)
        Log.d(TAG, "REMOTE_ANSWER_RECEIVED callId=$callId v=$version hasAudio=${sdpHasMedia(rawSdp, "audio")} hasVideo=${sdpHasMedia(rawSdp, "video")}")

        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (callGeneration.get() != gen) return
                signalingExecutor.execute {
                    if (callGeneration.get() != gen) return@execute
                    remoteDescApplied.set(true)
                    drainPendingCandidates()
                    syncRemoteTracks(pc, callId)
                }
            }

            override fun onSetFailure(error: String?) {
                Log.e(TAG, "setRemoteDescription(answer) failed: $error")
                logCrashlytics("setRemoteDescription(answer) failed: $error")
            }
        }, remoteAnswer)
    }

    private fun handleIncomingRemoteCandidate(gen: Long, sdpMid: String, sdpMLineIndex: Int, candidateSdp: String) {
        if (candidateSdp.isBlank() || callGeneration.get() != gen) return
        val normalizedMid = sdpMid.trim().takeIf { it.isNotBlank() }
        val fingerprint = "${normalizedMid.orEmpty()}|$sdpMLineIndex|$candidateSdp"
        synchronized(seenCandidateKeys) {
            if (!seenCandidateKeys.add(fingerprint)) return
        }
        val candidate = IceCandidate(normalizedMid, sdpMLineIndex, candidateSdp)
        signalingExecutor.execute {
            if (callGeneration.get() != gen) return@execute
            val pc = peerConnection
            val hasRemoteDesc = remoteDescApplied.get() && pc?.remoteDescription != null
            if (hasRemoteDesc && pc != null) {
                val ok = runCatching { pc.addIceCandidate(candidate) }
                    .onFailure { err -> Log.w(TAG, "ICE_ADD_ERROR mid=$normalizedMid idx=$sdpMLineIndex err=${err.message}") }
                    .getOrDefault(false)
                if (ok) {
                    Log.d(TAG, "ICE_ADD_OK mid=$normalizedMid idx=$sdpMLineIndex iceState=${pc.iceConnectionState()}")
                } else {
                    Log.w(TAG, "ICE_ADD_FALSE mid=$normalizedMid idx=$sdpMLineIndex cand=${candidateSdp.take(64)}")
                }
            } else {
                synchronized(pendingRemoteCandidates) {
                    pendingRemoteCandidates.add(candidate)
                    Log.d(TAG, "ICE_BUFFERED count=${pendingRemoteCandidates.size} mid=$normalizedMid idx=$sdpMLineIndex")
                }
            }
        }
    }

    private fun drainPendingCandidates() {
        val pc = peerConnection ?: return
        if (pc.remoteDescription == null) return
        val copy: List<IceCandidate>
        synchronized(pendingRemoteCandidates) {
            if (pendingRemoteCandidates.isEmpty()) return
            copy = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
        }
        var okCount = 0
        copy.forEach { cand ->
            val ok = runCatching { pc.addIceCandidate(cand) }
                .onFailure { err -> Log.w(TAG, "ICE_DRAIN_ERROR mid=${cand.sdpMid} idx=${cand.sdpMLineIndex} err=${err.message}") }
                .getOrDefault(false)
            if (ok) okCount++
            else Log.w(TAG, "ICE_DRAIN_FALSE mid=${cand.sdpMid} idx=${cand.sdpMLineIndex} cand=${cand.sdp.take(64)}")
        }
        Log.d(TAG, "ICE_DRAIN_DONE flushed=$okCount/${copy.size} iceState=${pc.iceConnectionState()}")
    }

    private fun startSignalingObservers(scope: CoroutineScope, gen: Long, callId: String) {
        rtdbIceObserverJob?.cancel()
        rtdbIceObserverJob = scope.launch(Dispatchers.IO) {
            repository.observeIceCandidates(callId = callId, fromCaller = !isCallerRole).collect { ice ->
                if (callGeneration.get() != gen) return@collect
                handleIncomingRemoteCandidate(gen, ice.sdpMid, ice.sdpMLineIndex, ice.candidate)
            }
        }

        if (isCallerRole) {
            answerObserverJob?.cancel()
            answerObserverJob = scope.launch(Dispatchers.IO) {
                repository.observeCallAnswer(callId).collect { answer ->
                    if (callGeneration.get() != gen) return@collect
                    signalingExecutor.execute {
                        if (callGeneration.get() == gen) {
                            handleRemoteAnswer(gen, callId, answer.sdp, answer.version)
                        }
                    }
                }
            }
        } else {
            offerObserverJob?.cancel()
            offerObserverJob = scope.launch(Dispatchers.IO) {
                repository.observeCallOffer(callId).collect { offer ->
                    if (callGeneration.get() != gen) return@collect
                    signalingExecutor.execute {
                        if (callGeneration.get() == gen) {
                            handleRemoteOfferAndSendAnswer(gen, callId, offer.sdp, offer.version)
                        }
                    }
                }
            }
        }
    }

    private fun enqueueOrPushIceCandidateToFirestore(
        gen: Long,
        callId: String,
        isCaller: Boolean,
        sdpMid: String?,
        sdpMLineIndex: Int,
        candidate: String
    ) {
        if (candidate.isBlank() || callGeneration.get() != gen) return
        if (!firestoreCallDocReady.get()) {
            synchronized(pendingLocalFirestoreCandidates) {
                pendingLocalFirestoreCandidates.add(
                    PendingLocalIce(gen, callId, isCaller, sdpMid, sdpMLineIndex, candidate)
                )
            }
            Log.d(TAG, "ICE_LOCAL_QUEUED_FOR_FIRESTORE callId=$callId isCaller=$isCaller idx=$sdpMLineIndex")
            return
        }
        pushIceCandidateToFirestore(gen, callId, isCaller, sdpMid, sdpMLineIndex, candidate, attempt = 0, removeFromQueueOnSuccess = false)
    }

    private fun flushPendingLocalFirestoreCandidates(gen: Long) {
        val copy: List<PendingLocalIce>
        synchronized(pendingLocalFirestoreCandidates) {
            if (pendingLocalFirestoreCandidates.isEmpty()) return
            copy = pendingLocalFirestoreCandidates.toList()
            pendingLocalFirestoreCandidates.clear()
        }
        Log.d(TAG, "ICE_LOCAL_FLUSH count=${copy.size}")
        copy.forEach { item ->
            if (item.gen == gen) {
                pushIceCandidateToFirestore(
                    gen = item.gen,
                    callId = item.callId,
                    isCaller = item.isCaller,
                    sdpMid = item.sdpMid,
                    sdpMLineIndex = item.sdpMLineIndex,
                    candidate = item.candidate,
                    attempt = 0,
                    removeFromQueueOnSuccess = false
                )
            }
        }
    }

    private fun pushIceCandidateToFirestore(
        gen: Long,
        callId: String,
        isCaller: Boolean,
        sdpMid: String?,
        sdpMLineIndex: Int,
        candidate: String,
        attempt: Int = 0,
        removeFromQueueOnSuccess: Boolean = false
    ) {
        if (candidate.isBlank() || callGeneration.get() != gen) return
        val fs = firestoreOrNull() ?: run {
            Log.w(TAG, "pushIceCandidateToFirestore skipped: Firestore null callId=$callId")
            return
        }
        val bucket = if (isCaller) "callerCandidates" else "calleeCandidates"
        val doc = hashMapOf<String, Any>(
            "sdpMid" to (sdpMid ?: ""),
            "sdpMLineIndex" to sdpMLineIndex,
            "candidate" to candidate,
            "sdp" to candidate,
            "createdAt" to System.currentTimeMillis()
        )
        runCatching {
            fs.collection("calls").document(callId).collection(bucket).add(doc)
                .addOnSuccessListener {
                    if (callGeneration.get() != gen) return@addOnSuccessListener
                    if (firestoreCallDocReady.compareAndSet(false, true)) {
                        flushPendingLocalFirestoreCandidates(gen)
                    }
                    if (removeFromQueueOnSuccess) {
                        synchronized(pendingLocalFirestoreCandidates) {
                            pendingLocalFirestoreCandidates.removeAll {
                                it.gen == gen && it.candidate == candidate && it.sdpMLineIndex == sdpMLineIndex
                            }
                        }
                    }
                    Log.d(TAG, "ICE_SENT_FIRESTORE_OK calls/$callId/$bucket idx=$sdpMLineIndex mid=${sdpMid.orEmpty()}")
                }
                .addOnFailureListener { err ->
                    val code = (err as? FirebaseFirestoreException)?.code
                    val retryable = code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        code == FirebaseFirestoreException.Code.NOT_FOUND ||
                        code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                        code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ||
                        code == FirebaseFirestoreException.Code.ABORTED ||
                        err.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true
                    Log.w(TAG, "ICE_SENT_FIRESTORE_FAIL calls/$callId/$bucket attempt=$attempt code=$code msg=${err.message}")
                    if (retryable && attempt < 12 && callGeneration.get() == gen) {
                        val backoffMs = ((attempt + 1) * 350L).coerceAtMost(2000L)
                        activeScope?.launch(Dispatchers.IO) {
                            delay(backoffMs)
                            if (callGeneration.get() == gen) {
                                pushIceCandidateToFirestore(gen, callId, isCaller, sdpMid, sdpMLineIndex, candidate, attempt + 1, removeFromQueueOnSuccess)
                            }
                        }
                    }
                }
        }.onFailure { err ->
            Log.e(TAG, "ICE_SENT_FIRESTORE_EXC calls/$callId/$bucket: ${err.message}", err)
        }
    }

    private fun startFirestoreIceObserver(gen: Long, callId: String, isCaller: Boolean, attempt: Int = 0) {
        if (callGeneration.get() != gen) return
        firestoreIceListener?.remove()
        firestoreIceListener = null
        firestoreIceListenerActive.set(false)
        val fs = firestoreOrNull() ?: run {
            Log.w(TAG, "startFirestoreIceObserver skipped: Firestore null callId=$callId")
            return
        }
        // Opposite bucket: Caller listens calleeCandidates, Callee listens callerCandidates
        val bucket = if (isCaller) "calleeCandidates" else "callerCandidates"
        Log.d(TAG, "ICE_LISTEN_ATTACH calls/$callId/$bucket isCaller=$isCaller attempt=$attempt")
        runCatching {
            val reg = fs.collection("calls").document(callId).collection(bucket)
                .addSnapshotListener { snapshot, error ->
                    if (callGeneration.get() != gen) return@addSnapshotListener
                    if (error != null) {
                        firestoreIceListenerActive.set(false)
                        val code = error.code
                        val retryable = code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                            code == FirebaseFirestoreException.Code.NOT_FOUND ||
                            code == FirebaseFirestoreException.Code.UNAVAILABLE ||
                            code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ||
                            code == FirebaseFirestoreException.Code.ABORTED
                        Log.w(TAG, "ICE_LISTEN_ERROR calls/$callId/$bucket attempt=$attempt code=$code msg=${error.message}")
                        if (retryable && attempt < 20 && callGeneration.get() == gen) {
                            firestoreIceListener?.remove()
                            firestoreIceListener = null
                            val backoffMs = ((attempt + 1) * 400L).coerceAtMost(2000L)
                            firestoreIceRetryJob?.cancel()
                            firestoreIceRetryJob = activeScope?.launch(Dispatchers.IO) {
                                delay(backoffMs)
                                if (callGeneration.get() == gen) {
                                    startFirestoreIceObserver(gen, callId, isCaller, attempt + 1)
                                }
                            }
                        }
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    firestoreIceListenerActive.set(true)
                    if (firestoreCallDocReady.compareAndSet(false, true)) {
                        flushPendingLocalFirestoreCandidates(gen)
                    }
                    for (change in snapshot.documentChanges) {
                        if (change.type == DocumentChange.Type.ADDED) {
                            val d = change.document
                            val candSdp = d.getString("candidate").orEmpty().ifBlank {
                                d.getString("sdp").orEmpty()
                            }
                            val sdpMid = d.getString("sdpMid").orEmpty()
                            val sdpMLineIndex = (d.get("sdpMLineIndex") as? Number)?.toInt() ?: 0
                            Log.d(TAG, "ICE_RECV_FIRESTORE calls/$callId/$bucket mid=$sdpMid idx=$sdpMLineIndex len=${candSdp.length}")
                            handleIncomingRemoteCandidate(
                                gen = gen,
                                sdpMid = sdpMid,
                                sdpMLineIndex = sdpMLineIndex,
                                candidateSdp = candSdp
                            )
                        }
                    }
                }
            firestoreIceListener = reg
            firestoreIceListenerActive.set(true)
        }.onFailure { err ->
            firestoreIceListenerActive.set(false)
            Log.e(TAG, "ICE_LISTEN_EXC calls/$callId/$bucket: ${err.message}", err)
        }
    }

    private fun scheduleBackupOpenRelayFallback(scope: CoroutineScope, gen: Long, callId: String) {
        backupTurnJob?.cancel()
        backupTurnJob = scope.launch(Dispatchers.IO) {
            delay(BACKUP_TURN_FALLBACK_DELAY_MS)
            if (callGeneration.get() != gen || _iceConnected.value) return@launch
            activateBackupOpenRelayFallback(gen, callId)
        }
    }

    private fun activateBackupOpenRelayFallback(gen: Long, callId: String) {
        if (callGeneration.get() != gen || _iceConnected.value) return
        if (!usingBackupOpenRelay.compareAndSet(false, true)) return
        Log.d(TAG, "Activating backup OpenRelay TURN on SAME PeerConnection callId=$callId")
        signalingExecutor.execute {
            if (callGeneration.get() != gen) return@execute
            val pc = peerConnection ?: return@execute
            runCatching { pc.setConfiguration(buildRtcConfig(includeBackupOpenRelay = true)) }
            if (isCallerRole && answerProcessedByCaller.get()) {
                createAndSendOffer(gen, callId, iceRestart = true)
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
        listOfNotNull(primary, secondary).forEach { name ->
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
                audioManager.requestAudioFocus(null, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = false
            applySpeakerDevice(audioManager, speakerOn)
            // Ensure voice call stream starts loudly & clearly (once per call, without overriding later manual changes)
            if (callVolumeBoosted.compareAndSet(false, true)) {
                runCatching {
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
                    if (maxVol > 0) {
                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
                        val minTarget = ((maxVol * 0.9f).toInt()).coerceAtLeast(1).coerceAtMost(maxVol)
                        if (curVol < minTarget) {
                            audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, minTarget, 0)
                        }
                    }
                }
            }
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
            if (target != null) audioManager.setCommunicationDevice(target)
        }
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = speakerOn
    }

    private fun updateDebugInfo(
        pcCount: Int = _debugInfo.value.peerConnectionCount,
        sdpHasAudio: Boolean = _debugInfo.value.sdpHasAudio,
        sdpHasVideo: Boolean = _debugInfo.value.sdpHasVideo,
        onTrackCount: Int = _debugInfo.value.onTrackCount,
        iceState: String = _debugInfo.value.iceState,
        hasLocalAudio: Boolean = _debugInfo.value.hasLocalAudio,
        hasLocalVideo: Boolean = _debugInfo.value.hasLocalVideo
    ) {
        _debugInfo.value = WebRtcDebugInfo(
            peerConnectionCount = pcCount,
            sdpHasAudio = sdpHasAudio,
            sdpHasVideo = sdpHasVideo,
            onTrackCount = onTrackCount,
            iceState = iceState,
            hasLocalAudio = hasLocalAudio,
            hasLocalVideo = hasLocalVideo
        )
    }

    fun setMuted(muted: Boolean) {
        userMuted = muted
        signalingExecutor.execute { runCatching { localAudioTrack?.setEnabled(!muted) } }
    }

    fun setCameraEnabled(enabled: Boolean) {
        userCameraEnabled = enabled
        signalingExecutor.execute { runCatching { localVideoTrackInternal?.setEnabled(enabled) } }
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
        callGeneration.incrementAndGet()
        activeCallId = null
        activeScope = null
        offerObserverJob?.cancel(); offerObserverJob = null
        answerObserverJob?.cancel(); answerObserverJob = null
        rtdbIceObserverJob?.cancel(); rtdbIceObserverJob = null
        firestoreIceRetryJob?.cancel(); firestoreIceRetryJob = null
        backupTurnJob?.cancel(); backupTurnJob = null
        firestoreIceListenerActive.set(false)
        firestoreCallDocReady.set(false)
        firestoreReadyCallId = null
        synchronized(pendingLocalFirestoreCandidates) { pendingLocalFirestoreCandidates.clear() }
        runCatching { firestoreIceListener?.remove() }
        firestoreIceListener = null

        signalingExecutor.execute {
            releaseCallResourcesOnExecutor()
        }
    }

    private fun releaseCallResourcesOnExecutor() {
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null

        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { localVideoTrackInternal?.dispose() }
        localVideoTrackInternal = null
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { audioSource?.dispose() }
        audioSource = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null

        _iceConnected.value = false
        _networkQuality.value = VoipNetworkQuality.GOOD
        _debugInfo.value = WebRtcDebugInfo()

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
                audioFocusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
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
