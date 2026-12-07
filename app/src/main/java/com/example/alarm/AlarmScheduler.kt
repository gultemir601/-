package com.example.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.MainActivity
import com.example.data.local.AlarmEntity

sealed class ScheduleResult(open val triggerAtMillis: Long) {
    data class Exact(override val triggerAtMillis: Long) : ScheduleResult(triggerAtMillis)
    data class InexactFallback(override val triggerAtMillis: Long) : ScheduleResult(triggerAtMillis)
}

class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun schedule(
        alarm: AlarmEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): ScheduleResult {
        val snoozeTime = alarm.snoozeUntilMillis
        val isSnooze = snoozeTime != null && snoozeTime > nowMillis
        val triggerAtMillis = if (isSnooze) {
            snoozeTime!!
        } else {
            AlarmTimeCalculator.computeNextTriggerMillis(alarm.hour, alarm.minute, nowMillis)
        }

        return scheduleAtMillis(alarm.id, triggerAtMillis, isSnooze)
    }

    fun scheduleImmediateCatchUp(alarmId: Long, triggerAtMillis: Long): ScheduleResult {
        return scheduleAtMillis(alarmId, triggerAtMillis, isSnooze = true)
    }

    private fun scheduleAtMillis(
        alarmId: Long,
        triggerAtMillis: Long,
        isSnooze: Boolean
    ): ScheduleResult {
        val alarmPendingIntent = createAlarmPendingIntent(
            alarmId = alarmId,
            isSnooze = isSnooze
        )
        val showAppPendingIntent = createShowAppPendingIntent(alarmId)

        return if (canScheduleExactAlarms()) {
            try {
                val info = AlarmManager.AlarmClockInfo(triggerAtMillis, showAppPendingIntent)
                alarmManager.setAlarmClock(info, alarmPendingIntent)
                ScheduleResult.Exact(triggerAtMillis)
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    alarmPendingIntent
                )
                ScheduleResult.InexactFallback(triggerAtMillis)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                alarmPendingIntent
            )
            ScheduleResult.InexactFallback(triggerAtMillis)
        }
    }

    fun cancel(alarmId: Long) {
        val pendingIntent = createAlarmPendingIntent(alarmId = alarmId, isSnooze = false)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun createAlarmPendingIntent(alarmId: Long, isSnooze: Boolean): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
        }
        return PendingIntent.getBroadcast(
            context,
            alarmId.toInt() * 2,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createShowAppPendingIntent(alarmId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ALARM_ID, alarmId)
        }
        return PendingIntent.getActivity(
            context,
            alarmId.toInt() * 2 + 1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_TRIGGER_ALARM = "com.example.alarm.ACTION_TRIGGER_ALARM"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    }
}
