/*
 * Copyright (C) 2025 KamiKaonashi
 *               2026 The LineageOS Project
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

package org.lineageos.settings.fastcharge;

import android.content.Context;

import androidx.preference.PreferenceManager;

import org.lineageos.settings.charging.ChargingUtils;
import org.lineageos.settings.utils.FileUtils;

public class FastChargeUtils {

    public static final String FORCE_FAST_CHARGE_NODE = "/sys/kernel/fast_charge/force_fast_charge";
    public static final String PREF_FORCE_FAST_CHARGE = "force_fast_charge";

    private final ChargingUtils mChargingUtils;

    public FastChargeUtils(Context context) {
        mChargingUtils = ChargingUtils.getInstance(context);
    }

    public boolean isBypassChargeEnabled() {
        return mChargingUtils.isBypassChargingEnabled();
    }

    public void enableBypassCharge(boolean enable) {
        mChargingUtils.setBypassChargingEnabled(enable);
        ChargingUtils.checkService(mChargingUtils.getContext());
    }

    public boolean isBypassChargeSupported() {
        return mChargingUtils.isBypassModeSupported();
    }

    public static boolean isForceFastChargeSupported() {
        return FileUtils.fileExists(FORCE_FAST_CHARGE_NODE);
    }

    public static boolean isForceFastChargeEnabled(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(PREF_FORCE_FAST_CHARGE, true);
    }

    public static boolean setForceFastChargeEnabled(Context context, boolean enable) {
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putBoolean(PREF_FORCE_FAST_CHARGE, enable)
                .apply();
        return FileUtils.writeLine(FORCE_FAST_CHARGE_NODE, enable ? "1" : "0");
    }
}
