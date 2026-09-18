/*
 * Copyright (C) 2020-2026 The LineageOS Project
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

package org.lineageos.settings.thermal

import android.content.ComponentName
import android.os.Bundle
import android.service.quicksettings.TileService
import org.lineageos.settings.ui.BaseHyperActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.lineageos.settings.R
import org.lineageos.settings.ui.HyperArrowPreference
import org.lineageos.settings.ui.HyperCard
import org.lineageos.settings.ui.HyperMiuixTheme
import org.lineageos.settings.ui.HyperPerAppListScreen
import org.lineageos.settings.ui.HyperSingleChoiceDialog

class ThermalActivity : BaseHyperActivity() {

    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HyperMiuixTheme {
                val context = LocalContext.current
                val utils = remember { ThermalUtils(context) }
                val modes = listOf(
                    stringResource(R.string.thermal_default),
                    stringResource(R.string.thermal_benchmark),
                    stringResource(R.string.thermal_browser),
                    stringResource(R.string.thermal_camera),
                    stringResource(R.string.thermal_dialer),
                    stringResource(R.string.thermal_gaming),
                    stringResource(R.string.thermal_navigation),
                    stringResource(R.string.thermal_streaming),
                    stringResource(R.string.thermal_video),
                )
                val globalOptions = listOf(stringResource(R.string.thermal_global_per_app)) + modes
                var globalState by remember { mutableIntStateOf(utils.globalState) }
                var showGlobalDialog by remember { mutableStateOf(false) }

                LaunchedEffect(resumeTick) {
                    globalState = utils.globalState
                }
                val globalSelectedIdx = (globalState + 1).coerceIn(0, globalOptions.lastIndex)

                HyperPerAppListScreen(
                    title = stringResource(R.string.thermal_title),
                    subtitle = stringResource(R.string.thermal_summary),
                    modeLabels = modes,
                    getStateForPackage = { pkg -> utils.getStateForPackage(pkg) },
                    onSelectState = { pkg, state -> utils.writePackage(pkg, state) },
                    onBack = { finish() },
                    headerContent = {
                        HyperCard {
                            HyperArrowPreference(
                                title = stringResource(R.string.thermal_global_title),
                                summary = stringResource(R.string.thermal_global_summary),
                                endText = globalOptions[globalSelectedIdx],
                                onClick = { showGlobalDialog = true },
                            )
                        }
                    },
                )

                if (showGlobalDialog) {
                    HyperSingleChoiceDialog(
                        title = stringResource(R.string.thermal_global_title),
                        options = globalOptions,
                        selectedIndex = globalSelectedIdx,
                        onSelect = { idx ->
                            val newState = idx - 1 // 0 -> STATE_GLOBAL_OFF (-1), 1..9 -> 0..8
                            globalState = newState
                            utils.setGlobalState(newState)
                            TileService.requestListeningState(
                                context,
                                ComponentName(context, ThermalTileService::class.java),
                            )
                        },
                        onDismiss = { showGlobalDialog = false },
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
