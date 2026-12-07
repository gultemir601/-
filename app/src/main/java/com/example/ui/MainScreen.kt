package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.alarm.ActiveAlarmUiState
import com.example.alarm.AlarmTimeCalculator
import com.example.data.local.AlarmEntity
import com.example.data.local.LightMode
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.AmberPrimaryContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessGreen
import java.util.Calendar

private sealed interface TimePickerTarget {
    data object CreateNew : TimePickerTarget
    data class EditExisting(val alarm: AlarmEntity) : TimePickerTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: SmartAlarmUiState,
    onCreateAlarm: (Int, Int) -> Unit,
    onUpdateAlarmTime: (AlarmEntity, Int, Int) -> Unit,
    onSelectAlarm: (Long) -> Unit,
    onToggleAlarm: (AlarmEntity, Boolean) -> Unit,
    onDeleteAlarm: (AlarmEntity) -> Unit,
    onPickAudio: (AlarmEntity) -> Unit,
    onResetAudio: (AlarmEntity) -> Unit,
    onUpdateSound: (AlarmEntity, Boolean, Int, Int, Int) -> Unit,
    onUpdateLight: (AlarmEntity, Boolean, LightMode, Boolean, Int) -> Unit,
    onTestAlarm: (AlarmEntity) -> Unit,
    onStopActiveAlarm: () -> Unit,
    onSnoozeActiveAlarm: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestExactAlarm: () -> Unit,
    onRequestFullScreenIntent: () -> Unit,
    onOpenSoundSettings: () -> Unit,
    onDismissBanner: () -> Unit
) {
    var timePickerTarget by remember { mutableStateOf<TimePickerTarget?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.bannerMessage) {
        val message = uiState.bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onDismissBanner()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(AmberPrimaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Alarm,
                                contentDescription = null,
                                tint = AmberPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = { timePickerTarget = TimePickerTarget.CreateNew },
                        modifier = Modifier.testTag("add_alarm_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.alarm_add_button))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianBg,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                uiState.activeRingingState?.let { ringing ->
                    item(key = "active_ringing_banner") {
                        ActiveRingingBanner(
                            state = ringing,
                            onStop = onStopActiveAlarm,
                            onSnooze = onSnoozeActiveAlarm
                        )
                    }
                }

                item(key = "system_readiness") {
                    SystemReadinessSection(
                        readiness = uiState.systemReadiness,
                        onRequestNotifications = onRequestNotifications,
                        onRequestExactAlarm = onRequestExactAlarm,
                        onRequestFullScreenIntent = onRequestFullScreenIntent,
                        onOpenSoundSettings = onOpenSoundSettings
                    )
                }

                val selectedAlarm = uiState.selectedAlarm
                if (selectedAlarm == null) {
                    item(key = "empty_state") {
                        EmptyAlarmCard(
                            onCreateClick = { timePickerTarget = TimePickerTarget.CreateNew }
                        )
                    }
                } else {
                    if (uiState.alarms.size > 1) {
                        item(key = "alarm_selector_strip") {
                            AlarmSelectorStrip(
                                alarms = uiState.alarms,
                                selectedId = selectedAlarm.id,
                                onSelect = onSelectAlarm
                            )
                        }
                    }

                    item(key = "hero_alarm_${selectedAlarm.id}") {
                        HeroAlarmCard(
                            alarm = selectedAlarm,
                            nowMillis = uiState.nowMillis,
                            onEditTime = { timePickerTarget = TimePickerTarget.EditExisting(selectedAlarm) },
                            onToggle = { enabled -> onToggleAlarm(selectedAlarm, enabled) },
                            onDelete = { onDeleteAlarm(selectedAlarm) },
                            onTest = { onTestAlarm(selectedAlarm) }
                        )
                    }

                    item(key = "sound_settings_${selectedAlarm.id}") {
                        SoundSettingsCard(
                            alarm = selectedAlarm,
                            onPickAudio = { onPickAudio(selectedAlarm) },
                            onResetAudio = { onResetAudio(selectedAlarm) },
                            onUpdateSound = { gradual, minVol, maxVol, rampSec ->
                                onUpdateSound(selectedAlarm, gradual, minVol, maxVol, rampSec)
                            }
                        )
                    }

                    item(key = "light_settings_${selectedAlarm.id}") {
                        FlashlightSettingsCard(
                            alarm = selectedAlarm,
                            capabilities = uiState.flashlightCapabilities,
                            onUpdateLight = { enabled, mode, gradualBrightness, rampSec ->
                                onUpdateLight(selectedAlarm, enabled, mode, gradualBrightness, rampSec)
                            }
                        )
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    timePickerTarget?.let { target ->
        val defaultCal = Calendar.getInstance()
        val initialHour = when (target) {
            is TimePickerTarget.EditExisting -> target.alarm.hour
            TimePickerTarget.CreateNew -> defaultCal.get(Calendar.HOUR_OF_DAY)
        }
        val initialMinute = when (target) {
            is TimePickerTarget.EditExisting -> target.alarm.minute
            TimePickerTarget.CreateNew -> defaultCal.get(Calendar.MINUTE)
        }

        AlarmTimePickerDialog(
            initialHour = initialHour,
            initialMinute = initialMinute,
            title = if (target is TimePickerTarget.CreateNew) "Новый будильник" else "Изменить время",
            onDismiss = { timePickerTarget = null },
            onConfirm = { h, m ->
                when (target) {
                    TimePickerTarget.CreateNew -> onCreateAlarm(h, m)
                    is TimePickerTarget.EditExisting -> onUpdateAlarmTime(target.alarm, h, m)
                }
                timePickerTarget = null
            }
        )
    }
}

@Composable
private fun ActiveRingingBanner(
    state: ActiveAlarmUiState,
    onStop: () -> Unit,
    onSnooze: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = AmberPrimaryContainer),
        border = BorderStroke(1.dp, AmberPrimary),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Сейчас звучит будильник • ${state.formattedTime}",
                style = MaterialTheme.typography.titleMedium,
                color = AmberPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onSnooze,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("banner_snooze_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Snooze,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Отложить 5 мин", maxLines = 1)
                }
                Button(
                    onClick = onStop,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("banner_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AlarmOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Остановить", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun AlarmSelectorStrip(
    alarms: List<AlarmEntity>,
    selectedId: Long,
    onSelect: (Long) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items(alarms, key = { it.id }) { alarm ->
            val isSelected = alarm.id == selectedId
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(alarm.id) },
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (alarm.isEnabled) SuccessGreen else MaterialTheme.colorScheme.outline
                                )
                        )
                        Text(
                            text = AlarmTimeCalculator.formatTime(alarm.hour, alarm.minute),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = ObsidianSurface,
                    selectedContainerColor = AmberPrimaryContainer,
                    selectedLabelColor = AmberPrimary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = ObsidianOutline,
                    selectedBorderColor = AmberPrimary
                )
            )
        }
    }
}

