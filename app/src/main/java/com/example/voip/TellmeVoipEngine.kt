package com.example.voip

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import com.example.data.TellmeCrypto
import com.example.data.TellmeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Encrypted real-time VoIP audio engine using Android AudioRecord/AudioTrack,
 * G.711 mu-law compression, and AES-256-GCM frame encryption via TellmeCrypto.
 */
class TellmeVoipEngine(
    private val context: Context,
    private val repository: TellmeRepository
) {
    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 3_200 // 200ms per packet at 16 kHz
    }

    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    @Volatile
    private var isMuted = false

    @Volatile
    private var isRunning = false

    @Volatile
    private var activeCallId: String? = null

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        callId: String,
        roomId: String,
        myUid: String,
        peerUid: String,
        speakerOn: Boolean = false
    ) {
        if (isRunning && activeCallId == callId) return
        stop()
        activeCallId = callId
        isRunning = true

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching {
            audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = speakerOn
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
            }.getOrNull() ?: return@launch

            if (record.state != AudioRecord.STATE_INITIALIZED) {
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
                            encodeMuLaw(pcmBuffer, read)
                        }
                        val encrypted = TellmeCrypto.encryptBytes(muLaw, scopeKey)
                        repository.pushVoipAudioFrame(callId, myUid, seq++, encrypted)
                    } else {
                        delay(40L)
                    }
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { record.stop() }
                runCatching { record.release() }
                runCatching { echoCanceler?.release() }
                runCatching { noiseSuppressor?.release() }
                echoCanceler = null
                noiseSuppressor = null
            }
        }

        playbackJob = scope.launch(Dispatchers.IO) {
            val minPlayBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(CHUNK_SAMPLES * 4)

            val track = runCatching {
                AudioTrack.Builder()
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
                    .build()
            }.getOrNull() ?: return@launch

            var lastSeq = 0L
            try {
                track.play()
                while (isActive && isRunning) {
                    val packet = repository.fetchVoipAudioFrame(callId, peerUid)
                    if (packet != null && packet.first > lastSeq) {
                        lastSeq = packet.first
                        val decodedMuLaw = TellmeCrypto.decryptBytes(packet.second, scopeKey)
                        if (decodedMuLaw != null && decodedMuLaw.isNotEmpty()) {
                            val pcm = decodeMuLaw(decodedMuLaw)
                            track.write(pcm, 0, pcm.size)
                        }
                    }
                    delay(120L)
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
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
        captureJob?.cancel()
        playbackJob?.cancel()
        captureJob = null
        playbackJob = null
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = false
            audioManager?.mode = AudioManager.MODE_NORMAL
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
