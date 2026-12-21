package com.example.voice

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.R
import com.example.data.AlarmDatabase
import com.example.data.PreferencesRepository
import com.example.data.TimeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class VoiceAlarmTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileAdded() {
        super.onTileAdded()
        refreshTileSubtitle()
    }

    override fun onStartListening() {
        super.onStartListening()
        refreshTileSubtitle()
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, VoiceAlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                9010,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTileSubtitle() {
        val tile = qsTile ?: return
        tile.label = getString(R.string.voice_alarm_tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_alarm)

        scope.launch {
            val alarms = runCatching {
                AlarmDatabase.getInstance(applicationContext).alarmDao().getAllAlarmsOnce()
            }.getOrDefault(emptyList())
            val prefs = runCatching {
                PreferencesRepository(applicationContext).preferences.first()
            }.getOrNull()
            val use24Hour = prefs?.use24HourFormat ?: false

            val now = System.currentTimeMillis()
            val nextPair = alarms
                .filter { it.isEnabled }
                .map { it to TimeUtils.computeNextTriggerMillis(it, now) }
                .minByOrNull { it.second }

            val subtitleText = if (nextPair != null) {
                val (alarm, _) = nextPair
                "Next: ${TimeUtils.formatTimeInline(alarm.hour, alarm.minute, use24Hour)}"
            } else {
                "No alarm set"
            }

            tile.state = if (nextPair != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = subtitleText
            }
            tile.updateTile()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun requestTileUpdate(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, VoiceAlarmTileService::class.java)
                )
            }
        }
    }
}
