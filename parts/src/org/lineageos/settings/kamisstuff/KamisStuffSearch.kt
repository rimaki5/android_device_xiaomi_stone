package org.lineageos.settings.kamisstuff

import android.content.Context
import org.lineageos.settings.R
import org.lineageos.settings.about.AboutActivity
import org.lineageos.settings.about.LicensesActivity
import org.lineageos.settings.charging.SmartChargingSettingsActivity
import org.lineageos.settings.dirac.DiracActivity
import org.lineageos.settings.display.DcDimmingSettingsActivity
import org.lineageos.settings.display.DisplayColorActivity
import org.lineageos.settings.hbm.HBMActivity
import org.lineageos.settings.kcal.KcalSettingsActivity
import org.lineageos.settings.kernelmanager.CpuSettingsActivity
import org.lineageos.settings.kernelmanager.GpuSettingsActivity
import org.lineageos.settings.kernelmanager.KernelManagerActivity
import org.lineageos.settings.kernelmanager.MemorySettingsActivity
import org.lineageos.settings.refreshrate.RefreshActivity
import org.lineageos.settings.resolution.ResolutionActivity
import org.lineageos.settings.resolution.SystemResolutionActivity
import org.lineageos.settings.speaker.ClearSpeakerActivity
import org.lineageos.settings.thermal.ThermalActivity
import org.lineageos.settings.touch.TouchFeatureActivity
import org.lineageos.settings.useless.UselessActivity
import org.lineageos.settings.utils.FeatureAvailability
import org.lineageos.settings.utils.LocaleHelper

sealed class SearchAction {
    data class OpenActivity(val activityClass: Class<*>) : SearchAction()
    data object OpenLanguageDialog : SearchAction()
    data object ToggleFpsInfo : SearchAction()
    data object ToggleHighTouchPolling : SearchAction()
    data object ToggleDt2w : SearchAction()
}

data class SearchEntry(
    val id: String,
    val title: String,
    val summary: String,
    val category: String,
    val keywords: List<String>,
    val action: SearchAction,
)

