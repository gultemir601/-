package com.example

import com.example.alarm.AlarmTimeCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AlarmLogicTest {

    @Test
    fun `next trigger moves to next day when time has already passed`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 7, 9, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val trigger = AlarmTimeCalculator.computeNextTriggerMillis(
            hour = 7,
            minute = 15,
            nowMillis = now
        )

        val resultCal = Calendar.getInstance().apply { timeInMillis = trigger }
        assertEquals(8, resultCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, resultCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, resultCal.get(Calendar.MINUTE))
    }

    @Test
    fun `next trigger stays same day when time is in future`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 7, 6, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val trigger = AlarmTimeCalculator.computeNextTriggerMillis(
            hour = 7,
            minute = 15,
            nowMillis = now
        )

        val resultCal = Calendar.getInstance().apply { timeInMillis = trigger }
        assertEquals(7, resultCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, resultCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, resultCal.get(Calendar.MINUTE))
    }

    @Test
    fun `snooze trigger adds exactly 5 minutes`() {
        val now = 1_700_000_000_000L
        val snooze = AlarmTimeCalculator.computeSnoozeTriggerMillis(now)
        assertEquals(now + 5 * 60 * 1000L, snooze)
    }

    @Test
    fun `volume ramp progresses monotonically from min to target`() {
        val start = AlarmTimeCalculator.computeVolumeGain(
            elapsedMillis = 0L,
            rampDurationSec = 30,
            minVolumePercent = 10,
            maxVolumePercent = 80,
            gradualEnabled = true
        )
        val mid = AlarmTimeCalculator.computeVolumeGain(
            elapsedMillis = 15_000L,
            rampDurationSec = 30,
            minVolumePercent = 10,
            maxVolumePercent = 80,
            gradualEnabled = true
        )
        val end = AlarmTimeCalculator.computeVolumeGain(
            elapsedMillis = 30_000L,
            rampDurationSec = 30,
            minVolumePercent = 10,
            maxVolumePercent = 80,
            gradualEnabled = true
        )

        assertEquals(0.10f, start, 0.001f)
        assertTrue(mid > start && mid < end)
        assertEquals(0.80f, end, 0.001f)
    }

    @Test
    fun `torch strength ramps from 1 to maxLevel`() {
        assertEquals(
            1,
            AlarmTimeCalculator.computeTorchStrengthLevel(0L, 20, maxLevel = 10, gradualEnabled = true)
        )
        assertEquals(
            10,
            AlarmTimeCalculator.computeTorchStrengthLevel(20_000L, 20, maxLevel = 10, gradualEnabled = true)
        )
        assertEquals(
            10,
            AlarmTimeCalculator.computeTorchStrengthLevel(0L, 20, maxLevel = 10, gradualEnabled = false)
        )
    }
}
