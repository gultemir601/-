package com.example.alarm

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

object AlarmTimeCalculator {

    const val SNOOZE_DURATION_MILLIS: Long = 5 * 60 * 1000L

    fun computeNextTriggerMillis(
        hour: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (calendar.timeInMillis <= nowMillis) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        return calendar.timeInMillis
    }

    fun computeSnoozeTriggerMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        return nowMillis + SNOOZE_DURATION_MILLIS
    }

    fun formatTime(hour: Int, minute: Int): String {
        return String.format(Locale.getDefault(), "%02d:%02d", hour, minute)
    }

    fun formatTimeFromMillis(millis: Long): String {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        return formatter.format(Date(millis))
    }

    fun formatRemainingTime(
        targetMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val diff = (targetMillis - nowMillis).coerceAtLeast(0L)
        val totalMinutes = (diff / 60_000L).toInt()
        if (totalMinutes < 1) {
            return "Менее чем через минуту"
        }
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours == 0 -> "Через $minutes мин"
            minutes == 0 -> "Через $hours ч"
            else -> "Через $hours ч $minutes мин"
        }
    }

    fun computeVolumeGain(
        elapsedMillis: Long,
        rampDurationSec: Int,
        minVolumePercent: Int,
        maxVolumePercent: Int,
        gradualEnabled: Boolean
    ): Float {
        val safeMin = minVolumePercent.coerceIn(1, 100)
        val safeMax = maxVolumePercent.coerceIn(safeMin, 100)
        val minGain = safeMin / 100f
        val maxGain = safeMax / 100f

        if (!gradualEnabled || rampDurationSec <= 0) {
            return maxGain
        }

        val totalRampMillis = rampDurationSec * 1000f
        val linearProgress = (elapsedMillis.coerceAtLeast(0L) / totalRampMillis).coerceIn(0f, 1f)
        val curvedProgress = linearProgress.toDouble().pow(1.6).toFloat()
        return (minGain + (maxGain - minGain) * curvedProgress).coerceIn(0f, 1f)
    }

    fun computeTorchStrengthLevel(
        elapsedMillis: Long,
        rampDurationSec: Int,
        maxLevel: Int,
        gradualEnabled: Boolean
    ): Int {
        if (maxLevel <= 1) return 1
        if (!gradualEnabled || rampDurationSec <= 0) return maxLevel

        val totalRampMillis = rampDurationSec * 1000f
        val progress = (elapsedMillis.coerceAtLeast(0L) / totalRampMillis).coerceIn(0f, 1f)
        return (1 + ((maxLevel - 1) * progress).roundToInt()).coerceIn(1, maxLevel)
    }
}
