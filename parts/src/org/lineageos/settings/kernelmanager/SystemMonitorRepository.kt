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

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.BatteryManager
import android.os.SystemClock
import android.system.Os
import androidx.compose.runtime.Immutable
import org.lineageos.settings.utils.FileUtils
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class CpuCoreInfo(
    val coreIndex: Int,
    val curFreqMhz: Int?,
    val maxFreqMhz: Int?,
    val online: Boolean,
)

@Immutable
data class CpuClusterMax(
    val label: String,
    val policyId: Int,
    val maxFreqMhz: Int,
)

@Immutable
data class CpuSnapshot(
    val cores: List<CpuCoreInfo> = emptyList(),
    val systemLoadPercent: Int? = null,
    val clusterMaxFreqs: List<CpuClusterMax> = emptyList(),
    val governor: String? = null,
)

@Immutable
data class GpuStaticInfo(
    val vendor: String? = null,
    val renderer: String? = null,
    val version: String? = null,
)

@Immutable
data class GpuSnapshot(
    val usagePercent: Int? = null,
    val curFreqMhz: Int? = null,
    val maxFreqMhz: Int? = null,
    val staticInfo: GpuStaticInfo = GpuStaticInfo(),
)

@Immutable
data class MemorySnapshot(
    val ramTotalMiB: Int? = null,
    val ramFreeMiB: Int? = null,
    val ramUsedMiB: Int? = null,
    val ramFreePercent: Int? = null,
    val ramUsedPercent: Int? = null,
    val zramTotalMiB: Int? = null,
    val zramUsedMiB: Int? = null,
    val zramUsedPercent: Int? = null,
)

@Immutable
data class BatterySnapshot(
    val capacityMah: Int? = null,
    val levelPercent: Int? = null,
    val remainingMah: Int? = null,
    val statusCode: Int = BatteryManager.BATTERY_STATUS_UNKNOWN,
    val currentMa: Int? = null,
    val healthPercent: Int? = null,
    val healthCode: Int = BatteryManager.BATTERY_HEALTH_UNKNOWN,
    val temperatureC: Float? = null,
)

@Immutable
data class SystemSnapshot(
    val loadAvg: String? = null,
    val entropyAvail: Int? = null,
    val entropyPoolSize: Int? = null,
    val entropyPercent: Int? = null,
    val uptimeMs: Long = 0L,
    val deepSleepMs: Long = 0L,
    val deepSleepPercent: Int = 0,
    val wireGuardVersion: String? = null,
    val kernelVersion: String = "",
)

@Immutable
data class SystemMonitorState(
    val isLoading: Boolean = true,
    val cpu: CpuSnapshot = CpuSnapshot(),
    val gpu: GpuSnapshot = GpuSnapshot(),
    val memory: MemorySnapshot = MemorySnapshot(),
    val battery: BatterySnapshot = BatterySnapshot(),
    val system: SystemSnapshot = SystemSnapshot(),
)

class SystemMonitorRepository(context: Context) {

    private val appContext = context.applicationContext
    private val coreCount: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

    @Volatile
    private var cachedGpuStatic: GpuStaticInfo? = null

    @Volatile
    private var cachedKernelVersion: String? = null

    @Volatile
    private var cachedWireGuardVersion: String? = null

    @Volatile
    private var wireGuardChecked: Boolean = false

    private var prevCpuTotal: Long = -1L
    private var prevCpuIdle: Long = -1L

    fun readSnapshot(): SystemMonitorState {
        val cpu = readCpuSnapshot()
        val gpu = readGpuSnapshot()
        val memory = readMemorySnapshot()
        val battery = readBatterySnapshot()
        val system = readSystemSnapshot()
        return SystemMonitorState(
            isLoading = false,
            cpu = cpu,
            gpu = gpu,
            memory = memory,
            battery = battery,
            system = system,
        )
    }

