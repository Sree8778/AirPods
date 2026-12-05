package dev.podbridge.service

import android.app.PendingIntent
import android.content.Intent
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.podbridge.data.PodRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Quick Settings tile: one tap to bring your AirPods to this phone from your iPad / laptop. */
class ConnectTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartListening() = refresh()

    override fun onClick() {
        val s = PodRepository.state.value
        if (s.controlChannelConnected && s.movedToMac == null && s.ownsConnection != false) {
            refresh() // already here
            return
        }
        qsTile?.apply { state = Tile.STATE_ACTIVE; subtitle = "Connecting…"; updateTile() }
        scope.launch {
            val ok = Switcher.useOnThisPhone(this@ConnectTileService)
            if (!ok) {
                // Android refused a background connect: open Bluetooth settings for a one-tap connect.
                val pi = PendingIntent.getActivity(
                    this@ConnectTileService, 0,
                    Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE,
                )
                startActivityAndCollapse(pi)
            }
            delay(4000)
            refresh()
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val s = PodRepository.state.value
        val here = s.controlChannelConnected && s.movedToMac == null
        tile.state = if (here) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = when {
            here -> "On this phone"
            PodService.inStandby || s.movedToMac != null -> "On another device"
            else -> "Tap to connect"
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
