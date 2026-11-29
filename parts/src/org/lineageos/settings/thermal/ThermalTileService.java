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

package org.lineageos.settings.thermal;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import org.lineageos.settings.R;

public class ThermalTileService extends TileService {

    private static final int[] PROFILE_LABEL_RES = {
        R.string.thermal_default,
        R.string.thermal_benchmark,
        R.string.thermal_browser,
        R.string.thermal_camera,
        R.string.thermal_dialer,
        R.string.thermal_gaming,
        R.string.thermal_navigation,
        R.string.thermal_streaming,
        R.string.thermal_video,
    };

    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile tile = getQsTile();
        if (tile != null) {
            ThermalUtils utils = new ThermalUtils(this);
            int globalState = utils.getGlobalState();
            tile.setIcon(Icon.createWithResource(this, R.drawable.ic_thermal));
            tile.setLabel(getString(R.string.thermal_title));
            if (globalState >= 0 && globalState < PROFILE_LABEL_RES.length) {
                tile.setSubtitle(getString(PROFILE_LABEL_RES[globalState]));
                tile.setState(Tile.STATE_ACTIVE);
            } else {
                tile.setSubtitle(getString(R.string.thermal_global_per_app));
                tile.setState(Tile.STATE_INACTIVE);
            }
            tile.updateTile();
        }
    }

    @Override
    public void onClick() {
        Intent intent = new Intent(this, ThermalActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        startActivityAndCollapse(pendingIntent);
    }
}
