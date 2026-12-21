package com.example.ui

import android.app.Application
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PrabhatApp
import com.example.alarm.AlarmScheduler
import com.example.alarm.AlarmService
import com.example.data.AlarmItem
import com.example.data.AlarmPreferences
import com.example.data.TimeUtils
import com.example.data.VibrationPattern
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class TimerState(
    val totalMs: Long = 5 * 60_000L,
    val remainingMs: Long = 5 * 60_000L,
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val label: String = "टाइमर",
    val finishedBanner: Boolean = false
)

data class StopwatchLap(
    val index: Int,
    val lapMs: Long,
    val totalMs: Long
)

data class StopwatchState(
    val elapsedMs: Long = 0L,
    val isRunning: Boolean = false,
    val laps: List<StopwatchLap> = emptyList()
)

class AlarmViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PrabhatApp
    private val alarmRepo = app.alarmRepository
    private val prefsRepo = app.preferencesRepository

    val preferences: StateFlow<AlarmPreferences> = prefsRepo.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AlarmPreferences()
    )

    private val rawAlarms: StateFlow<List<AlarmItem>> = alarmRepo.alarms.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val alarms: StateFlow<List<AlarmItem>> = combine(rawAlarms, preferences) { list, prefs ->
        if (prefs.sortByEnabledFirst) {
            list.sortedWith(compareByDescending<AlarmItem> { it.isEnabled }.thenBy { it.hour * 60 + it.minute })
        } else {
            list.sortedBy { it.hour * 60 + it.minute }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage = _snackbarMessage.asSharedFlow()

    private val _editingAlarm = MutableStateFlow<AlarmItem?>(null)
    val editingAlarm: StateFlow<AlarmItem?> = _editingAlarm.asStateFlow()

    private val _timerState = MutableStateFlow(TimerState())
    val timerState: StateFlow<TimerState> = _timerState.asStateFlow()

    private val _stopwatchState = MutableStateFlow(StopwatchState())
    val stopwatchState: StateFlow<StopwatchState> = _stopwatchState.asStateFlow()

    private var timerJob: Job? = null
    private var timerEndAtMillis = 0L
    private var stopwatchJob: Job? = null
    private var stopwatchAnchorMs = 0L
    private var previewRingtone: Ringtone? = null

    init {
        viewModelScope.launch {
            while (true) {
                _nowMillis.value = System.currentTimeMillis()
                delay(30_000L)
            }
        }
    }

    fun openNewAlarmEditor() {
        val prefs = preferences.value
        val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, 10) }
        _editingAlarm.value = AlarmItem(
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
            label = "",
            isEnabled = true,
            volumePercent = prefs.defaultVolumePercent,
            gradualVolumeSeconds = prefs.defaultGradualSeconds,
            snoozeMinutes = prefs.defaultSnoozeMinutes,
            dismissalMissionName = prefs.defaultMission.name
        )
    }

    fun openEditAlarm(alarm: AlarmItem) {
        _editingAlarm.value = alarm
    }

    fun openAlarmEditorWithTime(hour: Int, minute: Int, label: String) {
        val prefs = preferences.value
        _editingAlarm.value = AlarmItem(
            hour = hour,
            minute = minute,
            label = label,
            isEnabled = true,
            volumePercent = prefs.defaultVolumePercent,
            gradualVolumeSeconds = prefs.defaultGradualSeconds,
            snoozeMinutes = prefs.defaultSnoozeMinutes,
            dismissalMissionName = prefs.defaultMission.name
        )
    }

    fun closeAlarmEditor() {
        stopRingtonePreview()
        _editingAlarm.value = null
    }

    fun saveAlarm(alarm: AlarmItem) {
        viewModelScope.launch {
            val saved = alarmRepo.save(alarm.copy(isEnabled = true, skipNextOccurrenceMillis = 0L))
            val trigger = AlarmScheduler.scheduleAlarm(
                getApplication(),
                saved,
                preferences.value.upcomingNotificationMinutes
            )
            stopRingtonePreview()
            _editingAlarm.value = null
            if (trigger != null) {
                val countdown = TimeUtils.formatCountdownHindi(trigger)
                _snackbarMessage.tryEmit("अलार्म सेट हुआ: $countdown")
            }
        }
    }

    fun addQuickAlarm(minutesFromNow: Int, label: String) {
        viewModelScope.launch {
            val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, minutesFromNow) }
            val prefs = preferences.value
            val item = AlarmItem(
                hour = cal.get(Calendar.HOUR_OF_DAY),
                minute = cal.get(Calendar.MINUTE),
                label = label,
                isEnabled = true,
                isQuickAlarm = true,
                autoDeleteAfterRing = true,
                volumePercent = prefs.defaultVolumePercent,
                gradualVolumeSeconds = 0,
                snoozeMinutes = prefs.defaultSnoozeMinutes
            )
            val saved = alarmRepo.save(item)
            val trigger = AlarmScheduler.scheduleAlarm(getApplication(), saved, 0)
            if (trigger != null) {
                _snackbarMessage.tryEmit("$label सेट किया गया (${TimeUtils.formatCountdownHindi(trigger)})")
            }
        }
    }

    fun toggleAlarm(alarm: AlarmItem, enabled: Boolean) {
        viewModelScope.launch {
            val updated = alarm.copy(isEnabled = enabled, skipNextOccurrenceMillis = if (!enabled) 0L else alarm.skipNextOccurrenceMillis)
            alarmRepo.update(updated)
            if (enabled) {
                val trigger = AlarmScheduler.scheduleAlarm(
                    getApplication(),
                    updated,
                    preferences.value.upcomingNotificationMinutes
                )
                if (trigger != null) {
                    _snackbarMessage.tryEmit("अलार्म ${TimeUtils.formatCountdownHindi(trigger)} बजेगा")
                }
            } else {
                AlarmScheduler.cancelAlarm(getApplication(), updated.id)
            }
        }
    }

    fun skipNextOccurrence(alarm: AlarmItem) {
        viewModelScope.launch {
            val nextTrigger = TimeUtils.computeNextTriggerMillis(alarm)
            if (alarm.isRepeating) {
                val updated = alarm.copy(skipNextOccurrenceMillis = nextTrigger)
                alarmRepo.update(updated)
                AlarmScheduler.scheduleAlarm(getApplication(), updated, preferences.value.upcomingNotificationMinutes)
                _snackbarMessage.tryEmit("अगला अलार्म एक बार के लिए छोड़ा गया")
            } else {
                val updated = alarm.copy(isEnabled = false)
                alarmRepo.update(updated)
                AlarmScheduler.cancelAlarm(getApplication(), updated.id)
                _snackbarMessage.tryEmit("अलार्म बंद किया गया")
            }
        }
    }

    fun undoSkip(alarm: AlarmItem) {
        viewModelScope.launch {
            val updated = alarm.copy(skipNextOccurrenceMillis = 0L)
            alarmRepo.update(updated)
            AlarmScheduler.scheduleAlarm(getApplication(), updated, preferences.value.upcomingNotificationMinutes)
            _snackbarMessage.tryEmit("छोड़ा गया अलार्म पुनः सक्रिय किया गया")
        }
    }

    fun duplicateAlarm(alarm: AlarmItem) {
        viewModelScope.launch {
            val copy = alarm.copy(id = 0, label = "${alarm.label.ifBlank { "अलार्म" }} (कॉपी)", isEnabled = false)
            alarmRepo.save(copy)
            _snackbarMessage.tryEmit("अलार्म की कॉपी बनाई गई")
        }
    }

    fun deleteAlarm(alarm: AlarmItem) {
        viewModelScope.launch {
            AlarmScheduler.cancelAlarm(getApplication(), alarm.id)
            alarmRepo.delete(alarm)
            com.example.voice.VoiceAlarmTileService.requestTileUpdate(getApplication())
            _snackbarMessage.tryEmit("अलार्म हटाया गया")
        }
    }

    fun deleteAllAlarms() {
        viewModelScope.launch {
            alarms.value.forEach { AlarmScheduler.cancelAlarm(getApplication(), it.id) }
            alarmRepo.deleteAll()
            com.example.voice.VoiceAlarmTileService.requestTileUpdate(getApplication())
            _snackbarMessage.tryEmit("सभी अलार्म हटा दिए गए")
        }
    }

    fun addSampleAlarms() {
        viewModelScope.launch {
            alarmRepo.addSampleAlarms()
            com.example.voice.VoiceAlarmTileService.requestTileUpdate(getApplication())
            _snackbarMessage.tryEmit("उदाहरण अलार्म जोड़े गए")
        }
    }

    fun previewAlarmRinging(alarm: AlarmItem) {
        AlarmService.startRinging(
            context = getApplication(),
            alarmId = if (alarm.id > 0) alarm.id else -1,
            snoozeCount = 0,
            isPreview = true,
            label = alarm.label.ifBlank { "पूर्वावलोकन अलार्म" }
        )
    }

    fun updatePreferences(transform: (AlarmPreferences) -> AlarmPreferences) {
        viewModelScope.launch {
            prefsRepo.update(transform)
            val updatedPrefs = transform(preferences.value)
            alarms.value.filter { it.isEnabled }.forEach {
                AlarmScheduler.scheduleAlarm(getApplication(), it, updatedPrefs.upcomingNotificationMinutes)
            }
        }
    }

    fun previewRingtone(uriString: String) {
        stopRingtonePreview()
        runCatching {
            val uri = if (uriString.isNotBlank()) Uri.parse(uriString)
            else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            if (uri != null) {
                val rt = RingtoneManager.getRingtone(getApplication(), uri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    rt?.isLooping = false
                }
                rt?.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                rt?.play()
                previewRingtone = rt
            }
        }
    }

    fun stopRingtonePreview() {
        runCatching { previewRingtone?.stop() }
        previewRingtone = null
    }

    fun previewVibration(pattern: VibrationPattern) {
        val ctx = getApplication<Application>()
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (!vib.hasVibrator()) return
        runCatching {
            val single = pattern.timings.copyOfRange(0, pattern.timings.size.coerceAtMost(5))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(single, -1))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(single, -1)
            }
        }
    }

    // ---- Countdown Timer ----
    fun setTimerDuration(totalMs: Long, label: String = _timerState.value.label) {
        timerJob?.cancel()
        AlarmScheduler.cancelTimerFinished(getApplication())
        _timerState.value = TimerState(
            totalMs = totalMs.coerceAtLeast(1000L),
            remainingMs = totalMs.coerceAtLeast(1000L),
            isRunning = false,
            isPaused = false,
            label = label,
            finishedBanner = false
        )
    }

    fun startOrResumeTimer() {
        val current = _timerState.value
        if (current.isRunning || current.remainingMs <= 0L) return
        timerEndAtMillis = System.currentTimeMillis() + current.remainingMs
        AlarmScheduler.scheduleTimerFinished(getApplication(), timerEndAtMillis, current.label)
        _timerState.value = current.copy(isRunning = true, isPaused = false, finishedBanner = false)
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val left = (timerEndAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
                _timerState.value = _timerState.value.copy(remainingMs = left)
                if (left <= 0L) {
                    _timerState.value = _timerState.value.copy(isRunning = false, isPaused = false, finishedBanner = true)
                    previewVibration(VibrationPattern.PULSE)
                    break
                }
                delay(100L)
            }
        }
    }

    fun pauseTimer() {
        timerJob?.cancel()
        AlarmScheduler.cancelTimerFinished(getApplication())
        val left = (timerEndAtMillis - System.currentTimeMillis()).coerceAtLeast(0L)
        _timerState.value = _timerState.value.copy(remainingMs = left, isRunning = false, isPaused = true)
    }

    fun resetTimer() {
        timerJob?.cancel()
        AlarmScheduler.cancelTimerFinished(getApplication())
        val total = _timerState.value.totalMs
        _timerState.value = _timerState.value.copy(remainingMs = total, isRunning = false, isPaused = false, finishedBanner = false)
    }

    fun dismissTimerBanner() {
        _timerState.value = _timerState.value.copy(finishedBanner = false)
    }

    // ---- Stopwatch ----
    fun toggleStopwatch() {
        val current = _stopwatchState.value
        if (current.isRunning) {
            stopwatchJob?.cancel()
            _stopwatchState.value = current.copy(isRunning = false)
        } else {
            stopwatchAnchorMs = System.currentTimeMillis() - current.elapsedMs
            _stopwatchState.value = current.copy(isRunning = true)
            stopwatchJob?.cancel()
            stopwatchJob = viewModelScope.launch {
                while (true) {
                    _stopwatchState.value = _stopwatchState.value.copy(
                        elapsedMs = System.currentTimeMillis() - stopwatchAnchorMs
                    )
                    delay(40L)
                }
            }
        }
    }

    fun recordLap() {
        val current = _stopwatchState.value
        if (!current.isRunning && current.elapsedMs == 0L) return
        val prevTotal = current.laps.firstOrNull()?.totalMs ?: 0L
        val lapMs = (current.elapsedMs - prevTotal).coerceAtLeast(0L)
        val lap = StopwatchLap(index = current.laps.size + 1, lapMs = lapMs, totalMs = current.elapsedMs)
        _stopwatchState.value = current.copy(laps = listOf(lap) + current.laps)
    }

    fun resetStopwatch() {
        stopwatchJob?.cancel()
        _stopwatchState.value = StopwatchState()
    }

    override fun onCleared() {
        stopRingtonePreview()
        super.onCleared()
    }
}
