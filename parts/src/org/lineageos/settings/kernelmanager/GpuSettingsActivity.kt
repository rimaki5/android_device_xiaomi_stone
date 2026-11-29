/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.lineageos.settings.kernelmanager

import android.os.Bundle
import android.widget.Toast
import org.lineageos.settings.ui.BaseHyperActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lineageos.settings.R
import org.lineageos.settings.ui.HyperArrowPreference
import org.lineageos.settings.ui.HyperButton
import org.lineageos.settings.ui.HyperCard
import org.lineageos.settings.ui.HyperDivider
import org.lineageos.settings.ui.HyperHorizontalPadding
import org.lineageos.settings.ui.HyperMiuixTheme
import org.lineageos.settings.ui.HyperScaffold
import org.lineageos.settings.ui.HyperSingleChoiceDialog
import org.lineageos.settings.ui.HyperSwitchPreference

class GpuSettingsActivity : BaseHyperActivity() {

    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HyperMiuixTheme {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val na = stringResource(R.string.sysmon_na)

                var gpuGovernors by remember { mutableStateOf<List<String>>(emptyList()) }
                var gpuFreqs by remember { mutableStateOf<List<String>>(emptyList()) }
                var selectedGov by remember { mutableStateOf("") }
                var minFreq by remember { mutableStateOf("") }
                var maxFreq by remember { mutableStateOf("") }
                var applyOnBoot by remember { mutableStateOf(KernelTuningUtils.isGpuApplyOnBoot(context)) }
                var activeDialog by remember { mutableStateOf<String?>(null) }

                suspend fun reloadFromSysfs() {
                    withContext(Dispatchers.IO) {
                        val gov = KernelTuningUtils.getCurrentGpuGovernor()
                        val min = KernelTuningUtils.getCurrentGpuMinFreq()
                        val max = KernelTuningUtils.getCurrentGpuMaxFreq()
                        withContext(Dispatchers.Main) {
                            selectedGov = gov
                            minFreq = min
                            maxFreq = max
                            applyOnBoot = KernelTuningUtils.isGpuApplyOnBoot(context)
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    withContext(Dispatchers.IO) {
                        val govs = KernelTuningUtils.getAvailableGpuGovernors()
                        val freqs = KernelTuningUtils.getAvailableGpuFrequencies()
                        withContext(Dispatchers.Main) {
                            gpuGovernors = govs
                            gpuFreqs = freqs
                        }
                    }
                }

                LaunchedEffect(resumeTick) {
                    reloadFromSysfs()
                }

                HyperScaffold(
                    title = stringResource(R.string.sysmon_section_gpu_settings),
                    onBack = { finish() },
                ) {
                    item(key = "gpu_controls") {
                        HyperCard {
                            HyperArrowPreference(
                                title = stringResource(R.string.sysmon_gpu_governor),
                                endText = selectedGov.ifEmpty { na },
                                enabled = gpuGovernors.isNotEmpty(),
                                onClick = { activeDialog = "gpu_gov" },
                            )
                            HyperDivider()
                            HyperArrowPreference(
                                title = stringResource(R.string.sysmon_gpu_min_freq),
                                endText = KernelTuningUtils.formatGpuMhz(minFreq),
                                enabled = gpuFreqs.isNotEmpty(),
                                onClick = { activeDialog = "gpu_min" },
                            )
                            HyperDivider()
                            HyperArrowPreference(
                                title = stringResource(R.string.sysmon_gpu_max_freq_setting),
                                endText = KernelTuningUtils.formatGpuMhz(maxFreq),
                                enabled = gpuFreqs.isNotEmpty(),
                                onClick = { activeDialog = "gpu_max" },
                            )
                        }
                    }

                    item(key = "gpu_boot") {
                        Spacer(modifier = Modifier.height(12.dp))
                        HyperCard {
                            HyperSwitchPreference(
                                title = stringResource(R.string.sysmon_apply_on_boot),
                                summary = stringResource(R.string.sysmon_gpu_apply_on_boot_summary),
                                checked = applyOnBoot,
                                onCheckedChange = { enabled ->
                                    applyOnBoot = enabled
                                    KernelTuningUtils.setGpuApplyOnBoot(context, enabled)
                                },
                            )
                        }
                    }

                    item(key = "gpu_actions") {
                        Spacer(modifier = Modifier.height(16.dp))
                        HyperButton(
                            text = stringResource(R.string.action_reset),
                            enabled = gpuGovernors.isNotEmpty() || gpuFreqs.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        KernelTuningUtils.resetGpuToDefaults()
                                        KernelTuningUtils.clearGpuSettings(context)
                                    }
                                    reloadFromSysfs()
                                    Toast.makeText(context, R.string.settings_reset, Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = HyperHorizontalPadding),
                        )
                    }
                }

                fun applyGpuChange(
                    newGov: String = selectedGov,
                    newMin: String = minFreq,
                    newMax: String = maxFreq,
                ) {
                    var minToApply = newMin
                    var maxToApply = newMax
                    if (gpuFreqs.isNotEmpty() &&
                        (minToApply.toLongOrNull() ?: 0L) > (maxToApply.toLongOrNull() ?: 0L)
                    ) {
                        val tmp = minToApply; minToApply = maxToApply; maxToApply = tmp
                    }
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            if (newGov.isNotEmpty()) {
                                KernelTuningUtils.setGpuGovernor(newGov)
                            }
                            if (gpuFreqs.isNotEmpty()) {
                                KernelTuningUtils.setGpuFrequencyRange(minToApply, maxToApply)
                            }
                            KernelTuningUtils.saveGpuSettings(context, newGov, minToApply, maxToApply)
                        }
                        reloadFromSysfs()
                    }
                }

                when (activeDialog) {
                    "gpu_gov" -> HyperSingleChoiceDialog(
                        title = stringResource(R.string.sysmon_gpu_governor),
                        options = gpuGovernors,
                        selectedIndex = gpuGovernors.indexOf(selectedGov).coerceAtLeast(0),
                        onSelect = { applyGpuChange(newGov = gpuGovernors[it]) },
                        onDismiss = { activeDialog = null },
                    )

                    "gpu_min" -> HyperSingleChoiceDialog(
                        title = stringResource(R.string.sysmon_gpu_min_freq),
                        options = gpuFreqs.map { KernelTuningUtils.formatGpuMhz(it) },
                        selectedIndex = gpuFreqs.indexOf(minFreq).coerceAtLeast(0),
                        onSelect = { applyGpuChange(newMin = gpuFreqs[it]) },
                        onDismiss = { activeDialog = null },
                    )

                    "gpu_max" -> HyperSingleChoiceDialog(
                        title = stringResource(R.string.sysmon_gpu_max_freq_setting),
                        options = gpuFreqs.map { KernelTuningUtils.formatGpuMhz(it) },
                        selectedIndex = gpuFreqs.indexOf(maxFreq).coerceAtLeast(0),
                        onSelect = { applyGpuChange(newMax = gpuFreqs[it]) },
                        onDismiss = { activeDialog = null },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}
