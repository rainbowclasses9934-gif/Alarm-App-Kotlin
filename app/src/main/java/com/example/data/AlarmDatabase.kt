package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(entities = [AlarmItem::class], version = 1, exportSchema = false)
abstract class AlarmDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao

    companion object {
        @Volatile
        private var INSTANCE: AlarmDatabase? = null

        fun getInstance(context: Context): AlarmDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AlarmDatabase::class.java,
                    "prabhat_alarms.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .addCallback(SeedCallback(context.applicationContext))
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class SeedCallback(private val appContext: Context) : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                CoroutineScope(Dispatchers.IO).launch {
                    val dao = getInstance(appContext).alarmDao()
                    defaultSampleAlarms().forEach { alarm ->
                        val newId = dao.upsertAlarm(alarm).toInt()
                        if (alarm.isEnabled) {
                            com.example.alarm.AlarmScheduler.scheduleAlarm(
                                appContext,
                                alarm.copy(id = newId)
                            )
                        }
                    }
                    com.example.voice.VoiceAlarmTileService.requestTileUpdate(appContext)
                }
            }
        }

        fun defaultSampleAlarms(): List<AlarmItem> = listOf(
            AlarmItem(
                hour = 6,
                minute = 0,
                label = "सुबह उठना और योग",
                notes = "गुनगुना पानी पिएँ और 15 मिनट प्राणायाम करें।",
                isEnabled = true,
                repeatDaysMask = RepeatDay.WEEKDAYS_MASK,
                categoryName = AlarmCategory.HEALTH.name,
                volumePercent = 85,
                gradualVolumeSeconds = 30,
                vibrationEnabled = true,
                vibrationPatternName = VibrationPattern.GENTLE.name,
                snoozeEnabled = true,
                snoozeMinutes = 5,
                maxSnoozeCount = 3,
                dismissalMissionName = DismissalMission.MATH.name,
                mathDifficultyName = MathDifficulty.EASY.name,
                missionCount = 2,
                speakTimeTts = true
            ),
            AlarmItem(
                hour = 9,
                minute = 0,
                label = "ऑफ़िस / मुख्य कार्य",
                notes = "आज के शीर्ष 3 लक्ष्यों की समीक्षा करें।",
                isEnabled = false,
                repeatDaysMask = RepeatDay.WEEKDAYS_MASK,
                categoryName = AlarmCategory.WORK.name,
                volumePercent = 75,
                gradualVolumeSeconds = 15,
                vibrationEnabled = true,
                vibrationPatternName = VibrationPattern.NORMAL.name,
                snoozeEnabled = true,
                snoozeMinutes = 10,
                maxSnoozeCount = 2,
                dismissalMissionName = DismissalMission.NONE.name
            ),
            AlarmItem(
                hour = 21,
                minute = 30,
                label = "दवाई और पढ़ाई",
                notes = "रात की दवाई समय पर लें।",
                isEnabled = false,
                repeatDaysMask = RepeatDay.EVERYDAY_MASK,
                categoryName = AlarmCategory.STUDY.name,
                volumePercent = 90,
                gradualVolumeSeconds = 0,
                vibrationEnabled = true,
                vibrationPatternName = VibrationPattern.PULSE.name,
                snoozeEnabled = true,
                snoozeMinutes = 5,
                maxSnoozeCount = 3,
                dismissalMissionName = DismissalMission.MEMORY.name,
                missionCount = 2
            )
        )
    }
}