    private fun readCpuSnapshot(): CpuSnapshot {
        val cores = ArrayList<CpuCoreInfo>(coreCount)
        for (i in 0 until coreCount) {
            val onlineStr = safeReadOneLine("/sys/devices/system/cpu/cpu$i/online")
            val isOnline = onlineStr == null || onlineStr == "1"
            val curKhz = safeReadLong("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")
                ?: safeReadLong("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_cur_freq")
            val maxKhz = safeReadLong("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_max_freq")
                ?: safeReadLong("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
            cores.add(
                CpuCoreInfo(
                    coreIndex = i,
                    curFreqMhz = curKhz?.let { (it / 1000L).toInt() },
                    maxFreqMhz = maxKhz?.let { (it / 1000L).toInt() },
                    online = isOnline,
                ),
            )
        }

        val clusters = readClusterMaxFreqs()
        val littleGov = safeReadOneLine("/sys/devices/system/cpu/cpufreq/policy0/scaling_governor")
            ?: safeReadOneLine("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor")
        val bigGov = safeReadOneLine("/sys/devices/system/cpu/cpufreq/policy6/scaling_governor")
        val governor = when {
            littleGov != null && bigGov != null && littleGov != bigGov -> "$littleGov / $bigGov"
            littleGov != null -> littleGov
            else -> bigGov
        }
        val load = readCpuLoadFromProcStat() ?: estimateCpuLoadFromFreqs(cores)

        return CpuSnapshot(
            cores = cores,
            systemLoadPercent = load,
            clusterMaxFreqs = clusters,
            governor = governor,
        )
    }

    private fun readClusterMaxFreqs(): List<CpuClusterMax> {
        val policyDir = File("/sys/devices/system/cpu/cpufreq")
        val policyIds = policyDir.listFiles()
            ?.mapNotNull { file ->
                if (file.isDirectory && file.name.startsWith("policy")) {
                    file.name.removePrefix("policy").toIntOrNull()
                } else {
                    null
                }
            }
            ?.sorted()
            ?: listOf(KernelManagerUtils.EFFICIENCY_CLUSTER, KernelManagerUtils.PERFORMANCE_CLUSTER)

        val rawClusters = policyIds.mapNotNull { id ->
            val maxKhz = safeReadLong("/sys/devices/system/cpu/cpufreq/policy$id/scaling_max_freq")
                ?: safeReadLong("/sys/devices/system/cpu/cpufreq/policy$id/cpuinfo_max_freq")
            if (maxKhz != null && maxKhz > 0L) {
                id to (maxKhz / 1000L).toInt()
            } else {
                null
            }
        }

        return rawClusters.mapIndexed { idx, (policyId, maxMhz) ->
            val label = when {
                rawClusters.size == 1 -> "CPU"
                rawClusters.size == 2 -> if (idx == 0) "Little" else "Big"
                else -> when (idx) {
                    0 -> "Little"
                    rawClusters.lastIndex -> "Prime"
                    else -> "Big"
                }
            }
            CpuClusterMax(label = label, policyId = policyId, maxFreqMhz = maxMhz)
        }
    }

    private fun readCpuLoadFromProcStat(): Int? {
        val line = safeReadOneLine("/proc/stat") ?: return null
        if (!line.startsWith("cpu ")) return null
        val parts = line.trim().split(WHITESPACE_REGEX)
        if (parts.size < 5) return null
        val values = parts.drop(1).mapNotNull { it.toLongOrNull() }
        if (values.size < 4) return null

        val idle = values[3] + values.getOrElse(4) { 0L }
        val total = values.sum()
        val prevTotal = prevCpuTotal
        val prevIdle = prevCpuIdle
        prevCpuTotal = total
        prevCpuIdle = idle

        if (prevTotal < 0L || total <= prevTotal) return null
        val totalDelta = total - prevTotal
        val idleDelta = (idle - prevIdle).coerceAtLeast(0L)
        return (((totalDelta - idleDelta).toDouble() / totalDelta.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
    }

    private fun estimateCpuLoadFromFreqs(cores: List<CpuCoreInfo>): Int? {
        var sumRatio = 0.0
        var count = 0
        for (core in cores) {
            val cur = core.curFreqMhz
            val max = core.maxFreqMhz
            if (core.online && cur != null && max != null && max > 0) {
                sumRatio += (cur.toDouble() / max.toDouble()).coerceIn(0.0, 1.0)
                count++
            }
        }
        if (count == 0) return null
        return ((sumRatio / count) * 100.0).roundToInt().coerceIn(0, 100)
    }

    private fun readGpuSnapshot(): GpuSnapshot {
        val staticInfo = cachedGpuStatic ?: queryOpenGlStaticInfo().also { cachedGpuStatic = it }

        val busyRaw = safeReadOneLine("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage")
        val usagePercent = busyRaw
            ?.replace("%", "")
            ?.trim()
            ?.toIntOrNull()
            ?.coerceIn(0, 100)

        val curFreqMhz = readFreqNodeMhz(
            hzNodes = listOf(
                "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
                "/sys/class/kgsl/kgsl-3d0/gpuclk",
            ),
            mhzNodes = listOf("/sys/class/kgsl/kgsl-3d0/clock_mhz"),
        )

        val maxFreqMhz = readFreqNodeMhz(
            hzNodes = listOf(
                "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq",
                "/sys/class/kgsl/kgsl-3d0/max_gpuclk",
            ),
            mhzNodes = listOf("/sys/class/kgsl/kgsl-3d0/max_clock_mhz"),
        )

        return GpuSnapshot(
            usagePercent = usagePercent,
            curFreqMhz = curFreqMhz,
            maxFreqMhz = maxFreqMhz,
            staticInfo = staticInfo,
        )
    }

    private fun readFreqNodeMhz(hzNodes: List<String>, mhzNodes: List<String>): Int? {
        for (node in hzNodes) {
            val raw = safeReadLong(node)
            if (raw != null && raw > 0L) {
                return when {
                    raw > 10_000_000L -> (raw / 1_000_000L).toInt()
                    raw > 10_000L -> (raw / 1_000L).toInt()
                    else -> raw.toInt()
                }
            }
        }
        for (node in mhzNodes) {
            val raw = safeReadLong(node)
            if (raw != null && raw > 0L) {
                return raw.toInt()
            }
        }
        return null
    }

    private fun queryOpenGlStaticInfo(): GpuStaticInfo {
        var display = EGL14.EGL_NO_DISPLAY
        var context = EGL14.EGL_NO_CONTEXT
        var surface = EGL14.EGL_NO_SURFACE
        return try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) return GpuStaticInfo()
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) return GpuStaticInfo()

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
                numConfigs[0] == 0 || configs[0] == null
            ) {
                return GpuStaticInfo()
            }

            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE,
            )
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (context == EGL14.EGL_NO_CONTEXT) return GpuStaticInfo()