fun buildSearchCatalog(
    context: Context,
    avail: FeatureAvailability.Snapshot,
    currentLocaleTag: String,
): List<SearchEntry> = buildList {
    val displayCat = context.getString(R.string.tab_display)
    val audioCat = context.getString(R.string.tab_audio)
    val systemCat = context.getString(R.string.tab_system)
    val aboutCat = context.getString(R.string.about_title)

    add(
        SearchEntry(
            id = "refresh_rate",
            title = context.getString(R.string.refresh_title),
            summary = context.getString(R.string.refresh_summary),
            category = displayCat,
            keywords = listOf("refresh", "hz", "60hz", "120hz", "fps", "rate", "per-app"),
            action = SearchAction.OpenActivity(RefreshActivity::class.java),
        ),
    )

    add(
        SearchEntry(
            id = "per_app_resolution",
            title = context.getString(R.string.upscale_title),
            summary = context.getString(R.string.upscale_summary),
            category = displayCat,
            keywords = listOf("resolution", "upscale", "480p", "540p", "720p", "1080p", "1.5k", "per-app", "scale"),
            action = SearchAction.OpenActivity(ResolutionActivity::class.java),
        ),
    )

    if (avail.kcal) {
        val kcalTitle = context.getString(R.string.advanced_settings_kcal)
        add(
            SearchEntry(
                id = "kcal",
                title = kcalTitle,
                summary = context.getString(R.string.kcal_summary),
                category = displayCat,
                keywords = listOf("kcal", "color", "calibration", "rgb", "red", "green", "blue", "saturation", "contrast", "hue", "temperature"),
                action = SearchAction.OpenActivity(KcalSettingsActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "kcal_grayscale",
                title = context.getString(R.string.grayscale),
                summary = kcalTitle,
                category = displayCat,
                keywords = listOf("grayscale", "monochrome", "black and white", "kcal", "color"),
                action = SearchAction.OpenActivity(KcalSettingsActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "kcal_presets",
                title = context.getString(R.string.kcal_presets),
                summary = kcalTitle,
                category = displayCat,
                keywords = listOf("kcal", "preset", "presets", "amoled", "triluminous", "rgb", "color"),
                action = SearchAction.OpenActivity(KcalSettingsActivity::class.java),
            ),
        )
    }

    if (avail.displayColor) {
        add(
            SearchEntry(
                id = "display_color",
                title = context.getString(R.string.display_color_title),
                summary = context.getString(R.string.display_color_summary),
                category = displayCat,
                keywords = listOf("color", "profile", "vivid", "saturated", "standard", "p3", "srgb", "displayfeature", "gamut"),
                action = SearchAction.OpenActivity(DisplayColorActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "display_color_aod",
                title = context.getString(R.string.display_color_aod_standard_title),
                summary = context.getString(R.string.display_color_aod_standard_summary),
                category = displayCat,
                keywords = listOf("aod", "always on display", "standard", "black", "glow", "amoled"),
                action = SearchAction.OpenActivity(DisplayColorActivity::class.java),
            ),
        )
    }

    add(
        SearchEntry(
            id = "system_resolution",
            title = context.getString(R.string.system_resolution_title),
            summary = context.getString(R.string.system_resolution_summary_setting),
            category = displayCat,
            keywords = listOf("resolution", "system", "dpi", "480p", "540p", "720p", "1080p", "1.5k", "screen"),
            action = SearchAction.OpenActivity(SystemResolutionActivity::class.java),
        ),
    )

    if (avail.fpsInfo) {
        add(
            SearchEntry(
                id = "fps_info",
                title = context.getString(R.string.fps_info_title),
                summary = context.getString(R.string.fps_info_summary),
                category = displayCat,
                keywords = listOf("fps", "overlay", "frames", "counter", "monitor", "rate"),
                action = SearchAction.ToggleFpsInfo,
            ),
        )
    }

    if (avail.highTouchPolling) {
        add(
            SearchEntry(
                id = "high_touch_polling",
                title = context.getString(R.string.high_touch_polling_title),
                summary = context.getString(R.string.high_touch_polling_summary),
                category = displayCat,
                keywords = listOf("touch", "polling", "htsr", "response", "gaming", "hz", "rate"),
                action = SearchAction.ToggleHighTouchPolling,
            ),
        )
    }

    if (avail.touchFeature) {
        add(
            SearchEntry(
                id = "touch_feature",
                title = context.getString(R.string.touch_feature_title),
                summary = context.getString(R.string.touch_feature_summary),
                category = displayCat,
                keywords = listOf("touch", "gaming", "sensitivity", "stability", "tolerance", "edge", "mistouch"),
                action = SearchAction.OpenActivity(TouchFeatureActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "touch_game_mode",
                title = context.getString(R.string.touch_feature_game_mode_title),
                summary = context.getString(R.string.touch_feature_summary),
                category = displayCat,
                keywords = listOf("game", "touch", "gaming", "mode", "tuning"),
                action = SearchAction.OpenActivity(TouchFeatureActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "touch_sensitivity",
                title = context.getString(R.string.touch_feature_sensitivity_title),
                summary = context.getString(R.string.touch_feature_sensitivity_summary),
                category = displayCat,
                keywords = listOf("touch", "sensitivity", "swipe", "tap", "response"),
                action = SearchAction.OpenActivity(TouchFeatureActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "touch_edge_filter",
                title = context.getString(R.string.touch_feature_edge_filter_title),
                summary = context.getString(R.string.touch_feature_edge_filter_summary),
                category = displayCat,
                keywords = listOf("edge", "mistouch", "rejection", "filter", "accidental", "touch"),
                action = SearchAction.OpenActivity(TouchFeatureActivity::class.java),
            ),
        )
    }

    if (avail.dt2w) {
        add(
            SearchEntry(
                id = "dt2w",
                title = context.getString(R.string.dt2w_enable_title),
                summary = context.getString(R.string.dt2w_enable_summary),
                category = displayCat,
                keywords = listOf("dt2w", "double tap", "wake", "gesture", "screen", "tap"),
                action = SearchAction.ToggleDt2w,
            ),
        )
    }

    if (avail.dcDimming) {
        add(
            SearchEntry(
                id = "dc_dimming",
                title = context.getString(R.string.dc_dimming_enable_title),
                summary = context.getString(R.string.dc_dimming_enable_summary),
                category = displayCat,
                keywords = listOf("dc", "dimming", "flicker", "pwm", "eye", "oled", "brightness"),
                action = SearchAction.OpenActivity(DcDimmingSettingsActivity::class.java),
            ),
        )
    }

    if (avail.hbm) {
        add(
            SearchEntry(
                id = "hbm",
                title = context.getString(R.string.hbm_fragment_title),
                summary = context.getString(R.string.hbm_fragment_summary),
                category = displayCat,
                keywords = listOf("hbm", "brightness", "sunlight", "peak", "luminance", "outdoor"),
                action = SearchAction.OpenActivity(HBMActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "auto_hbm",
                title = context.getString(R.string.auto_hbm_title),
                summary = context.getString(R.string.auto_hbm_summary),
                category = displayCat,
                keywords = listOf("auto hbm", "automatic", "lux", "threshold", "sunlight", "brightness"),
                action = SearchAction.OpenActivity(HBMActivity::class.java),
            ),
        )
    }

    if (avail.dirac) {
        val diracTitle = context.getString(R.string.dirac_title)
        add(
            SearchEntry(
                id = "dirac",
                title = diracTitle,
                summary = context.getString(R.string.dirac_summary),
                category = audioCat,
                keywords = listOf("dirac", "sound", "audio", "equalizer", "eq", "headset", "headphones", "bass", "scene"),
                action = SearchAction.OpenActivity(DiracActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "dirac_hifi",
                title = context.getString(R.string.dirac_hifi_title),
                summary = context.getString(R.string.dirac_hifi_summary),
                category = audioCat,
                keywords = listOf("hifi", "hi-fi", "dirac", "dac", "audio", "lossless", "noise"),
                action = SearchAction.OpenActivity(DiracActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "dirac_preset",
                title = context.getString(R.string.dirac_preset_title),
                summary = diracTitle,
                category = audioCat,
                keywords = listOf("dirac", "preset", "equalizer", "eq", "rock", "jazz", "pop", "bass", "treble"),
                action = SearchAction.OpenActivity(DiracActivity::class.java),
            ),
        )
    }

    add(
        SearchEntry(
            id = "clear_speaker",
            title = context.getString(R.string.clear_speaker_title),
            summary = context.getString(R.string.clear_speaker_summary),
            category = audioCat,
            keywords = listOf("speaker", "clear", "dust", "water", "clean", "audio"),
            action = SearchAction.OpenActivity(ClearSpeakerActivity::class.java),
        ),
    )

    if (avail.thermal) {
        add(
            SearchEntry(
                id = "thermal",
                title = context.getString(R.string.thermal_title),
                summary = context.getString(R.string.thermal_summary),
                category = systemCat,
                keywords = listOf("thermal", "profile", "performance", "gaming", "benchmark", "heat", "temperature", "per-app"),
                action = SearchAction.OpenActivity(ThermalActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "thermal_global",
                title = context.getString(R.string.thermal_global_title),
                summary = context.getString(R.string.thermal_global_summary),
                category = systemCat,
                keywords = listOf("thermal", "global", "baseline", "default", "gaming", "performance"),
                action = SearchAction.OpenActivity(ThermalActivity::class.java),
            ),
        )
    }

    if (avail.chargingControl) {
        add(
            SearchEntry(
                id = "charging_control",
                title = context.getString(R.string.charging_control_title),
                summary = context.getString(R.string.charging_control_mode_limit_summary),
                category = systemCat,
                keywords = listOf("charging", "battery", "limit", "smart", "charge", "power", "fast", "turbo", "bypass"),
                action = SearchAction.OpenActivity(SmartChargingSettingsActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "bypass_charging",
                title = context.getString(R.string.fastcharge_bypass_title),
                summary = context.getString(R.string.fastcharge_bypass_summary),
                category = systemCat,
                keywords = listOf("bypass", "charging", "direct", "charger", "battery", "gaming", "wear"),
                action = SearchAction.OpenActivity(SmartChargingSettingsActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "charging_limit",
                title = context.getString(R.string.charging_control_limit_title),
                summary = context.getString(R.string.charging_control_limit_summary),
                category = systemCat,
                keywords = listOf("charge", "limit", "percentage", "battery", "stop", "cap"),
                action = SearchAction.OpenActivity(SmartChargingSettingsActivity::class.java),
            ),
        )
    }

    if (avail.kernelManager) {
        add(
            SearchEntry(
                id = "kernel_manager",
                title = context.getString(R.string.kernel_manager_title),
                summary = context.getString(R.string.kernel_manager_summary),
                category = systemCat,
                keywords = listOf("kernel", "manager", "monitor", "sysmon", "cpu", "gpu", "memory", "ram", "zram", "battery"),
                action = SearchAction.OpenActivity(KernelManagerActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "kernel_cpu",
                title = context.getString(R.string.sysmon_section_cpu_settings),
                summary = context.getString(R.string.cpu_governor_title),
                category = systemCat,
                keywords = listOf("cpu", "governor", "frequency", "freq", "cluster", "efficiency", "performance", "clock"),
                action = SearchAction.OpenActivity(CpuSettingsActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "kernel_gpu",
                title = context.getString(R.string.sysmon_section_gpu_settings),
                summary = context.getString(R.string.sysmon_gpu_governor),
                category = systemCat,
                keywords = listOf("gpu", "governor", "frequency", "freq", "adreno", "graphics", "opengl"),
                action = SearchAction.OpenActivity(GpuSettingsActivity::class.java),
            ),
        )
        add(
            SearchEntry(
                id = "kernel_memory",
                title = context.getString(R.string.sysmon_section_memory_settings),
                summary = "${context.getString(R.string.sysmon_zram_section)}, ${context.getString(R.string.sysmon_io_scheduler)}, ${context.getString(R.string.sysmon_tcp_congestion)}",
                category = systemCat,
                keywords = listOf("memory", "zram", "io", "scheduler", "read-ahead", "vm", "virtual memory", "tcp", "congestion", "bbr", "swap", "ram"),
                action = SearchAction.OpenActivity(MemorySettingsActivity::class.java),
            ),
        )
    }

    add(
        SearchEntry(
            id = "useless_mode",
            title = context.getString(R.string.useless_mode_title),
            summary = context.getString(R.string.useless_mode_summary),
            category = systemCat,
            keywords = listOf("useless", "easter egg", "fun", "vibrate", "flicker"),
            action = SearchAction.OpenActivity(UselessActivity::class.java),
        ),
    )

    add(
        SearchEntry(
            id = "app_language",
            title = context.getString(R.string.app_language_title),
            summary = LocaleHelper.getDisplayLabel(context, currentLocaleTag),
            category = systemCat,
            keywords = listOf("language", "locale", "translation", "english", "chinese", "indonesian", "russian"),
            action = SearchAction.OpenLanguageDialog,
        ),
    )

    add(
        SearchEntry(
            id = "about",
            title = aboutCat,
            summary = context.getString(R.string.about_app_title),
            category = aboutCat,
            keywords = listOf("about", "xiaomiparts", "maintainer", "device", "specs", "source", "github", "telegram"),
            action = SearchAction.OpenActivity(AboutActivity::class.java),
        ),
    )

    add(
        SearchEntry(
            id = "third_party_licenses",
            title = context.getString(R.string.about_third_party_licenses),
            summary = context.getString(R.string.about_license_title),
            category = aboutCat,
            keywords = listOf("license", "licenses", "open source", "third-party", "apache", "mit", "miuix"),
            action = SearchAction.OpenActivity(LicensesActivity::class.java),
        ),
    )
}

private fun matchTier(text: String, query: String): Int {
    if (text.isEmpty()) return Int.MAX_VALUE
    if (text == query) return 0
    if (text.startsWith(query)) return 1
    var searchFrom = 0
    while (true) {
        val idx = text.indexOf(query, searchFrom)
        if (idx < 0) break
        if (idx == 0 || !text[idx - 1].isLetterOrDigit()) return 2
        searchFrom = idx + 1
    }
    if (text.contains(query)) return 3
    return Int.MAX_VALUE
}

private fun scoreEntry(entry: SearchEntry, query: String): Int {
    var bestTier = Int.MAX_VALUE
    var bestField = Int.MAX_VALUE

    fun consider(tier: Int, field: Int) {
        if (tier < bestTier || (tier == bestTier && field < bestField)) {
            bestTier = tier
            bestField = field
        }
    }

    consider(matchTier(entry.title.lowercase(), query), 0)
    for (kw in entry.keywords) {
        consider(matchTier(kw.lowercase(), query), 1)
    }
    consider(matchTier(entry.summary.lowercase(), query), 2)
    consider(matchTier(entry.category.lowercase(), query), 3)

    return if (bestTier == Int.MAX_VALUE) Int.MAX_VALUE else bestTier * 10 + bestField
}

fun filterSearchEntries(
    query: String,
    catalog: List<SearchEntry>,
): List<SearchEntry> {
    if (query.isBlank()) return emptyList()
    val normalized = query.trim().lowercase()
    return catalog
        .mapNotNull { entry ->
            val score = scoreEntry(entry, normalized)
            if (score == Int.MAX_VALUE) null else entry to score
        }
        .sortedBy { it.second }
        .map { it.first }
}
