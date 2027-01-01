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

package org.lineageos.settings.charging

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.service.quicksettings.TileService
import org.lineageos.settings.ui.BaseHyperActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.settings.R
import org.lineageos.settings.fastcharge.BypassChargeTileService
import org.lineageos.settings.fastcharge.FastChargeUtils
import org.lineageos.settings.ui.HyperCard
import org.lineageos.settings.ui.HyperDivider
import org.lineageos.settings.ui.HyperMiuixTheme
import org.lineageos.settings.ui.HyperScaffold
import org.lineageos.settings.ui.HyperSliderPreference
import org.lineageos.settings.ui.HyperSmallTitle
import org.lineageos.settings.ui.HyperSwitchPreference
import org.lineageos.settings.ui.HyperTheme

class SmartChargingSettingsActivity : BaseHyperActivity() {

    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HyperMiuixTheme {
                val context = LocalContext.current
                val utils = remember { ChargingUtils.getInstance(context) }
                val supported = remember { utils.isSupported }
                val limitSupported = remember { utils.isLimitModeSupported }
                val bypassSupported = remember { utils.isBypassModeSupported }
                val forceFastChargeSupported = remember { FastChargeUtils.isForceFastChargeSupported() }

                var enabled by remember { mutableStateOf(utils.isEnabled) }
                var limit by remember { mutableIntStateOf(utils.chargingLimit) }
                var bypass by remember { mutableStateOf(utils.isBypassChargingEnabled) }
                var forceFastCharge by remember { mutableStateOf(FastChargeUtils.isForceFastChargeEnabled(context)) }

                LaunchedEffect(resumeTick) {
                    enabled = utils.isEnabled
                    limit = utils.chargingLimit
                    bypass = utils.isBypassChargingEnabled
                    forceFastCharge = FastChargeUtils.isForceFastChargeEnabled(context)
                }

                HyperScaffold(
                    title = stringResource(R.string.charging_control_title),
                    subtitle = stringResource(R.string.charging_control_summary),
                    onBack = { finish() },
                ) {
                    item(key = "charging_limit_control") {
                        HyperCard {
                            HyperSwitchPreference(
                                title = stringResource(R.string.charging_limit_switch_title),
                                checked = enabled,
                                enabled = supported,
                                onCheckedChange = { checked ->
                                    enabled = checked
                                    utils.isEnabled = checked
                                    ChargingUtils.checkService(context)
                                },
                            )
                            HyperDivider()
                            HyperSliderPreference(
                                title = stringResource(R.string.charging_control_limit_title),
                                summary = stringResource(R.string.charging_control_limit_summary),
                                value = limit,
                                min = 20,
                                max = 100,
                                step = 1,
                                valueLabel = "$limit%",
                                enabled = limitSupported && enabled,
                                onValueChange = { newLimit ->
                                    limit = newLimit
                                    utils.chargingLimit = newLimit
                                    val intent = Intent(context, SmartChargingService::class.java).apply {
                                        action = SmartChargingService.ACTION_RE_EVALUATE
                                    }
                                    context.startService(intent)
                                },
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    item(key = "charging_options") {
                        HyperSmallTitle(stringResource(R.string.charging_control_mode_title))
                        HyperCard {
                            HyperSwitchPreference(
                                title = stringResource(R.string.fastcharge_bypass_title),
                                summary = if (bypassSupported) {
                                    stringResource(R.string.fastcharge_bypass_summary)
                                } else {
                                    stringResource(R.string.fastcharge_bypass_unavailable)
                                },
                                checked = bypass,
                                enabled = bypassSupported,
                                onCheckedChange = { newBypass ->
                                    bypass = newBypass
                                    utils.isBypassChargingEnabled = newBypass
                                    ChargingUtils.checkService(context)
                                    TileService.requestListeningState(
                                        context,
                                        ComponentName(context, BypassChargeTileService::class.java),
                                    )
                                },
                            )
                            if (forceFastChargeSupported) {
                                HyperDivider()
                                HyperSwitchPreference(
                                    title = stringResource(R.string.force_fast_charge_title),
                                    summary = stringResource(R.string.force_fast_charge_summary),
                                    checked = forceFastCharge,
                                    enabled = true,
                                    onCheckedChange = { newEnabled ->
                                        forceFastCharge = newEnabled
                                        FastChargeUtils.setForceFastChargeEnabled(context, newEnabled)
                                    },
                                )
                            }
                        }
                    }

                    item(key = "charging_disclaimer") {
                        Text(
                            text = stringResource(R.string.charging_replug_disclaimer),
                            style = HyperTheme.typography.itemSummary,
                            color = HyperTheme.colors.onSurfaceSummary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}