            val surfaceAttribs = intArrayOf(
                EGL14.EGL_WIDTH, 1,
                EGL14.EGL_HEIGHT, 1,
                EGL14.EGL_NONE,
            )
            surface = EGL14.eglCreatePbufferSurface(display, configs[0], surfaceAttribs, 0)
            if (surface == EGL14.EGL_NO_SURFACE) return GpuStaticInfo()

            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return GpuStaticInfo()

            GpuStaticInfo(
                vendor = GLES20.glGetString(GLES20.GL_VENDOR),
                renderer = GLES20.glGetString(GLES20.GL_RENDERER),
                version = GLES20.glGetString(GLES20.GL_VERSION),
            )
        } catch (_: Throwable) {
            GpuStaticInfo()
        } finally {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(
                    display,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT,
                )
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglTerminate(display)
            }
        }
    }

    private fun readMemorySnapshot(): MemorySnapshot {
        var ramTotalKb: Long? = null
        var ramAvailKb: Long? = null
        var ramFreeKb: Long? = null
        var buffersKb: Long = 0L
        var cachedKb: Long = 0L

        try {
            val memInfoFile = File("/proc/meminfo")
            if (memInfoFile.canRead()) {
                memInfoFile.useLines { lines ->
                    for (line in lines) {
                        when {
                            line.startsWith("MemTotal:") -> ramTotalKb = parseMemInfoKb(line)
                            line.startsWith("MemAvailable:") -> ramAvailKb = parseMemInfoKb(line)
                            line.startsWith("MemFree:") -> ramFreeKb = parseMemInfoKb(line)
                            line.startsWith("Buffers:") -> buffersKb = parseMemInfoKb(line) ?: 0L
                            line.startsWith("Cached:") -> cachedKb = parseMemInfoKb(line) ?: 0L
                        }
                    }
                }
            }
        } catch (_: IOException) {
        }

        val ramTotalMiB: Int?
        val ramFreeMiB: Int?
        val ramUsedMiB: Int?
        val ramFreePct: Int?
        val ramUsedPct: Int?

        val totalKb = ramTotalKb
        val freeKb = ramAvailKb ?: ramFreeKb?.let { it + buffersKb + cachedKb }
        if (totalKb != null && totalKb > 0L && freeKb != null) {
            val clampedFreeKb = freeKb.coerceIn(0L, totalKb)
            val usedKb = totalKb - clampedFreeKb
            ramTotalMiB = (totalKb / 1024L).toInt()
            ramFreeMiB = (clampedFreeKb / 1024L).toInt()
            ramUsedMiB = (usedKb / 1024L).toInt()
            ramFreePct = ((clampedFreeKb * 100.0) / totalKb).roundToInt().coerceIn(0, 100)
            ramUsedPct = (100 - ramFreePct).coerceIn(0, 100)
        } else {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            if (am != null) {
                am.getMemoryInfo(mi)
                val totalBytes = mi.totalMem.coerceAtLeast(1L)
                val availBytes = mi.availMem.coerceIn(0L, totalBytes)
                val usedBytes = totalBytes - availBytes
                ramTotalMiB = (totalBytes / BYTES_PER_MIB).toInt()
                ramFreeMiB = (availBytes / BYTES_PER_MIB).toInt()
                ramUsedMiB = (usedBytes / BYTES_PER_MIB).toInt()
                ramFreePct = ((availBytes * 100.0) / totalBytes).roundToInt().coerceIn(0, 100)
                ramUsedPct = (100 - ramFreePct).coerceIn(0, 100)
            } else {
                ramTotalMiB = null
                ramFreeMiB = null
                ramUsedMiB = null
                ramFreePct = null
                ramUsedPct = null
            }
        }

        val zramDiskBytes = safeReadLong("/sys/block/zram0/disksize")
        val zramUsedBytes = readZramUsedBytes()
        val zramTotalMiB = zramDiskBytes?.takeIf { it > 0L }?.let { (it / BYTES_PER_MIB).toInt() }
        val zramUsedMiB = zramUsedBytes?.let { (it / BYTES_PER_MIB).toInt() }
        val zramUsedPct = if (zramDiskBytes != null && zramDiskBytes > 0L && zramUsedBytes != null) {
            ((zramUsedBytes * 100.0) / zramDiskBytes).roundToInt().coerceIn(0, 100)
        } else {
            null
        }

        return MemorySnapshot(
            ramTotalMiB = ramTotalMiB,
            ramFreeMiB = ramFreeMiB,
            ramUsedMiB = ramUsedMiB,
            ramFreePercent = ramFreePct,
            ramUsedPercent = ramUsedPct,
            zramTotalMiB = zramTotalMiB,
            zramUsedMiB = zramUsedMiB,
            zramUsedPercent = zramUsedPct,
        )
    }

    private fun readZramUsedBytes(): Long? {
        val mmStat = safeReadOneLine("/sys/block/zram0/mm_stat")
        if (mmStat != null) {
            val cols = mmStat.trim().split(WHITESPACE_REGEX)
            // Column 0 = orig_data_size (uncompressed bytes stored in zRAM)
            cols.firstOrNull()?.toLongOrNull()?.let { return it }
        }
        return safeReadLong("/sys/block/zram0/orig_data_size")
            ?: safeReadLong("/sys/block/zram0/mem_used_total")
    }

    private fun parseMemInfoKb(line: String): Long? {
        val parts = line.trim().split(WHITESPACE_REGEX)
        return parts.getOrNull(1)?.toLongOrNull()
    }

    private fun readBatterySnapshot(): BatterySnapshot {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val levelPercent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        } else {
            null
        }

        val statusCode = intent?.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            BatteryManager.BATTERY_STATUS_UNKNOWN,
        ) ?: BatteryManager.BATTERY_STATUS_UNKNOWN

        val healthCode = intent?.getIntExtra(
            BatteryManager.EXTRA_HEALTH,
            BatteryManager.BATTERY_HEALTH_UNKNOWN,
        ) ?: BatteryManager.BATTERY_HEALTH_UNKNOWN

        val intentTemp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val sysfsTemp = safeReadLong("/sys/class/power_supply/battery/temp")
        val temperatureC = when {
            intentTemp != null && intentTemp != Int.MIN_VALUE -> intentTemp / 10f
            sysfsTemp != null -> sysfsTemp / 10f
            else -> null
        }

        val designRaw = safeReadLong("/sys/class/power_supply/battery/charge_full_design")
        val fullRaw = safeReadLong("/sys/class/power_supply/battery/charge_full")
        val designMah = designRaw?.let { normalizeToMah(it) }
        val fullMah = fullRaw?.let { normalizeToMah(it) }
        val capacityMah = designMah ?: fullMah ?: readBatteryDesignCapacityFallback()

        val remainingMah = if (capacityMah != null && levelPercent != null) {
            ((fullMah ?: capacityMah) * levelPercent / 100f).roundToInt()
        } else {
            null
        }

        val healthPercent = if (designMah != null && designMah > 0 && fullMah != null && fullMah > 0) {
            ((fullMah * 100f) / designMah).roundToInt().coerceIn(1, 100)
        } else {
            null
        }

        val currentNowRaw = safeReadLong("/sys/class/power_supply/battery/current_now")
            ?: bm?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                ?.takeIf { it != Long.MIN_VALUE }
        val currentMa = currentNowRaw?.let { raw ->
            val ma = if (abs(raw) > 10_000L) (raw / 1000L).toInt() else raw.toInt()
            // Normalize sign: positive when charging, negative when discharging
            val mag = abs(ma)
            if (statusCode == BatteryManager.BATTERY_STATUS_CHARGING) mag else -mag
        }

        return BatterySnapshot(
            capacityMah = capacityMah,
            levelPercent = levelPercent,
            remainingMah = remainingMah,
            statusCode = statusCode,
            currentMa = currentMa,
            healthPercent = healthPercent,
            healthCode = healthCode,
            temperatureC = temperatureC,
        )
    }

    private fun normalizeToMah(raw: Long): Int? {
        if (raw <= 0L) return null
        return if (raw > 100_000L) (raw / 1000L).toInt() else raw.toInt()
    }

    private fun readBatteryDesignCapacityFallback(): Int? {
        return try {
            val powerProfileClass = Class.forName("com.android.internal.os.PowerProfile")
            val ctor = powerProfileClass.getConstructor(Context::class.java)
            val profile = ctor.newInstance(appContext)
            val method = powerProfileClass.getMethod("getBatteryCapacity")
            val cap = (method.invoke(profile) as? Double)?.roundToInt()
            cap?.takeIf { it > 0 }
        } catch (_: ReflectiveOperationException) {
            null
        }
    }

    private fun readSystemSnapshot(): SystemSnapshot {
        val loadAvg = safeReadOneLine("/proc/loadavg")
        val entropyAvail = safeReadLong("/proc/sys/kernel/random/entropy_avail")?.toInt()
        val entropyPool = safeReadLong("/proc/sys/kernel/random/poolsize")?.toInt()
        val entropyPct = if (entropyAvail != null && entropyPool != null && entropyPool > 0) {
            ((entropyAvail * 100f) / entropyPool).roundToInt().coerceIn(0, 100)
        } else {
            null
        }

        val elapsedMs = SystemClock.elapsedRealtime()
        val uptimeMs = SystemClock.uptimeMillis()
        val deepSleepMs = (elapsedMs - uptimeMs).coerceAtLeast(0L)
        val deepSleepPct = if (elapsedMs > 0L) {
            ((deepSleepMs * 100.0) / elapsedMs).roundToInt().coerceIn(0, 100)
        } else {
            0
        }

        if (!wireGuardChecked) {
            cachedWireGuardVersion = safeReadOneLine("/sys/module/wireguard/version")
            wireGuardChecked = true
        }

        val kernelVersion = cachedKernelVersion ?: (
            safeReadOneLine("/proc/version")
                ?: run {
                    val u = Os.uname()
                    "${u.sysname} ${u.release} ${u.version}"
                }
            ).also { cachedKernelVersion = it }

        return SystemSnapshot(
            loadAvg = loadAvg,
            entropyAvail = entropyAvail,
            entropyPoolSize = entropyPool,
            entropyPercent = entropyPct,
            uptimeMs = elapsedMs,
            deepSleepMs = deepSleepMs,
            deepSleepPercent = deepSleepPct,
            wireGuardVersion = cachedWireGuardVersion,
            kernelVersion = kernelVersion,
        )
    }

    private fun safeReadOneLine(path: String): String? =
        FileUtils.readOneLine(path)?.trim()?.takeIf { it.isNotEmpty() }

    private fun safeReadLong(path: String): Long? {
        return safeReadOneLine(path)?.toLongOrNull()
    }

    companion object {
        private const val BYTES_PER_MIB = 1024L * 1024L
        private val WHITESPACE_REGEX = Regex("\\s+")
    }
}
