package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SmartAlarmApplication
import com.example.alarm.ActiveAlarmUiState
import com.example.alarm.AlarmNotificationHelper
import com.example.alarm.AlarmScheduler
import com.example.alarm.AlarmService
import com.example.alarm.AlarmTimeCalculator
import com.example.alarm.FlashlightCapabilities
import com.example.alarm.FlashlightController
import com.example.alarm.ScheduleResult
import com.example.data.local.AlarmEntity
import com.example.data.local.LightMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class SystemReadiness(
    val canScheduleExactAlarms: Boolean = true,
    val hasNotificationPermission: Boolean = true,
    val canUseFullScreenIntent: Boolean = true,
    val isAlarmStreamMuted: Boolean = false
)

data class SmartAlarmUiState(
    val alarms: List<AlarmEntity> = emptyList(),
    val selectedAlarm: AlarmEntity? = null,
    val nowMillis: Long = System.currentTimeMillis(),
    val flashlightCapabilities: FlashlightCapabilities = FlashlightCapabilities(
        hasFlash = false,
        supportsBrightnessControl = false,
        maxStrengthLevel = 1,
        cameraId = null
    ),
    val systemReadiness: SystemReadiness = SystemReadiness(),
    val activeRingingState: ActiveAlarmUiState? = null,
    val bannerMessage: String? = null
)

class AlarmViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SmartAlarmApplication
    private val repository = app.repository
    private val scheduler = app.scheduler
    private val flashlightController = FlashlightController(app)

    private val selectedAlarmId = MutableStateFlow<Long?>(null)
    private val nowMillis = MutableStateFlow(System.currentTimeMillis())
    private val readiness = MutableStateFlow(readSystemReadiness())
    private val capabilities = MutableStateFlow(flashlightController.inspectCapabilities())
    private val bannerMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SmartAlarmUiState> = combine(
        repository.alarms,
        selectedAlarmId,
        nowMillis,
        readiness,
        AlarmService.activeAlarmState
    ) { alarms, selectedId, now, sysReadiness, ringing ->
        val selected = alarms.firstOrNull { it.id == selectedId }
            ?: alarms.firstOrNull { it.isEnabled }
            ?: alarms.firstOrNull()

        SmartAlarmUiState(
            alarms = alarms,
            selectedAlarm = selected,
            nowMillis = now,
            flashlightCapabilities = capabilities.value,
            systemReadiness = sysReadiness,
            activeRingingState = ringing,
            bannerMessage = bannerMessage.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SmartAlarmUiState(
            flashlightCapabilities = capabilities.value,
            systemReadiness = readiness.value
        )
    )

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                nowMillis.value = System.currentTimeMillis()
            }
        }
        viewModelScope.launch {
            var lastHandledEvent = 0L
            AlarmService.testSnoozeEvent.collect { timestamp ->
                if (timestamp > 0L && timestamp != lastHandledEvent) {
                    lastHandledEvent = timestamp
                    bannerMessage.value =
                        "Тестовый режим: «Отложить на 5 минут» проверено без изменения будильника"
                }
            }
        }
    }

    fun refreshSystemChecks() {
        val wasExactAllowed = readiness.value.canScheduleExactAlarms
        nowMillis.value = System.currentTimeMillis()
        val updatedReadiness = readSystemReadiness()
        readiness.value = updatedReadiness
        capabilities.value = flashlightController.inspectCapabilities()

        if (!wasExactAllowed && updatedReadiness.canScheduleExactAlarms) {
            viewModelScope.launch {
                val now = System.currentTimeMillis()
                val enabledAlarms = repository.getEnabledAlarms()
                enabledAlarms.forEach { alarm ->
                    scheduler.schedule(alarm, now)
                }
                if (enabledAlarms.isNotEmpty()) {
                    bannerMessage.value = "Точные будильники разрешены и перепланированы"
                }
            }
        }
    }

    fun dismissBanner() {
        bannerMessage.value = null
    }

    fun selectAlarm(alarmId: Long) {
        selectedAlarmId.value = alarmId
    }

    fun createAlarm(hour: Int, minute: Int) {
        viewModelScope.launch {
            val newAlarm = AlarmEntity(
                hour = hour,
                minute = minute,
                isEnabled = true,
                gradualBrightnessEnabled = capabilities.value.supportsBrightnessControl,
                flashlightEnabled = capabilities.value.hasFlash
            )
            val insertedId = repository.saveAlarm(newAlarm)
            val saved = newAlarm.copy(id = insertedId)
            selectedAlarmId.value = insertedId
            scheduleAndNotify(saved)
        }
    }

    fun updateAlarmTime(alarm: AlarmEntity, hour: Int, minute: Int) {
        viewModelScope.launch {
            val updated = alarm.copy(
                hour = hour,
                minute = minute,
                isEnabled = true,
                snoozeUntilMillis = null,
                updatedAtMillis = System.currentTimeMillis()
            )
            repository.updateAlarm(updated)
            scheduleAndNotify(updated)
        }
    }

    fun toggleAlarm(alarm: AlarmEntity, enabled: Boolean) {
        viewModelScope.launch {
            val updated = alarm.copy(
                isEnabled = enabled,
                snoozeUntilMillis = if (enabled) alarm.snoozeUntilMillis else null,
                updatedAtMillis = System.currentTimeMillis()
            )
            repository.updateAlarm(updated)
            if (enabled) {
                scheduleAndNotify(updated)
            } else {
                scheduler.cancel(alarm.id)
                bannerMessage.value = "Будильник ${AlarmTimeCalculator.formatTime(alarm.hour, alarm.minute)} выключен"
            }
        }
    }

    fun deleteAlarm(alarm: AlarmEntity) {
        viewModelScope.launch {
            scheduler.cancel(alarm.id)
            repository.deleteAlarm(alarm.id)
            if (selectedAlarmId.value == alarm.id) {
                selectedAlarmId.value = null
            }
            bannerMessage.value = "Будильник удалён"
        }
    }

    fun setAudioTrack(alarm: AlarmEntity, uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            try {
                app.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Document provider may only grant temporary access; playback handles fallback if revoked
            }

            val displayName = resolveAudioTitle(uri) ?: "Выбранная аудиозапись"
            val updated = alarm.copy(
                audioUri = uri.toString(),
                audioTitle = displayName,
                updatedAtMillis = System.currentTimeMillis()
            )
            repository.updateAlarm(updated)
            bannerMessage.value = "Выбрана мелодия: $displayName"
        }
    }

    fun resetAudioToDefault(alarm: AlarmEntity) {
        viewModelScope.launch {
            val updated = alarm.copy(
                audioUri = null,
                audioTitle = null,
                updatedAtMillis = System.currentTimeMillis()
            )
            repository.updateAlarm(updated)
        }
    }

    fun updateSoundSettings(
        alarm: AlarmEntity,
        gradualVolumeEnabled: Boolean,
        minVolumePercent: Int,
        maxVolumePercent: Int,
        soundRampDurationSec: Int
    ) {
        val safeMin = minVolumePercent.coerceIn(1, 90)
        val safeMax = maxVolumePercent.coerceIn(safeMin, 100)
        viewModelScope.launch {
            repository.updateAlarm(
                alarm.copy(
                    gradualVolumeEnabled = gradualVolumeEnabled,
                    minVolumePercent = safeMin,
                    maxVolumePercent = safeMax,
                    soundRampDurationSec = soundRampDurationSec.coerceIn(5, 300),
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateLightSettings(
        alarm: AlarmEntity,
        flashlightEnabled: Boolean,
        lightMode: LightMode,
        gradualBrightnessEnabled: Boolean,
        lightRampDurationSec: Int
    ) {
        viewModelScope.launch {
            repository.updateAlarm(
                alarm.copy(
                    flashlightEnabled = flashlightEnabled,
                    lightMode = lightMode,
                    gradualBrightnessEnabled = gradualBrightnessEnabled,
                    lightRampDurationSec = lightRampDurationSec.coerceIn(5, 300),
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    fun testAlarm(alarm: AlarmEntity) {
        val intent = Intent(app, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmService.EXTRA_IS_TEST, true)
        }
        ContextCompat.startForegroundService(app, intent)
    }

    fun stopActiveAlarm() {
        val active = AlarmService.activeAlarmState.value ?: return
        val intent = Intent(app, com.example.alarm.AlarmActionReceiver::class.java).apply {
            action = AlarmService.ACTION_STOP_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, active.alarmId)
            putExtra(AlarmService.EXTRA_IS_TEST, active.isTest)
        }
        app.sendBroadcast(intent)
    }

    fun snoozeActiveAlarm() {
        val active = AlarmService.activeAlarmState.value ?: return
        val intent = Intent(app, com.example.alarm.AlarmActionReceiver::class.java).apply {
            action = AlarmService.ACTION_SNOOZE_ALARM
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, active.alarmId)
            putExtra(AlarmService.EXTRA_IS_TEST, active.isTest)
        }
        app.sendBroadcast(intent)
    }

    private fun scheduleAndNotify(alarm: AlarmEntity) {
        val result = scheduler.schedule(alarm, System.currentTimeMillis())
        readiness.value = readSystemReadiness()
        bannerMessage.value = when (result) {
            is ScheduleResult.Exact -> {
                val remaining = AlarmTimeCalculator.formatRemainingTime(result.triggerAtMillis)
                "Будильник установлен • $remaining"
            }
            is ScheduleResult.InexactFallback -> {
                "Установлен без точного разрешения — разрешите «Точные будильники» в настройках"
            }
        }
    }

    private fun resolveAudioTitle(uri: Uri): String? {
        return try {
            app.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun readSystemReadiness(): SystemReadiness {
        val exact = scheduler.canScheduleExactAlarms()
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                app,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val fullScreen = AlarmNotificationHelper.canUseFullScreenIntent(app)
        val audioMgr = app.getSystemService(AudioManager::class.java)
        val alarmVol = audioMgr?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 1

        return SystemReadiness(
            canScheduleExactAlarms = exact,
            hasNotificationPermission = notificationsGranted,
            canUseFullScreenIntent = fullScreen,
            isAlarmStreamMuted = alarmVol == 0
        )
    }
}
