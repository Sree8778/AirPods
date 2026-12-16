package dev.podbridge.eq

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class EqConfig(
    val enabled: Boolean = false,
    val presetId: String = "flat",
    val custom: FloatArray = FloatArray(EqBands.COUNT),
    /** Personal EQ per ear from the listening test (null until taken). */
    val personalLeft: FloatArray? = null,
    val personalRight: FloatArray? = null,
    val personalTakenAt: Long = 0L,
) {
    val hasPersonal get() = personalLeft != null && personalRight != null

    /** Gains to apply as (left, right). */
    fun gains(): Pair<FloatArray, FloatArray> = when (presetId) {
        EqPresets.CUSTOM -> custom to custom
        EqPresets.PERSONAL -> {
            val l = personalLeft
            val r = personalRight
            if (l != null && r != null) l to r else FloatArray(EqBands.COUNT).let { it to it }
        }
        else -> (EqPresets.byId(presetId)?.gains ?: FloatArray(EqBands.COUNT)).let { it to it }
    }

    fun displayName(): String = when (presetId) {
        EqPresets.CUSTOM -> "Custom"
        EqPresets.PERSONAL -> "Personal"
        else -> EqPresets.byId(presetId)?.name ?: "Flat"
    }
}

class EqSettings private constructor(context: Context, address: String?) {
    private val sp = context.getSharedPreferences(dev.podbridge.data.Profiles.prefsName("eq", address), Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(read())
    val config: StateFlow<EqConfig> = _config
    val value get() = _config.value

    fun update(block: (EqConfig) -> EqConfig) {
        val c = block(_config.value)
        val o = JSONObject()
            .put("enabled", c.enabled)
            .put("preset", c.presetId)
            .put("custom", arr(c.custom))
            .put("takenAt", c.personalTakenAt)
        c.personalLeft?.let { o.put("pl", arr(it)) }
        c.personalRight?.let { o.put("pr", arr(it)) }
        sp.edit().putString("config", o.toString()).apply()
        _config.value = c
    }

    private fun read(): EqConfig = try {
        val o = JSONObject(sp.getString("config", null) ?: "{}")
        EqConfig(
            enabled = o.optBoolean("enabled", false),
            presetId = o.optString("preset", "flat"),
            custom = o.optJSONArray("custom")?.let(::floats) ?: FloatArray(EqBands.COUNT),
            personalLeft = o.optJSONArray("pl")?.let(::floats),
            personalRight = o.optJSONArray("pr")?.let(::floats),
            personalTakenAt = o.optLong("takenAt", 0L),
        )
    } catch (_: Exception) { EqConfig() }

    private fun arr(f: FloatArray) = JSONArray().apply { f.forEach { put(it.toDouble()) } }
    private fun floats(a: JSONArray) = FloatArray(EqBands.COUNT) { i -> a.optDouble(i, 0.0).toFloat() }

    companion object {
        private val instances = java.util.concurrent.ConcurrentHashMap<String, EqSettings>()

        /** EQ settings for the current pair of AirPods (see Profiles). */
        fun get(context: Context): EqSettings {
            dev.podbridge.data.Profiles.init(context)
            val address = dev.podbridge.data.Profiles.current.value
            return instances.getOrPut(address ?: "") { EqSettings(context.applicationContext, address) }
        }
    }
}
