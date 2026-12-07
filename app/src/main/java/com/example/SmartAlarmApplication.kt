package com.example

import android.app.Application
import com.example.alarm.AlarmNotificationHelper
import com.example.alarm.AlarmScheduler
import com.example.data.local.AlarmRepository
import com.example.data.local.SmartAlarmDatabase

class SmartAlarmApplication : Application() {

    val database: SmartAlarmDatabase by lazy { SmartAlarmDatabase.getInstance(this) }
    val repository: AlarmRepository by lazy { AlarmRepository(database.alarmDao()) }
    val scheduler: AlarmScheduler by lazy { AlarmScheduler(this) }

    override fun onCreate() {
        super.onCreate()
        AlarmNotificationHelper.ensureChannel(this)
    }
}
