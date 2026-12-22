package com.example.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AlarmItem
import com.example.data.TimeUtils

object NotificationHelper {
    const val CHANNEL_RING = "prabhat_alarm_ring_v1"
    const val CHANNEL_UPCOMING = "prabhat_alarm_upcoming_v1"
    const val CHANNEL_WAKEUP = "prabhat_wakeup_check_v1"
    const val CHANNEL_TIMER = "prabhat_timer_v1"

    const val NOTIF_ID_RING_BASE = 1000
    const val NOTIF_ID_UPCOMING_BASE = 2000
    const val NOTIF_ID_WAKEUP_BASE = 3000
    const val NOTIF_ID_TIMER = 4001

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val ringChannel = NotificationChannel(
            CHANNEL_RING,
            context.getString(R.string.channel_alarm_ring_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_alarm_ring_desc)
            setSound(null, null) // Sound managed by AlarmService MediaPlayer with USAGE_ALARM
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }

        val upcomingChannel = NotificationChannel(
            CHANNEL_UPCOMING,
            context.getString(R.string.channel_alarm_upcoming_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_alarm_upcoming_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val wakeupChannel = NotificationChannel(
            CHANNEL_WAKEUP,
            context.getString(R.string.channel_wakeup_check_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_wakeup_check_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val timerChannel = NotificationChannel(
            CHANNEL_TIMER,
            context.getString(R.string.channel_timer_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_timer_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        nm.createNotificationChannels(listOf(ringChannel, upcomingChannel, wakeupChannel, timerChannel))
    }

    fun buildRingingNotification(
        context: Context,
        alarmId: Int,
        label: String,
        hour: Int,
        minute: Int,
        use24Hour: Boolean,
        snoozeEnabled: Boolean,
        snoozeMinutes: Int,
        isPreview: Boolean,
        snoozeCount: Int = 0
    ): Notification {
        val fullScreenIntent = Intent(context, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmConstants.EXTRA_IS_PREVIEW, isPreview)
            putExtra(AlarmConstants.EXTRA_LABEL, label)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            alarmId + 5000,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_DISMISS_ALARM
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmConstants.EXTRA_IS_PREVIEW, isPreview)
        }
        val dismissPending = PendingIntent.getBroadcast(
            context,
            alarmId + 6000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeStr = TimeUtils.formatTimeInline(hour, minute, use24Hour)
        val title = label.ifBlank { "अलार्म" }

        val builder = NotificationCompat.Builder(context, CHANNEL_RING)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setColor(0xFFFFB347.toInt())
            .setContentTitle(title)
            .setContentText("बज रहा है • $timeStr")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(0, "बंद करें", dismissPending)

        if (snoozeEnabled) {
            val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
                action = AlarmConstants.ACTION_SNOOZE_ALARM
                putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmConstants.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
                putExtra(AlarmConstants.EXTRA_SNOOZE_COUNT, snoozeCount)
                putExtra(AlarmConstants.EXTRA_IS_PREVIEW, isPreview)
            }
            val snoozePending = PendingIntent.getBroadcast(
                context,
                alarmId + 7000,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "स्नूज़ ($snoozeMinutes मि)", snoozePending)
        }

        return builder.build()
    }

    fun showUpcomingNotification(
        context: Context,
        alarm: AlarmItem,
        triggerMillis: Long,
        use24Hour: Boolean
    ) {
        val openIntent = Intent(context, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            context,
            alarm.id + 8000,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val skipIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_SKIP_UPCOMING
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmConstants.EXTRA_TRIGGER_MILLIS, triggerMillis)
        }
        val skipPending = PendingIntent.getBroadcast(
            context,
            alarm.id + 9000,
            skipIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeStr = TimeUtils.formatTimeInline(alarm.hour, alarm.minute, use24Hour)
        val notification = NotificationCompat.Builder(context, CHANNEL_UPCOMING)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setColor(0xFFFFB347.toInt())
            .setContentTitle("आगामी अलार्म: $timeStr")
            .setContentText(alarm.label.ifBlank { "अलार्म जल्द ही बजेगा" })
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .addAction(0, "यह एक बार छोड़ें", skipPending)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_UPCOMING_BASE + alarm.id, notification)
    }

    fun showWakeUpCheckNotification(context: Context, alarmId: Int, label: String) {
        val okIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConstants.ACTION_WAKEUP_OK
            putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
        }
        val okPending = PendingIntent.getBroadcast(
            context,
            alarmId + 11000,
            okIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_WAKEUP)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setColor(0xFFFFB347.toInt())
            .setContentTitle("क्या आप जाग चुके हैं?")
            .setContentText("${label.ifBlank { "अलार्म" }} बंद हुए 5 मिनट हो गए हैं।")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(0, "हाँ, जाग गया", okPending)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_WAKEUP_BASE + alarmId, notification)
    }

    fun showTimerFinishedNotification(context: Context, label: String) {
        val openIntent = Intent(context, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            context,
            4002,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_notification_alarm)
            .setColor(0xFFFFB347.toInt())
            .setContentTitle("टाइमर पूरा हुआ!")
            .setContentText(label.ifBlank { "आपका निर्धारित समय समाप्त हो गया है।" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID_TIMER, notification)
    }

    fun cancel(context: Context, notificationId: Int) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notificationId)
    }
}

object AlarmConstants {
    const val ACTION_TRIGGER_ALARM = "com.example.ACTION_TRIGGER_ALARM"
    const val ACTION_DISMISS_ALARM = "com.example.ACTION_DISMISS_ALARM"
    const val ACTION_SNOOZE_ALARM = "com.example.ACTION_SNOOZE_ALARM"
    const val ACTION_UPCOMING_ALARM = "com.example.ACTION_UPCOMING_ALARM"
    const val ACTION_SKIP_UPCOMING = "com.example.ACTION_SKIP_UPCOMING"
    const val ACTION_WAKEUP_CHECK = "com.example.ACTION_WAKEUP_CHECK"
    const val ACTION_WAKEUP_OK = "com.example.ACTION_WAKEUP_OK"
    const val ACTION_TIMER_FINISHED = "com.example.ACTION_TIMER_FINISHED"

    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_IS_PREVIEW = "extra_is_preview"
    const val EXTRA_LABEL = "extra_label"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_SNOOZE_COUNT = "extra_snooze_count"
    const val EXTRA_TRIGGER_MILLIS = "extra_trigger_millis"
}
