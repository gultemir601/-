package com.example.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.UserManager
import com.example.data.local.AlarmRepository
import com.example.data.local.SmartAlarmDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
        if (userManager != null && !userManager.isUserUnlocked) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val database = SmartAlarmDatabase.getInstance(context.applicationContext)
                val repository = AlarmRepository(database.alarmDao())
                val scheduler = AlarmScheduler(context.applicationContext)
                val now = System.currentTimeMillis()

                val enabledAlarms = repository.getEnabledAlarms()
                for (alarm in enabledAlarms) {
                    val snoozeTime = alarm.snoozeUntilMillis
                    if (snoozeTime != null && snoozeTime <= now) {
                        val overdueMillis = now - snoozeTime
                        val cleared = alarm.copy(
                            snoozeUntilMillis = null,
                            updatedAtMillis = now
                        )
                        repository.updateAlarm(cleared)
                        if (overdueMillis <= SNOOZE_REBOOT_GRACE_MILLIS) {
                            scheduler.scheduleImmediateCatchUp(cleared.id, now + 1_200L)
                        } else {
                            scheduler.schedule(cleared, now)
                        }
                    } else {
                        scheduler.schedule(alarm, now)
                    }
                }
            } catch (_: Exception) {
                // Ignore if device storage is temporarily unavailable during early boot
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val SNOOZE_REBOOT_GRACE_MILLIS = 15 * 60 * 1000L

        private val EXACT_ALARM_PERMISSION_ACTION =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
            } else {
                "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
            }

        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            EXACT_ALARM_PERMISSION_ACTION
        )
    }
}
