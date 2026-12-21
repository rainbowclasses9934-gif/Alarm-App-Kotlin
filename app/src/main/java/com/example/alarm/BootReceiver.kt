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

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val dao = AlarmDatabase.getInstance(context).alarmDao()
                    val prefs = PreferencesRepository(context).preferences.first()
                    dao.getAllAlarmsOnce()
                        .filter { it.isEnabled }
                        .forEach { alarm ->
                            AlarmScheduler.scheduleAlarm(context, alarm, prefs.upcomingNotificationMinutes)
                        }
                    com.example.voice.VoiceAlarmTileService.requestTileUpdate(context)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
