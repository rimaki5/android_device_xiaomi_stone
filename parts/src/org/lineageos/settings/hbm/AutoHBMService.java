/*
 * Copyright (C) 2016 The OmniROM Project
 * Copyright (C) 2022 The Evolution X Project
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

package org.lineageos.settings.hbm;

import android.app.KeyguardManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import androidx.preference.PreferenceManager;

import org.lineageos.settings.display.DcDimmingTileService;
import org.lineageos.settings.utils.FileUtils;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class AutoHBMService extends Service {

    private volatile boolean mAutoHBMActive = false;
    private volatile float mCurrentLux = 0f;
    private volatile float mLuxThreshold = 20000f;
    private volatile long mTimeToDisableHbm = 1L;
    private volatile int mSavedBrightness = -1;
    private boolean mDisableScheduled = false;
    private boolean mSensorRegistered = false;
    private ExecutorService mExecutorService;
    private Handler mHandler;

    private SensorManager mSensorManager;
    private Sensor mLightSensor;
    private KeyguardManager mKeyguardManager;

    private SharedPreferences mSharedPrefs;

    private final SharedPreferences.OnSharedPreferenceChangeListener mPrefsListener =
            (prefs, key) -> {
                if (HBMUtils.KEY_AUTO_HBM_THRESHOLD.equals(key)) {
                    mLuxThreshold = readLuxThreshold();
                } else if (HBMUtils.KEY_HBM_DISABLE_TIME.equals(key)) {
                    mTimeToDisableHbm = readTimeToDisableHBM();
                }
            };

    private float readLuxThreshold() {
        try {
            return Float.parseFloat(
                    mSharedPrefs.getString(HBMUtils.KEY_AUTO_HBM_THRESHOLD, "20000"));
        } catch (NumberFormatException e) {
            return 20000f;
        }
    }

    private long readTimeToDisableHBM() {
        try {
            return Long.parseLong(
                    mSharedPrefs.getString(HBMUtils.KEY_HBM_DISABLE_TIME, "1"));
        } catch (NumberFormatException e) {
            return 1L;
        }
    }

    private final Runnable mDisableHbmRunnable = () -> {
        mDisableScheduled = false;
        if (mAutoHBMActive && mCurrentLux < mLuxThreshold) {
            mAutoHBMActive = false;
            if (!mSharedPrefs.getBoolean(HBMUtils.KEY_HBM, false)) {
                submit(() -> enableHBM(false));
            }
        }
    };

    public void activateLightSensorRead() {
        submit(() -> {
            if (mSensorRegistered) {
                return;
            }
            mSensorManager = (SensorManager) getApplicationContext().getSystemService(Context.SENSOR_SERVICE);
            if (mSensorManager != null) {
                mLightSensor = mSensorManager.getDefaultSensor(Sensor.TYPE_LIGHT);
                if (mLightSensor != null) {
                    mSensorRegistered = mSensorManager.registerListener(
                            mSensorEventListener, mLightSensor, SensorManager.SENSOR_DELAY_NORMAL);
                }
            }
        });
    }

    public void deactivateLightSensorRead(boolean allowSysfsDisable) {
        if (mHandler != null) {
            mHandler.removeCallbacks(mDisableHbmRunnable);
        }
        mDisableScheduled = false;
        submit(() -> {
            if (mSensorManager != null && mSensorRegistered) {
                mSensorManager.unregisterListener(mSensorEventListener);
                mSensorRegistered = false;
            }
            mAutoHBMActive = false;
            // Do NOT write to HBM sysfs while screen is off/suspending — writing to
            // DRM/DSI panel nodes during suspend can wedge the display until reboot.
            if (allowSysfsDisable && HBMUtils.isInteractive(this)
                    && !mSharedPrefs.getBoolean(HBMUtils.KEY_HBM, false)
                    && isCurrentlyEnabled()) {
                enableHBM(false);
            }
        });
    }

    private void enableHBM(boolean enable) {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm == null || !pm.isInteractive()) {
            return;
        }
        String node = HBMUtils.getHbmNode();
        if (!FileUtils.isFileWritable(node)) {
            return;
        }
        if (enable) {
            if (mSavedBrightness < 0) {
                mSavedBrightness = Settings.System.getInt(
                        getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1);
            }
            FileUtils.writeLine(node, "1");
            if (FileUtils.isFileWritable(HBMUtils.BACKLIGHT_NODE)) {
                FileUtils.writeLine(HBMUtils.BACKLIGHT_NODE, "2047");
            }
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 255);
        } else {
            FileUtils.writeLine(node, "0");
            if (mSavedBrightness >= 0) {
                Settings.System.putInt(
                        getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, mSavedBrightness);
                mSavedBrightness = -1;
            }
        }
    }

    private boolean isCurrentlyEnabled() {
        return FileUtils.getFileValueAsBoolean(HBMUtils.getHbmNode(), false);
    }

    private SensorEventListener mSensorEventListener = new SensorEventListener() {

        @Override
        public void onSensorChanged(SensorEvent event) {
            float lux = event.values[0];
            mCurrentLux = lux;
            boolean keyguardShowing = mKeyguardManager != null && mKeyguardManager.isKeyguardLocked();
            float luxThreshold = mLuxThreshold;
            long timeToDisableHBM = mTimeToDisableHbm;
            boolean dcDimmingEnabled = mSharedPrefs.getBoolean(DcDimmingTileService.DC_DIMMING_ENABLE_KEY, false);
            boolean manualHbmEnabled = mSharedPrefs.getBoolean(HBMUtils.KEY_HBM, false);

            if (lux > luxThreshold) {
                if (mDisableScheduled) {
                    mHandler.removeCallbacks(mDisableHbmRunnable);
                    mDisableScheduled = false;
                }
                if (!mAutoHBMActive && !keyguardShowing && !dcDimmingEnabled && !manualHbmEnabled) {
                    mAutoHBMActive = true;
                    submit(() -> {
                        if (HBMUtils.isInteractive(AutoHBMService.this) && !isCurrentlyEnabled()) {
                            enableHBM(true);
                        }
                    });
                }
            } else if (lux < luxThreshold) {
                if (mAutoHBMActive && !mDisableScheduled) {
                    mDisableScheduled = true;
                    mHandler.postDelayed(mDisableHbmRunnable, timeToDisableHBM * 1000L);
                }
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private BroadcastReceiver mScreenStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                activateLightSensorRead();
            } else if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                deactivateLightSensorRead(false);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        mHandler = new Handler(Looper.getMainLooper());
        mExecutorService = Executors.newSingleThreadExecutor();
        mKeyguardManager = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        IntentFilter screenStateFilter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        screenStateFilter.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(mScreenStateReceiver, screenStateFilter, Context.RECEIVER_NOT_EXPORTED);
        mSharedPrefs = PreferenceManager.getDefaultSharedPreferences(getApplicationContext());
        mLuxThreshold = readLuxThreshold();
        mTimeToDisableHbm = readTimeToDisableHBM();
        mSharedPrefs.registerOnSharedPreferenceChangeListener(mPrefsListener);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null && pm.isInteractive()) {
            activateLightSensorRead();
        }
    }

    private Future<?> submit(Runnable runnable) {
        if (mExecutorService == null || mExecutorService.isShutdown()) {
            return null;
        }
        return mExecutorService.submit(runnable);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (mHandler != null) {
            mHandler.removeCallbacksAndMessages(null);
        }
        mDisableScheduled = false;
        if (mSharedPrefs != null) {
            mSharedPrefs.unregisterOnSharedPreferenceChangeListener(mPrefsListener);
        }
        try {
            unregisterReceiver(mScreenStateReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        deactivateLightSensorRead(true);
        HBMUtils.onServiceDestroyed();
        if (mExecutorService != null) {
            mExecutorService.shutdown();
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
