package dev.podbridge.service

import dev.podbridge.data.features

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.podbridge.data.PodRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Quick Settings tile: tap to cycle Noise Cancellation → Transparency → Adaptive. */
class NoiseModeTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartListening() = refresh()

    override fun onClick() {
        val s = PodRepository.state.value
        if (!s.controlChannelConnected) return
        scope.launch {
            PodRepository.nextMode(s.listeningMode)?.let { PodRepository.setListeningMode(it) }
            refresh()
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val s = PodRepository.state.value
        if (s.controlChannelConnected && !s.features.noiseControl) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.subtitle = "No noise control"   // e.g. AirPods 4 without ANC
        } else if (s.controlChannelConnected) {
            tile.state = if (s.listeningMode == dev.podbridge.protocol.ListeningMode.OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            tile.subtitle = s.listeningMode?.label ?: "Connected"
        } else {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.subtitle = if (s.bluetoothConnected) "No control channel" else "Not connected"
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
