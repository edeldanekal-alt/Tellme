package com.example.voip

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import com.example.data.TellmeCrypto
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

enum class VoipNetworkQuality {
    GOOD,
    WEAK,
    AUDIO_ONLY
}

/**
 * Encrypted real-time VoIP audio + video engine using Android AudioRecord/AudioTrack
 * (with AEC, NoiseSuppressor, AGC, and G.711 mu-law PCM16) and encrypted JPEG video frame relay.
 */
class TellmeVoipEngine(
    private val context: Context,
    private val repository: TellmeRepository
) {
    companion object {
        private const val TAG = "TellmeCall"
        private const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 960 // 60ms ultra-low-latency packet at 16 kHz
    }

    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var videoPlaybackJob: Job? = null
    private var activeScope: CoroutineScope? = null

    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var autoGainControl: AutomaticGainControl? = null

    @Volatile
    private var isMuted = false

    @Volatile
    private var isRunning = false

    @Volatile
    private var activeCallId: String? = null

    @Volatile
    private var activeRoomId: String? = null

    @Volatile
    private var activeMyUid: String? = null

    private val videoSeq = AtomicLong(1L)
    private val videoUploadBusy = AtomicBoolean(false)
    private val lastVideoFrameSentAt = AtomicLong(0L)
    private val lastRemoteFrameAt = AtomicLong(0L)
    private var slowUploadStreak = 0

    private val _remoteVideoBitmap = MutableStateFlow<Bitmap?>(null)
    val remoteVideoBitmap: StateFlow<Bitmap?> = _remoteVideoBitmap.asStateFlow()

    private val _networkQuality = MutableStateFlow(VoipNetworkQuality.GOOD)
    val networkQuality: StateFlow<VoipNetworkQuality> = _networkQuality.asStateFlow()

    private var healthMonitorJob: Job? = null

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        callId: String,
        roomId: String,
        myUid: String,
        peerUid: String,
        speakerOn: Boolean = false,
        isVideoCall: Boolean = false
    ) {
        if (isRunning && activeCallId == callId) return
        stop()
        activeCallId = callId
        activeRoomId = roomId
        activeMyUid = myUid
        activeScope = scope
        videoSeq.set(1L)
        videoUploadBusy.set(false)
        lastVideoFrameSentAt.set(0L)
        lastRemoteFrameAt.set(System.currentTimeMillis())
        slowUploadStreak = 0
        _networkQuality.value = VoipNetworkQuality.GOOD
        isRunning = true

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching {
            audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = speakerOn || isVideoCall
        }

        val scopeKey = TellmeCrypto.voipCallScope(callId, roomId)

        captureJob = scope.launch(Dispatchers.IO) {
            val minRecBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(CHUNK_SAMPLES * 4)

            val record = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minRecBuf
                )
            }.onFailure { err ->
                Log.e(TAG, "AudioRecord creation failed (callId=$callId): ${err.message}", err)
            }.getOrNull() ?: return@launch

            if (record.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "AudioRecord not initialized (state=${record.state}, callId=$callId) — check RECORD_AUDIO permission")
                runCatching { record.release() }
                return@launch
            }

            runCatching {
                if (AcousticEchoCanceler.isAvailable()) {
                    echoCanceler = AcousticEchoCanceler.create(record.audioSessionId)?.apply {
                        enabled = true
                    }
                }
                if (NoiseSuppressor.isAvailable()) {
                    noiseSuppressor = NoiseSuppressor.create(record.audioSessionId)?.apply {
                        enabled = true
                    }
                }
                if (AutomaticGainControl.isAvailable()) {
                    autoGainControl = AutomaticGainControl.create(record.audioSessionId)?.apply {
                        enabled = true
                    }
                }
            }

            val pcmBuffer = ShortArray(CHUNK_SAMPLES)
            var seq = 1L

            try {
                record.startRecording()
                while (isActive && isRunning) {
                    val read = record.read(pcmBuffer, 0, pcmBuffer.size)
                    if (read > 0) {
                        val muLaw = if (isMuted) {
                            ByteArray(read) { 0xFF.toByte() }
                        } else {
                            applyVoiceClarityFilter(pcmBuffer, read)
                            encodeMuLaw(pcmBuffer, read)
                        }
                        val encrypted = TellmeCrypto.encryptBytes(muLaw, scopeKey)
                        repository.pushVoipAudioFrame(callId, myUid, seq++, encrypted)
                    } else {
                        delay(30L)
                    }
                }
            } catch (t: Throwable) {
                if (isRunning) {
                    Log.e(TAG, "Audio capture loop failed (callId=$callId): ${t.message}", t)
                }
            } finally {
                runCatching { record.stop() }
                runCatching { record.release() }
                runCatching { echoCanceler?.release() }
                runCatching { noiseSuppressor?.release() }
                runCatching { autoGainControl?.release() }
                echoCanceler = null
                noiseSuppressor = null
                autoGainControl = null
            }
        }

        playbackJob = scope.launch(Dispatchers.IO) {
            val minPlayBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(CHUNK_SAMPLES * 4)

            val track = runCatching {
                val builder = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minPlayBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                }
                builder.build()
            }.onFailure { err ->
                Log.e(TAG, "AudioTrack creation failed (callId=$callId): ${err.message}", err)
            }.getOrNull() ?: return@launch

            if (track.state != AudioTrack.STATE_INITIALIZED) {
                Log.e(TAG, "AudioTrack not initialized (state=${track.state}, callId=$callId)")
                runCatching { track.release() }
                return@launch
            }

            var lastSeq = 0L
            var decryptFailCount = 0
            try {
                track.play()
                repository.observeVoipAudioFrame(callId, peerUid).collect { packet ->
                    if (!isRunning) return@collect
                    if (packet.first > lastSeq) {
                        lastSeq = packet.first
                        val decodedMuLaw = TellmeCrypto.decryptBytes(packet.second, scopeKey)
                        if (decodedMuLaw != null && decodedMuLaw.isNotEmpty()) {
                            val pcm = decodeMuLaw(decodedMuLaw)
                            track.write(pcm, 0, pcm.size)
                        } else {
                            decryptFailCount++
                            if (decryptFailCount == 1 || decryptFailCount % 25 == 0) {
                                Log.w(TAG, "VoIP audio decrypt returned null/empty (count=$decryptFailCount, callId=$callId, seq=${packet.first})")
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                if (isRunning) {
                    Log.e(TAG, "Audio playback loop failed (callId=$callId): ${t.message}", t)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }

        if (isVideoCall) {
            videoPlaybackJob = scope.launch(Dispatchers.IO) {
                var lastVideoSeq = 0L
                val options = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                try {
                    repository.observeVoipVideoFrame(callId, peerUid).collect { packet ->
                        if (!isRunning) return@collect
                        if (packet.first > lastVideoSeq) {
                            lastVideoSeq = packet.first
                            lastRemoteFrameAt.set(System.currentTimeMillis())
                            if (packet.second == "VIDEO_OFF") {
                                _remoteVideoBitmap.value = null
                            } else {
                                val jpegBytes = TellmeCrypto.decryptBytes(packet.second, scopeKey)
                                if (jpegBytes != null && jpegBytes.isNotEmpty()) {
                                    val bmp = runCatching {
                                        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, options)
                                    }.getOrNull()
                                    if (bmp != null) {
                                        _remoteVideoBitmap.value = bmp
                                        if (slowUploadStreak == 0) {
                                            _networkQuality.value = VoipNetworkQuality.GOOD
                                        }
                                    }
                                } else {
                                    Log.w(TAG, "VoIP video decrypt returned null/empty (callId=$callId, seq=${packet.first})")
                                }
                            }
                        }
                    }
                } catch (t: Throwable) {
                    if (isRunning) {
                        Log.e(TAG, "Video playback loop failed (callId=$callId): ${t.message}", t)
                    }
                }
            }

            healthMonitorJob = scope.launch(Dispatchers.IO) {
                while (isActive && isRunning) {
                    delay(2_000L)
                    val silenceMs = System.currentTimeMillis() - lastRemoteFrameAt.get()
                    _networkQuality.value = when {
                        silenceMs >= 9_000L || slowUploadStreak >= 5 -> VoipNetworkQuality.AUDIO_ONLY
                        silenceMs >= 4_500L || slowUploadStreak >= 2 -> VoipNetworkQuality.WEAK
                        else -> VoipNetworkQuality.GOOD
                    }
                }
            }
        }
    }

    fun sendLocalVideoFrame(jpegBytes: ByteArray) {
        if (!isRunning || jpegBytes.isEmpty()) return
        val callId = activeCallId ?: return
        val roomId = activeRoomId ?: return
        val myUid = activeMyUid ?: return
        val scope = activeScope ?: return

        val quality = _networkQuality.value
        val minIntervalMs = when (quality) {
            VoipNetworkQuality.GOOD -> 60L
            VoipNetworkQuality.WEAK -> 220L
            VoipNetworkQuality.AUDIO_ONLY -> 900L
        }
        val now = System.currentTimeMillis()
        if (now - lastVideoFrameSentAt.get() < minIntervalMs) return
        if (!videoUploadBusy.compareAndSet(false, true)) return
        lastVideoFrameSentAt.set(now)

        scope.launch(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            try {
                // Downscale payload gently under weak network instead of dropping the call
                val outboundBytes = if (quality != VoipNetworkQuality.GOOD && jpegBytes.size > 14_000) {
                    runCatching {
                        val rawBmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
                        if (rawBmp != null) {
                            val targetW = if (quality == VoipNetworkQuality.WEAK) 320 else 192
                            val ratio = targetW.toFloat() / rawBmp.width.coerceAtLeast(1)
                            val scaled = if (ratio < 1f) {
                                Bitmap.createScaledBitmap(
                                    rawBmp,
                                    targetW,
                                    (rawBmp.height * ratio).toInt().coerceAtLeast(120),
                                    true
                                )
                            } else rawBmp
                            val out = java.io.ByteArrayOutputStream()
                            val compQ = if (quality == VoipNetworkQuality.WEAK) 52 else 36
                            scaled.compress(Bitmap.CompressFormat.JPEG, compQ, out)
                            if (scaled != rawBmp) rawBmp.recycle()
                            scaled.recycle()
                            out.toByteArray()
                        } else jpegBytes
                    }.getOrDefault(jpegBytes)
                } else {
                    jpegBytes
                }

                val scopeKey = TellmeCrypto.voipCallScope(callId, roomId)
                val encrypted = TellmeCrypto.encryptBytes(outboundBytes, scopeKey)
                repository.pushVoipVideoFrame(
                    callId = callId,
                    senderUid = myUid,
                    seq = videoSeq.getAndIncrement(),
                    encryptedPayload = encrypted
                )
                val elapsed = System.currentTimeMillis() - started
                if (elapsed > 650L) {
                    slowUploadStreak = (slowUploadStreak + 1).coerceAtMost(8)
                } else {
                    slowUploadStreak = (slowUploadStreak - 1).coerceAtLeast(0)
                }
            } catch (t: Throwable) {
                slowUploadStreak = (slowUploadStreak + 1).coerceAtMost(8)
                Log.w(TAG, "Video frame upload failed (callId=$callId, streak=$slowUploadStreak): ${t.message}")
            } finally {
                videoUploadBusy.set(false)
            }
        }
    }

    fun notifyLocalVideoPaused() {
        val callId = activeCallId ?: return
        val myUid = activeMyUid ?: return
        val scope = activeScope ?: return
        scope.launch(Dispatchers.IO) {
            repository.pushVoipVideoFrame(
                callId = callId,
                senderUid = myUid,
                seq = videoSeq.getAndIncrement(),
                encryptedPayload = "VIDEO_OFF"
            )
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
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
        activeRoomId = null
        activeMyUid = null
        activeScope = null
        captureJob?.cancel()
        playbackJob?.cancel()
        videoPlaybackJob?.cancel()
        healthMonitorJob?.cancel()
        captureJob = null
        playbackJob = null
        videoPlaybackJob = null
        healthMonitorJob = null
        videoUploadBusy.set(false)
        slowUploadStreak = 0
        _networkQuality.value = VoipNetworkQuality.GOOD
        _remoteVideoBitmap.value = null
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = false
            audioManager?.mode = AudioManager.MODE_NORMAL
        }
    }

    /**
     * Soft noise gate + gentle peak limiter to keep voice clear without clipping.
     */
    private fun applyVoiceClarityFilter(samples: ShortArray, count: Int) {
        var peak = 0
        for (i in 0 until count) {
            val a = abs(samples[i].toInt())
            if (a > peak) peak = a
        }
        if (peak < 180) {
            // Very low background hum below noise floor -> silence cleanly
            for (i in 0 until count) samples[i] = 0
            return
        }
        if (peak in 180..7000) {
            val gain = (12000f / peak.toFloat()).coerceAtMost(2.2f)
            for (i in 0 until count) {
                samples[i] = (samples[i] * gain).toInt().coerceIn(-32000, 32000).toShort()
            }
        }
    }

    private fun encodeMuLaw(samples: ShortArray, count: Int): ByteArray {
        val out = ByteArray(count)
        for (i in 0 until count) {
            out[i] = linearToMuLaw(samples[i].toInt())
        }
        return out
    }

    private fun decodeMuLaw(bytes: ByteArray): ShortArray {
        val out = ShortArray(bytes.size)
        for (i in bytes.indices) {
            out[i] = muLawToLinear(bytes[i])
        }
        return out
    }

    private fun linearToMuLaw(sample: Int): Byte {
        var s = sample
        val sign = if (s < 0) {
            s = -s
            0x80
        } else {
            0
        }
        if (s > 32635) s = 32635
        s += 0x84
        var exponent = 7
        var expMask = 0x4000
        while ((s and expMask) == 0 && exponent > 0) {
            exponent--
            expMask = expMask ushr 1
        }
        val mantissa = (s shr (exponent + 3)) and 0x0F
        return (sign or (exponent shl 4) or mantissa).inv().toByte()
    }

    private fun muLawToLinear(muByte: Byte): Short {
        val u = muByte.toInt().inv() and 0xFF
        val sign = u and 0x80
        val exponent = (u shr 4) and 0x07
        val mantissa = u and 0x0F
        var sample = ((mantissa shl 3) + 0x84) shl exponent
        sample -= 0x84
        return (if (sign != 0) -sample else sample).toShort()
    }
}
