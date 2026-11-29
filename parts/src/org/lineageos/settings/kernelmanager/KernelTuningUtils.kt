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

import android.content.Context
import android.os.SystemProperties
import androidx.compose.runtime.Immutable
import androidx.preference.PreferenceManager
import org.lineageos.settings.utils.FileUtils
import java.io.File
import java.io.IOException

@Immutable
data class VmTunableSpec(
    val key: String,
    val suffix: String? = null,
    val numericOnly: Boolean = true,
)

@Immutable
data class VmTunableItem(
    val spec: VmTunableSpec,
    val value: String,
    val writable: Boolean,
)

data class IoDeviceState(
    val name: String,
    val schedulers: List<String>,
    val currentScheduler: String,
    val readAheadKb: Int?,
)

object KernelTuningUtils {

    private const val GPU_DEVFREQ_BASE = "/sys/class/kgsl/kgsl-3d0/devfreq"
    private const val GPU_GOVERNOR = "$GPU_DEVFREQ_BASE/governor"
    private const val GPU_AVAIL_GOVERNORS = "$GPU_DEVFREQ_BASE/available_governors"
    private const val GPU_MIN_FREQ = "$GPU_DEVFREQ_BASE/min_freq"
    private const val GPU_MAX_FREQ = "$GPU_DEVFREQ_BASE/max_freq"
    private const val GPU_AVAIL_FREQS = "$GPU_DEVFREQ_BASE/available_frequencies"
    private const val DEFAULT_GPU_GOVERNOR = "msm-adreno-tz"

    private const val ZRAM_BASE = "/sys/block/zram0"
    private const val ZRAM_DISKSIZE = "$ZRAM_BASE/disksize"
    private const val ZRAM_COMP_ALGO = "$ZRAM_BASE/comp_algorithm"
    private const val PROC_SWAPS = "/proc/swaps"
    private const val BYTES_PER_MIB = 1024L * 1024L

    private const val VM_BASE = "/proc/sys/vm"

    val VM_TUNABLES: List<VmTunableSpec> = listOf(
        VmTunableSpec("admin_reserve_kbytes"),
        VmTunableSpec("block_dump"),
        VmTunableSpec("compact_unevictable_allowed"),
        VmTunableSpec("dirty_bytes"),
        VmTunableSpec("dirty_expire_centisecs"),
        VmTunableSpec("dirty_ratio"),
        VmTunableSpec("dirty_writeback_centisecs"),
        VmTunableSpec("dirtytime_expire_seconds"),
        VmTunableSpec("extfrag_threshold"),
        VmTunableSpec("extra_free_kbytes"),
        VmTunableSpec("kswapd_threads"),
        VmTunableSpec("laptop_mode"),
        VmTunableSpec("legacy_va_layout"),
        VmTunableSpec("lowmem_reserve_ratio", numericOnly = false),
        VmTunableSpec("max_map_count"),
        VmTunableSpec("min_free_kbytes"),
        VmTunableSpec("oom_dump_tasks"),
        VmTunableSpec("oom_kill_allocating_task"),
        VmTunableSpec("overcommit_kbytes"),
        VmTunableSpec("overcommit_memory"),
        VmTunableSpec("overcommit_ratio"),
        VmTunableSpec("page-cluster"),
        VmTunableSpec("page_lock_unfairness"),
        VmTunableSpec("panic_on_oom"),
        VmTunableSpec("percpu_pagelist_fraction"),
        VmTunableSpec("reap_mem_on_sigkill"),
        VmTunableSpec("stat_interval"),
        VmTunableSpec("swappiness", suffix = "%"),
        VmTunableSpec("unprivileged_userfaultfd"),
        VmTunableSpec("user_reserve_kbytes"),
        VmTunableSpec("vfs_cache_pressure"),
        VmTunableSpec("want_old_faultaround_pte"),
        VmTunableSpec("watermark_boost_factor"),
        VmTunableSpec("watermark_scale_factor"),
    )

    private const val TCP_CONGESTION = "/proc/sys/net/ipv4/tcp_congestion_control"
    private const val TCP_AVAIL_CONGESTION = "/proc/sys/net/ipv4/tcp_available_congestion_control"

