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
import org.lineageos.settings.ui.HyperSmallTitle
import org.lineageos.settings.ui.HyperSwitchPreference

class CpuSettingsActivity : BaseHyperActivity() {

    private var resumeTick by mutableIntStateOf(0)

    private fun formatMhz(khz: String?): String {
        val value = khz?.trim()?.toIntOrNull() ?: 0
        return "${value / 1000} MHz"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HyperMiuixTheme {
                val context = LocalContext.current
                val utils = remember { KernelManagerUtils() }
                val scope = rememberCoroutineScope()
                val na = stringResource(R.string.sysmon_na)

                var effGovernors by remember { mutableStateOf<List<String>>(emptyList()) }
                var perfGovernors by remember { mutableStateOf<List<String>>(emptyList()) }
                var effFreqs by remember { mutableStateOf<List<String>>(emptyList()) }
                var perfFreqs by remember { mutableStateOf<List<String>>(emptyList()) }

                var effGov by remember { mutableStateOf("") }
                var perfGov by remember { mutableStateOf("") }
                var effMin by remember { mutableStateOf("") }
                var effMax by remember { mutableStateOf("") }
                var perfMin by remember { mutableStateOf("") }
                var perfMax by remember { mutableStateOf("") }
                var applyOnBoot by remember { mutableStateOf(KernelTuningUtils.isCpuApplyOnBoot(context)) }

                var activeDialog by remember { mutableStateOf<String?>(null) }

                suspend fun reloadFromSysfs() {
                    val snapshot = withContext(Dispatchers.IO) {
                        listOf(
                            utils.getCurrentGovernor(KernelManagerUtils.EFFICIENCY_CLUSTER),
                            utils.getCurrentGovernor(KernelManagerUtils.PERFORMANCE_CLUSTER),
                            utils.getCurrentMinFrequency(KernelManagerUtils.EFFICIENCY_CLUSTER),
                            utils.getCurrentMaxFrequency(KernelManagerUtils.EFFICIENCY_CLUSTER),
                            utils.getCurrentMinFrequency(KernelManagerUtils.PERFORMANCE_CLUSTER),
                            utils.getCurrentMaxFrequency(KernelManagerUtils.PERFORMANCE_CLUSTER),
                        )
                    }
                    effGov = snapshot[0]
                    perfGov = snapshot[1]
                    effMin = snapshot[2]
                    effMax = snapshot[3]
                    perfMin = snapshot[4]
                    perfMax = snapshot[5]
                    applyOnBoot = KernelTuningUtils.isCpuApplyOnBoot(context)
                }

                LaunchedEffect(Unit) {
                    withContext(Dispatchers.IO) {
                        val eGovs = utils.getAvailableGovernors(KernelManagerUtils.EFFICIENCY_CLUSTER)?.toList() ?: emptyList()
                        val pGovs = utils.getAvailableGovernors(KernelManagerUtils.PERFORMANCE_CLUSTER)?.toList() ?: emptyList()
                        val eFreqs = utils.getAvailableFrequencies(KernelManagerUtils.EFFICIENCY_CLUSTER)?.toList() ?: emptyList()
                        val pFreqs = utils.getAvailableFrequencies(KernelManagerUtils.PERFORMANCE_CLUSTER)?.toList() ?: emptyList()
                        withContext(Dispatchers.Main) {
                            effGovernors = eGovs
                            perfGovernors = pGovs
                            effFreqs = eFreqs
                            perfFreqs = pFreqs
                        }
                    }
                }

                LaunchedEffect(resumeTick) {
                    reloadFromSysfs()
                }

                HyperScaffold(
                    title = stringResource(R.string.sysmon_section_cpu_settings),
                    onBack = { finish() },
                ) {
                    item(key = "cpu_eff") {
                        HyperSmallTitle(stringResource(R.string.efficiency_cluster_title))
                        HyperCard {
                            HyperArrowPreference(
                                title = stringResource(R.string.cpu_governor_title),
                                endText = effGov.ifEmpty { na },
                                enabled = effGovernors.isNotEmpty(),
                                onClick = { activeDialog = "eff_gov" },
                            )
                            HyperDivider()
                            HyperArrowPreference(
                                title = stringResource(R.string.cpu_min_freq_title),
                                endText = formatMhz(effMin),
                                enabled = effFreqs.isNotEmpty(),
                                onClick = { activeDialog = "eff_min" },
                            )
                            HyperDivider()
                            HyperArrowPreference(
                                title = stringResource(R.string.cpu_max_freq_title),
                                endText = formatMhz(effMax),
                                enabled = effFreqs.isNotEmpty(),
                                onClick = { activeDialog = "eff_max" },
                            )
                        }
                    }

                    item(key = "cpu_perf") {
                        HyperSmallTitle(stringResource(R.string.performance_cluster_title))
                        HyperCard {
                            HyperArrowPreference(
                                title = stringResource(R.string.cpu_governor_title),
                                endText = perfGov.ifEmpty { na },
                                enabled = perfGovernors.isNotEmpty(),
                                onClick = { activeDialog = "perf_gov" },
                            )
                            HyperDivider()
                            HyperArrowPreference(
                                title = stringResource(R.string.cpu_min_freq_title),
                                endText = formatMhz(perfMin),
                                enabled = perfFreqs.isNotEmpty(),
                                onClick = { activeDialog = "perf_min" },
                            )
                            HyperDivider()
                            HyperArrowPreference(
                                title = stringResource(R.string.cpu_max_freq_title),
                                endText = formatMhz(perfMax),
                                enabled = perfFreqs.isNotEmpty(),
                                onClick = { activeDialog = "perf_max" },
                            )
                        }
                    }

                    item(key = "cpu_boot") {
                        Spacer(modifier = Modifier.height(12.dp))
                        HyperCard {
                            HyperSwitchPreference(
                                title = stringResource(R.string.sysmon_apply_on_boot),
                                summary = stringResource(R.string.sysmon_cpu_apply_on_boot_summary),
                                checked = applyOnBoot,
                                onCheckedChange = { enabled ->
                                    applyOnBoot = enabled
                                    KernelTuningUtils.setCpuApplyOnBoot(context, enabled)
                                },
                            )
                        }
                    }

                    item(key = "cpu_actions") {
                        Spacer(modifier = Modifier.height(16.dp))
                        HyperButton(
                            text = stringResource(R.string.action_reset),
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        utils.resetToDefaults()
                                        KernelTuningUtils.clearCpuSettings(context)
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

                fun applyCpuChange(
                    newEffGov: String = effGov,
                    newPerfGov: String = perfGov,
                    newEffMin: String = effMin,
                    newEffMax: String = effMax,
                    newPerfMin: String = perfMin,
                    newPerfMax: String = perfMax,
                ) {
                    var eMin = newEffMin
                    var eMax = newEffMax
                    if (effFreqs.isNotEmpty() &&
                        (eMin.toIntOrNull() ?: 0) > (eMax.toIntOrNull() ?: 0)
                    ) {
                        val tmp = eMin; eMin = eMax; eMax = tmp
                    }
                    var pMin = newPerfMin
                    var pMax = newPerfMax
                    if (perfFreqs.isNotEmpty() &&
                        (pMin.toIntOrNull() ?: 0) > (pMax.toIntOrNull() ?: 0)
                    ) {
                        val tmp = pMin; pMin = pMax; pMax = tmp
                    }
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            if (newEffGov.isNotEmpty()) {
                                utils.setGovernor(KernelManagerUtils.EFFICIENCY_CLUSTER, newEffGov)
                            }
                            if (newPerfGov.isNotEmpty()) {
                                utils.setGovernor(KernelManagerUtils.PERFORMANCE_CLUSTER, newPerfGov)
                            }
                            if (effFreqs.isNotEmpty()) {
                                utils.setEfficiencyClusterFrequency(eMin, eMax)
                            }
                            if (perfFreqs.isNotEmpty()) {
                                utils.setPerformanceClusterFrequency(pMin, pMax)
                            }
                            KernelTuningUtils.saveCpuSettings(
                                context,
                                newEffGov,
                                newPerfGov,
                                eMin,
                                eMax,
                                pMin,
                                pMax,
                            )
                        }
                        reloadFromSysfs()
                    }
                }

                when (activeDialog) {
                    "eff_gov" -> HyperSingleChoiceDialog(
                        title = stringResource(R.string.efficiency_cluster_title),
                        options = effGovernors,
                        selectedIndex = effGovernors.indexOf(effGov).coerceAtLeast(0),
                        onSelect = { applyCpuChange(newEffGov = effGovernors[it]) },
                        onDismiss = { activeDialog = null },
                    )

                    "perf_gov" -> HyperSingleChoiceDialog(
                        title = stringResource(R.string.performance_cluster_title),
                        options = perfGovernors,
                        selectedIndex = perfGovernors.indexOf(perfGov).coerceAtLeast(0),
                        onSelect = { applyCpuChange(newPerfGov = perfGovernors[it]) },
                        onDismiss = { activeDialog = null },
                    )

                    "eff_min" -> HyperSingleChoiceDialog(
                        title = stringResource(R.string.sysmon_eff_min_freq),
                        options = effFreqs.map { formatMhz(it) },
                        selectedIndex = effFreqs.indexOf(effMin).coerceAtLeast(0),
                        onSelect = { applyCpuChange(newEffMin = effFreqs[it]) },
                        onDismiss = { activeDialog = null },
                    )

                    "eff_max" -> HyperSingleChoiceDialog(
                        title = stringResource(R.string.sysmon_eff_max_freq),
                        options = effFreqs.map { formatMhz(it) },
                        selectedIndex = effFreqs.indexOf(effMax).coerceAtLeast(0),
                        onSelect = { applyCpuChange(newEffMax = effFreqs[it]) },
                        onDismiss = { activeDialog = null },
                    )

                    "perf_min" -> HyperSingleChoiceDialog(
                        title = stringResource(R.string.sysmon_perf_min_freq),
                        options = perfFreqs.map { formatMhz(it) },
                        selectedIndex = perfFreqs.indexOf(perfMin).coerceAtLeast(0),
                        onSelect = { applyCpuChange(newPerfMin = perfFreqs[it]) },
                        onDismiss = { activeDialog = null },
                    )

                    "perf_max" -> HyperSingleChoiceDialog(
                        title = stringResource(R.string.sysmon_perf_max_freq),
                        options = perfFreqs.map { formatMhz(it) },
                        selectedIndex = perfFreqs.indexOf(perfMax).coerceAtLeast(0),
                        onSelect = { applyCpuChange(newPerfMax = perfFreqs[it]) },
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
