package dev.podbridge.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class LastSeen(
    val timeMillis: Long,
    val deviceName: String,
    val latitude: Double?,
    val longitude: Double?,
    val accuracyMeters: Float?,
)

/** Our stand-in for Find My: where and when the AirPods last disconnected from this phone. */
class LastSeenStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("last_seen", Context.MODE_PRIVATE)
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<LastSeen>> = _entries

    fun add(entry: LastSeen) {
        val list = (listOf(entry) + _entries.value).take(MAX)
        _entries.value = list
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("t", e.timeMillis)
                put("n", e.deviceName)
                e.latitude?.let { put("lat", it) }
                e.longitude?.let { put("lon", it) }
                e.accuracyMeters?.let { put("acc", it.toDouble()) }
            })
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    fun clear() {
        _entries.value = emptyList()
        prefs.edit().remove(KEY).apply()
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
            )
        }
    } catch (_: Exception) { emptyList() }

    companion object {
        private const val KEY = "entries"
        private const val MAX = 20
        @Volatile private var instance: LastSeenStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: LastSeenStore(context.applicationContext).also { instance = it }
        }
    }
}
