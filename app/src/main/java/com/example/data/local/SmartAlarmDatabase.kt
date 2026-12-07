package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class AlarmTypeConverters {
    @TypeConverter
    fun fromLightMode(mode: LightMode): String = mode.name

    @TypeConverter
    fun toLightMode(value: String): LightMode =
        runCatching { LightMode.valueOf(value) }.getOrDefault(LightMode.STEADY)
}

@Database(entities = [AlarmEntity::class], version = 1, exportSchema = false)
@TypeConverters(AlarmTypeConverters::class)
abstract class SmartAlarmDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao

    companion object {
        @Volatile
        private var INSTANCE: SmartAlarmDatabase? = null

        fun getInstance(context: Context): SmartAlarmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmartAlarmDatabase::class.java,
                    "smart_alarm.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
