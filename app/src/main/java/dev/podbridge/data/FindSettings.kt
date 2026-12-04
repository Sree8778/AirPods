package dev.podbridge.data

import android.content.Context
import android.location.Location
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class TrustedPlace(val name: String, val latitude: Double, val longitude: Double) {
    fun contains(lat: Double, lon: Double): Boolean {
        val out = FloatArray(1)
        Location.distanceBetween(latitude, longitude, lat, lon, out)
        return out[0] <= RADIUS_METERS
    }
    companion object { const val RADIUS_METERS = 150f }
}

data class FindConfig(
    val notifyWhenLeftBehind: Boolean = true,
    val trustedPlaces: List<TrustedPlace> = emptyList(),
    /** Play Sound was requested while disconnected; play as soon as the AirPods reconnect. */
    val soundPending: Boolean = false,
    /** BLE model id of the user's AirPods, so Find Nearby can ignore other people's. */
    val modelId: Int? = null,
)

/** Settings for the Find My features (iPhone-style "Notify When Left Behind", "Notify Me, Except At"). */
class FindSettings private constructor(context: Context) {
    private val sp = context.getSharedPreferences("find", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(read())
    val config: StateFlow<FindConfig> = _config
    val value get() = _config.value

    fun update(block: (FindConfig) -> FindConfig) {
        val c = block(_config.value)
        val places = JSONArray().apply {
            c.trustedPlaces.forEach { put(JSONObject().put("n", it.name).put("lat", it.latitude).put("lon", it.longitude)) }
        }
        sp.edit()
            .putBoolean("notify", c.notifyWhenLeftBehind)
            .putString("places", places.toString())
            .putBoolean("soundPending", c.soundPending)
            .apply { if (c.modelId != null) putInt("model", c.modelId) else remove("model") }
            .apply()
        _config.value = c
    }

    private fun read(): FindConfig {
        val places = try {
            val arr = JSONArray(sp.getString("places", "[]"))
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TrustedPlace(o.getString("n"), o.getDouble("lat"), o.getDouble("lon"))
            }
        } catch (_: Exception) { emptyList() }
        return FindConfig(
            notifyWhenLeftBehind = sp.getBoolean("notify", true),
            trustedPlaces = places,
            soundPending = sp.getBoolean("soundPending", false),
            modelId = if (sp.contains("model")) sp.getInt("model", 0) else null,
        )
    }

    companion object {
        @Volatile private var instance: FindSettings? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: FindSettings(context.applicationContext).also { instance = it }
        }
    }
}