    private const val PREF_CPU_APPLY_ON_BOOT = "km_cpu_apply_on_boot"
    private const val PREF_GPU_APPLY_ON_BOOT = "km_gpu_apply_on_boot"
    private const val PREF_IO_APPLY_ON_BOOT = "km_io_apply_on_boot"
    private const val PREF_VM_APPLY_ON_BOOT = "km_vm_apply_on_boot"
    private const val PREF_TCP_APPLY_ON_BOOT = "km_tcp_apply_on_boot"
    private const val PREF_CPU_EFF_GOV = "km_cpu_eff_governor"
    private const val PREF_CPU_PERF_GOV = "km_cpu_perf_governor"
    private const val PREF_CPU_EFF_MIN = "km_cpu_eff_min"
    private const val PREF_CPU_EFF_MAX = "km_cpu_eff_max"
    private const val PREF_CPU_PERF_MIN = "km_cpu_perf_min"
    private const val PREF_CPU_PERF_MAX = "km_cpu_perf_max"
    private const val PREF_GPU_GOV = "km_gpu_governor"
    private const val PREF_GPU_MIN = "km_gpu_min_freq"
    private const val PREF_GPU_MAX = "km_gpu_max_freq"
    private const val PREF_IO_SCHED_PREFIX = "km_io_sched_"
    private const val PREF_IO_RA_PREFIX = "km_io_ra_"
    private const val PREF_ZRAM_ENABLED = "km_zram_enabled"
    private const val PREF_ZRAM_SIZE_MIB = "km_zram_size_mib"
    private const val PREF_ZRAM_SIZE_BYTES = "km_zram_size_bytes"
    private const val PREF_ZRAM_ALGO = "km_zram_algo"
    private const val PREF_VM_TUNABLE_PREFIX = "km_vm_tunable_"
    private const val PREF_TCP_ALGO = "km_tcp_congestion"

    private const val PROP_PREFIX = "persist.sys.kernel."
    private const val PROP_ZRAM_ENABLED = "${PROP_PREFIX}zram_enabled"
    private const val PROP_ZRAM_SIZE = "${PROP_PREFIX}zram_size"
    private const val PROP_ZRAM_ALGO = "${PROP_PREFIX}zram_algo"
    private const val PROP_ZRAM_APPLY = "${PROP_PREFIX}zram_apply"
    private const val PROP_TCP_CONGESTION = "${PROP_PREFIX}tcp_congestion_control"

    private val WHITESPACE_REGEX = Regex("\\s+")
    val READ_AHEAD_OPTIONS = listOf(128, 256, 512, 1024, 2048)