@Composable
private fun HeroAlarmCard(
    alarm: AlarmEntity,
    nowMillis: Long,
    onEditTime: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onTest: () -> Unit
) {
    val snoozeUntil = alarm.snoozeUntilMillis
    val isSnoozed = alarm.isEnabled && snoozeUntil != null && snoozeUntil > nowMillis
    val nextTriggerMillis = when {
        isSnoozed -> snoozeUntil!!
        alarm.isEnabled -> AlarmTimeCalculator.computeNextTriggerMillis(alarm.hour, alarm.minute, nowMillis)
        else -> null
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(
            width = 1.dp,
            color = if (alarm.isEnabled) AmberPrimary.copy(alpha = 0.4f) else ObsidianOutline
        ),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    if (alarm.isEnabled) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    AmberPrimary.copy(alpha = 0.14f),
                                    Color.Transparent
                                ),
                                center = androidx.compose.ui.geometry.Offset(size.width * 0.35f, size.height * 0.35f),
                                radius = size.maxDimension * 0.65f
                            )
                        )
                    }
                }
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = when {
                        isSnoozed -> AmberPrimaryContainer
                        alarm.isEnabled -> SuccessContainer
                        else -> ObsidianSurfaceElevated
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    val statusText = when {
                        isSnoozed -> "Отложен до ${AlarmTimeCalculator.formatTimeFromMillis(snoozeUntil!!)}"
                        alarm.isEnabled && nextTriggerMillis != null ->
                            "${stringResource(R.string.alarm_status_enabled)} • ${AlarmTimeCalculator.formatRemainingTime(nextTriggerMillis, nowMillis)}"
                        else -> stringResource(R.string.alarm_status_disabled)
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = when {
                            isSnoozed -> AmberPrimary
                            alarm.isEnabled -> SuccessGreen
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Switch(
                    checked = alarm.isEnabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("alarm_enable_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClick = onEditTime)
                    .padding(vertical = 4.dp)
                    .testTag("edit_alarm_time_area"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = AlarmTimeCalculator.formatTime(alarm.hour, alarm.minute),
                    style = MaterialTheme.typography.displayLarge,
                    color = if (alarm.isEnabled) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Изменить время",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTest,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("test_alarm_button"),
                    border = BorderStroke(1.dp, ObsidianOutline)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = AmberPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.alarm_test_button))
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_alarm_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.alarm_delete_cd),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyAlarmCard(onCreateClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(AmberPrimaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Alarm,
                    contentDescription = null,
                    tint = AmberPrimary,
                    modifier = Modifier.size(36.dp)
                )
            }
            Text(
                text = stringResource(R.string.alarm_empty_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.alarm_empty_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onCreateClick,
                modifier = Modifier
                    .height(52.dp)
                    .testTag("create_first_alarm_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.alarm_create_button))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurfaceElevated,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(
                    state = timePickerState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = ObsidianSurface,
                        selectorColor = AmberPrimary,
                        clockDialSelectedContentColor = MaterialTheme.colorScheme.onPrimary,
                        clockDialUnselectedContentColor = MaterialTheme.colorScheme.onSurface,
                        timeSelectorSelectedContainerColor = AmberPrimaryContainer,
                        timeSelectorSelectedContentColor = AmberPrimary,
                        timeSelectorUnselectedContainerColor = ObsidianSurface,
                        timeSelectorUnselectedContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(timePickerState.hour, timePickerState.minute) },
                modifier = Modifier.testTag("confirm_time_picker_button")
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
