package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.alarm.FlashlightCapabilities
import com.example.data.local.AlarmEntity
import com.example.data.local.LightMode
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningContainer
import kotlin.math.roundToInt

@Composable
fun SystemReadinessSection(
    readiness: SystemReadiness,
    onRequestNotifications: () -> Unit,
    onRequestExactAlarm: () -> Unit,
    onRequestFullScreenIntent: () -> Unit,
    onOpenSoundSettings: () -> Unit
) {
    val hasIssues = !readiness.hasNotificationPermission ||
        !readiness.canScheduleExactAlarms ||
        !readiness.canUseFullScreenIntent ||
        readiness.isAlarmStreamMuted

    if (!hasIssues) return

    Card(
        colors = CardDefaults.cardColors(containerColor = WarningContainer),
        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f)),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = WarningAmber
                )
                Text(
                    text = "Требуются системные разрешения",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (!readiness.hasNotificationPermission) {
                PermissionActionRow(
                    icon = Icons.Rounded.NotificationsActive,
                    text = "Разрешите уведомления, чтобы будильник мог отображать сигнал и кнопки управления на экране блокировки.",
                    actionLabel = "Разрешить",
                    testTag = "grant_notifications_button",
                    onClick = onRequestNotifications
                )
            }

            if (!readiness.canScheduleExactAlarms) {
                PermissionActionRow(
                    icon = Icons.Rounded.Schedule,
                    text = "Разрешите точные будильники, чтобы сигнал срабатывал вовремя даже в режиме сна.",
                    actionLabel = "Настроить",
                    testTag = "grant_exact_alarm_button",
                    onClick = onRequestExactAlarm
                )
            }

            if (!readiness.canUseFullScreenIntent) {
                PermissionActionRow(
                    icon = Icons.Rounded.ScreenLockPortrait,
                    text = "Разрешите полноэкранные уведомления, чтобы экран остановки открывался поверх блокировки.",
                    actionLabel = "Открыть",
                    testTag = "grant_fullscreen_button",
                    onClick = onRequestFullScreenIntent
                )
            }

            if (readiness.isAlarmStreamMuted) {
                PermissionActionRow(
                    icon = Icons.Rounded.VolumeOff,
                    text = "Системная громкость будильников равна нулю — звук может быть не слышен.",
                    actionLabel = "Звук",
                    testTag = "open_sound_settings_button",
                    onClick = onOpenSoundSettings
                )
            }
        }
    }
}

@Composable
private fun PermissionActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = WarningAmber,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.9f),
            modifier = Modifier.weight(1f)
        )
        TextButton(
            onClick = onClick,
            modifier = Modifier.testTag(testTag)
        ) {
            Text(actionLabel, color = WarningAmber)
        }
    }
}