    private fun setProp(key: String, value: String): Boolean {
        return try {
            SystemProperties.set(key, value)
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    fun getAvailableGpuGovernors(): List<String> {
        val raw = readNode(GPU_AVAIL_GOVERNORS) ?: return emptyList()
        return raw.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
    }

    fun getCurrentGpuGovernor(): String {
        return readNode(GPU_GOVERNOR) ?: ""
    }

    fun setGpuGovernor(governor: String): Boolean {
        if (governor.isEmpty()) return false
        return FileUtils.writeLine(GPU_GOVERNOR, governor)
    }

    fun getAvailableGpuFrequencies(): List<String> {
        val raw = readNode(GPU_AVAIL_FREQS) ?: return emptyList()
        return raw.split(WHITESPACE_REGEX)
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedBy { it.toLongOrNull() ?: 0L }
    }

    fun getCurrentGpuMinFreq(): String {
        return readNode(GPU_MIN_FREQ) ?: getAvailableGpuFrequencies().firstOrNull().orEmpty()
    }

    fun getCurrentGpuMaxFreq(): String {
        return readNode(GPU_MAX_FREQ) ?: getAvailableGpuFrequencies().lastOrNull().orEmpty()
    }

    fun setGpuFrequencyRange(minFreq: String, maxFreq: String) {
        if (minFreq.isEmpty() || maxFreq.isEmpty()) return
        val maxWritten = FileUtils.writeLine(GPU_MAX_FREQ, maxFreq)
        FileUtils.writeLine(GPU_MIN_FREQ, minFreq)
        if (!maxWritten) {
            FileUtils.writeLine(GPU_MAX_FREQ, maxFreq)
        }
    }

    fun resetGpuToDefaults() {
        val govs = getAvailableGpuGovernors()
        val defaultGov = if (govs.contains(DEFAULT_GPU_GOVERNOR)) {
            DEFAULT_GPU_GOVERNOR
        } else {
            govs.firstOrNull().orEmpty()
        }
        if (defaultGov.isNotEmpty()) {
            setGpuGovernor(defaultGov)
        }
        val freqs = getAvailableGpuFrequencies()
        if (freqs.isNotEmpty()) {
            setGpuFrequencyRange(freqs.first(), freqs.last())
        }
    }

    fun formatGpuMhz(rawFreq: String?): String {
        val raw = rawFreq?.trim()?.toLongOrNull() ?: return "N/A"
        if (raw <= 0L) return "N/A"
        val mhz = when {
            raw > 10_000_000L -> raw / 1_000_000L
            raw > 10_000L -> raw / 1_000L
            else -> raw
        }
        return "$mhz MHz"
    }

    private val IO_BLOCK_DEVICES = listOf("sda", "sdb", "sdc", "sdd", "sde", "sdf")

    private fun getBlockDevices(): List<File> {
        val blockDir = File("/sys/block")
        return IO_BLOCK_DEVICES
            .map { File(blockDir, it) }
            .filter { File(it, "queue/scheduler").exists() || File(it, "queue/read_ahead_kb").exists() }
    }

    fun readAllIoDevices(): List<IoDeviceState> {
        return getBlockDevices().map { dev ->
            val rawSched = readNode(File(dev, "queue/scheduler").absolutePath).orEmpty()
            val tokens = rawSched.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
            val schedulers = tokens.map { it.removePrefix("[").removeSuffix("]") }
            val current = tokens
                .firstOrNull { it.startsWith("[") && it.endsWith("]") }
                ?.removePrefix("[")?.removeSuffix("]")
                ?: schedulers.firstOrNull().orEmpty()
            val readAhead = readNode(File(dev, "queue/read_ahead_kb").absolutePath)?.toIntOrNull()
            IoDeviceState(
                name = dev.name,
                schedulers = schedulers,
                currentScheduler = current,
                readAheadKb = readAhead,
            )
        }
    }

    fun setIoScheduler(device: String, scheduler: String): Boolean {
        if (device !in IO_BLOCK_DEVICES || scheduler.isEmpty()) return false
        val path = "/sys/block/$device/queue/scheduler"
        return FileUtils.isFileWritable(path) && FileUtils.writeLine(path, scheduler)
    }

    fun setReadAheadKb(device: String, kb: Int): Boolean {
        if (device !in IO_BLOCK_DEVICES || kb <= 0) return false
        val path = "/sys/block/$device/queue/read_ahead_kb"
        return FileUtils.isFileWritable(path) && FileUtils.writeLine(path, kb.toString())
    }

    fun resetIoDefaults() {
        for (dev in getBlockDevices()) {
            setReadAheadKb(dev.name, 128)
        }
    }

    fun isZramPresent(): Boolean = File(ZRAM_DISKSIZE).exists()

    fun isZramWritable(): Boolean = isZramPresent()

    fun isZramEnabled(): Boolean {
        val swaps = try {
            val f = File(PROC_SWAPS)
            if (f.canRead()) f.readText() else null
        } catch (_: IOException) {
            null
        }
        if (swaps != null) {
            return swaps.contains("zram0")
        }
        return (getZramSizeMiB() ?: 0) > 0
    }

    fun getZramSizeBytes(): Long? = readNode(ZRAM_DISKSIZE)?.toLongOrNull()

    fun getZramSizeMiB(): Int? {
        val bytes = getZramSizeBytes() ?: return null
        return (bytes / BYTES_PER_MIB).toInt()
    }

    fun getAvailableZramAlgorithms(): List<String> {
        val raw = readNode(ZRAM_COMP_ALGO) ?: return emptyList()
        return raw.split(WHITESPACE_REGEX)
            .map { it.removePrefix("[").removeSuffix("]") }
            .filter { it.isNotEmpty() }
    }

    fun getCurrentZramAlgorithm(): String {
        val raw = readNode(ZRAM_COMP_ALGO) ?: return ""
        val bracketed = raw.split(WHITESPACE_REGEX)
            .firstOrNull { it.startsWith("[") && it.endsWith("]") }
        return bracketed?.removePrefix("[")?.removeSuffix("]")
            ?: raw.split(WHITESPACE_REGEX).firstOrNull().orEmpty()
    }

    fun setZramState(enabled: Boolean, fallbackSizeMiB: Int, algo: String): Boolean {
        val fallbackBytes = if (fallbackSizeMiB > 0) fallbackSizeMiB.toLong() * BYTES_PER_MIB else 2048L * BYTES_PER_MIB
        return setZramStateBytes(enabled, fallbackBytes, algo)
    }

    fun setZramStateBytes(enabled: Boolean, fallbackSizeBytes: Long, algo: String): Boolean {
        if (!isZramPresent()) return false
        val targetBytes = alignZramBytes(if (fallbackSizeBytes > 0L) fallbackSizeBytes else 2048L * BYTES_PER_MIB)
        setProp(PROP_ZRAM_ENABLED, if (enabled) "1" else "0")
        if (enabled) {
            setProp(PROP_ZRAM_SIZE, targetBytes.toString())
            if (algo.isNotEmpty()) setProp(PROP_ZRAM_ALGO, algo)
        }
        setProp(PROP_ZRAM_APPLY, "0")
        return setProp(PROP_ZRAM_APPLY, "1")
    }

    fun reconfigureZramBytes(sizeBytes: Long, algo: String): Boolean {
        val aligned = alignZramBytes(sizeBytes)
        if (!isZramPresent() || aligned <= 0L) return false
        setProp(PROP_ZRAM_ENABLED, "1")
        setProp(PROP_ZRAM_SIZE, aligned.toString())
        if (algo.isNotEmpty()) setProp(PROP_ZRAM_ALGO, algo)
        setProp(PROP_ZRAM_APPLY, "0")
        return setProp(PROP_ZRAM_APPLY, "1")
    }

    fun alignZramBytes(bytes: Long): Long {
        if (bytes <= 0L) return 0L
        return ((bytes + 2048L) / 4096L) * 4096L
    }

    fun readAllVmTunables(): List<VmTunableItem> {
        val list = ArrayList<VmTunableItem>(VM_TUNABLES.size)
        for (spec in VM_TUNABLES) {
            val value = readNode("$VM_BASE/${spec.key}") ?: continue
            list.add(VmTunableItem(spec = spec, value = value, writable = true))
        }
        return list
    }

    fun writeVmTunable(key: String, value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return false
        return setProp("$PROP_PREFIX$key", trimmed)
    }

    fun getAvailableTcpAlgorithms(): List<String> {
        val raw = readNode(TCP_AVAIL_CONGESTION) ?: return emptyList()
        return raw.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
    }

    fun getCurrentTcpAlgorithm(): String {
        return readNode(TCP_CONGESTION) ?: ""
    }

    fun setTcpAlgorithm(algo: String): Boolean {
        if (algo.isEmpty()) return false
        return setProp(PROP_TCP_CONGESTION, algo)
    }

    fun isTcpWritable(): Boolean = getAvailableTcpAlgorithms().isNotEmpty()

    fun isCpuApplyOnBoot(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_CPU_APPLY_ON_BOOT, false)

    fun setCpuApplyOnBoot(context: Context, enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(PREF_CPU_APPLY_ON_BOOT, enabled).apply()
    }

    fun isGpuApplyOnBoot(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_GPU_APPLY_ON_BOOT, false)

    fun setGpuApplyOnBoot(context: Context, enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(PREF_GPU_APPLY_ON_BOOT, enabled).apply()
    }

    fun isIoApplyOnBoot(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_IO_APPLY_ON_BOOT, false)

    fun setIoApplyOnBoot(context: Context, enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(PREF_IO_APPLY_ON_BOOT, enabled).apply()
    }

    fun isVmApplyOnBoot(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_VM_APPLY_ON_BOOT, false)

    fun setVmApplyOnBoot(context: Context, enabled: Boolean) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().putBoolean(PREF_VM_APPLY_ON_BOOT, enabled).apply()
        if (!enabled) {
            setProp(PROP_ZRAM_ENABLED, "")
            setProp(PROP_ZRAM_SIZE, "")
            setProp(PROP_ZRAM_ALGO, "")
            setProp(PROP_ZRAM_APPLY, "0")
            for (spec in VM_TUNABLES) {
                setProp("$PROP_PREFIX${spec.key}", "")
            }
        }
    }

    fun isTcpApplyOnBoot(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_TCP_APPLY_ON_BOOT, false)

    fun setTcpApplyOnBoot(context: Context, enabled: Boolean) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(PREF_TCP_APPLY_ON_BOOT, enabled).apply()
        if (!enabled) {
            setProp(PROP_TCP_CONGESTION, "")
        }
    }

