package com.example.data

import kotlinx.coroutines.flow.Flow

class AlarmRepository(private val dao: AlarmDao) {
    val alarms: Flow<List<AlarmItem>> = dao.observeAllAlarms()

    suspend fun getAllOnce(): List<AlarmItem> = dao.getAllAlarmsOnce()

    suspend fun getById(id: Int): AlarmItem? = dao.getAlarmById(id)

    suspend fun save(alarm: AlarmItem): AlarmItem {
        val id = dao.upsertAlarm(alarm).toInt()
        return alarm.copy(id = if (alarm.id == 0) id else alarm.id)
    }

    suspend fun update(alarm: AlarmItem) = dao.updateAlarm(alarm)

    suspend fun delete(alarm: AlarmItem) = dao.deleteAlarm(alarm)

    suspend fun deleteById(id: Int) = dao.deleteById(id)

    suspend fun deleteAll() = dao.deleteAll()

    suspend fun addSampleAlarms() {
        AlarmDatabase.defaultSampleAlarms().forEach { dao.upsertAlarm(it) }
    }
}
