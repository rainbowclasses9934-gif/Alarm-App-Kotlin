package com.example.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import com.example.data.AlarmDatabase
import com.example.data.AlarmItem
import com.example.data.PreferencesRepository
import com.example.data.TimeUtils
import com.example.data.VibrationPattern
import com.example.voice.VoiceAlarmTileService
import android.app.NotificationManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

class AlarmService : Service(), TextToSpeech.OnInitListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var fadeJob: Job? = null
    private var autoDismissJob: Job? = null
    private var flashlightJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeechText: String? = null
    private var currentAlarmId: Int = -1
    @Volatile
    private var isTorchOn = false
    private var isStopping = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        if (action == ACTION_STOP) {
            stopAlarmAndSelf()
            return START_NOT_STICKY
        }

        val alarmId = intent?.getIntExtra(AlarmConstants.EXTRA_ALARM_ID, -1) ?: -1
        val isPreview = intent?.getBooleanExtra(AlarmConstants.EXTRA_IS_PREVIEW, false) ?: false
        val snoozeCount = intent?.getIntExtra(AlarmConstants.EXTRA_SNOOZE_COUNT, 0) ?: 0
        currentAlarmId = alarmId
        isStopping = false

        NotificationHelper.createChannels(this)
        acquireWakeLock()

        val initialNotifId = NotificationHelper.NOTIF_ID_RING_BASE + (if (alarmId > 0) alarmId else 9999)
        val initialLabel = intent?.getStringExtra(AlarmConstants.EXTRA_LABEL) ?: "CM Alarm"
        val initialNotification = NotificationHelper.buildRingingNotification(
            context = this,
            alarmId = if (alarmId > 0) alarmId else 9999,
            label = initialLabel,
            hour = 0,
            minute = 0,
            use24Hour = false,
            snoozeEnabled = false,
            snoozeMinutes = 5,
            isPreview = isPreview,
            snoozeCount = snoozeCount
        )
        // Call startForeground synchronously to prevent ForegroundServiceDidNotStartInTimeException
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                initialNotifId,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(initialNotifId, initialNotification)
        }

        serviceScope.launch {
            val prefs = PreferencesRepository(this@AlarmService).preferences.first()
            val alarm = if (alarmId > 0) {
                AlarmDatabase.getInstance(this@AlarmService).alarmDao().getAlarmById(alarmId)
            } else {
                null
            } ?: AlarmItem(
                id = if (alarmId > 0) alarmId else 9999,
                label = initialLabel
            )

            val notification = NotificationHelper.buildRingingNotification(
                context = this@AlarmService,
                alarmId = alarm.id,
                label = alarm.label,
                hour = alarm.hour,
                minute = alarm.minute,
                use24Hour = prefs.use24HourFormat,
                snoozeEnabled = alarm.snoozeEnabled && (alarm.maxSnoozeCount == 0 || snoozeCount < alarm.maxSnoozeCount),
                snoozeMinutes = alarm.snoozeMinutes,
                isPreview = isPreview,
                snoozeCount = snoozeCount
            )
            runCatching {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(initialNotifId, notification)
            }

            // Launch full-screen ringing UI immediately as well
            val ringingIntent = Intent(this@AlarmService, AlarmRingingActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(AlarmConstants.EXTRA_ALARM_ID, alarm.id)
                putExtra(AlarmConstants.EXTRA_IS_PREVIEW, isPreview)
                putExtra(AlarmConstants.EXTRA_SNOOZE_COUNT, snoozeCount)
                putExtra(AlarmConstants.EXTRA_LABEL, alarm.label)
            }
            runCatching { startActivity(ringingIntent) }

            startAudio(alarm)
            if (alarm.vibrationEnabled) startVibration(alarm.vibrationPattern)
            if (alarm.flashlightEnabled) startFlashlightBlink()
            if (alarm.speakTimeTts) {
                val timeStr = TimeUtils.formatTimeInline(alarm.hour, alarm.minute, prefs.use24HourFormat)
                speakAnnouncement("सुप्रभात! समय हो गया है $timeStr. ${alarm.label}")
            }

            if (alarm.autoDismissMinutes > 0 && !isPreview) {
                autoDismissJob?.cancel()
                autoDismissJob = serviceScope.launch {
                    delay(alarm.autoDismissMinutes * 60_000L)
                    if (!alarm.isRepeating && alarm.id > 0) {
                        runCatching {
                            val dao = AlarmDatabase.getInstance(this@AlarmService).alarmDao()
                            dao.updateAlarm(alarm.copy(isEnabled = false))
                            VoiceAlarmTileService.requestTileUpdate(this@AlarmService)
                        }
                    }
                    stopAlarmAndSelf()
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CmAlarm::RingWakeLock")
                .apply { acquire(15 * 60_000L) }
        }
    }

    private fun startAudio(alarm: AlarmItem) {
        stopAudio()
        val uri: Uri? = if (alarm.ringtoneUri.isNotBlank()) {
            Uri.parse(alarm.ringtoneUri)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }

        val targetVolume = (alarm.volumePercent.coerceIn(5, 100)) / 100f
        val startVolume = if (alarm.gradualVolumeSeconds > 0) 0.08f else targetVolume

        if (uri == null) return
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmService, uri)
                isLooping = true
                setVolume(startVolume, startVolume)
                prepare()
                start()
            }
            mediaPlayer = player

            if (alarm.gradualVolumeSeconds > 0) {
                fadeJob?.cancel()
                fadeJob = serviceScope.launch {
                    val steps = (alarm.gradualVolumeSeconds * 2).coerceAtLeast(2)
                    val stepDelay = 500L
                    for (i in 1..steps) {
                        delay(stepDelay)
                        val v = startVolume + ((targetVolume - startVolume) * (i.toFloat() / steps))
                        runCatching { mediaPlayer?.setVolume(v, v) }
                    }
                }
            }
        }
    }

    private fun startVibration(pattern: VibrationPattern) {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator = vib
        if (!vib.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern.timings, 0))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern.timings, 0)
            }
        }
    }

    private fun startFlashlightBlink() {
        flashlightJob?.cancel()
        flashlightJob = serviceScope.launch(Dispatchers.IO) {
            val cm = getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return@launch
            val cameraId = runCatching {
                cm.cameraIdList.firstOrNull { id ->
                    cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
            }.getOrNull() ?: return@launch

            repeat(120) {
                runCatching {
                    isTorchOn = !isTorchOn
                    cm.setTorchMode(cameraId, isTorchOn)
                }
                delay(450L)
            }
            runCatching {
                cm.setTorchMode(cameraId, false)
                isTorchOn = false
            }
        }
    }

    private fun speakAnnouncement(text: String) {
        pendingSpeechText = text
        if (tts == null) {
            tts = TextToSpeech(this, this)
        } else if (ttsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "prabhat_alarm_tts")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("hi", "IN"))
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.ENGLISH)
            }
            ttsReady = true
            pendingSpeechText?.let { text ->
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "prabhat_alarm_tts")
            }
        }
    }

    private fun stopAudio() {
        fadeJob?.cancel()
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    private fun stopAlarmAndSelf(fromDestroy: Boolean = false) {
        if (isStopping) return
        isStopping = true
        stopAudio()
        autoDismissJob?.cancel()
        flashlightJob?.cancel()
        runCatching {
            if (isTorchOn) {
                val cm = getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                val cameraId = cm?.cameraIdList?.firstOrNull {
                    cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
                if (cameraId != null) cm.setTorchMode(cameraId, false)
                isTorchOn = false
            }
        }
        runCatching { vibrator?.cancel() }
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        val notifId = NotificationHelper.NOTIF_ID_RING_BASE + (if (currentAlarmId > 0) currentAlarmId else 9999)
        NotificationHelper.cancel(this, notifId)
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (!fromDestroy) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        stopAlarmAndSelf(fromDestroy = true)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.alarm.SERVICE_START"
        const val ACTION_STOP = "com.example.alarm.SERVICE_STOP"

        fun startRinging(context: Context, alarmId: Int, snoozeCount: Int = 0, isPreview: Boolean = false, label: String = "") {
            val intent = Intent(context, AlarmService::class.java).apply {
                action = ACTION_START
                putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmConstants.EXTRA_SNOOZE_COUNT, snoozeCount)
                putExtra(AlarmConstants.EXTRA_IS_PREVIEW, isPreview)
                putExtra(AlarmConstants.EXTRA_LABEL, label)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopRinging(context: Context) {
            context.stopService(Intent(context, AlarmService::class.java))
        }
    }
}
