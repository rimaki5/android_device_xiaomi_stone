/*
 * Copyright (C) 2018,2020 The LineageOS Project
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

package org.lineageos.settings.dirac;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;

import androidx.preference.PreferenceManager;

import java.util.List;

public class DiracUtils {

    private static final String TAG = "DiracUtils";
    public static final String PREF_DIRAC_ENABLE = "dirac_enable";
    public static final String PREF_DIRAC_HIFI = "dirac_hifi_pref";
    public static final String PREF_SCENARIO = "scenario_selection";
    public static final String PREF_HEADSET = "dirac_headset_pref";
    public static final String PREF_PRESET = "dirac_preset_pref";

    private static DiracUtils mInstance;
    private DiracSound mDiracSound;
    private MediaSessionManager mMediaSessionManager;
    private Handler mHandler = new Handler(Looper.getMainLooper());
    private Context mContext;

    public DiracUtils(Context context) {
        mContext = context;
        mMediaSessionManager = (MediaSessionManager) mContext.getSystemService(Context.MEDIA_SESSION_SERVICE);
        mDiracSound = new DiracSound(0, 0);
    }

    public static synchronized DiracUtils getInstance(Context context) {
        if (mInstance == null) {
            mInstance = new DiracUtils(context.getApplicationContext());
        }

        return mInstance;
    }

    public void release() {
        if (mDiracSound != null) {
            mDiracSound.release();
            mDiracSound = null;
        }
        mInstance = null;
    }

    private void triggerPlayPause(MediaController controller) {
        long when = SystemClock.uptimeMillis();
        final KeyEvent evDownPause = new KeyEvent(when, when, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0);
        final KeyEvent evUpPause = KeyEvent.changeAction(evDownPause, KeyEvent.ACTION_UP);
        final KeyEvent evDownPlay = new KeyEvent(when, when, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0);
        final KeyEvent evUpPlay = KeyEvent.changeAction(evDownPlay, KeyEvent.ACTION_UP);
        mHandler.post(new Runnable() {
            @Override
            public void run() {
                controller.dispatchMediaButtonEvent(evDownPause);
            }
        });
        mHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                controller.dispatchMediaButtonEvent(evUpPause);
            }
        }, 20);
        mHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                controller.dispatchMediaButtonEvent(evDownPlay);
            }
        }, 1000);
        mHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                controller.dispatchMediaButtonEvent(evUpPlay);
            }
        }, 1020);
    }

    private int getMediaControllerPlaybackState(MediaController controller) {
        if (controller != null) {
            final PlaybackState playbackState = controller.getPlaybackState();
            if (playbackState != null) {
                return playbackState.getState();
            }
        }
        return PlaybackState.STATE_NONE;
    }

    private void refreshPlaybackIfNecessary() {
        if (mMediaSessionManager == null) return;

        final List<MediaController> sessions
                = mMediaSessionManager.getActiveSessionsForUser(
                null, UserHandle.ALL);
        for (MediaController aController : sessions) {
            if (PlaybackState.STATE_PLAYING ==
                    getMediaControllerPlaybackState(aController)) {
                triggerPlayPause(aController);
                break;
            }
        }
    }

    public void setEnabled(boolean enable) {
        if (mDiracSound == null) return;
        try {
            mDiracSound.setEnabled(enable);
            mDiracSound.setMusic(enable ? 1 : 0);
            if (enable) {
                refreshPlaybackIfNecessary();
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "Failed to set Dirac enabled=" + enable, e);
        }
    }

    public boolean isDiracEnabled() {
        if (mDiracSound == null) return false;
        try {
            return mDiracSound.getMusic() == 1;
        } catch (RuntimeException e) {
            Log.e(TAG, "Failed to query Dirac enabled state", e);
            return false;
        }
    }

    public void setLevel(String preset) {
        if (mDiracSound == null || preset == null) return;
        String[] level = preset.split("\\s*,\\s*");
        try {
            for (int band = 0; band < level.length; band++) {
                mDiracSound.setLevel(band, Float.parseFloat(level[band]));
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "Failed to set Dirac EQ preset", e);
        }
    }

    public void setHeadsetType(int paramInt) {
        if (mDiracSound == null) return;
        try {
            mDiracSound.setHeadsetType(paramInt);
        } catch (RuntimeException e) {
            Log.e(TAG, "Failed to set Dirac headset type", e);
        }
    }

    public boolean getHifiMode() {
        AudioManager audioManager = mContext.getSystemService(AudioManager.class);
        if (audioManager == null) return false;
        String params = audioManager.getParameters("hifi_mode");
        return params != null && params.contains("true");
    }

    public void setHifiMode(int paramInt) {
        AudioManager audioManager = mContext.getSystemService(AudioManager.class);
        if (audioManager != null) {
            audioManager.setParameters("hifi_mode=" + (paramInt == 1));
        }
        if (mDiracSound == null) return;
        try {
            mDiracSound.setHifiMode(paramInt);
        } catch (RuntimeException e) {
            Log.e(TAG, "Failed to set Dirac HiFi mode", e);
        }
    }

    public void setScenario(int sceneInt) {
        if (mDiracSound == null) return;
        try {
            mDiracSound.setScenario(sceneInt);
        } catch (RuntimeException e) {
            Log.e(TAG, "Failed to set Dirac scenario", e);
        }
    }

    public void restoreOnBoot(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        boolean enabled = prefs.getBoolean(PREF_DIRAC_ENABLE, false);
        boolean hifi = prefs.getBoolean(PREF_DIRAC_HIFI, false);
        String scene = prefs.getString(PREF_SCENARIO, "4");
        String headset = prefs.getString(PREF_HEADSET, "0");
        String preset = prefs.getString(PREF_PRESET, "0,0,0,0,0,0,0");

        setEnabled(enabled);
        if (!enabled) {
            setHifiMode(0);
            return;
        }
        try {
            setScenario(Integer.parseInt(scene));
        } catch (NumberFormatException ignored) {
        }
        if (hifi) {
            setHifiMode(1);
        } else {
            setHifiMode(0);
            try {
                setHeadsetType(Integer.parseInt(headset));
            } catch (NumberFormatException ignored) {
            }
            setLevel(preset);
        }
    }
}
