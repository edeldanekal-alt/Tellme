package com.example.voip

import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import com.aistudio.tellme.kqmtxz.BuildConfig
import com.example.data.TellmeRepository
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
import org.webrtc.MediaStreamTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Modern P2P WebRTC calling engine (UDP + DTLS-SRTP).
 * Firebase RTDB is used EXCLUSIVELY for signaling (SDP offer/answer + ICE candidates)
 * at calls/{callId}. Zero audio or video bytes pass through Firebase.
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

        val AUDIO_CODEC_PRIORITY = listOf("opus")
        // Hardware H264 first (fastest encode/decode & instant first frame on Android/MIUI), then VP8, then VP9
        val VIDEO_CODEC_PRIORITY = listOf("H264", "VP8", "VP9")

        val FREE_STUN_URLS = listOf(
            "stun:stun.l.google.com:19302",
            "stun:stun1.l.google.com:19302",
            "stun:stun2.l.google.com:19302",
            "stun:stun3.l.google.com:19302",
            "stun:stun4.l.google.com:19302",
            "stun:stun.cloudflare.com:3478",
            "stun:global.stun.twilio.com:3478"
        )
        val FREE_OPENRELAY_TURN_URLS = listOf(
            "turn:openrelay.metered.ca:80",
            "turn:openrelay.metered.ca:443",
            "turn:openrelay.metered.ca:80?transport=tcp",
            "turn:openrelay.metered.ca:443?transport=tcp",
            "turns:openrelay.metered.ca:443?transport=tcp",
            "turn:a.relay.metered.ca:80",
            "turn:a.relay.metered.ca:443?transport=tcp"
        )
        const val FREE_OPENRELAY_USERNAME = "openrelayproject"
        const val FREE_OPENRELAY_CREDENTIAL = "openrelayproject"

        internal data class TurnConfig(
            val urls: List<String>,
            val username: String,
            val credential: String,
            val isDefaultFreeFallback: Boolean
        )

        /**
         * Uses optional BuildConfig override when fully provided; otherwise defaults
         * directly to the free OpenRelay TURN servers so no paid service or manual
         * secret setup is required.
         */
        internal fun resolveTurnConfig(
            configuredUrlsRaw: String,
            configuredUsername: String,
            configuredCredential: String
        ): TurnConfig {
            val urls = configuredUrlsRaw.split(",")
                .map { it.trim() }
                .filter { it.isNotBlank() }
            val user = configuredUsername.trim()
            val cred = configuredCredential.trim()
            return if (urls.isNotEmpty() && user.isNotBlank() && cred.isNotBlank()) {
                TurnConfig(
                    urls = urls,
                    username = user,
                    credential = cred,
                    isDefaultFreeFallback = false
                )
            } else {
                TurnConfig(
                    urls = FREE_OPENRELAY_TURN_URLS,
                    username = FREE_OPENRELAY_USERNAME,
                    credential = FREE_OPENRELAY_CREDENTIAL,
                    isDefaultFreeFallback = true
                )
            }
        }

        /**
         * Pure SDP helper that promotes preferred codecs (Opus for audio;
         * VP9 -> H264 -> AV1 -> VP8 for video) to the top of the m= line and enables
         * Opus FEC/DTX for resilient low-bandwidth voice.
         */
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

            // Optimize Opus for low-latency, packet-loss-resilient voice (FEC + DTX)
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

    private var activeScope: CoroutineScope? = null
    private var offerObserverJob: Job? = null
    private var answerObserverJob: Job? = null
    private var iceObserverJob: Job? = null
    private var statsJob: Job? = null
    private var iceRestartJob: Job? = null
    private var checkingWatchdogJob: Job? = null
    private val signalingExecutor = Executors.newSingleThreadExecutor()

    private val offerVersion = AtomicLong(0L)
    private val lastHandledOfferVersion = AtomicLong(0L)
    private val lastHandledAnswerVersion = AtomicLong(0L)
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val seenCandidateIds = mutableSetOf<String>()
    private val remoteDescSet = AtomicBoolean(false)
    private val isRestartingIce = AtomicBoolean(false)

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastNetworkId: String? = null

    private var prevPacketsLost: Long = 0L
    private var prevPacketsReceived: Long = 0L
    private var poorStreak = 0
    private var goodStreak = 0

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
            val audioDeviceModule = JavaAudioDeviceModule.builder(context.applicationContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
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
            Log.e(TAG, "WebRTC PeerConnectionFactory init FAILED: ${err.message}", err)
        }.getOrNull()
    }

    /**
     * Pre-initializes EglBase + PeerConnectionFactory in the background so
     * starting or answering a call has near-zero cold-start delay.
     */
    fun warmUp() {
        signalingExecutor.execute {
            ensureFactoryInitialized()
        }
    }

    private fun buildIceServers(): List<PeerConnection.IceServer> {
        val servers = mutableListOf<PeerConnection.IceServer>()

        // 1. Free Google STUN servers (direct P2P tried first — fastest & lowest latency)
        FREE_STUN_URLS.forEach { stunUrl ->
            servers.add(PeerConnection.IceServer.builder(stunUrl).createIceServer())
        }

        // 2. Free OpenRelay TURN fallback (UDP 80/443 + TCP 443 backup) when direct P2P fails
        val turnConfig = resolveTurnConfig(
            configuredUrlsRaw = runCatching { BuildConfig.TURN_URLS }.getOrNull().orEmpty(),
            configuredUsername = runCatching { BuildConfig.TURN_USERNAME }.getOrNull().orEmpty(),
            configuredCredential = runCatching { BuildConfig.TURN_CREDENTIAL }.getOrNull().orEmpty()
        )
        turnConfig.urls.forEach { turnUrl ->
            servers.add(
                PeerConnection.IceServer.builder(turnUrl)
                    .setUsername(turnConfig.username)
                    .setPassword(turnConfig.credential)
                    .createIceServer()
            )
        }
        if (turnConfig.isDefaultFreeFallback) {
            Log.i(TAG, "Configured ${FREE_STUN_URLS.size} Google STUN + ${turnConfig.urls.size} free OpenRelay TURN fallback server(s)")
        } else {
            Log.i(TAG, "Configured ${FREE_STUN_URLS.size} Google STUN + ${turnConfig.urls.size} custom TURN server(s)")
        }
        return servers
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
        pendingRemoteCandidates.clear()
        seenCandidateIds.clear()
        remoteDescSet.set(false)
        isRestartingIce.set(false)
        prevPacketsLost = 0L
        prevPacketsReceived = 0L
        poorStreak = 0
        goodStreak = 0
        _networkQuality.value = VoipNetworkQuality.GOOD
        _iceConnected.value = false
        isRunning = true

        configureAudioRouting(speakerOn || isVideoCall)

        val rtcConfig = PeerConnection.RTCConfiguration(buildIceServers()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            // Enable TCP candidates & pre-gather pool so restrictive WiFi/NATs connect fast
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            iceCandidatePoolSize = 4
            keyType = PeerConnection.KeyType.ECDSA
        }

        val pc = activeFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {
                Log.d(TAG, "signalingState=$state callId=$callId")
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                Log.i(TAG, "iceConnectionState=$state callId=$callId")
                when (state) {
                    PeerConnection.IceConnectionState.CHECKING -> {
                        if (isCallerRole) scheduleCheckingWatchdog(callId)
                    }
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        checkingWatchdogJob?.cancel()
                        checkingWatchdogJob = null
                        _iceConnected.value = true
                        isRestartingIce.set(false)
                        if (poorStreak == 0) _networkQuality.value = VoipNetworkQuality.GOOD
                        syncRemoteVideoTracks(peerConnection)
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        _networkQuality.value = VoipNetworkQuality.WEAK
                        if (isCallerRole) scheduleIceRestart(delayMs = 1_200L)
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        checkingWatchdogJob?.cancel()
                        checkingWatchdogJob = null
                        _iceConnected.value = false
                        _networkQuality.value = VoipNetworkQuality.WEAK
                        if (isCallerRole) scheduleIceRestart(delayMs = 300L)
                    }
                    PeerConnection.IceConnectionState.CLOSED -> {
                        checkingWatchdogJob?.cancel()
                        checkingWatchdogJob = null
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
                if (candidate == null || !isRunning) return
                repository.pushIceCandidate(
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
                val track = receiver?.track()
                if (track is VideoTrack || track?.kind() == MediaStreamTrack.VIDEO_TRACK_KIND) {
                    val vTrack = track as? VideoTrack ?: return
                    runCatching { vTrack.setEnabled(true) }
                    Log.i(TAG, "Remote VideoTrack attached callId=$callId")
                    _remoteVideoTrack.value = vTrack
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack || track?.kind() == MediaStreamTrack.VIDEO_TRACK_KIND) {
                    val vTrack = track as? VideoTrack ?: return
                    runCatching { vTrack.setEnabled(true) }
                    Log.i(TAG, "Remote VideoTrack via onTrack callId=$callId")
                    _remoteVideoTrack.value = vTrack
                }
            }
        })

        if (pc == null) {
            Log.e(TAG, "createPeerConnection returned null callId=$callId")
            stop()
            return
        }
        peerConnection = pc

        // Audio track with AEC, NS, AGC, Highpass filter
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

        // Video track (640x480@24fps start for instant <1s first frame & low latency over WiFi/NAT)
        if (isVideoCall) {
            val capturer = createCameraCapturer(useFrontCamera)
            if (capturer != null) {
                val vSource = activeFactory.createVideoSource(capturer.isScreencast)
                val helper = SurfaceTextureHelper.create("TellmeCaptureThread", activeEgl.eglBaseContext)
                capturer.initialize(helper, context.applicationContext, vSource.capturerObserver)
                runCatching { capturer.startCapture(640, 480, 24) }
                    .onFailure {
                        Log.w(TAG, "480p capture failed, falling back to 480x360@20: ${it.message}")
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
                applyVideoQualityParams(scaleDown = 1.0, maxFps = 24, maxBitrateBps = 900_000, minBitrateBps = 150_000)
            } else {
                Log.w(TAG, "No camera capturer available — ensuring recvonly video transceiver")
                runCatching {
                    pc.addTransceiver(
                        MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                        RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
                    )
                }
            }
        }

        // Start signaling listeners (Firebase used ONLY for SDP & ICE)
        startSignalingObservers(scope, callId)
        registerNetworkSwitchCallback()
        startAdaptiveStatsMonitor(scope)

        // Caller immediately creates and publishes Offer
        if (isCaller) {
            createAndSendOffer(iceRestart = false)
        }
    }

    private fun startSignalingObservers(scope: CoroutineScope, callId: String) {
        iceObserverJob = scope.launch(Dispatchers.IO) {
            repository.observeIceCandidates(callId = callId, fromCaller = !isCallerRole).collect { ice ->
                if (!isRunning || activeCallId != callId) return@collect
                synchronized(seenCandidateIds) {
                    if (!seenCandidateIds.add(ice.id)) return@collect
                }
                val candidate = IceCandidate(ice.sdpMid, ice.sdpMLineIndex, ice.candidate)
                signalingExecutor.execute {
                    if (!isRunning || activeCallId != callId) return@execute
                    if (remoteDescSet.get()) {
                        runCatching { peerConnection?.addIceCandidate(candidate) }
                    } else {
                        synchronized(pendingRemoteCandidates) {
                            pendingRemoteCandidates.add(candidate)
                        }
                    }
                }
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
                        Log.e(TAG, "setLocalDescription(offer) FAILED: $error")
                    }
                }, finalDesc)
            }

            override fun onCreateFailure(error: String?) {
                Log.e(TAG, "createOffer FAILED (iceRestart=$iceRestart): $error")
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
                syncRemoteVideoTracks(pc)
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
                                Log.e(TAG, "setLocalDescription(answer) FAILED: $error")
                            }
                        }, finalAnswer)
                    }

                    override fun onCreateFailure(error: String?) {
                        Log.e(TAG, "createAnswer FAILED: $error")
                    }
                }, constraints)
            }

            override fun onSetFailure(error: String?) {
                Log.e(TAG, "setRemoteDescription(offer) FAILED: $error")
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
                syncRemoteVideoTracks(pc)
                isRestartingIce.set(false)
                Log.i(TAG, "Remote Answer applied cleanly")
            }

            override fun onSetFailure(error: String?) {
                Log.e(TAG, "setRemoteDescription(answer) FAILED: $error")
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
        }
    }

    private fun syncRemoteVideoTracks(pc: PeerConnection?) {
        if (!isVideoCallActive || pc == null) return
        runCatching {
            val fromTransceiver = pc.transceivers
                .mapNotNull { it.receiver?.track() }
                .firstOrNull { it is VideoTrack || it.kind() == MediaStreamTrack.VIDEO_TRACK_KIND } as? VideoTrack
            val fromReceiver = fromTransceiver ?: pc.receivers
                .mapNotNull { it.track() }
                .firstOrNull { it is VideoTrack || it.kind() == MediaStreamTrack.VIDEO_TRACK_KIND } as? VideoTrack
            if (fromReceiver != null) {
                runCatching { fromReceiver.setEnabled(true) }
                if (_remoteVideoTrack.value !== fromReceiver) {
                    _remoteVideoTrack.value = fromReceiver
                }
            }
        }
    }

    private fun scheduleCheckingWatchdog(callId: String) {
        if (!isRunning || !isCallerRole) return
        if (checkingWatchdogJob?.isActive == true) return
        checkingWatchdogJob = activeScope?.launch(Dispatchers.IO) {
            delay(5_000L)
            if (!isRunning || activeCallId != callId || _iceConnected.value) return@launch
            Log.w(TAG, "ICE stuck in CHECKING >5s, triggering fast ICE restart callId=$callId")
            scheduleIceRestart(delayMs = 100L)
        }
    }

    private fun scheduleIceRestart(delayMs: Long) {
        if (!isRunning || !isCallerRole) return
        if (!isRestartingIce.compareAndSet(false, true)) return
        iceRestartJob?.cancel()
        iceRestartJob = activeScope?.launch(Dispatchers.IO) {
            delay(delayMs)
            if (!isRunning) {
                isRestartingIce.set(false)
                return@launch
            }
            Log.i(TAG, "Triggering WebRTC ICE Restart for fast recovery callId=$activeCallId")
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
                    Log.i(TAG, "Network changed ($prev -> $id), triggering ICE restart")
                    scheduleIceRestart(delayMs = 300L)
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
            Log.w(TAG, "NetworkCallback registration failed: ${err.message}")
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

                    if (isVideoCallActive) {
                        when {
                            poorStreak >= 4 -> {
                                _networkQuality.value = VoipNetworkQuality.AUDIO_ONLY
                                applyVideoQualityParams(scaleDown = 4.0, maxFps = 10)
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
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerOn
        }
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
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = speakerOn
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
        offerObserverJob = null
        answerObserverJob = null
        iceObserverJob = null
        statsJob = null
        iceRestartJob = null
        checkingWatchdogJob = null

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

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = false
            audioManager?.mode = AudioManager.MODE_NORMAL
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
