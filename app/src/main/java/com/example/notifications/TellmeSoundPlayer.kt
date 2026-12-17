package com.example.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.aistudio.tellme.kqmtxz.R
import com.example.data.TellmeRingtone

object TellmeSoundPlayer {
    private var activePreviewPlayer: MediaPlayer? = null
    private var activeLoopPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun rawResForRingtone(ringtone: TellmeRingtone): Int? {
        return when (ringtone) {
            TellmeRingtone.CHIME -> R.raw.ringtone_chime
            TellmeRingtone.CALL_CLASSIC -> R.raw.ringtone_call_classic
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

    fun playOutgoingSentPing(context: Context) {
        mainHandler.post {
            try {
                val mp = MediaPlayer.create(context.applicationContext, R.raw.sent_ping) ?: return@post
                mp.setVolume(0.38f, 0.38f)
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

    fun previewRingtone(context: Context, ringtone: TellmeRingtone) {
        stopPreview()
        val resId = rawResForRingtone(ringtone) ?: return
        mainHandler.post {
            try {
                val mp = MediaPlayer.create(context.applicationContext, resId) ?: return@post
                mp.setVolume(0.85f, 0.85f)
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

    fun startCallRingTone(context: Context, ringtone: TellmeRingtone, isIncoming: Boolean) {
        stopCallRingTone()
        val effectiveRingtone = if (ringtone == TellmeRingtone.SILENT && !isIncoming) {
            TellmeRingtone.DEFAULT_CALL
        } else {
            ringtone
        }
        val resId = rawResForRingtone(effectiveRingtone) ?: return
        mainHandler.post {
            try {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(
                                if (isIncoming) AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                                else AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING
                            )
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    val uri = Uri.parse("android.resource://${context.packageName}/$resId")
                    setDataSource(context.applicationContext, uri)
                    isLooping = true
                    val vol = if (isIncoming) 0.85f else 0.35f
                    setVolume(vol, vol)
                    setOnErrorListener { player, _, _ ->
                        if (activeLoopPlayer === player) activeLoopPlayer = null
                        runCatching { player.release() }
                        true
                    }
                    prepare()
                    start()
                }
                activeLoopPlayer = mp
            } catch (_: Throwable) {
            }
        }
    }

    fun stopCallRingTone() {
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
