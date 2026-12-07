package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val hour: Int,
    val minute: Int,
    val isEnabled: Boolean = true,
    val audioUri: String? = null,
    val audioTitle: String? = null,
    val gradualVolumeEnabled: Boolean = true,
    val minVolumePercent: Int = 5,
    val maxVolumePercent: Int = 85,
    val soundRampDurationSec: Int = 30,
    val flashlightEnabled: Boolean = true,
    val lightMode: LightMode = LightMode.STEADY,
    val gradualBrightnessEnabled: Boolean = true,
    val lightRampDurationSec: Int = 30,
    val snoozeUntilMillis: Long? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
