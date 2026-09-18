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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lineageos.settings.R
import org.lineageos.settings.ui.HyperArrowPreference
import org.lineageos.settings.ui.HyperArrowUpDownIcon
import org.lineageos.settings.ui.HyperButton
import org.lineageos.settings.ui.HyperCard
import org.lineageos.settings.ui.HyperDivider
import org.lineageos.settings.ui.HyperGlassBottomBar
import org.lineageos.settings.ui.HyperGlassTopBar
import org.lineageos.settings.ui.HyperHorizontalPadding
import org.lineageos.settings.ui.HyperInputDialog
import org.lineageos.settings.ui.HyperListPopup
import org.lineageos.settings.ui.HyperMiuixTheme
import org.lineageos.settings.ui.HyperNavTab
import org.lineageos.settings.ui.HyperSingleChoiceDialog
import org.lineageos.settings.ui.HyperSmallTitle
import org.lineageos.settings.ui.HyperSwitchPreference
import org.lineageos.settings.ui.HyperTheme
import org.lineageos.settings.ui.hyperBackdropSource
import org.lineageos.settings.ui.hyperOverScrollVertical
import org.lineageos.settings.ui.rememberHyperBackdropState

private const val BYTES_PER_MB = 1024L * 1024L
private const val BYTES_PER_GB = 1024L * 1024L * 1024L

private enum class ZramUnit(val label: String) {
    MB("MB"),
    GB("GB"),
}

private fun formatZramDisplay(bytes: Long, na: String): String {
    if (bytes <= 0L) return na
    return if (bytes >= BYTES_PER_GB) {
        String.format(Locale.US, "%.2f GB", bytes / BYTES_PER_GB.toDouble())
    } else {
        "${bytes / BYTES_PER_MB} MB"
    }
}

private fun formatGbInput(gb: Double): String =
    String.format(Locale.US, "%.2f", gb).trimEnd('0').trimEnd('.')

