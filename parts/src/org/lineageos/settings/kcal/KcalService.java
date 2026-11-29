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

package org.lineageos.settings.kcal;

import android.app.ActivityTaskManager;
import android.app.IActivityTaskManager;
import android.app.Service;
import android.app.TaskStackListener;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.RemoteException;
import android.provider.Settings;

import org.lineageos.settings.R;
import org.lineageos.settings.utils.FileUtils;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class KcalService extends Service implements KcalController {

    private static final String TAG = "KcalService";
    private static final long RESTORE_DELAY_MS = 800;

    private IActivityTaskManager mActivityTaskManager;
    private Handler mHandler;
    private ExecutorService mExecutor;
    private PowerManager mPowerManager;
    private final AtomicBoolean mRestoreScheduled = new AtomicBoolean(false);

    @Override
    public void onCreate() {
        super.onCreate();
        mHandler = new Handler(Looper.getMainLooper());
        mExecutor = Executors.newSingleThreadExecutor();
        mPowerManager = getSystemService(PowerManager.class);
        try {
            mActivityTaskManager = ActivityTaskManager.getService();
            if (mActivityTaskManager != null) {
                mActivityTaskManager.registerTaskStackListener(mTaskListener);
            }
        } catch (RemoteException ignored) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        try {
            if (mActivityTaskManager != null) {
                mActivityTaskManager.unregisterTaskStackListener(mTaskListener);
            }
        } catch (RemoteException ignored) {
        }
        if (mHandler != null) {
            mHandler.removeCallbacksAndMessages(null);
        }
        if (mExecutor != null) {
            mExecutor.shutdown();
        }
        mRestoreScheduled.set(false);
        super.onDestroy();
    }

    public static void startService(Context context) {
        context.startService(new Intent(context, KcalService.class));
    }

    private void scheduleRestore() {
        if (!mRestoreScheduled.compareAndSet(false, true)) {
            return;
        }
        mHandler.postDelayed(() -> {
            mRestoreScheduled.set(false);
            if (mExecutor != null && !mExecutor.isShutdown()) {
                mExecutor.execute(this::restoreKcal);
            }
        }, RESTORE_DELAY_MS);
    }

    private static void setIfDifferent(String path, int value) {
        String target = Integer.toString(value);
        String current = FileUtils.readOneLine(path);
        if (current != null && target.equals(current.trim())) {
            return;
        }
        FileUtils.setValue(path, target);
    }

    private void restoreKcal() {
        if (mPowerManager == null || !mPowerManager.isInteractive()) {
            return;
        }
        if (Settings.Secure.getInt(getContentResolver(), PREF_SETONBOOT, 0) != 1) {
            return;
        }

        String kcalRed = getString(R.string.config_kcalRedSysNode);
        String kcalGreen = getString(R.string.config_kcalGreenSysNode);
        String kcalBlue = getString(R.string.config_kcalBlueSysNode);
        String kcalSat = getString(R.string.config_kcalSatSysNode);
        String kcalVal = getString(R.string.config_kcalValSysNode);
        String kcalCont = getString(R.string.config_kcalContSysNode);
        String kcalHue = getString(R.string.config_kcalHueSysNode);

        setIfDifferent(kcalRed, Settings.Secure.getInt(getContentResolver(),
                PREF_RED, RED_DEFAULT));
        setIfDifferent(kcalGreen, Settings.Secure.getInt(getContentResolver(),
                PREF_GREEN, GREEN_DEFAULT));
        setIfDifferent(kcalBlue, Settings.Secure.getInt(getContentResolver(),
                PREF_BLUE, BLUE_DEFAULT));
        setIfDifferent(kcalSat, Settings.Secure.getInt(getContentResolver(),
                PREF_GRAYSCALE, 0) == 1 ? 0 :
                        Settings.Secure.getInt(getContentResolver(),
                                PREF_SATURATION, SATURATION_DEFAULT));
        setIfDifferent(kcalVal, Settings.Secure.getInt(getContentResolver(),
                PREF_VALUE, VALUE_DEFAULT));
        setIfDifferent(kcalCont, Settings.Secure.getInt(getContentResolver(),
                PREF_CONTRAST, CONTRAST_DEFAULT));
        setIfDifferent(kcalHue, Settings.Secure.getInt(getContentResolver(),
                PREF_HUE, HUE_DEFAULT));
    }

    private final TaskStackListener mTaskListener = new TaskStackListener() {
        @Override
        public void onTaskStackChanged() {
            scheduleRestore();
        }
    };
}
