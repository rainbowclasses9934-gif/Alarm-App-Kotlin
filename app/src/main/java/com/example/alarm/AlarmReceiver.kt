package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.AlarmDatabase
import com.example.data.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val alarmId = intent.getIntExtra(AlarmConstants.EXTRA_ALARM_ID, -1)
        val isPreview = intent.getBooleanExtra(AlarmConstants.EXTRA_IS_PREVIEW, false)
        val snoozeCount = intent.getIntExtra(AlarmConstants.EXTRA_SNOOZE_COUNT, 0)

        when (action) {
            AlarmConstants.ACTION_TRIGGER_ALARM -> {
                if (alarmId > 0) {
                    NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_UPCOMING_BASE + alarmId)
                    AlarmService.startRinging(context, alarmId, snoozeCount = snoozeCount, isPreview = false)
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val dao = AlarmDatabase.getInstance(context).alarmDao()
                            val prefs = PreferencesRepository(context).preferences.first()
                            val alarm = dao.getAlarmById(alarmId)
                            if (alarm != null && alarm.isEnabled && alarm.isRepeating && snoozeCount == 0) {
                                // Clear any skip marker and schedule next repeating occurrence
                                val cleaned = alarm.copy(skipNextOccurrenceMillis = 0L)
                                dao.updateAlarm(cleaned)
                                AlarmScheduler.scheduleAlarm(context, cleaned, prefs.upcomingNotificationMinutes)
                            }
                        } finally {
                            com.example.voice.VoiceAlarmTileService.requestTileUpdate(context)
                            pending.finish()
                        }
                    }
                }
            }

            AlarmConstants.ACTION_DISMISS_ALARM -> {
                AlarmService.stopRinging(context)
                if (alarmId > 0 && !isPreview) {
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val dao = AlarmDatabase.getInstance(context).alarmDao()
                            val alarm = dao.getAlarmById(alarmId)
                            if (alarm != null) {
                                if (alarm.wakeUpCheckEnabled) {
                                    AlarmScheduler.scheduleWakeUpCheck(context, alarm.id, alarm.label)
                                }
                                if (!alarm.isRepeating) {
                                    if (alarm.autoDeleteAfterRing || alarm.isQuickAlarm) {
                                        dao.deleteById(alarm.id)
                                    } else {
                                        dao.updateAlarm(alarm.copy(isEnabled = false, specificDateMillis = null, skipNextOccurrenceMillis = 0L))
                                    }
                                    AlarmScheduler.cancelAlarm(context, alarm.id)
                                }
                            }
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }

            AlarmConstants.ACTION_SNOOZE_ALARM -> {
                AlarmService.stopRinging(context)
                val minutes = intent.getIntExtra(AlarmConstants.EXTRA_SNOOZE_MINUTES, 5)
                if (alarmId > 0 && !isPreview) {
                    AlarmScheduler.scheduleSnooze(context, alarmId, minutes, snoozeCount + 1)
                }
            }

            AlarmConstants.ACTION_UPCOMING_ALARM -> {
                if (alarmId > 0) {
                    val triggerMillis = intent.getLongExtra(AlarmConstants.EXTRA_TRIGGER_MILLIS, System.currentTimeMillis())
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val alarm = AlarmDatabase.getInstance(context).alarmDao().getAlarmById(alarmId)
                            val prefs = PreferencesRepository(context).preferences.first()
                            if (alarm != null && alarm.isEnabled) {
                                NotificationHelper.showUpcomingNotification(context, alarm, triggerMillis, prefs.use24HourFormat)
                            }
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }

            AlarmConstants.ACTION_SKIP_UPCOMING -> {
                if (alarmId > 0) {
                    val triggerMillis = intent.getLongExtra(AlarmConstants.EXTRA_TRIGGER_MILLIS, 0L)
                    NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_UPCOMING_BASE + alarmId)
                    val pending = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val dao = AlarmDatabase.getInstance(context).alarmDao()
                            val prefs = PreferencesRepository(context).preferences.first()
                            val alarm = dao.getAlarmById(alarmId)
                            if (alarm != null) {
                                if (alarm.isRepeating) {
                                    val updated = alarm.copy(skipNextOccurrenceMillis = triggerMillis)
                                    dao.updateAlarm(updated)
                                    AlarmScheduler.scheduleAlarm(context, updated, prefs.upcomingNotificationMinutes)
                                } else {
                                    dao.updateAlarm(alarm.copy(isEnabled = false))
                                    AlarmScheduler.cancelAlarm(context, alarm.id)
                                }
                            }
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }

            AlarmConstants.ACTION_WAKEUP_CHECK -> {
                val label = intent.getStringExtra(AlarmConstants.EXTRA_LABEL) ?: "अलार्म"
                NotificationHelper.createChannels(context)
                NotificationHelper.showWakeUpCheckNotification(context, alarmId, label)
            }

            AlarmConstants.ACTION_WAKEUP_OK -> {
                if (alarmId > 0) {
                    NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_WAKEUP_BASE + alarmId)
                }
            }

            AlarmConstants.ACTION_TIMER_FINISHED -> {
                val label = intent.getStringExtra(AlarmConstants.EXTRA_LABEL) ?: ""
                NotificationHelper.createChannels(context)
                NotificationHelper.showTimerFinishedNotification(context, label)
            }
        }
    }
}
