package com.example.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0L) return

        // Held across the async startForegroundService() gap until AlarmService acquires its own WakeLock.
        AlarmWakeLock.acquireReceiverLock(context)

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(
                AlarmScheduler.EXTRA_IS_SNOOZE,
                intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
            )
        }

        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (e: Exception) {
            AlarmWakeLock.releaseReceiverLock()
            throw e
        }
    }
}