    fun saveCpuSettings(
        context: Context,
        effGovernor: String,
        perfGovernor: String,
        effMin: String,
        effMax: String,
        perfMin: String,
        perfMax: String,
    ) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(PREF_CPU_EFF_GOV, effGovernor)
            .putString(PREF_CPU_PERF_GOV, perfGovernor)
            .putString(PREF_CPU_EFF_MIN, effMin)
            .putString(PREF_CPU_EFF_MAX, effMax)
            .putString(PREF_CPU_PERF_MIN, perfMin)
            .putString(PREF_CPU_PERF_MAX, perfMax)
            .apply()
    }

    fun clearCpuSettings(context: Context) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .remove(PREF_CPU_EFF_GOV)
            .remove(PREF_CPU_PERF_GOV)
            .remove(PREF_CPU_EFF_MIN)
            .remove(PREF_CPU_EFF_MAX)
            .remove(PREF_CPU_PERF_MIN)
            .remove(PREF_CPU_PERF_MAX)
            .apply()
    }

    fun saveGpuSettings(context: Context, governor: String, minFreq: String, maxFreq: String) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(PREF_GPU_GOV, governor)
            .putString(PREF_GPU_MIN, minFreq)
            .putString(PREF_GPU_MAX, maxFreq)
            .apply()
    }

    fun clearGpuSettings(context: Context) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .remove(PREF_GPU_GOV)
            .remove(PREF_GPU_MIN)
            .remove(PREF_GPU_MAX)
            .apply()
    }

    fun saveIoDeviceSettings(context: Context, device: String, scheduler: String?, readAheadKb: Int?) {
        val editor = PreferenceManager.getDefaultSharedPreferences(context).edit()
        if (!scheduler.isNullOrEmpty()) editor.putString("$PREF_IO_SCHED_PREFIX$device", scheduler)
        if (readAheadKb != null) editor.putInt("$PREF_IO_RA_PREFIX$device", readAheadKb)
        editor.apply()
    }

    fun clearIoSettings(context: Context) {
        val editor = PreferenceManager.getDefaultSharedPreferences(context).edit()
        for (dev in IO_BLOCK_DEVICES) {
            editor.remove("$PREF_IO_SCHED_PREFIX$dev")
            editor.remove("$PREF_IO_RA_PREFIX$dev")
        }
        editor.apply()
    }

    fun saveZramSettingsBytes(context: Context, enabled: Boolean, sizeBytes: Long, algo: String) {
        val editor = PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(PREF_ZRAM_ENABLED, enabled)
        if (sizeBytes > 0L) {
            editor.putLong(PREF_ZRAM_SIZE_BYTES, sizeBytes)
            editor.putInt(PREF_ZRAM_SIZE_MIB, (sizeBytes / BYTES_PER_MIB).toInt())
        }
        if (algo.isNotEmpty()) editor.putString(PREF_ZRAM_ALGO, algo)
        editor.apply()
    }

    fun saveVmTunable(context: Context, key: String, value: String) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString("$PREF_VM_TUNABLE_PREFIX$key", value.trim())
            .apply()
    }

    fun saveTcpSettings(context: Context, algo: String) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(PREF_TCP_ALGO, algo)
            .apply()
    }

    @JvmStatic
    fun restoreOnBoot(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)

        if (prefs.getBoolean(PREF_CPU_APPLY_ON_BOOT, false)) {
            val cpuUtils = KernelManagerUtils()
            prefs.getString(PREF_CPU_EFF_GOV, null)?.takeIf { it.isNotEmpty() }?.let {
                cpuUtils.setGovernor(KernelManagerUtils.EFFICIENCY_CLUSTER, it)
            }
            prefs.getString(PREF_CPU_PERF_GOV, null)?.takeIf { it.isNotEmpty() }?.let {
                cpuUtils.setGovernor(KernelManagerUtils.PERFORMANCE_CLUSTER, it)
            }
            val effMin = prefs.getString(PREF_CPU_EFF_MIN, null)
            val effMax = prefs.getString(PREF_CPU_EFF_MAX, null)
            if (!effMin.isNullOrEmpty() && !effMax.isNullOrEmpty()) {
                cpuUtils.setEfficiencyClusterFrequency(effMin, effMax)
            }
            val perfMin = prefs.getString(PREF_CPU_PERF_MIN, null)
            val perfMax = prefs.getString(PREF_CPU_PERF_MAX, null)
            if (!perfMin.isNullOrEmpty() && !perfMax.isNullOrEmpty()) {
                cpuUtils.setPerformanceClusterFrequency(perfMin, perfMax)
            }
        }

        if (prefs.getBoolean(PREF_GPU_APPLY_ON_BOOT, false)) {
            prefs.getString(PREF_GPU_GOV, null)?.takeIf { it.isNotEmpty() }?.let {
                setGpuGovernor(it)
            }
            val gpuMin = prefs.getString(PREF_GPU_MIN, null)
            val gpuMax = prefs.getString(PREF_GPU_MAX, null)
            if (!gpuMin.isNullOrEmpty() && !gpuMax.isNullOrEmpty()) {
                setGpuFrequencyRange(gpuMin, gpuMax)
            }
        }

        if (prefs.getBoolean(PREF_IO_APPLY_ON_BOOT, false)) {
            for (dev in IO_BLOCK_DEVICES) {
                prefs.getString("$PREF_IO_SCHED_PREFIX$dev", null)?.takeIf { it.isNotEmpty() }?.let {
                    setIoScheduler(dev, it)
                }
                val raKey = "$PREF_IO_RA_PREFIX$dev"
                if (prefs.contains(raKey)) {
                    setReadAheadKb(dev, prefs.getInt(raKey, 128))
                }
            }
        }

        if (prefs.getBoolean(PREF_VM_APPLY_ON_BOOT, false)) {
            if (prefs.contains(PREF_ZRAM_ENABLED)) {
                val enabled = prefs.getBoolean(PREF_ZRAM_ENABLED, true)
                val savedBytes = prefs.getLong(PREF_ZRAM_SIZE_BYTES, 0L)
                val sizeBytes = when {
                    savedBytes > 0L -> savedBytes
                    prefs.contains(PREF_ZRAM_SIZE_MIB) ->
                        prefs.getInt(PREF_ZRAM_SIZE_MIB, 2048).toLong() * BYTES_PER_MIB
                    else -> getZramSizeBytes() ?: (2048L * BYTES_PER_MIB)
                }
                val algo = prefs.getString(PREF_ZRAM_ALGO, null) ?: getCurrentZramAlgorithm()
                setZramStateBytes(enabled, sizeBytes, algo)
            }
            for (spec in VM_TUNABLES) {
                val saved = prefs.getString("$PREF_VM_TUNABLE_PREFIX${spec.key}", null)
                if (!saved.isNullOrEmpty()) {
                    writeVmTunable(spec.key, saved)
                }
            }
        }

        if (prefs.getBoolean(PREF_TCP_APPLY_ON_BOOT, false)) {
            prefs.getString(PREF_TCP_ALGO, null)?.takeIf { it.isNotEmpty() }?.let {
                setTcpAlgorithm(it)
            }
        }
    }

    private fun readNode(path: String): String? =
        FileUtils.readOneLine(path)?.trim()?.takeIf { it.isNotEmpty() }
}
