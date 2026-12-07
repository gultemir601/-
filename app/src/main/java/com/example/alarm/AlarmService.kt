package com.example.alarm

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import com.example.data.local.AlarmEntity
import com.example.data.local.AlarmRepository
import com.example.data.local.SmartAlarmDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class ActiveAlarmUiState(
    val alarmId: Long,
    val formattedTime: String,
    val audioTitle: String,
    val currentVolumePercent: Int,
    val targetVolumePercent: Int,
    val flashlightStatus: FlashlightStatus,
    val audioFallbackNotice: String? = null,
    val isTest: Boolean = false
)

class AlarmService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var wakeLock: PowerManager.WakeLock? = null
    private var mediaPlayer: MediaPlayer? = null
    private var mediaPrepJob: Job? = null
    private var volumeRampJob: Job? = null
    private var autoStopJob: Job? = null
    private var startAlarmJob: Job? = null
    private lateinit var flashlightController: FlashlightController
    private lateinit var audioManager: AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var vibrator: Vibrator? = null

    private var currentAlarm: AlarmEntity? = null
    private var isTestRun: Boolean = false
    private var isForegroundActive: Boolean = false
    private var pendingFlashlightRetry: Boolean = false

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        flashlightController = FlashlightController(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_ALARM -> {
                val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
                val isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false)
                if (alarmId > 0L) {
                    startAlarmPlayback(alarmId, isTest)
                } else {
                    AlarmWakeLock.releaseReceiverLock()
                    if (!isForegroundActive) stopSelf()
                }
            }
            ACTION_STOP_ALARM -> {
                if (!isForegroundActive) {
                    stopSelf()
                } else {
                    val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarm?.id ?: -1L)
                    val isTest = intent.getBooleanExtra(EXTRA_IS_TEST, isTestRun)
                    handleStopAction(alarmId, isTest)
                }
            }
            ACTION_SNOOZE_ALARM -> {
                if (!isForegroundActive) {
                    stopSelf()
                } else {
                    val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarm?.id ?: -1L)
                    val isTest = intent.getBooleanExtra(EXTRA_IS_TEST, isTestRun)
                    handleSnoozeAction(alarmId, isTest)
                }
            }
            ACTION_RETRY_FLASHLIGHT -> {
                if (!isForegroundActive) {
                    stopSelf()
                } else {
                    val alarm = currentAlarm
                    val status = _activeAlarmState.value?.flashlightStatus
                    if (alarm != null && alarm.flashlightEnabled) {
                        when (status) {
                            is FlashlightStatus.Unavailable -> startFlashlightForAlarm(alarm)
                            FlashlightStatus.Off, null -> pendingFlashlightRetry = true
                            is FlashlightStatus.Active -> Unit
                        }
                    } else {
                        pendingFlashlightRetry = true
                    }
                }
            }
            else -> {
                AlarmWakeLock.releaseReceiverLock()
                if (!isForegroundActive) stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startAlarmPlayback(alarmId: Long, isTest: Boolean) {
        acquireServiceWakeLock()
        AlarmWakeLock.releaseReceiverLock()

        val initialNotification = AlarmNotificationHelper.buildRingingNotification(
            context = this,
            alarmId = alarmId,
            formattedTime = AlarmTimeCalculator.formatTimeFromMillis(System.currentTimeMillis()),
            subtitle = if (isTest) "Тестовый запуск сигнала" else "Время просыпаться",
            isTest = isTest
        )
        ServiceCompat.startForeground(
            this,
            AlarmNotificationHelper.NOTIFICATION_ID,
            initialNotification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
        )
        isForegroundActive = true

        startAlarmJob?.cancel()
        startAlarmJob = serviceScope.launch {
            val previousAlarm = currentAlarm
            val previousWasTest = isTestRun

            // Clean up any currently ringing alarm before starting the new one
            if (previousAlarm != null) {
                cleanupPlaybackOnly()
                if (!previousWasTest && previousAlarm.id != alarmId) {
                    finalizeAlarmInDb(previousAlarm.id)
                }
            }

            isTestRun = isTest
            pendingFlashlightRetry = false

            val database = SmartAlarmDatabase.getInstance(applicationContext)
            val repository = AlarmRepository(database.alarmDao())
            val alarm = withContext(Dispatchers.IO) {
                repository.getAlarmById(alarmId)
            }
            if (alarm == null) {
                stopAlarmAndService()
                return@launch
            }

            currentAlarm = alarm
            val timeStr = AlarmTimeCalculator.formatTime(alarm.hour, alarm.minute)
            val trackTitle = alarm.audioTitle ?: "Стандартный сигнал будильника"

            _activeAlarmState.value = ActiveAlarmUiState(
                alarmId = alarm.id,
                formattedTime = timeStr,
                audioTitle = trackTitle,
                currentVolumePercent = if (alarm.gradualVolumeEnabled) alarm.minVolumePercent else alarm.maxVolumePercent,
                targetVolumePercent = alarm.maxVolumePercent,
                flashlightStatus = FlashlightStatus.Off,
                isTest = isTest
            )

            val updatedNotification = AlarmNotificationHelper.buildRingingNotification(
                context = this@AlarmService,
                alarmId = alarm.id,
                formattedTime = timeStr,
                subtitle = trackTitle,
                isTest = isTest
            )
            val notificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.notify(AlarmNotificationHelper.NOTIFICATION_ID, updatedNotification)

            if (alarm.flashlightEnabled) {
                startFlashlightForAlarm(alarm)
            }
            launchRingingActivity(alarm.id, isTest)
            startMediaWithRamp(alarm)
            startGentleVibration()

            autoStopJob?.cancel()
            autoStopJob = serviceScope.launch {
                delay(MAX_RING_DURATION_MILLIS)
                handleStopAction(alarm.id, isTest)
            }
        }
    }

    private fun launchRingingActivity(alarmId: Long, isTest: Boolean) {
        try {
            val activityIntent = Intent(this, AlarmRingingActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_IS_TEST, isTest)
            }
            startActivity(activityIntent)
        } catch (_: Exception) {
            // Full-screen notification intent serves as fallback when background activity starts are restricted
        }
    }

    private fun startMediaWithRamp(alarm: AlarmEntity) {
        mediaPrepJob?.cancel()
        stopMediaPlayer()
        requestAlarmAudioFocus()

        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val customUri = alarm.audioUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

        mediaPrepJob = serviceScope.launch {
            val prepResult = withContext(Dispatchers.IO) {
                prepareMediaPlayer(attributes, customUri, defaultUri)
            }

            if (!isActive || currentAlarm?.id != alarm.id) {
                prepResult.player?.let { runCatching { it.release() } }
                return@launch
            }

            val player = prepResult.player
            if (player == null) {
                _activeAlarmState.value = _activeAlarmState.value?.copy(
                    audioFallbackNotice = "Не удалось открыть аудиопоток; активна вибрация и свет"
                )
                return@launch
            }

            player.setOnErrorListener { failedPlayer, _, _ ->
                runCatching { failedPlayer.release() }
                if (mediaPlayer === failedPlayer) {
                    mediaPlayer = null
                }
                handleRuntimeAudioError(alarm, attributes, defaultUri)
                true
            }

            mediaPlayer = player
            val initialGain = AlarmTimeCalculator.computeVolumeGain(
                elapsedMillis = 0L,
                rampDurationSec = alarm.soundRampDurationSec,
                minVolumePercent = alarm.minVolumePercent,
                maxVolumePercent = alarm.maxVolumePercent,
                gradualEnabled = alarm.gradualVolumeEnabled
            )
            player.setVolume(initialGain, initialGain)
            player.start()

            _activeAlarmState.value = _activeAlarmState.value?.copy(
                currentVolumePercent = (initialGain * 100).roundToInt(),
                audioFallbackNotice = prepResult.fallbackNotice
            )

            if (alarm.gradualVolumeEnabled && alarm.soundRampDurationSec > 0) {
                startVolumeRampLoop(alarm, elapsedOffsetMillis = 0L)
            }
        }
    }

    private data class PreparedAudioResult(
        val player: MediaPlayer?,
        val fallbackNotice: String?
    )

    private fun prepareMediaPlayer(
        attributes: AudioAttributes,
        customUri: Uri?,
        defaultUri: Uri?
    ): PreparedAudioResult {
        var fallbackNotice: String? = null
        val player = MediaPlayer()
        var prepared = false

        if (customUri != null) {
            try {
                player.setAudioAttributes(attributes)
                player.setDataSource(applicationContext, customUri)
                player.isLooping = true
                player.prepare()
                prepared = true
            } catch (_: Exception) {
                player.reset()
                fallbackNotice = "Выбранный аудиофайл недоступен — воспроизведён стандартный сигнал"
            }
        }

        if (!prepared && defaultUri != null) {
            try {
                player.setAudioAttributes(attributes)
                player.setDataSource(applicationContext, defaultUri)
                player.isLooping = true
                player.prepare()
                prepared = true
            } catch (_: Exception) {
                player.reset()
            }
        }

        if (!prepared) {
            runCatching { player.release() }
            return PreparedAudioResult(null, fallbackNotice)
        }
        return PreparedAudioResult(player, fallbackNotice)
    }

    private fun handleRuntimeAudioError(
        alarm: AlarmEntity,
        attributes: AudioAttributes,
        defaultUri: Uri?
    ) {
        if (defaultUri == null) {
            _activeAlarmState.value = _activeAlarmState.value?.copy(
                audioFallbackNotice = "Ошибка воспроизведения аудио; активна вибрация и свет"
            )
            return
        }

        serviceScope.launch {
            val fallback = withContext(Dispatchers.IO) {
                prepareMediaPlayer(attributes, customUri = null, defaultUri = defaultUri)
            }
            val player = fallback.player ?: return@launch
            if (!isActive || currentAlarm?.id != alarm.id) {
                runCatching { player.release() }
                return@launch
            }
            mediaPlayer = player
            val gain = AlarmTimeCalculator.computeVolumeGain(
                elapsedMillis = alarm.soundRampDurationSec * 1000L,
                rampDurationSec = alarm.soundRampDurationSec,
                minVolumePercent = alarm.minVolumePercent,
                maxVolumePercent = alarm.maxVolumePercent,
                gradualEnabled = alarm.gradualVolumeEnabled
            )
            player.setVolume(gain, gain)
            player.start()
            _activeAlarmState.value = _activeAlarmState.value?.copy(
                audioFallbackNotice = "Сбой выбранного аудиофайла — включён стандартный сигнал"
            )
        }
    }

    private fun startVolumeRampLoop(alarm: AlarmEntity, elapsedOffsetMillis: Long) {
        volumeRampJob?.cancel()
        volumeRampJob = serviceScope.launch {
            val startTime = System.currentTimeMillis() - elapsedOffsetMillis
            val durationMillis = alarm.soundRampDurationSec * 1000L
            while (isActive) {
                val elapsed = System.currentTimeMillis() - startTime
                val gain = AlarmTimeCalculator.computeVolumeGain(
                    elapsedMillis = elapsed,
                    rampDurationSec = alarm.soundRampDurationSec,
                    minVolumePercent = alarm.minVolumePercent,
                    maxVolumePercent = alarm.maxVolumePercent,
                    gradualEnabled = true
                )
                runCatching { mediaPlayer?.setVolume(gain, gain) }
                _activeAlarmState.value = _activeAlarmState.value?.copy(
                    currentVolumePercent = (gain * 100).roundToInt()
                )
                if (elapsed >= durationMillis) break
                delay(150L)
            }
        }
    }

    private fun startFlashlightForAlarm(alarm: AlarmEntity) {
        flashlightController.start(
            mode = alarm.lightMode,
            gradualBrightness = alarm.gradualBrightnessEnabled,
            rampDurationSec = alarm.lightRampDurationSec,
            onStatusChanged = { status ->
                serviceScope.launch {
                    if (currentAlarm?.id != alarm.id) return@launch
                    _activeAlarmState.value = _activeAlarmState.value?.copy(flashlightStatus = status)
                    if (status is FlashlightStatus.Unavailable && pendingFlashlightRetry) {
                        pendingFlashlightRetry = false
                        delay(150L)
                        if (currentAlarm?.id == alarm.id && alarm.flashlightEnabled) {
                            startFlashlightForAlarm(alarm)
                        }
                    }
                }
            }
        )
    }

    private fun startGentleVibration() {
        try {
            val vib = vibrator ?: return
            if (!vib.hasVibrator()) return
            val pattern = longArrayOf(0L, 450L, 900L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
            // Ignore vibration failures on devices without haptic support
        }
    }

    private fun handleStopAction(alarmId: Long, isTest: Boolean) {
        serviceScope.launch {
            if (!isTest && alarmId > 0L) {
                finalizeAlarmInDb(alarmId)
            }
            stopAlarmAndService()
        }
    }

    private fun handleSnoozeAction(alarmId: Long, isTest: Boolean) {
        serviceScope.launch {
            if (isTest) {
                _testSnoozeEvent.value = System.currentTimeMillis()
                stopAlarmAndService()
                return@launch
            }

            if (alarmId > 0L) {
                withContext(Dispatchers.IO) {
                    val repository =
                        AlarmRepository(SmartAlarmDatabase.getInstance(applicationContext).alarmDao())
                    val alarm = repository.getAlarmById(alarmId)
                    if (alarm != null) {
                        val snoozeUntil = AlarmTimeCalculator.computeSnoozeTriggerMillis()
                        val updated = alarm.copy(
                            isEnabled = true,
                            snoozeUntilMillis = snoozeUntil,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                        repository.updateAlarm(updated)
                        AlarmScheduler(applicationContext).schedule(updated)
                    }
                }
            }
            stopAlarmAndService()
        }
    }

    private suspend fun finalizeAlarmInDb(alarmId: Long) {
        withContext(Dispatchers.IO) {
            val repository =
                AlarmRepository(SmartAlarmDatabase.getInstance(applicationContext).alarmDao())
            val alarm = repository.getAlarmById(alarmId)
            if (alarm != null) {
                repository.updateAlarm(
                    alarm.copy(
                        isEnabled = false,
                        snoozeUntilMillis = null,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }
            AlarmScheduler(applicationContext).cancel(alarmId)
        }
    }

    private fun cleanupPlaybackOnly() {
        mediaPrepJob?.cancel()
        mediaPrepJob = null
        volumeRampJob?.cancel()
        volumeRampJob = null
        autoStopJob?.cancel()
        autoStopJob = null

        flashlightController.stop()
        stopMediaPlayer()
        abandonAlarmAudioFocus()
        runCatching { vibrator?.cancel() }
    }

    private fun stopAlarmAndService() {
        startAlarmJob?.cancel()
        startAlarmJob = null
        cleanupPlaybackOnly()

        currentAlarm = null
        pendingFlashlightRetry = false
        _activeAlarmState.value = null
        releaseServiceWakeLock()
        AlarmWakeLock.releaseReceiverLock()

        isForegroundActive = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopMediaPlayer() {
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) {
                    player.stop()
                }
            }
            runCatching { player.release() }
        }
        mediaPlayer = null
    }

    private fun requestAlarmAudioFocus() {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes)
                .setAcceptsDelayedFocusGain(false)
                .build()
            audioFocusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                null,
                AudioManager.STREAM_ALARM,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            )
        }
    }

    private fun abandonAlarmAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
    }

    private fun acquireServiceWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SmartAlarm::AlarmServiceWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(MAX_RING_DURATION_MILLIS + 10_000L)
        }
    }

    private fun releaseServiceWakeLock() {
        wakeLock?.let {
            if (it.isHeld) {
                runCatching { it.release() }
            }
        }
        wakeLock = null
    }

    override fun onDestroy() {
        isServiceRunning = false
        isForegroundActive = false
        flashlightController.stop()
        stopMediaPlayer()
        abandonAlarmAudioFocus()
        runCatching { vibrator?.cancel() }
        releaseServiceWakeLock()
        AlarmWakeLock.releaseReceiverLock()
        _activeAlarmState.value = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_ALARM = "com.example.alarm.ACTION_START_ALARM"
        const val ACTION_STOP_ALARM = "com.example.alarm.ACTION_STOP_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.example.alarm.ACTION_SNOOZE_ALARM"
        const val ACTION_RETRY_FLASHLIGHT = "com.example.alarm.ACTION_RETRY_FLASHLIGHT"
        const val EXTRA_IS_TEST = "extra_is_test"
        private const val MAX_RING_DURATION_MILLIS = 10 * 60 * 1000L

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        private val _activeAlarmState = MutableStateFlow<ActiveAlarmUiState?>(null)
        val activeAlarmState: StateFlow<ActiveAlarmUiState?> = _activeAlarmState.asStateFlow()

        private val _testSnoozeEvent = MutableStateFlow(0L)
        val testSnoozeEvent: StateFlow<Long> = _testSnoozeEvent.asStateFlow()
    }
}
