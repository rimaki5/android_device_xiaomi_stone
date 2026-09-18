/*
 * Copyright (C) 2025 KamiKaonashi
 *               2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */

package org.lineageos.settings.kernelmanager

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.BatteryManager
import android.os.Bundle
import org.lineageos.settings.ui.BaseHyperActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import org.lineageos.settings.R
import org.lineageos.settings.charging.SmartChargingSettingsActivity
import org.lineageos.settings.ui.HyperArrowPreference
import org.lineageos.settings.ui.HyperBottomDialog
import org.lineageos.settings.ui.HyperButton
import org.lineageos.settings.ui.HyperCard
import org.lineageos.settings.ui.HyperDivider
import org.lineageos.settings.ui.HyperMiuixTheme
import org.lineageos.settings.ui.HyperScaffold
import org.lineageos.settings.ui.HyperSmallTitle
import org.lineageos.settings.ui.HyperTheme
import java.util.Locale

class KernelManagerActivity : BaseHyperActivity() {

    private lateinit var monitorViewModel: SystemMonitorViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        monitorViewModel = ViewModelProvider(
            this,
            SystemMonitorViewModel.Factory(this),
        )[SystemMonitorViewModel::class.java]

        setContent {
            HyperMiuixTheme {
                KernelManagerScreen(
                    viewModel = monitorViewModel,
                    onBack = { finish() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        monitorViewModel.refreshNow()
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return "${hours}h ${minutes}m ${seconds}s"
}

@Composable
private fun KernelManagerScreen(
    viewModel: SystemMonitorViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = context as? LifecycleOwner
    val monitorState by viewModel.state.collectAsState()
    val na = stringResource(R.string.sysmon_na)
    var showBatteryOptionsDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, viewModel) {
        val owner = lifecycleOwner
        if (owner == null) {
            viewModel.startPolling()
            onDispose { viewModel.stopPolling() }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> viewModel.startPolling()
                    Lifecycle.Event.ON_STOP -> viewModel.stopPolling()
                    else -> Unit
                }
            }
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                viewModel.startPolling()
            }
            owner.lifecycle.addObserver(observer)
            onDispose {
                owner.lifecycle.removeObserver(observer)
                viewModel.stopPolling()
            }
        }
    }

