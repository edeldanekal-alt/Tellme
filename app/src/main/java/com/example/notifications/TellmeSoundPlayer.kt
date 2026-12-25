package com.example.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.aistudio.tellme.kqmtxz.R
import com.example.data.TellmeRingtone

import java.io.File

object TellmeSoundPlayer {
    private var activePreviewPlayer: MediaPlayer? = null
    private var activeIncomingPlayer: MediaPlayer? = null
    private var activeLoopPlayer: MediaPlayer? = null
    @Volatile
    private var activeVibrator: Vibrator? = null
    private var activeWelcomePlayer: MediaPlayer? = null
    @Volatile
    private var welcomePlayedThisProcess: Boolean = false
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * Plays the soft-spoken female humanoid narration "Welcome to Tellme" once per app open,
     * no looping, at 40% volume.
     */
    fun playWelcomeNarration(context: Context) {
        if (welcomePlayedThisProcess) return
        welcomePlayedThisProcess = true
        val appCtx = context.applicationContext
        mainHandler.post {
            try {
                val previous = activeWelcomePlayer
                activeWelcomePlayer = null
                if (previous != null) {
                    runCatching { if (previous.isPlaying) previous.stop() }
                    runCatching { previous.release() }
                }
                val mp = createConfiguredPlayer(
                    context = appCtx,
                    resId = R.raw.welcome_tellme,
                    usage = AudioAttributes.USAGE_MEDIA,
                    volume = 0.40f,
                    looping = false
                ) ?: return@post
                mp.setOnCompletionListener { player ->
                    if (activeWelcomePlayer === player) activeWelcomePlayer = null
                    runCatching { player.release() }
                }
                mp.setOnErrorListener { player, _, _ ->
                    if (activeWelcomePlayer === player) activeWelcomePlayer = null
                    runCatching { player.release() }
                    true
                }
                activeWelcomePlayer = mp
                mp.start()
            } catch (_: Throwable) {
            }
        }
    }

    fun rawResForRingtone(ringtone: TellmeRingtone): Int? {
        return when (ringtone) {
            TellmeRingtone.CHIME -> R.raw.ringtone_chime
            TellmeRingtone.AURORA -> R.raw.ringtone_aurora
            TellmeRingtone.BUBBLE -> R.raw.ringtone_bubble
            TellmeRingtone.HARMONY -> R.raw.ringtone_harmony
            TellmeRingtone.CALL_CLASSIC -> R.raw.ringtone_call_classic
            TellmeRingtone.CALL_DIGITAL -> R.raw.ringtone_call_digital
            TellmeRingtone.CALL_MARIMBA -> R.raw.ringtone_call_marimba
            TellmeRingtone.CALL_GALAXY -> R.raw.ringtone_call_galaxy
            TellmeRingtone.CRYSTAL -> R.raw.ringtone_crystal
            TellmeRingtone.DOVE -> R.raw.ringtone_dove
            TellmeRingtone.SOFT -> R.raw.ringtone_soft
            TellmeRingtone.SILENT -> null
        }
    }

    fun ringtoneUri(context: Context, ringtone: TellmeRingtone): Uri? {
        val resId = rawResForRingtone(ringtone) ?: return null
        return Uri.parse("android.resource://${context.packageName}/$resId")
    }