@Composable
fun SoundSettingsCard(
    alarm: AlarmEntity,
    onPickAudio: () -> Unit,
    onResetAudio: () -> Unit,
    onUpdateSound: (gradual: Boolean, minVol: Int, maxVol: Int, rampSec: Int) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.section_sound_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }

            Surface(
                color = ObsidianSurfaceElevated,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (alarm.audioUri != null) Icons.Rounded.Audiotrack else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Мелодия сигнала",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = alarm.audioTitle ?: stringResource(R.string.alarm_default_sound),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (alarm.audioUri != null) {
                        IconButton(
                            onClick = onResetAudio,
                            modifier = Modifier.testTag("reset_audio_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.reset_audio_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onPickAudio,
                        modifier = Modifier.testTag("pick_audio_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(stringResource(R.string.pick_audio_button))
                    }
                }
            }

            HorizontalDivider(color = ObsidianOutline.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.gradual_volume_label),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Плавный рост от минимальной до целевой громкости",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = alarm.gradualVolumeEnabled,
                    onCheckedChange = { checked ->
                        onUpdateSound(
                            checked,
                            alarm.minVolumePercent,
                            alarm.maxVolumePercent,
                            alarm.soundRampDurationSec
                        )
                    },
                    modifier = Modifier.testTag("gradual_volume_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }

            var minVolDraft by remember(alarm.id, alarm.minVolumePercent) {
                mutableFloatStateOf(alarm.minVolumePercent.toFloat())
            }
            var maxVolDraft by remember(alarm.id, alarm.maxVolumePercent) {
                mutableFloatStateOf(alarm.maxVolumePercent.toFloat())
            }
            var soundRampDraft by remember(alarm.id, alarm.soundRampDurationSec) {
                mutableFloatStateOf(alarm.soundRampDurationSec.toFloat())
            }

            AnimatedVisibility(visible = alarm.gradualVolumeEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SliderRow(
                        label = "Минимальная громкость",
                        valueLabel = "${minVolDraft.roundToInt()}%",
                        value = minVolDraft,
                        valueRange = 1f..60f,
                        onValueChange = { raw ->
                            minVolDraft = raw.roundToInt().coerceIn(1, 60).toFloat()
                            if (maxVolDraft < minVolDraft + 5f) {
                                maxVolDraft = (minVolDraft + 5f).coerceAtMost(100f)
                            }
                        },
                        onValueChangeFinished = {
                            val nextMin = minVolDraft.roundToInt().coerceIn(1, 60)
                            val nextMax = maxVolDraft.roundToInt().coerceAtLeast(nextMin + 5).coerceAtMost(100)
                            onUpdateSound(true, nextMin, nextMax, soundRampDraft.roundToInt())
                        }
                    )

                    val displayedSoundSec = ((soundRampDraft / 5f).roundToInt() * 5).coerceIn(5, 300)
                    SliderRow(
                        label = "Длительность нарастания звука",
                        valueLabel = formatSecondsLabel(displayedSoundSec),
                        value = soundRampDraft,
                        valueRange = 5f..300f,
                        steps = 58,
                        onValueChange = { raw ->
                            soundRampDraft = (((raw / 5f).roundToInt() * 5).coerceIn(5, 300)).toFloat()
                        },
                        onValueChangeFinished = {
                            val sec = ((soundRampDraft / 5f).roundToInt() * 5).coerceIn(5, 300)
                            onUpdateSound(
                                true,
                                minVolDraft.roundToInt(),
                                maxVolDraft.roundToInt(),
                                sec
                            )
                        }
                    )
                }
            }

            SliderRow(
                label = "Целевая громкость",
                valueLabel = "${maxVolDraft.roundToInt()}%",
                value = maxVolDraft,
                valueRange = (minVolDraft.roundToInt() + 5).coerceAtMost(95).toFloat()..100f,
                onValueChange = { raw ->
                    maxVolDraft = raw.roundToInt().coerceIn(minVolDraft.roundToInt(), 100).toFloat()
                },
                onValueChangeFinished = {
                    val nextMax = maxVolDraft.roundToInt().coerceIn(minVolDraft.roundToInt(), 100)
                    onUpdateSound(
                        alarm.gradualVolumeEnabled,
                        minVolDraft.roundToInt(),
                        nextMax,
                        soundRampDraft.roundToInt()
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashlightSettingsCard(
    alarm: AlarmEntity,
    capabilities: FlashlightCapabilities,
    onUpdateLight: (enabled: Boolean, mode: LightMode, gradualBrightness: Boolean, rampSec: Int) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FlashlightOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.section_light_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }

            if (!capabilities.hasFlash) {
                Surface(
                    color = ObsidianSurfaceElevated,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "На этом устройстве не обнаружена аппаратная вспышка.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.flashlight_enable_label),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Световой сигнал при срабатывании",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = alarm.flashlightEnabled,
                        onCheckedChange = { checked ->
                            onUpdateLight(
                                checked,
                                alarm.lightMode,
                                alarm.gradualBrightnessEnabled,
                                alarm.lightRampDurationSec
                            )
                        },
                        modifier = Modifier.testTag("flashlight_enable_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }

                AnimatedVisibility(visible = alarm.flashlightEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        HorizontalDivider(color = ObsidianOutline.copy(alpha = 0.6f))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Режим света",
                                style = MaterialTheme.typography.titleMedium
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = alarm.lightMode == LightMode.STEADY,
                                    onClick = {
                                        onUpdateLight(
                                            true,
                                            LightMode.STEADY,
                                            alarm.gradualBrightnessEnabled,
                                            alarm.lightRampDurationSec
                                        )
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                    colors = SegmentedButtonDefaults.colors(
                                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        activeContentColor = MaterialTheme.colorScheme.primary,
                                        inactiveContainerColor = ObsidianSurfaceElevated
                                    ),
                                    modifier = Modifier.testTag("light_mode_steady_button")
                                ) {
                                    Text(stringResource(R.string.flashlight_mode_steady))
                                }

                                SegmentedButton(
                                    selected = alarm.lightMode == LightMode.BLINKING,
                                    onClick = {
                                        onUpdateLight(
                                            true,
                                            LightMode.BLINKING,
                                            alarm.gradualBrightnessEnabled,
                                            alarm.lightRampDurationSec
                                        )
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                    colors = SegmentedButtonDefaults.colors(
                                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        activeContentColor = MaterialTheme.colorScheme.primary,
                                        inactiveContainerColor = ObsidianSurfaceElevated
                                    ),
                                    modifier = Modifier.testTag("light_mode_blinking_button")
                                ) {
                                    Text(stringResource(R.string.flashlight_mode_blinking))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = stringResource(R.string.flashlight_gradual_label),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (capabilities.supportsBrightnessControl) {
                                        "Уровней яркости устройства: ${capabilities.maxStrengthLevel}"
                                    } else {
                                        "Не поддерживается устройством (только вкл/выкл)"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = capabilities.supportsBrightnessControl && alarm.gradualBrightnessEnabled,
                                enabled = capabilities.supportsBrightnessControl,
                                onCheckedChange = { checked ->
                                    onUpdateLight(
                                        true,
                                        alarm.lightMode,
                                        checked,
                                        alarm.lightRampDurationSec
                                    )
                                },
                                modifier = Modifier.testTag("gradual_brightness_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }

                        var lightRampDraft by remember(alarm.id, alarm.lightRampDurationSec) {
                            mutableFloatStateOf(alarm.lightRampDurationSec.toFloat())
                        }
                        AnimatedVisibility(visible = capabilities.supportsBrightnessControl && alarm.gradualBrightnessEnabled) {
                            val displayedLightSec = ((lightRampDraft / 5f).roundToInt() * 5).coerceIn(5, 300)
                            SliderRow(
                                label = "Длительность нарастания света",
                                valueLabel = formatSecondsLabel(displayedLightSec),
                                value = lightRampDraft,
                                valueRange = 5f..300f,
                                steps = 58,
                                onValueChange = { raw ->
                                    lightRampDraft = (((raw / 5f).roundToInt() * 5).coerceIn(5, 300)).toFloat()
                                },
                                onValueChangeFinished = {
                                    val sec = ((lightRampDraft / 5f).roundToInt() * 5).coerceIn(5, 300)
                                    onUpdateLight(
                                        true,
                                        alarm.lightMode,
                                        true,
                                        sec
                                    )
                                }
                            )
                        }

                        Surface(
                            color = ObsidianSurfaceElevated,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "На некоторых устройствах Android ограничивает включение фонарика в фоне при заблокированном экране. Звук будильника сработает гарантированно, а фонарик включится при наличии аппаратного доступа или пробуждении экрана.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = ObsidianOutline
            )
        )
    }
}

private fun formatSecondsLabel(seconds: Int): String {
    return if (seconds < 60) {
        "$seconds сек"
    } else {
        val min = seconds / 60
        val rem = seconds % 60
        if (rem == 0) "$min мин" else "$min мин $rem сек"
    }
}
