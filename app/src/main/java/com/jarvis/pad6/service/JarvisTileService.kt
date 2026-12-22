package com.jarvis.pad6.service

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.jarvis.pad6.JarvisApp
import com.jarvis.pad6.MainActivity

class JarvisTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val container = (applicationContext as? JarvisApp)?.container ?: return
        val next = !container.isServiceRunning.value
        if (next) {
            container.setAlwaysOnEnabled(true)
            val openApp = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_TRIGGER_LISTEN, true)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching {
                    startActivityAndCollapse(
                        android.app.PendingIntent.getActivity(
                            this,
                            0,
                            openApp,
                            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(openApp)
            }
        } else {
            container.setAlwaysOnEnabled(false)
            ContextCompat.startForegroundService(
                this,
                Intent(this, JarvisForegroundService::class.java).apply {
                    action = JarvisForegroundService.ACTION_STOP
                }
            )
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val active = (applicationContext as? JarvisApp)?.container?.isServiceRunning?.value == true
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "JARVIS"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (active) "Always On" else "Standby"
        }
        tile.updateTile()
    }

    companion object {
        const val EXTRA_TRIGGER_LISTEN = "jarvis_trigger_listen"
    }
}
