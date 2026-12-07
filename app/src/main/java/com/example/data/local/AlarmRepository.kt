package com.example.data.local

import kotlinx.coroutines.flow.Flow

class AlarmRepository(private val alarmDao: AlarmDao) {
    val alarms: Flow<List<AlarmEntity>> = alarmDao.observeAllAlarms()

    suspend fun getAllAlarms(): List<AlarmEntity> = alarmDao.getAllAlarms()

    suspend fun getEnabledAlarms(): List<AlarmEntity> = alarmDao.getEnabledAlarms()

    suspend fun getAlarmById(id: Long): AlarmEntity? = alarmDao.getAlarmById(id)

    suspend fun saveAlarm(alarm: AlarmEntity): Long = alarmDao.insertAlarm(alarm)

    suspend fun updateAlarm(alarm: AlarmEntity) = alarmDao.updateAlarm(alarm)

    suspend fun deleteAlarm(id: Long) = alarmDao.deleteAlarmById(id)
}