    HyperScaffold(
        title = stringResource(R.string.kernel_manager_title),
        onBack = onBack,
    ) {
        item(key = "section_cpu") {
            HyperSmallTitle(stringResource(R.string.sysmon_section_cpu))
            HyperCard {
                CpuCoreGrid(cores = monitorState.cpu.cores)
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_cpu_load),
                    value = monitorState.cpu.systemLoadPercent?.let { "$it%" } ?: na,
                    highlight = true,
                )
                monitorState.cpu.clusterMaxFreqs.forEach { cluster ->
                    HyperDivider()
                    MonitorMetricRow(
                        label = stringResource(R.string.sysmon_cpu_cluster_max, cluster.label),
                        value = "${cluster.maxFreqMhz} MHz",
                    )
                }
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_cpu_governor),
                    value = monitorState.cpu.governor ?: na,
                )
                HyperDivider()
                MonitorSubMenuButton(
                    text = stringResource(R.string.sysmon_section_cpu_settings),
                    onClick = {
                        context.startActivity(Intent(context, CpuSettingsActivity::class.java))
                    },
                )
            }
        }

        item(key = "section_gpu") {
            val gpu = monitorState.gpu
            HyperSmallTitle(stringResource(R.string.sysmon_section_gpu))
            HyperCard {
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_gpu_usage),
                    value = gpu.usagePercent?.let { "$it%" } ?: na,
                    highlight = true,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_gpu_cur_freq),
                    value = gpu.curFreqMhz?.let { "$it MHz" } ?: na,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_gpu_max_freq),
                    value = gpu.maxFreqMhz?.let { "$it MHz" } ?: na,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_gpu_vendor),
                    value = gpu.staticInfo.vendor ?: na,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_gpu_renderer),
                    value = gpu.staticInfo.renderer ?: na,
                )
                HyperDivider()
                MonitorStackedInfoRow(
                    label = stringResource(R.string.sysmon_gpu_version),
                    value = gpu.staticInfo.version ?: na,
                )
                HyperDivider()
                MonitorSubMenuButton(
                    text = stringResource(R.string.sysmon_section_gpu_settings),
                    onClick = {
                        context.startActivity(Intent(context, GpuSettingsActivity::class.java))
                    },
                )
            }
        }

        item(key = "section_memory") {
            val mem = monitorState.memory
            HyperSmallTitle(stringResource(R.string.sysmon_section_memory))
            HyperCard {
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_ram_total),
                    value = mem.ramTotalMiB?.let { "$it MiB" } ?: na,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_ram_free),
                    value = if (mem.ramFreeMiB != null && mem.ramFreePercent != null) {
                        "${mem.ramFreeMiB} MiB (${mem.ramFreePercent}%)"
                    } else {
                        na
                    },
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_ram_used),
                    value = if (mem.ramUsedMiB != null && mem.ramUsedPercent != null) {
                        "${mem.ramUsedMiB} MiB (${mem.ramUsedPercent}%)"
                    } else {
                        na
                    },
                    highlight = true,
                )
                if (mem.ramUsedPercent != null) {
                    MonitorProgressBar(fraction = mem.ramUsedPercent / 100f)
                }
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_zram_total),
                    value = mem.zramTotalMiB?.let { "$it MiB" } ?: na,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_zram_used),
                    value = if (mem.zramUsedMiB != null && mem.zramUsedPercent != null) {
                        "${mem.zramUsedMiB} MiB (${mem.zramUsedPercent}%)"
                    } else {
                        na
                    },
                )
                if (mem.zramUsedPercent != null) {
                    MonitorProgressBar(fraction = mem.zramUsedPercent / 100f)
                }
                HyperDivider()
                MonitorSubMenuButton(
                    text = stringResource(R.string.sysmon_section_memory_settings),
                    onClick = {
                        context.startActivity(Intent(context, MemorySettingsActivity::class.java))
                    },
                )
            }
        }

        item(key = "section_battery") {
            val bat = monitorState.battery
            val statusLabel = when (bat.statusCode) {
                BatteryManager.BATTERY_STATUS_CHARGING ->
                    stringResource(R.string.sysmon_battery_charging_charging)
                BatteryManager.BATTERY_STATUS_DISCHARGING ->
                    stringResource(R.string.sysmon_battery_charging_discharging)
                BatteryManager.BATTERY_STATUS_FULL ->
                    stringResource(R.string.sysmon_battery_charging_full)
                BatteryManager.BATTERY_STATUS_NOT_CHARGING ->
                    stringResource(R.string.sysmon_battery_charging_not_charging)
                else -> na
            }
            val statusWithCurrent = if (bat.currentMa != null) {
                val sign = if (bat.currentMa > 0) "+" else ""
                "$statusLabel ($sign${bat.currentMa} mA)"
            } else {
                statusLabel
            }
            val healthLabel = when (bat.healthCode) {
                BatteryManager.BATTERY_HEALTH_GOOD ->
                    stringResource(R.string.sysmon_battery_health_good)
                BatteryManager.BATTERY_HEALTH_OVERHEAT ->
                    stringResource(R.string.sysmon_battery_health_overheat)
                BatteryManager.BATTERY_HEALTH_DEAD ->
                    stringResource(R.string.sysmon_battery_health_dead)
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE ->
                    stringResource(R.string.sysmon_battery_health_over_voltage)
                BatteryManager.BATTERY_HEALTH_COLD ->
                    stringResource(R.string.sysmon_battery_health_cold)
                else -> stringResource(R.string.sysmon_battery_health_unknown)
            }
            val healthValue = if (bat.healthPercent != null) {
                "${bat.healthPercent}% ($healthLabel)"
            } else {
                healthLabel
            }
            val levelValue = when {
                bat.levelPercent != null && bat.remainingMah != null ->
                    "${bat.levelPercent}% (${bat.remainingMah} mAh)"
                bat.levelPercent != null -> "${bat.levelPercent}%"
                else -> na
            }

            HyperSmallTitle(stringResource(R.string.sysmon_section_battery))
            HyperCard {
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_battery_capacity),
                    value = bat.capacityMah?.let { "$it mAh" } ?: na,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_battery_level),
                    value = levelValue,
                    highlight = true,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_battery_status),
                    value = statusWithCurrent,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_battery_health),
                    value = healthValue,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_battery_temp),
                    value = bat.temperatureC?.let {
                        String.format(Locale.US, "%.1f °C", it)
                    } ?: na,
                )
                HyperDivider()
                MonitorSubMenuButton(
                    text = stringResource(R.string.sysmon_battery_stats_options),
                    onClick = { showBatteryOptionsDialog = true },
                )
            }
        }

        item(key = "section_system") {
            val sys = monitorState.system
            HyperSmallTitle(stringResource(R.string.sysmon_section_system))
            HyperCard {
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_sys_loadavg),
                    value = sys.loadAvg ?: na,
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_sys_entropy),
                    value = if (sys.entropyAvail != null && sys.entropyPoolSize != null && sys.entropyPercent != null) {
                        "${sys.entropyAvail}/${sys.entropyPoolSize} (${sys.entropyPercent}%)"
                    } else {
                        na
                    },
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_sys_uptime),
                    value = formatDuration(sys.uptimeMs),
                )
                HyperDivider()
                MonitorMetricRow(
                    label = stringResource(R.string.sysmon_sys_deep_sleep),
                    value = "${formatDuration(sys.deepSleepMs)} (${sys.deepSleepPercent}%)",
                )
                if (!sys.wireGuardVersion.isNullOrEmpty()) {
                    HyperDivider()
                    MonitorMetricRow(
                        label = stringResource(R.string.sysmon_sys_wireguard),
                        value = sys.wireGuardVersion,
                    )
                }
                HyperDivider()
                MonitorStackedInfoRow(
                    label = stringResource(R.string.sysmon_sys_kernel),
                    value = sys.kernelVersion.ifEmpty { na },
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showBatteryOptionsDialog) {
        HyperBottomDialog(
            title = stringResource(R.string.sysmon_battery_stats_options),
            onDismiss = { showBatteryOptionsDialog = false },
        ) {
            HyperArrowPreference(
                title = stringResource(R.string.sysmon_battery_usage_title),
                summary = stringResource(R.string.sysmon_battery_usage_summary),
                onClick = {
                    showBatteryOptionsDialog = false
                    try {
                        context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
                    } catch (_: ActivityNotFoundException) {
                    }
                },
            )
            HyperDivider()
            HyperArrowPreference(
                title = stringResource(R.string.charging_control_title),
                summary = stringResource(R.string.charging_control_summary),
                onClick = {
                    showBatteryOptionsDialog = false
                    context.startActivity(Intent(context, SmartChargingSettingsActivity::class.java))
                },
            )
        }
    }
}

