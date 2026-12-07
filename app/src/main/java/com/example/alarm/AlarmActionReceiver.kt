package com.example.alarm

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.AlarmRepository
import com.example.data.local.SmartAlarmDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != AlarmService.ACTION_STOP_ALARM && action != AlarmService.ACTION_SNOOZE_ALARM) {
            return
        }

        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        val isTest = intent.getBooleanExtra(AlarmService.EXTRA_IS_TEST, false)

        if (AlarmService.isServiceRunning) {
            val serviceIntent = Intent(context, AlarmService::class.java).apply {
                this.action = action
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmService.EXTRA_IS_TEST, isTest)
            }
            runCatching { context.startService(serviceIntent) }
            return
        }

        // Fallback if AlarmService was already stopped or killed while the notification remained visible
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(AlarmNotificationHelper.NOTIFICATION_ID)

        if (alarmId <= 0L || isTest) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = AlarmRepository(
                    SmartAlarmDatabase.getInstance(context.applicationContext).alarmDao()
                )
                val scheduler = AlarmScheduler(context.applicationContext)
                val alarm = repository.getAlarmById(alarmId) ?: return@launch

                if (action == AlarmService.ACTION_STOP_ALARM) {
                    repository.updateAlarm(
                        alarm.copy(
                            isEnabled = false,
                            snoozeUntilMillis = null,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    )
                    scheduler.cancel(alarmId)
                } else if (action == AlarmService.ACTION_SNOOZE_ALARM) {
                    val snoozeUntil = AlarmTimeCalculator.computeSnoozeTriggerMillis()
                    val updated = alarm.copy(
                        isEnabled = true,
                        snoozeUntilMillis = snoozeUntil,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    repository.updateAlarm(updated)
                    scheduler.schedule(updated)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
