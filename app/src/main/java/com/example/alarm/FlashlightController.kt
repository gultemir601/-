package com.example.alarm

import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import com.example.data.local.LightMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class FlashlightCapabilities(
    val hasFlash: Boolean,
    val supportsBrightnessControl: Boolean,
    val maxStrengthLevel: Int,
    val cameraId: String?
)

sealed interface FlashlightStatus {
    data object Off : FlashlightStatus
    data class Active(val currentLevel: Int, val maxLevel: Int, val isBlinking: Boolean) : FlashlightStatus
    data class Unavailable(val message: String) : FlashlightStatus
}

@OptIn(ExperimentalCoroutinesApi::class)
class FlashlightController(context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val torchDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val controllerScope = CoroutineScope(SupervisorJob() + torchDispatcher)
    private val torchMutex = Mutex()

    @Volatile
    private var torchJob: Job? = null

    @Volatile
    private var activeCameraId: String? = null

    fun inspectCapabilities(): FlashlightCapabilities {
        val manager = cameraManager ?: return FlashlightCapabilities(
            hasFlash = false,
            supportsBrightnessControl = false,
            maxStrengthLevel = 1,
            cameraId = null
        )

        return try {
            val cameraIds = manager.cameraIdList
            var fallbackCameraId: String? = null
            var backCameraId: String? = null

            for (id in cameraIds) {
                val characteristics = manager.getCameraCharacteristics(id)
                val hasFlash = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                if (!hasFlash) continue

                if (fallbackCameraId == null) fallbackCameraId = id
                val facing = characteristics.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                    backCameraId = id
                    break
                }
            }

            val chosenId = backCameraId ?: fallbackCameraId
            if (chosenId == null) {
                FlashlightCapabilities(
                    hasFlash = false,
                    supportsBrightnessControl = false,
                    maxStrengthLevel = 1,
                    cameraId = null
                )
            } else {
                val characteristics = manager.getCameraCharacteristics(chosenId)
                val maxLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    characteristics.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                } else {
                    1
                }
                FlashlightCapabilities(
                    hasFlash = true,
                    supportsBrightnessControl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && maxLevel > 1,
                    maxStrengthLevel = maxLevel.coerceAtLeast(1),
                    cameraId = chosenId
                )
            }
        } catch (_: Exception) {
            FlashlightCapabilities(
                hasFlash = false,
                supportsBrightnessControl = false,
                maxStrengthLevel = 1,
                cameraId = null
            )
        }
    }

    fun start(
        mode: LightMode,
        gradualBrightness: Boolean,
        rampDurationSec: Int,
        onStatusChanged: (FlashlightStatus) -> Unit
    ) {
        val previousJob = torchJob
        val capabilities = inspectCapabilities()
        val cameraId = capabilities.cameraId
        activeCameraId = cameraId

        if (!capabilities.hasFlash || cameraId == null) {
            previousJob?.cancel()
            torchJob = null
            onStatusChanged(FlashlightStatus.Unavailable("Вспышка не обнаружена на устройстве"))
            return
        }

        val useGradual = capabilities.supportsBrightnessControl && gradualBrightness

        torchJob = controllerScope.launch {
            previousJob?.cancelAndJoin()
            val startTime = System.currentTimeMillis()
            try {
                when (mode) {
                    LightMode.STEADY -> {
                        if (!useGradual || rampDurationSec <= 0) {
                            val ok = torchMutex.withLock {
                                if (!isActive) return@withLock false
                                setTorchOn(
                                    cameraId = cameraId,
                                    strengthLevel = capabilities.maxStrengthLevel,
                                    supportsBrightnessControl = capabilities.supportsBrightnessControl,
                                    onStatusChanged = onStatusChanged
                                )
                            }
                            if (ok && isActive) {
                                onStatusChanged(
                                    FlashlightStatus.Active(
                                        currentLevel = capabilities.maxStrengthLevel,
                                        maxLevel = capabilities.maxStrengthLevel,
                                        isBlinking = false
                                    )
                                )
                                // Stay suspended until stop() cancels this job so steady torch cleans up on cancel
                                while (isActive) {
                                    delay(1_000L)
                                }
                            }
                        } else {
                            var lastLevel = -1
                            var failed = false
                            while (isActive) {
                                val elapsed = System.currentTimeMillis() - startTime
                                val level = AlarmTimeCalculator.computeTorchStrengthLevel(
                                    elapsedMillis = elapsed,
                                    rampDurationSec = rampDurationSec,
                                    maxLevel = capabilities.maxStrengthLevel,
                                    gradualEnabled = true
                                )
                                if (level != lastLevel) {
                                    val ok = torchMutex.withLock {
                                        if (!isActive) return@withLock false
                                        setTorchOn(
                                            cameraId = cameraId,
                                            strengthLevel = level,
                                            supportsBrightnessControl = capabilities.supportsBrightnessControl,
                                            onStatusChanged = onStatusChanged
                                        )
                                    }
                                    if (!ok) {
                                        failed = true
                                        break
                                    }
                                    lastLevel = level
                                    onStatusChanged(
                                        FlashlightStatus.Active(
                                            currentLevel = level,
                                            maxLevel = capabilities.maxStrengthLevel,
                                            isBlinking = false
                                        )
                                    )
                                }
                                if (elapsed >= rampDurationSec * 1000L && level >= capabilities.maxStrengthLevel) {
                                    break
                                }
                                delay(180L)
                            }
                            if (!failed) {
                                while (isActive) {
                                    delay(1_000L)
                                }
                            }
                        }
                    }

                    LightMode.BLINKING -> {
                        while (isActive) {
                            val elapsed = System.currentTimeMillis() - startTime
                            val level = AlarmTimeCalculator.computeTorchStrengthLevel(
                                elapsedMillis = elapsed,
                                rampDurationSec = rampDurationSec,
                                maxLevel = capabilities.maxStrengthLevel,
                                gradualEnabled = useGradual
                            )
                            val ok = torchMutex.withLock {
                                if (!isActive) return@withLock false
                                setTorchOn(
                                    cameraId = cameraId,
                                    strengthLevel = level,
                                    supportsBrightnessControl = capabilities.supportsBrightnessControl,
                                    onStatusChanged = onStatusChanged
                                )
                            }
                            if (!ok) break

                            onStatusChanged(
                                FlashlightStatus.Active(
                                    currentLevel = level,
                                    maxLevel = capabilities.maxStrengthLevel,
                                    isBlinking = true
                                )
                            )
                            delay(550L)

                            torchMutex.withLock {
                                setTorchOff(cameraId)
                            }
                            delay(450L)
                        }
                    }
                }
            } finally {
                withContext(NonCancellable) {
                    torchMutex.withLock {
                        setTorchOff(cameraId)
                    }
                    onStatusChanged(FlashlightStatus.Off)
                }
            }
        }
    }

    fun stop() {
        val jobToStop = torchJob
        torchJob = null
        val cachedId = activeCameraId ?: inspectCapabilities().cameraId
        controllerScope.launch {
            jobToStop?.cancelAndJoin()
            torchMutex.withLock {
                cachedId?.let { setTorchOff(it) }
            }
        }
    }

    private fun setTorchOn(
        cameraId: String,
        strengthLevel: Int,
        supportsBrightnessControl: Boolean,
        onStatusChanged: (FlashlightStatus) -> Unit
    ): Boolean {
        val manager = cameraManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && supportsBrightnessControl) {
                manager.turnOnTorchWithStrengthLevel(cameraId, strengthLevel.coerceAtLeast(1))
            } else {
                manager.setTorchMode(cameraId, true)
            }
            true
        } catch (e: CameraAccessException) {
            val message = when (e.reason) {
                CameraAccessException.CAMERA_IN_USE,
                CameraAccessException.MAX_CAMERAS_IN_USE ->
                    "Камера занята другим приложением — фонарик недоступен"
                CameraAccessException.CAMERA_DISABLED ->
                    "Фонарик заблокирован политикой системы или в фоне"
                else ->
                    "Android ограничил доступ к фонарику в текущем режиме"
            }
            onStatusChanged(FlashlightStatus.Unavailable(message))
            false
        } catch (_: SecurityException) {
            onStatusChanged(
                FlashlightStatus.Unavailable("Система ограничила доступ к фонарику при заблокированном экране")
            )
            false
        } catch (_: Exception) {
            onStatusChanged(FlashlightStatus.Unavailable("Не удалось включить фонарик на этом устройстве"))
            false
        }
    }

    private fun setTorchOff(cameraId: String) {
        try {
            cameraManager?.setTorchMode(cameraId, false)
        } catch (_: Exception) {
            // Safe cleanup if camera/torch was already released or unavailable
        }
    }
}
