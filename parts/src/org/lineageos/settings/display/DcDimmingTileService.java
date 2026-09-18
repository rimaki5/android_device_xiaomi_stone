/*
 * Copyright (C) 2018 The OmniROM Project
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 *
 */

package org.lineageos.settings.display;

import android.content.ComponentName;
import android.content.SharedPreferences;
import android.content.SharedPreferences.Editor;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import androidx.preference.PreferenceManager;

import org.lineageos.settings.hbm.HBMModeTileService;
import org.lineageos.settings.hbm.HBMUtils;
import org.lineageos.settings.utils.FileUtils;

public class DcDimmingTileService extends TileService {

    public static final String DC_DIMMING_ENABLE_KEY = DcDimmingUtils.DC_DIMMING_ENABLE_KEY;

    private void updateUI(boolean enabled) {
        final Tile tile = getQsTile();
        if (tile != null) {
            if (!FileUtils.fileExists(DcDimmingUtils.DC_DIMMING_NODE)) {
                tile.setState(Tile.STATE_UNAVAILABLE);
            } else {
                tile.setState(enabled ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            }
            tile.updateTile();
        }
    }

    private void disableHBM() {
        FileUtils.writeLine(HBMUtils.getHbmNode(), "0");
        SharedPreferences sharedPrefs = PreferenceManager.getDefaultSharedPreferences(this);
        Editor editor = sharedPrefs.edit();
        editor.putBoolean(HBMUtils.KEY_HBM, false);
        editor.apply();
        TileService.requestListeningState(this,
                new ComponentName(this, HBMModeTileService.class));
    }

    @Override
    public void onStartListening() {
        super.onStartListening();
        SharedPreferences sharedPrefs = PreferenceManager.getDefaultSharedPreferences(this);
        updateUI(sharedPrefs.getBoolean(DC_DIMMING_ENABLE_KEY, false));
    }

    @Override
    public void onClick() {
        super.onClick();
        if (!FileUtils.fileExists(DcDimmingUtils.DC_DIMMING_NODE)) {
            updateUI(false);
            return;
        }
        SharedPreferences sharedPrefs = PreferenceManager.getDefaultSharedPreferences(this);
        final boolean enabled = !(sharedPrefs.getBoolean(DC_DIMMING_ENABLE_KEY, false));
        if (!FileUtils.writeLine(DcDimmingUtils.DC_DIMMING_NODE, enabled ? "1" : "0")) {
            return;
        }
        if (enabled) {
            disableHBM();
        }
        sharedPrefs.edit().putBoolean(DC_DIMMING_ENABLE_KEY, enabled).apply();
        updateUI(enabled);
    }
}
