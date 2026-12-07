package com.example.alarm

import android.content.Context
import android.os.PowerManager

object AlarmWakeLock {

    private val lock = Any()
    private var receiverWakeLock: PowerManager.WakeLock? = null

    fun acquireReceiverLock(context: Context, timeoutMillis: Long = 30_000L) {
        synchronized(lock) {
            val existing = receiverWakeLock
            if (existing != null && existing.isHeld) {
                existing.acquire(timeoutMillis)
                return
            }
            val powerManager = context.applicationContext
                .getSystemService(Context.POWER_SERVICE) as PowerManager
            receiverWakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "SmartAlarm::AlarmReceiverHandoffLock"
            ).apply {
                setReferenceCounted(false)
                acquire(timeoutMillis)
            }
        }
    }

    fun releaseReceiverLock() {
        synchronized(lock) {
            receiverWakeLock?.let { wl ->
                if (wl.isHeld) {
                    runCatching { wl.release() }
                }
            }
            receiverWakeLock = null
        }
    }
}
