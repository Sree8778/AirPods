package dev.podbridge.wear

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

/** Latest AirPods state received from the phone (persisted so tiles/complications can read it any time). */
data class PodsState(
    val connected: Boolean = false,
    val name: String = "AirPods",
    val left: Int = -1, val right: Int = -1, val case: Int = -1,
    val leftCharging: Boolean = false, val rightCharging: Boolean = false,
    val mode: String = "unknown",
    val time: Long = 0L,
    /** The connected AirPods have a heart-rate sensor (AirPods Pro 3). */
    val heartRate: Boolean = false,
    /** Noise modes the connected model supports (empty = no noise control); null = not told yet. */
    val modes: List<String>? = null,
) {
    /** The name without the owner: "Alex’s AirPods Pro" → "AirPods Pro", so it fits a watch screen. */
    val shortName: String get() {
        val cut = Regex("^.+?['’]s\\s+").find(name)?.value
        val rest = if (cut != null) name.removePrefix(cut).trim() else name
        return rest.ifBlank { name }
    }

    /** Lowest earbud level, for the complication. */
    val budLevel: Int get() = listOf(left, right).filter { it >= 0 }.minOrNull() ?: -1
}

object WatchStore {
    private const val PREFS = "pods_state"
    private val _state = MutableStateFlow(PodsState())
    val state: StateFlow<PodsState> = _state
    private var loaded = false

    fun get(context: Context): PodsState {
        if (!loaded) {
            loaded = true
            val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            _state.value = PodsState(
                connected = sp.getBoolean("connected", false), name = (sp.getString("name", null) ?: "AirPods"),
                left = sp.getInt("left", -1), right = sp.getInt("right", -1), case = sp.getInt("case", -1),
                leftCharging = sp.getBoolean("lc", false), rightCharging = sp.getBoolean("rc", false),
                mode = (sp.getString("mode", null) ?: "unknown"), time = sp.getLong("time", 0L),
                heartRate = sp.getBoolean("hr", false),
                modes = sp.getString("modes", null)?.split(",")?.filter { it.isNotBlank() },
            )
        }
        return _state.value
    }

    fun set(context: Context, s: PodsState) {
        _state.value = s
        loaded = true
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("connected", s.connected).putString("name", s.name)
            .putInt("left", s.left).putInt("right", s.right).putInt("case", s.case)
            .putBoolean("lc", s.leftCharging).putBoolean("rc", s.rightCharging)
            .putString("mode", s.mode).putLong("time", s.time).putBoolean("hr", s.heartRate).putString("modes", s.modes?.joinToString(",")).apply()
        refreshSurfaces(context)
    }

    /** Ask the system to redraw our tile and complications. */
    fun refreshSurfaces(context: Context) {
        try {
            TileService.getUpdater(context).requestUpdate(PodTileService::class.java)
            ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, PodComplicationService::class.java)).requestUpdateAll()
        } catch (e: Exception) {
            Log.w("WatchStore", "refresh failed", e)
        }
    }
}

/** Sends a command to PodBridge on the phone. */
object PhoneLink {
    const val COMMAND_PATH = "/podbridge/cmd"

    suspend fun send(context: Context, command: String): Boolean = try {
        val nodes = Wearable.getNodeClient(context).connectedNodes.await()
        nodes.forEach { Wearable.getMessageClient(context).sendMessage(it.id, COMMAND_PATH, command.toByteArray()).await() }
        nodes.isNotEmpty()
    } catch (e: Exception) {
        Log.w("PhoneLink", "send failed", e)
        false
    }

    /** Optimistically show the new mode right away; the phone confirms with the next state update. */
    fun setModeLocally(context: Context, mode: String) {
        WatchStore.set(context, WatchStore.get(context).copy(mode = mode))
    }
}

/** Live heart rate streamed from the phone while the watch's heart-rate view is open. */
object WatchHeart {
    const val PATH = "/podbridge/hr"
    data class Reading(val bpm: Int = -1, val status: String = "IDLE")
    private val _reading = MutableStateFlow(Reading())
    val reading: StateFlow<Reading> = _reading
    fun update(bpm: Int, status: String) { _reading.value = Reading(bpm, status) }
    fun clear() { _reading.value = Reading() }
}

/** Receives state updates from the phone. */
class WatchListener : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        events.forEach { e ->
            if (e.type != DataEvent.TYPE_CHANGED) return@forEach
            if (e.dataItem.uri.path == WatchHeart.PATH) {
                val m = DataMapItem.fromDataItem(e.dataItem).dataMap
                WatchHeart.update(m.getInt("bpm", -1), m.getString("status") ?: "IDLE")
                return@forEach
            }
            if (e.dataItem.uri.path != "/podbridge/state") return@forEach
            val m = DataMapItem.fromDataItem(e.dataItem).dataMap
            WatchStore.set(
                this,
                PodsState(
                    connected = m.getBoolean("connected"), name = m.getString("name") ?: "AirPods",
                    left = m.getInt("left", -1), right = m.getInt("right", -1), case = m.getInt("case", -1),
                    leftCharging = m.getBoolean("leftCharging"), rightCharging = m.getBoolean("rightCharging"),
                    mode = m.getString("mode") ?: "unknown", time = m.getLong("time"),
                    heartRate = m.getBoolean("hr", false),
                    modes = m.getString("modes")?.split(",")?.filter { it.isNotBlank() },
                ),
            )
        }
    }
}
