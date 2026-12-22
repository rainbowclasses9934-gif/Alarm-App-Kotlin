package com.example.voice

import android.content.Context
import android.media.AudioManager
import android.os.Build

/**
 * Safely suppresses Android / Samsung One UI SpeechRecognizer start & stop
 * ("tun-tun") beep tones across STREAM_MUSIC, STREAM_NOTIFICATION, and STREAM_SYSTEM,
 * restoring every exact original stream state immediately before TTS speaks or when
 * listening stops/pauses/destroys.
 */
class AudioBeepSuppressor(context: Context) {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private data class SavedStreamState(
        val streamType: Int,
        val previousVolume: Int,
        val wasMuted: Boolean,
        val usedAdjustMute: Boolean
    )

    private val savedStates = mutableListOf<SavedStreamState>()
    private var isSuppressed = false

    private val targetStreams = intArrayOf(
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_SYSTEM
    )

    @Synchronized
    fun mute() {
        val am = audioManager ?: return
        if (isSuppressed || am.isVolumeFixed) return

        savedStates.clear()
        for (stream in targetStreams) {
            val prevVol = runCatching { am.getStreamVolume(stream) }.getOrNull() ?: continue
            val wasMuted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching { am.isStreamMute(stream) }.getOrDefault(prevVol == 0)
            } else {
                prevVol == 0
            }

            if (wasMuted || prevVol == 0) {
                continue
            }

            var usedAdjustMute = false
            val setSucceeded = runCatching {
                am.setStreamVolume(stream, 0, 0)
                am.getStreamVolume(stream) == 0
            }.getOrDefault(false)

            if (!setSucceeded && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                usedAdjustMute = runCatching {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0)
                    true
                }.getOrDefault(false)
            }

            savedStates.add(
                SavedStreamState(
                    streamType = stream,
                    previousVolume = prevVol,
                    wasMuted = wasMuted,
                    usedAdjustMute = usedAdjustMute
                )
            )
        }
        isSuppressed = true
    }

    @Synchronized
    fun restore() {
        val am = audioManager ?: return
        if (!isSuppressed) return

        for (saved in savedStates) {
            if (saved.usedAdjustMute && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                runCatching {
                    am.adjustStreamVolume(saved.streamType, AudioManager.ADJUST_UNMUTE, 0)
                }
            }
            if (!saved.wasMuted && saved.previousVolume > 0) {
                runCatching {
                    am.setStreamVolume(saved.streamType, saved.previousVolume, 0)
                }
            }
        }
        savedStates.clear()
        isSuppressed = false
    }
}
