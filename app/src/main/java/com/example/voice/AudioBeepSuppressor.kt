package com.example.voice

import android.content.Context
import android.media.AudioManager

/**
 * Temporarily mutes STREAM_NOTIFICATION and STREAM_SYSTEM right before
 * SpeechRecognizer.startListening() to suppress Android's "tun-tun" start/stop beep,
 * then safely restores the original volumes immediately afterward.
 */
class AudioBeepSuppressor(context: Context) {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var savedNotificationVolume: Int? = null
    private var savedSystemVolume: Int? = null
    private var isMuted = false

    fun mute() {
        val am = audioManager ?: return
        if (isMuted || am.isVolumeFixed) return
        runCatching {
            savedNotificationVolume = am.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
            am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)
        }
        runCatching {
            savedSystemVolume = am.getStreamVolume(AudioManager.STREAM_SYSTEM)
            am.setStreamVolume(AudioManager.STREAM_SYSTEM, 0, 0)
        }
        isMuted = true
    }

    fun restore() {
        val am = audioManager ?: return
        if (!isMuted) return
        savedNotificationVolume?.let { vol ->
            runCatching { am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, vol, 0) }
        }
        savedSystemVolume?.let { vol ->
            runCatching { am.setStreamVolume(AudioManager.STREAM_SYSTEM, vol, 0) }
        }
        savedNotificationVolume = null
        savedSystemVolume = null
        isMuted = false
    }
}
