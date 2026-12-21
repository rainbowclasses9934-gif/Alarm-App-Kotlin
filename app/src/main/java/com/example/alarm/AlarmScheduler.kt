package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.AlarmItem
import com.example.data.TimeUtils

object AlarmScheduler {

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    fun scheduleAlarm(
        context: Context,
        alarm: AlarmItem,
        upcomingNotificationMinutes: Int = 60
    ): Long? {
        if (!alarm.isEnabled || alarm.id == 0) {
            cancelAlarm(context, alarm.id)
            return null
        }

        val triggerAt = TimeUtils.computeNextTriggerMillis(alarm)
        scheduleTriggerAt(context, alarm.id, triggerAt)

        // Schedule upcoming reminder notification if enabled and far enough away
        cancelUpcoming(context, alarm.id)
        if (upcomingNotificationMinutes > 0) {
            val upcomingAt = triggerAt - (upcomingNotificationMinutes * 60_000L)
            if (upcomingAt > System.currentTimeMillis() + 30_000L) {
                scheduleUpcoming(context, alarm.id, upcomingAt, triggerAt)
            }
        }
        com.example.voice.VoiceAlarmTileService.requestTileUpdate(context)
        return triggerAt
    }

    fun scheduleSnooze(
        context: Context,
        alarmId: Int,
        snoozeMinutes: Int,
        nextSnoozeCount: Int
    ): Long {
        val triggerAt = System.currentTimeMillis() + (snoozeMinutes * 60_000L)
        scheduleTriggerAt(context, alarmId, triggerAt, snoozeCount = nextSnoozeCount)
        com.example.voice.VoiceAlarmTileService.requestTileUpdate(context)
        return triggerAt
    }

    private fun scheduleTriggerAt(
        context: Context,
        alarmId: Int,
        triggerAtMillis: Long,
        snoozeCount: Int = 0
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_TRIGGER_ALARM
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmConstants.EXTRA_SNOOZE_COUNT, snoozeCount)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = PendingIntent.getActivity(
            context,
            alarmId + 10000,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (canScheduleExactAlarms(context)) {
                val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
                am.setAlarmClock(info, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun scheduleUpcoming(
        context: Context,
        alarmId: Int,
        upcomingAtMillis: Long,
        triggerAtMillis: Long
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_UPCOMING_ALARM
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmConstants.EXTRA_TRIGGER_MILLIS, triggerAtMillis)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId + 20000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, upcomingAtMillis, pi)
    }

    fun scheduleWakeUpCheck(context: Context, alarmId: Int, label: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_WAKEUP_CHECK
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmConstants.EXTRA_LABEL, label)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId + 30000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + 5 * 60_000L
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
    }

    fun scheduleTimerFinished(context: Context, triggerAtMillis: Long, label: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_TIMER_FINISHED
            putExtra(AlarmConstants.EXTRA_LABEL, label)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            40001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (canScheduleExactAlarms(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    fun cancelTimerFinished(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_TIMER_FINISHED
        }
        val pi = PendingIntent.getBroadcast(
            context,
            40001,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) am.cancel(pi)
    }

    fun cancelAlarm(context: Context, alarmId: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_TRIGGER_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) am.cancel(pi)
        cancelUpcoming(context, alarmId)
        NotificationHelper.cancel(context, NotificationHelper.NOTIF_ID_UPCOMING_BASE + alarmId)
        com.example.voice.VoiceAlarmTileService.requestTileUpdate(context)
    }

    private fun cancelUpcoming(context: Context, alarmId: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_UPCOMING_ALARM
        }
        val pi = PendingIntent.getBroadcast(
            context,
            alarmId + 20000,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) am.cancel(pi)
    }
}