class MemorySettingsActivity : BaseHyperActivity() {

    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HyperMiuixTheme {
                MemorySettingsScreen(
                    resumeTick = resumeTick,
                    onBack = { finish() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemorySettingsScreen(
    resumeTick: Int,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = HyperTheme.colors
    val scope = rememberCoroutineScope()
    val na = stringResource(R.string.sysmon_na)

    val ioTabLabel = stringResource(R.string.sysmon_tab_io)
    val vmTabLabel = stringResource(R.string.sysmon_tab_vm)
    val miscTabLabel = stringResource(R.string.sysmon_tab_misc)
    val tabs = remember(ioTabLabel, vmTabLabel, miscTabLabel) {
        listOf(
            HyperNavTab(label = ioTabLabel),
            HyperNavTab(label = vmTabLabel),
            HyperNavTab(label = miscTabLabel),
        )
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { tabs.size })
    val listStates = listOf(
        rememberLazyListState(),
        rememberLazyListState(),
        rememberLazyListState(),
    )
    val backdrop = rememberHyperBackdropState()
    val density = LocalDensity.current
    val statusTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarHeightDp = statusTopDp + 60.dp
    val rampPx = with(density) { 64.dp.toPx() }
    val activeListState = listStates[pagerState.currentPage]
    val collapseProgressState = remember(activeListState, rampPx) {
        derivedStateOf {
            if (activeListState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (activeListState.firstVisibleItemScrollOffset / rampPx).coerceIn(0f, 1f)
            }
        }
    }
    val redrawSignal = remember(activeListState) {
        { activeListState.firstVisibleItemIndex * 10000 + activeListState.firstVisibleItemScrollOffset }
    }

    var ioDevices by remember { mutableStateOf<List<IoDeviceState>>(emptyList()) }
    var ioApplyOnBoot by remember { mutableStateOf(KernelTuningUtils.isIoApplyOnBoot(context)) }
    var editingIoSchedDevice by remember { mutableStateOf<IoDeviceState?>(null) }
    var editingIoRaDevice by remember { mutableStateOf<IoDeviceState?>(null) }

    var zramPresent by remember { mutableStateOf(false) }
    var zramWritable by remember { mutableStateOf(false) }
    var zramEnabled by remember { mutableStateOf(false) }
    var zramSizeBytes by remember { mutableLongStateOf(0L) }
    var zramAlgos by remember { mutableStateOf<List<String>>(emptyList()) }
    var zramAlgo by remember { mutableStateOf("") }
    var vmTunables by remember { mutableStateOf<List<VmTunableItem>>(emptyList()) }
    var vmApplyOnBoot by remember { mutableStateOf(KernelTuningUtils.isVmApplyOnBoot(context)) }

    var tcpAlgorithms by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectedTcpAlgo by remember { mutableStateOf("") }
    var canWriteTcp by remember { mutableStateOf(false) }
    var tcpApplyOnBoot by remember { mutableStateOf(KernelTuningUtils.isTcpApplyOnBoot(context)) }

    var activeDialog by remember { mutableStateOf<String?>(null) }
    var editingVmTunable by remember { mutableStateOf<VmTunableItem?>(null) }

    suspend fun reloadFromSysfs() {
        withContext(Dispatchers.IO) {
            val ios = KernelTuningUtils.readAllIoDevices()
            val zPresent = KernelTuningUtils.isZramPresent()
            val zWritable = KernelTuningUtils.isZramWritable()
            val zEnabled = if (zPresent) KernelTuningUtils.isZramEnabled() else false
            val zBytes = if (zPresent) (KernelTuningUtils.getZramSizeBytes() ?: 0L) else 0L
            val zAlgo = if (zPresent) KernelTuningUtils.getCurrentZramAlgorithm() else ""
            val vms = KernelTuningUtils.readAllVmTunables()
            val tcp = KernelTuningUtils.getCurrentTcpAlgorithm()

            withContext(Dispatchers.Main) {
                ioDevices = ios
                zramPresent = zPresent
                zramWritable = zWritable
                zramEnabled = zEnabled
                zramSizeBytes = zBytes
                zramAlgo = zAlgo
                vmTunables = vms
                selectedTcpAlgo = tcp
                ioApplyOnBoot = KernelTuningUtils.isIoApplyOnBoot(context)
                vmApplyOnBoot = KernelTuningUtils.isVmApplyOnBoot(context)
                tcpApplyOnBoot = KernelTuningUtils.isTcpApplyOnBoot(context)
            }
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val zAlgos = KernelTuningUtils.getAvailableZramAlgorithms()
            val tcps = KernelTuningUtils.getAvailableTcpAlgorithms()
            val wTcp = KernelTuningUtils.isTcpWritable()

            withContext(Dispatchers.Main) {
                zramAlgos = zAlgos
                tcpAlgorithms = tcps
                canWriteTcp = wTcp
            }
        }
    }

    LaunchedEffect(resumeTick) {
        reloadFromSysfs()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surface),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .hyperBackdropSource(backdrop, colors.surface, redrawSignal)
                .background(colors.surface),
        ) { page ->
            LazyColumn(
                state = listStates[page],
                modifier = Modifier
                    .fillMaxSize()
                    .hyperOverScrollVertical(),
                contentPadding = PaddingValues(top = topBarHeightDp + 64.dp, bottom = 104.dp),
            ) {
                when (page) {
                    0 -> {
                        ioDevices.forEach { dev ->
                            item(key = "io_${dev.name}") {
                                HyperSmallTitle(dev.name)
                                HyperCard {
                                    HyperArrowPreference(
                                        title = stringResource(R.string.sysmon_io_scheduler),
                                        endText = dev.currentScheduler.ifEmpty { na },
                                        enabled = dev.schedulers.isNotEmpty(),
                                        onClick = { editingIoSchedDevice = dev },
                                    )
                                    HyperDivider()
                                    HyperArrowPreference(
                                        title = stringResource(R.string.sysmon_io_read_ahead),
                                        endText = dev.readAheadKb?.let { "$it KB" } ?: na,
                                        enabled = dev.readAheadKb != null,
                                        onClick = { editingIoRaDevice = dev },
                                    )
                                }
                            }
                        }
                        item(key = "io_boot") {
                            Spacer(modifier = Modifier.height(12.dp))
                            HyperCard {
                                HyperSwitchPreference(
                                    title = stringResource(R.string.sysmon_apply_on_boot),
                                    summary = stringResource(R.string.sysmon_io_apply_on_boot_summary),
                                    checked = ioApplyOnBoot,
                                    onCheckedChange = { enabled ->
                                        ioApplyOnBoot = enabled
                                        KernelTuningUtils.setIoApplyOnBoot(context, enabled)
                                    },
                                )
                            }
                        }
                        item(key = "io_actions") {
                            Spacer(modifier = Modifier.height(16.dp))
                            HyperButton(
                                text = stringResource(R.string.action_reset),
                                enabled = ioDevices.isNotEmpty(),
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            KernelTuningUtils.resetIoDefaults()
                                            KernelTuningUtils.clearIoSettings(context)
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

                    1 -> {
                        if (zramPresent) {
                            item(key = "zram_section") {
                                HyperSmallTitle(stringResource(R.string.sysmon_zram_section))
                                HyperCard {
                                    HyperSwitchPreference(
                                        title = stringResource(R.string.sysmon_zram_state),
                                        summary = if (zramEnabled) {
                                            stringResource(R.string.sysmon_zram_enabled)
                                        } else {
                                            stringResource(R.string.sysmon_zram_disabled)
                                        },
                                        checked = zramEnabled,
                                        enabled = zramWritable,
                                        onCheckedChange = { enabled ->
                                            scope.launch {
                                                val ok = withContext(Dispatchers.IO) {
                                                    val written = KernelTuningUtils.setZramStateBytes(
                                                        enabled = enabled,
                                                        fallbackSizeBytes = zramSizeBytes,
                                                        algo = zramAlgo,
                                                    )
                                                    if (written) {
                                                        KernelTuningUtils.saveZramSettingsBytes(
                                                            context,
                                                            enabled,
                                                            KernelTuningUtils.getZramSizeBytes() ?: zramSizeBytes,
                                                            KernelTuningUtils.getCurrentZramAlgorithm(),
                                                        )
                                                    }
                                                    written
                                                }
                                                delay(300L)
                                                reloadFromSysfs()
                                                if (ok) {
                                                    Toast.makeText(context, R.string.settings_applied, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                    )
                                    HyperDivider()
                                    HyperArrowPreference(
                                        title = stringResource(R.string.sysmon_zram_size),
                                        endText = formatZramDisplay(zramSizeBytes, na),
                                        enabled = zramWritable,
                                        onClick = { activeDialog = "zram_size" },
                                    )
                                    HyperDivider()
                                    HyperArrowPreference(
                                        title = stringResource(R.string.sysmon_zram_comp_algo),
                                        endText = zramAlgo.ifEmpty { na },
                                        enabled = zramWritable && zramAlgos.isNotEmpty(),
                                        onClick = { activeDialog = "zram_algo" },
                                    )
                                }
                            }
                        }

                        item(key = "vm_boot") {
                            Spacer(modifier = Modifier.height(12.dp))
                            HyperCard {
                                HyperSwitchPreference(
                                    title = stringResource(R.string.sysmon_apply_on_boot),
                                    summary = stringResource(R.string.sysmon_vm_apply_on_boot_summary),
                                    checked = vmApplyOnBoot,
                                    onCheckedChange = { enabled ->
                                        vmApplyOnBoot = enabled
                                        KernelTuningUtils.setVmApplyOnBoot(context, enabled)
                                    },
                                )
                            }
                        }

                        item(key = "vm_tunables") {
                            HyperSmallTitle(stringResource(R.string.sysmon_vm_tunables_section))
                            HyperCard {
                                vmTunables.forEachIndexed { idx, item ->
                                    if (idx > 0) HyperDivider()
                                    val displayValue = if (item.spec.suffix != null) {
                                        "${item.value}${item.spec.suffix}"
                                    } else {
                                        item.value
                                    }
                                    HyperArrowPreference(
                                        title = item.spec.key,
                                        endText = displayValue,
                                        enabled = item.writable,
                                        onClick = { editingVmTunable = item },
                                    )
                                }
                            }
                        }
                    }

                    2 -> {
                        item(key = "misc_tcp") {
                            HyperCard {
                                HyperArrowPreference(
                                    title = stringResource(R.string.sysmon_tcp_congestion),
                                    summary = stringResource(R.string.sysmon_tcp_congestion_summary),
                                    endText = selectedTcpAlgo.ifEmpty { na },
                                    enabled = canWriteTcp && tcpAlgorithms.isNotEmpty(),
                                    onClick = { activeDialog = "tcp_algo" },
                                )
                            }
                        }
                        item(key = "misc_boot") {
                            Spacer(modifier = Modifier.height(12.dp))
                            HyperCard {
                                HyperSwitchPreference(
                                    title = stringResource(R.string.sysmon_apply_on_boot),
                                    summary = stringResource(R.string.sysmon_tcp_apply_on_boot_summary),
                                    checked = tcpApplyOnBoot,
                                    onCheckedChange = { enabled ->
                                        tcpApplyOnBoot = enabled
                                        KernelTuningUtils.setTcpApplyOnBoot(context, enabled)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        HyperGlassTopBar(
            title = stringResource(R.string.sysmon_section_memory_settings),
            collapseProgress = { collapseProgressState.value },
            backdrop = backdrop,
            redrawSignal = redrawSignal,
            onBack = onBack,
            alwaysShowTitle = true,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        HyperGlassBottomBar(
            tabs = tabs,
            selectedIndex = pagerState.currentPage,
            pagePosition = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
            backdrop = backdrop,
            redrawSignal = redrawSignal,
            onSelect = { index ->
                scope.launch {
                    pagerState.animateScrollToPage(
                        page = index,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    editingIoSchedDevice?.let { dev ->
        HyperSingleChoiceDialog(
            title = "${stringResource(R.string.sysmon_io_scheduler)} (${dev.name})",
            options = dev.schedulers,
            selectedIndex = dev.schedulers.indexOf(dev.currentScheduler).coerceAtLeast(0),
            onSelect = { idx ->
                val sched = dev.schedulers[idx]
                scope.launch {
                    withContext(Dispatchers.IO) {
                        KernelTuningUtils.setIoScheduler(dev.name, sched)
                        KernelTuningUtils.saveIoDeviceSettings(context, dev.name, sched, null)
                    }
                    reloadFromSysfs()
                }
            },
            onDismiss = { editingIoSchedDevice = null },
        )
    }

    editingIoRaDevice?.let { dev ->
        HyperSingleChoiceDialog(
            title = "${stringResource(R.string.sysmon_io_read_ahead)} (${dev.name})",
            options = KernelTuningUtils.READ_AHEAD_OPTIONS.map { "$it KB" },
            selectedIndex = KernelTuningUtils.READ_AHEAD_OPTIONS.indexOf(dev.readAheadKb ?: 128).coerceAtLeast(0),
            onSelect = { idx ->
                val ra = KernelTuningUtils.READ_AHEAD_OPTIONS[idx]
                scope.launch {
                    withContext(Dispatchers.IO) {
                        KernelTuningUtils.setReadAheadKb(dev.name, ra)
                        KernelTuningUtils.saveIoDeviceSettings(context, dev.name, null, ra)
                    }
                    reloadFromSysfs()
                }
            },
            onDismiss = { editingIoRaDevice = null },
        )
    }

    when (activeDialog) {

        "zram_size" -> {
            var unit by remember(zramSizeBytes) {
                mutableStateOf(if (zramSizeBytes >= BYTES_PER_GB) ZramUnit.GB else ZramUnit.MB)
            }
            var unitMenuExpanded by remember { mutableStateOf(false) }
            val initialText = remember(zramSizeBytes) {
                when {
                    zramSizeBytes >= BYTES_PER_GB -> formatGbInput(zramSizeBytes / BYTES_PER_GB.toDouble())
                    zramSizeBytes > 0L -> (zramSizeBytes / BYTES_PER_MB).toString()
                    else -> ""
                }
            }
            HyperInputDialog(
                title = stringResource(R.string.sysmon_zram_size),
                initialValue = initialText,
                placeholder = if (unit == ZramUnit.GB) "2" else "2048",
                numericOnly = true,
                allowDecimal = unit == ZramUnit.GB,
                hideSelectionHandle = unitMenuExpanded,
                trailingContent = { text, setText ->
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { unitMenuExpanded = !unitMenuExpanded }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = unit.label,
                                style = HyperTheme.typography.itemSummary,
                                color = colors.onSurface,
                            )
                            HyperArrowUpDownIcon(color = colors.onSurfaceSummary)
                        }
                        HyperListPopup(
                            expanded = unitMenuExpanded,
                            options = ZramUnit.entries.map { it.label },
                            selectedIndex = unit.ordinal,
                            onSelect = { idx ->
                                val target = ZramUnit.entries[idx]
                                if (target != unit) {
                                    val parsed = text.replace(',', '.').toDoubleOrNull()
                                    if (parsed != null && parsed > 0.0) {
                                        val converted = when (target) {
                                            ZramUnit.GB -> formatGbInput(parsed / 1024.0)
                                            ZramUnit.MB -> (parsed * 1024.0).roundToInt().toString()
                                        }
                                        setText(converted)
                                    }
                                    unit = target
                                }
                            },
                            onDismiss = { unitMenuExpanded = false },
                        )
                    }
                },
                onConfirm = { raw ->
                    val value = raw.replace(',', '.').toDoubleOrNull() ?: return@HyperInputDialog
                    if (value <= 0.0) return@HyperInputDialog
                    val rawBytes = when (unit) {
                        ZramUnit.MB -> value.toLong() * BYTES_PER_MB
                        ZramUnit.GB -> (value * BYTES_PER_GB.toDouble()).toLong()
                    }
                    val alignedBytes = KernelTuningUtils.alignZramBytes(rawBytes)
                    if (alignedBytes <= 0L) return@HyperInputDialog
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            val written = KernelTuningUtils.reconfigureZramBytes(alignedBytes, zramAlgo)
                            if (written) {
                                KernelTuningUtils.saveZramSettingsBytes(context, true, alignedBytes, zramAlgo)
                            }
                            written
                        }
                        delay(300L)
                        reloadFromSysfs()
                        if (ok) {
                            Toast.makeText(context, R.string.settings_applied, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = { activeDialog = null },
            )
        }

        "zram_algo" -> HyperSingleChoiceDialog(
            title = stringResource(R.string.sysmon_zram_comp_algo),
            options = zramAlgos,
            selectedIndex = zramAlgos.indexOf(zramAlgo).coerceAtLeast(0),
            onSelect = { idx ->
                val algo = zramAlgos[idx]
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        val sizeBytes = if (zramSizeBytes > 0L) zramSizeBytes else 2048L * BYTES_PER_MB
                        val written = KernelTuningUtils.reconfigureZramBytes(sizeBytes, algo)
                        if (written) {
                            KernelTuningUtils.saveZramSettingsBytes(context, true, sizeBytes, algo)
                        }
                        written
                    }
                    delay(300L)
                    reloadFromSysfs()
                    if (ok) {
                        Toast.makeText(context, R.string.settings_applied, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { activeDialog = null },
        )

        "tcp_algo" -> HyperSingleChoiceDialog(
            title = stringResource(R.string.sysmon_tcp_congestion),
            options = tcpAlgorithms,
            selectedIndex = tcpAlgorithms.indexOf(selectedTcpAlgo).coerceAtLeast(0),
            onSelect = { idx ->
                val algo = tcpAlgorithms[idx]
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        val written = KernelTuningUtils.setTcpAlgorithm(algo)
                        if (written) KernelTuningUtils.saveTcpSettings(context, algo)
                        written
                    }
                    if (ok) {
                        selectedTcpAlgo = algo
                        Toast.makeText(context, R.string.settings_applied, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { activeDialog = null },
        )
    }

    editingVmTunable?.let { item ->
        HyperInputDialog(
            title = item.spec.key,
            initialValue = item.value,
            summary = "/proc/sys/vm/${item.spec.key}",
            suffix = item.spec.suffix,
            numericOnly = item.spec.numericOnly,
            onConfirm = { newVal ->
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        val written = KernelTuningUtils.writeVmTunable(item.spec.key, newVal)
                        if (written) {
                            KernelTuningUtils.saveVmTunable(context, item.spec.key, newVal)
                        }
                        written
                    }
                    delay(150L)
                    reloadFromSysfs()
                    if (ok) {
                        Toast.makeText(context, R.string.settings_applied, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { editingVmTunable = null },
        )
    }
}