    private fun createConfiguredPlayer(
        context: Context,
        resId: Int,
        usage: Int,
        volume: Float,
        looping: Boolean = false
    ): MediaPlayer? {
        val appCtx = context.applicationContext
        val afd = runCatching { appCtx.resources.openRawResourceFd(resId) }.getOrNull()
        return try {
            if (afd != null) {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    runCatching { afd.close() }
                    isLooping = looping
                    setVolume(volume, volume)
                    prepare()
                }
            } else {
                MediaPlayer.create(appCtx, resId)?.apply {
                    isLooping = looping
                    setVolume(volume, volume)
                }
            }
        } catch (_: Throwable) {
            runCatching { afd?.close() }
            null
        }
    }

    private fun createConfiguredFilePlayer(
        filePath: String,
        usage: Int,
        volume: Float,
        looping: Boolean = false
    ): MediaPlayer? {
        val file = File(filePath)
        if (!file.exists() || file.length() <= 0L) return null
        return try {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(file.absolutePath)
                isLooping = looping
                setVolume(volume, volume)
                prepare()
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun playOutgoingSentPing(context: Context) {
        mainHandler.post {
            try {
                val mp = createConfiguredPlayer(
                    context = context,
                    resId = R.raw.sent_ping,
                    usage = AudioAttributes.USAGE_NOTIFICATION,
                    volume = 0.38f
                ) ?: return@post
                mp.setOnCompletionListener { runCatching { it.release() } }
                mp.setOnErrorListener { player, _, _ ->
                    runCatching { player.release() }
                    true
                }
                mp.start()
            } catch (_: Throwable) {
            }
        }
    }

    fun playIncomingMessageTone(
        context: Context,
        ringtone: TellmeRingtone,
        volume: Float = 0.88f,
        customFilePath: String? = null
    ) {
        val validCustom = customFilePath?.takeIf { it.isNotBlank() && File(it).let { f -> f.exists() && f.length() > 0L } }
        val resId = if (validCustom == null) rawResForRingtone(ringtone) ?: return else 0
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null && audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            return
        }
        mainHandler.post {
            try {
                val previous = activeIncomingPlayer
                activeIncomingPlayer = null
                if (previous != null) {
                    runCatching { if (previous.isPlaying) previous.stop() }
                    runCatching { previous.release() }
                }
                val mp = if (validCustom != null) {
                    createConfiguredFilePlayer(
                        filePath = validCustom,
                        usage = AudioAttributes.USAGE_NOTIFICATION,
                        volume = volume
                    )
                } else {
                    createConfiguredPlayer(
                        context = context,
                        resId = resId,
                        usage = AudioAttributes.USAGE_NOTIFICATION,
                        volume = volume
                    )
                } ?: return@post
                mp.setOnCompletionListener { player ->
                    if (activeIncomingPlayer === player) activeIncomingPlayer = null
                    runCatching { player.release() }
                }
                mp.setOnErrorListener { player, _, _ ->
                    if (activeIncomingPlayer === player) activeIncomingPlayer = null
                    runCatching { player.release() }
                    true
                }
                activeIncomingPlayer = mp
                mp.start()
            } catch (_: Throwable) {
            }
        }
    }

    fun previewRingtone(context: Context, ringtone: TellmeRingtone) {
        stopPreview()
        val resId = rawResForRingtone(ringtone) ?: return
        mainHandler.post {
            try {
                val mp = createConfiguredPlayer(
                    context = context,
                    resId = resId,
                    usage = AudioAttributes.USAGE_MEDIA,
                    volume = 0.88f
                ) ?: return@post
                mp.setOnCompletionListener { player ->
                    if (activePreviewPlayer === player) activePreviewPlayer = null
                    runCatching { player.release() }
                }
                mp.setOnErrorListener { player, _, _ ->
                    if (activePreviewPlayer === player) activePreviewPlayer = null
                    runCatching { player.release() }
                    true
                }
                activePreviewPlayer = mp
                mp.start()
            } catch (_: Throwable) {
            }
        }
    }

    fun previewCustomAudioFile(filePath: String) {
        stopPreview()
        if (filePath.isBlank()) return
        mainHandler.post {
            try {
                val mp = createConfiguredFilePlayer(
                    filePath = filePath,
                    usage = AudioAttributes.USAGE_MEDIA,
                    volume = 0.88f
                ) ?: return@post
                mp.setOnCompletionListener { player ->
                    if (activePreviewPlayer === player) activePreviewPlayer = null
                    runCatching { player.release() }
                }
                mp.setOnErrorListener { player, _, _ ->
                    if (activePreviewPlayer === player) activePreviewPlayer = null
                    runCatching { player.release() }
                    true
                }
                activePreviewPlayer = mp
                mp.start()
            } catch (_: Throwable) {
            }
        }
    }

    fun stopPreview() {
        mainHandler.post {
            val player = activePreviewPlayer
            activePreviewPlayer = null
            if (player != null) {
                runCatching { if (player.isPlaying) player.stop() }
                runCatching { player.release() }
            }
        }
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    private fun startRingVibration(context: Context) {
        val vibrator = resolveVibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        runCatching {
            val pattern = longArrayOf(0L, 650L, 450L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createWaveform(pattern, 0)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_RINGTONE)
                        .build()
                    vibrator.vibrate(effect, attrs)
                } else {
                    vibrator.vibrate(effect)
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, 0)
            }
            activeVibrator = vibrator
        }
    }

    private fun stopRingVibration() {
        val vibrator = activeVibrator
        activeVibrator = null
        if (vibrator != null) {
            runCatching { vibrator.cancel() }
        }
    }

    fun startCallRingTone(
        context: Context,
        ringtone: TellmeRingtone,
        isIncoming: Boolean,
        customFilePath: String? = null,
        vibrateEnabled: Boolean = true
    ) {
        stopCallRingTone()
        val validCustom = if (isIncoming) {
            customFilePath?.takeIf { it.isNotBlank() && File(it).let { f -> f.exists() && f.length() > 0L } }
        } else {
            null
        }
        val audioManager = if (isIncoming) {
            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        } else {
            null
        }
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (isIncoming && vibrateEnabled && ringerMode != AudioManager.RINGER_MODE_SILENT) {
            startRingVibration(context)
        }
        val resId = if (isIncoming) {
            if (ringerMode == AudioManager.RINGER_MODE_SILENT || ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
                return
            }
            if (validCustom == null) rawResForRingtone(ringtone) ?: return else 0
        } else {
            // Soft, calm conventional landline ringback tone ("tuut... tuut...") for outgoing calls
            R.raw.ringback_classic
        }
        mainHandler.post {
            try {
                val usage = if (isIncoming) {
                    AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                } else {
                    AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING
                }
                val vol = if (isIncoming) 0.92f else 0.35f
                val mp = if (validCustom != null) {
                    createConfiguredFilePlayer(
                        filePath = validCustom,
                        usage = usage,
                        volume = vol,
                        looping = true
                    )
                } else {
                    createConfiguredPlayer(
                        context = context,
                        resId = resId,
                        usage = usage,
                        volume = vol,
                        looping = true
                    )
                } ?: return@post
                mp.setOnErrorListener { player, _, _ ->
                    if (activeLoopPlayer === player) activeLoopPlayer = null
                    runCatching { player.release() }
                    true
                }
                activeLoopPlayer = mp
                mp.start()
            } catch (_: Throwable) {
            }
        }
    }

    fun stopCallRingTone() {
        stopRingVibration()
        mainHandler.post {
            val player = activeLoopPlayer
            activeLoopPlayer = null
            if (player != null) {
                runCatching { if (player.isPlaying) player.stop() }
                runCatching { player.release() }
            }
        }
    }
}
