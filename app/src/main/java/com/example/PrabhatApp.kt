package com.example

import android.app.Application
import com.example.alarm.NotificationHelper
import com.example.data.AlarmDatabase
import com.example.data.AlarmRepository
import com.example.data.PreferencesRepository

class PrabhatApp : Application() {
    lateinit var alarmRepository: AlarmRepository
        private set
    lateinit var preferencesRepository: PreferencesRepository
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        val db = AlarmDatabase.getInstance(this)
        alarmRepository = AlarmRepository(db.alarmDao())
        preferencesRepository = PreferencesRepository(this)
    }
}
