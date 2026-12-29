package com.luo.motion

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class MotionTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = if (MotionService.isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = if (MotionService.isRunning) "Luo Motion ON" else "Luo Motion"
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_FROM_QUICK_TILE, true)
        startActivityAndCollapse(intent)
    }
}
