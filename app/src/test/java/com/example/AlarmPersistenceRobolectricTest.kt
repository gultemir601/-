package com.example

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alarm.AlarmScheduler
import com.example.data.local.AlarmEntity
import com.example.data.local.AlarmRepository
import com.example.data.local.LightMode
import com.example.data.local.SmartAlarmDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AlarmPersistenceRobolectricTest {

    private lateinit var context: Context
    private lateinit var database: SmartAlarmDatabase
    private lateinit var repository: AlarmRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, SmartAlarmDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AlarmRepository(database.alarmDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `alarm entity persists all audio and flashlight settings`() = runTest {
        val alarm = AlarmEntity(
            hour = 7,
            minute = 45,
            isEnabled = true,
            audioUri = "content://media/external/audio/media/42",
            audioTitle = "Morning Piano.mp3",
            gradualVolumeEnabled = true,
            minVolumePercent = 5,
            maxVolumePercent = 90,
            soundRampDurationSec = 45,
            flashlightEnabled = true,
            lightMode = LightMode.BLINKING,
            gradualBrightnessEnabled = true,
            lightRampDurationSec = 60
        )

        val id = repository.saveAlarm(alarm)
        val loaded = repository.getAlarmById(id)

        assertNotNull(loaded)
        assertEquals(7, loaded?.hour)
        assertEquals(45, loaded?.minute)
        assertEquals("Morning Piano.mp3", loaded?.audioTitle)
        assertEquals(LightMode.BLINKING, loaded?.lightMode)
        assertEquals(60, loaded?.lightRampDurationSec)

        repository.deleteAlarm(id)
        assertNull(repository.getAlarmById(id))
    }

    @Test
    fun `alarm scheduler registers and cancels alarm in AlarmManager`() {
        val scheduler = AlarmScheduler(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = Shadows.shadowOf(alarmManager)

        val alarm = AlarmEntity(id = 11L, hour = 8, minute = 0, isEnabled = true)
        scheduler.schedule(alarm)

        assertNotNull(shadowAlarmManager.peekNextScheduledAlarm())

        scheduler.cancel(alarm.id)
        assertNull(shadowAlarmManager.peekNextScheduledAlarm())
    }
}
