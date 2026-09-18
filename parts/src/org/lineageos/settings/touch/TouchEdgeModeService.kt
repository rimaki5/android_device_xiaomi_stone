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

package org.lineageos.settings.touch

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.Surface
import org.lineageos.settings.utils.FileUtils

/**
 * Mirrors Xiaomi's `sys.tp.grip_enable` -> `fts_edge_mode` (reg 0x8C) behavior on AOSP.
 *
 * Updates FT3519T `fts_edge_mode` whenever display rotation changes:
 * - ROTATION_0 / ROTATION_180 -> 0 (portrait / off)
 * - ROTATION_90               -> 1 (landscape, USB port right)
 * - ROTATION_270              -> 2 (landscape, USB port left)
 */
class TouchEdgeModeService : Service() {

    private var displayManager: DisplayManager? = null
    private var lastEdgeMode = -1
    private var screenReceiverRegistered = false

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                updateEdgeMode(force = false)
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (Intent.ACTION_SCREEN_ON == intent.action) {
                updateEdgeMode(force = true)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (!FileUtils.isFileWritable(EDGE_MODE_NODE)) {
            Log.w(TAG, "$EDGE_MODE_NODE is not writable, stopping service")
            stopSelf()
            return
        }

        displayManager = getSystemService(DisplayManager::class.java)
        displayManager?.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))

        val filter = IntentFilter(Intent.ACTION_SCREEN_ON)
        registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        screenReceiverRegistered = true

        updateEdgeMode(force = true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        displayManager?.unregisterDisplayListener(displayListener)
        if (screenReceiverRegistered) {
            unregisterReceiver(screenReceiver)
            screenReceiverRegistered = false
        }
        super.onDestroy()
    }

    private fun updateEdgeMode(force: Boolean) {
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY) ?: return
        val newMode = when (display.rotation) {
            Surface.ROTATION_90 -> 1
            Surface.ROTATION_270 -> 2
            else -> 0
        }

        if (!force && newMode == lastEdgeMode) return

        // FT3519T focaltech_ex_mode.c only accepts 1 or 2 when ts_data->edge_mode == 0,
        // so reset to 0 first when switching directly between landscape orientations (1 <-> 2).
        if (newMode != 0 && lastEdgeMode != 0) {
            FileUtils.writeLine(EDGE_MODE_NODE, "0")
        }

        if (FileUtils.writeLine(EDGE_MODE_NODE, newMode.toString())) {
            lastEdgeMode = newMode
        }
    }

    companion object {
        private const val TAG = "TouchEdgeModeService"
        const val EDGE_MODE_NODE =
            "/sys/devices/platform/soc/4c88000.i2c/i2c-2/2-0038/fts_edge_mode"

        @JvmStatic
        fun startService(context: Context) {
            if (FileUtils.isFileWritable(EDGE_MODE_NODE)) {
                context.startService(Intent(context, TouchEdgeModeService::class.java))
            }
        }
    }
}
