package org.lineageos.settings.dirac;

import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.util.Log;

import androidx.preference.PreferenceManager;

import org.lineageos.settings.R;

public class DiracTileService extends TileService {

    private static final String TAG = "DiracTileService";
    private DiracUtils mDiracUtils;

    private DiracUtils getDiracUtils() {
        if (mDiracUtils == null) {
            try {
                mDiracUtils = DiracUtils.getInstance(getApplicationContext());
            } catch (Exception e) {
                Log.d(TAG, "Dirac is not present in system");
                mDiracUtils = null;
            }
        }
        return mDiracUtils;
    }

    @Override
    public void onStartListening() {
        DiracUtils utils = getDiracUtils();

        Tile tile = getQsTile();
        if (tile != null) {
            tile.setIcon(Icon.createWithResource(this, R.drawable.ic_qs_dirac));
            tile.setLabel(getString(R.string.dirac_title));
            if (utils == null) {
                tile.setState(Tile.STATE_UNAVAILABLE);
            } else if (utils.isDiracEnabled()) {
                tile.setState(Tile.STATE_ACTIVE);
            } else {
                tile.setState(Tile.STATE_INACTIVE);
            }
            tile.updateTile();
        }
        super.onStartListening();
    }

    @Override
    public void onClick() {
        DiracUtils utils = getDiracUtils();
        if (utils == null) return;
        Tile tile = getQsTile();
        if (tile != null) {
            boolean newState = !utils.isDiracEnabled();
            utils.setEnabled(newState);
            SharedPreferences.Editor editor = PreferenceManager
                    .getDefaultSharedPreferences(this).edit();
            editor.putBoolean(DiracUtils.PREF_DIRAC_ENABLE, newState);
            if (!newState) {
                utils.setHifiMode(0);
                editor.putBoolean(DiracUtils.PREF_DIRAC_HIFI, false);
            }
            editor.apply();
            tile.setState(newState ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            tile.updateTile();
        }
    }
}