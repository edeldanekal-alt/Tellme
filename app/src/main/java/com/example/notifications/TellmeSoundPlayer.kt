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
            runCatching {
                val mp = MediaPlayer.create(context.applicationContext, R.raw.sent_ping) ?: return@runCatching
                mp.setVolume(0.38f, 0.38f)
                mp.setOnCompletionListener { it.release() }
                mp.setOnErrorListener { player, _, _ ->
                    player.release()
                    true
                }
                mp.start()
            }
        }
    }

    fun previewRingtone(context: Context, ringtone: TellmeRingtone) {
        stopPreview()
        val resId = rawResForRingtone(ringtone) ?: return
        mainHandler.post {
            runCatching {
                val mp = MediaPlayer.create(context.applicationContext, resId) ?: return@runCatching
                mp.setVolume(0.85f, 0.85f)
                mp.setOnCompletionListener { player ->
                    if (activePreviewPlayer === player) activePreviewPlayer = null
                    player.release()
                }
                mp.setOnErrorListener { player, _, _ ->
                    if (activePreviewPlayer === player) activePreviewPlayer = null
                    player.release()
                    true
                }
                activePreviewPlayer = mp
                mp.start()
            }
        }
    }

    fun stopPreview() {
        mainHandler.post {
            runCatching {
                activePreviewPlayer?.stop()
                activePreviewPlayer?.release()
            }
            activePreviewPlayer = null
        }
    }

    fun startCallRingTone(context: Context, ringtone: TellmeRingtone, isIncoming: Boolean) {
        stopCallRingTone()
        val resId = rawResForRingtone(if (ringtone == TellmeRingtone.SILENT && isIncoming) TellmeRingtone.CHIME else ringtone)
            ?: R.raw.ringtone_soft
        mainHandler.post {
            runCatching {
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
                    prepare()
                    start()
                }
                activeLoopPlayer = mp
            }
        }
    }

    fun stopCallRingTone() {
        mainHandler.post {
            runCatching {
                activeLoopPlayer?.stop()
                activeLoopPlayer?.release()
            }
            activeLoopPlayer = null
        }
    }
}
