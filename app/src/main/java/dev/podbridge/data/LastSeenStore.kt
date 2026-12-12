package dev.podbridge.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class SeenReason { PUT_AWAY, LEFT_BEHIND, DISCONNECTED, WHILE_CONNECTED, MOVED_TO_OTHER_DEVICE }

data class LastSeen(
    val timeMillis: Long,
    val deviceName: String,
    val latitude: Double?,
    val longitude: Double?,
    val accuracyMeters: Float?,
    val address: String? = null,
    val reason: SeenReason = SeenReason.DISCONNECTED,
) {
    val hasLocation get() = latitude != null && longitude != null
}

/**
 * Our stand-in for Find My's "last known location": where the phone was when the AirPods were last
 * with it. Updated periodically while connected, and on every disconnect.
 */
class LastSeenStore private constructor(context: Context, address: String?) {
    private val prefs = context.getSharedPreferences(dev.podbridge.data.Profiles.prefsName("last_seen", address), Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<LastSeen>> = _entries

    /** Most recent entry that actually has a location. */
    val latestWithLocation: LastSeen? get() = _entries.value.firstOrNull { it.hasLocation }

    fun add(entry: LastSeen) {
        // While connected we refresh a single "live" entry instead of growing the history.
        val base = _entries.value.let { list ->
            if (list.firstOrNull()?.reason == SeenReason.WHILE_CONNECTED) list.drop(1) else list
        }
        save((listOf(entry) + base).take(MAX))
    }

    fun clear() = save(emptyList())

    private fun save(list: List<LastSeen>) {
        _entries.value = list
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("t", e.timeMillis)
                put("n", e.deviceName)
                e.latitude?.let { put("lat", it) }
                e.longitude?.let { put("lon", it) }
                e.accuracyMeters?.let { put("acc", it.toDouble()) }
                e.address?.let { put("addr", it) }
                put("r", e.reason.name)
            })
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    private fun load(): List<LastSeen> = try {
        val arr = JSONArray(prefs.getString(KEY, "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LastSeen(
                timeMillis = o.getLong("t"),
                deviceName = o.optString("n", "AirPods"),
                latitude = if (o.has("lat")) o.getDouble("lat") else null,
                longitude = if (o.has("lon")) o.getDouble("lon") else null,
                accuracyMeters = if (o.has("acc")) o.getDouble("acc").toFloat() else null,
                address = o.optString("addr").takeIf { it.isNotBlank() },
                reason = runCatching { SeenReason.valueOf(o.optString("r")) }.getOrDefault(SeenReason.DISCONNECTED),
            )
        }
    } catch (_: Exception) { emptyList() }

    companion object {
        private const val KEY = "entries"
        private const val MAX = 30
        private val instances = java.util.concurrent.ConcurrentHashMap<String, LastSeenStore>()

        /** Last-seen history for the current pair of AirPods (see Profiles). */
        fun get(context: Context): LastSeenStore {
            Profiles.init(context)
            val address = Profiles.current.value
            return instances.getOrPut(address ?: "") { LastSeenStore(context.applicationContext, address) }
        }
    }
}