@Composable
private fun MonitorSubMenuButton(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        HyperButton(
            text = text,
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CpuCoreGrid(cores: List<CpuCoreInfo>) {
    val colors = HyperTheme.colors
    val na = stringResource(R.string.sysmon_na)
    val offline = stringResource(R.string.sysmon_offline)

    if (cores.isEmpty()) {
        MonitorMetricRow(
            label = stringResource(R.string.sysmon_section_cpu),
            value = na,
        )
        return
    }

    val columns = when {
        cores.size >= 4 -> 4
        else -> cores.size.coerceAtLeast(1)
    }
    val rows = cores.chunked(columns)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { rowCores ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowCores.forEach { core ->
                    val freqText = when {
                        !core.online -> offline
                        core.curFreqMhz != null -> "${core.curFreqMhz} MHz"
                        else -> na
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.secondaryVariant.copy(alpha = 0.72f))
                            .padding(horizontal = 6.dp, vertical = 9.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.sysmon_cpu_core_label, core.coreIndex),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurfaceSummary,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = freqText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (core.online) colors.onSurface else colors.disabledOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                repeat(columns - rowCores.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MonitorMetricRow(
    label: String,
    value: String,
    highlight: Boolean = false,
) {
    val colors = HyperTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = HyperTheme.typography.itemTitle,
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.padding(horizontal = 6.dp))
        Text(
            text = value,
            style = HyperTheme.typography.itemSummary,
            fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
            color = if (highlight) colors.primary else colors.onSurfaceSummary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun MonitorStackedInfoRow(
    label: String,
    value: String,
) {
    val colors = HyperTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Text(
            text = label,
            style = HyperTheme.typography.itemTitle,
            color = colors.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = HyperTheme.typography.itemSummary,
            color = colors.onSurfaceSummary,
        )
    }
}

@Composable
private fun MonitorProgressBar(fraction: Float) {
    val colors = HyperTheme.colors
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 13.dp)
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(colors.sliderBackground),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped.coerceAtLeast(0.02f))
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(colors.primary),
        )
    }
}
