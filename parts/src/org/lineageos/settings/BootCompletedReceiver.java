/*
 * Copyright (C) 2015 The CyanogenMod Project
 *               2017-2019 The LineageOS Project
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

package org.lineageos.settings;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.util.Log;

import androidx.preference.PreferenceManager;

import org.lineageos.settings.R;
import org.lineageos.settings.dirac.DiracUtils;
import org.lineageos.settings.display.DcDimmingUtils;
import org.lineageos.settings.display.DisplayColorUtils;
import org.lineageos.settings.fastcharge.FastChargeUtils;
import org.lineageos.settings.fps.FPSInfoService;
import org.lineageos.settings.hbm.HBMUtils;
import org.lineageos.settings.kcal.KcalController;
import org.lineageos.settings.kcal.KcalService;
import org.lineageos.settings.kernelmanager.KernelTuningUtils;
import org.lineageos.settings.preferences.DT2WSwitchPreference;
import org.lineageos.settings.refreshrate.RefreshUtils;
import org.lineageos.settings.resolution.ResolutionUtils;
import org.lineageos.settings.thermal.ThermalUtils;
import org.lineageos.settings.touch.TouchEdgeModeService;
import org.lineageos.settings.touch.TouchFeatureUtils;
import org.lineageos.settings.utils.FeatureAvailability;
import org.lineageos.settings.utils.FileUtils;

public class BootCompletedReceiver extends BroadcastReceiver implements KcalController {
    private static final boolean DEBUG = false;
    private static final String TAG = "XiaomiParts";
    private static final String PREF_DT2W_INITIALIZED = "dt2w_initialized";

    @Override
    public void onReceive(final Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        if (DEBUG)
            Log.d(TAG, "Received boot completed intent");

        if (Settings.Secure.getInt(context.getContentResolver(), PREF_SETONBOOT, 0) == 1) {
            String kcalRed = context.getString(R.string.config_kcalRedSysNode);
            String kcalGreen = context.getString(R.string.config_kcalGreenSysNode);
            String kcalBlue = context.getString(R.string.config_kcalBlueSysNode);
            String kcalSat = context.getString(R.string.config_kcalSatSysNode);
            String kcalVal = context.getString(R.string.config_kcalValSysNode);
            String kcalCont = context.getString(R.string.config_kcalContSysNode);
            String kcalHue = context.getString(R.string.config_kcalHueSysNode);

            FileUtils.setValue(kcalRed, Settings.Secure.getInt(context.getContentResolver(),
                    PREF_RED, RED_DEFAULT));
            FileUtils.setValue(kcalGreen, Settings.Secure.getInt(context.getContentResolver(),
                    PREF_GREEN, GREEN_DEFAULT));
            FileUtils.setValue(kcalBlue, Settings.Secure.getInt(context.getContentResolver(),
                    PREF_BLUE, BLUE_DEFAULT));
            FileUtils.setValue(kcalSat, Settings.Secure.getInt(context.getContentResolver(),
                    PREF_GRAYSCALE, 0) == 1 ? 0 :
                    Settings.Secure.getInt(context.getContentResolver(),
                            PREF_SATURATION, SATURATION_DEFAULT));
            FileUtils.setValue(kcalVal, Settings.Secure.getInt(context.getContentResolver(),
                    PREF_VALUE, VALUE_DEFAULT));
            FileUtils.setValue(kcalCont, Settings.Secure.getInt(context.getContentResolver(),
                    PREF_CONTRAST, CONTRAST_DEFAULT));
            FileUtils.setValue(kcalHue, Settings.Secure.getInt(context.getContentResolver(),
                    PREF_HUE, HUE_DEFAULT));
        }

        // KCAL watchdog — restores KCAL on display mode switch (resolution change, etc.)
        // Screen on/off restore handled by kernel
        if (FileUtils.fileExists(context.getString(R.string.config_kcalRedSysNode))) {
            KcalService.startService(context);
        }

        try {
            DiracUtils.getInstance(context).restoreOnBoot(context);
        } catch (Exception e) {
            Log.d(TAG, "Dirac is not present in system");
        }

        if (FeatureAvailability.INSTANCE.isAvailable(context, FeatureAvailability.Feature.THERMAL)) {
            ThermalUtils.startService(context);
        }
        RefreshUtils.startService(context);
        ResolutionUtils.startService(context);

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);

        if (FileUtils.fileExists(DcDimmingUtils.DC_DIMMING_NODE)) {
            boolean dcDimmingEnabled = prefs.getBoolean(DcDimmingUtils.DC_DIMMING_ENABLE_KEY, false);
            FileUtils.writeLine(DcDimmingUtils.DC_DIMMING_NODE, dcDimmingEnabled ? "1" : "0");
        }

        // Kernel resets HBM on reboot; clear pref without touching HBM sysfs.
        prefs.edit().putBoolean(HBMUtils.KEY_HBM, false).apply();

        HBMUtils.enableService(context);

        if (prefs.getBoolean("fps_info", false)) {
            context.startService(new Intent(context, FPSInfoService.class));
        }

        org.lineageos.settings.charging.ChargingUtils.checkService(context);

        if (FastChargeUtils.isForceFastChargeSupported()) {
            boolean forceFastCharge = FastChargeUtils.isForceFastChargeEnabled(context);
            FileUtils.writeLine(FastChargeUtils.FORCE_FAST_CHARGE_NODE, forceFastCharge ? "1" : "0");
        }

        String touchPollingNode = context.getString(R.string.config_touchPollingSysNode);
        if (FileUtils.isFileWritable(touchPollingNode)) {
            boolean htsrEnabled = prefs.getBoolean("high_touch_polling", false);
            FileUtils.writeLine(touchPollingNode, htsrEnabled ? "1" : "0");
        }

        if (!prefs.getBoolean(PREF_DT2W_INITIALIZED, false)) {
            DT2WSwitchPreference.writeToSysfs(context, false);
            DT2WSwitchPreference.syncSettings(context, false);
            prefs.edit().putBoolean(PREF_DT2W_INITIALIZED, true).apply();
        } else {
            int dt2w = DT2WSwitchPreference.readSetting(context, 0);
            DT2WSwitchPreference.writeToSysfs(context, dt2w == 1);
        }
        DT2WSwitchPreference.registerObserver(context);

        TouchFeatureUtils.restoreOnBoot(context);
        TouchEdgeModeService.startService(context);
        DisplayColorUtils.restoreOnBoot(context);
        KernelTuningUtils.restoreOnBoot(context);
    }
}
