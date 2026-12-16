package dev.podbridge.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

data class SwitchConfig(
    /** This phone's Bluetooth address as the AirPods see it (Android hides it from apps, so we learn it). */
    val selfMac: String? = null,
    /** Other hosts we've identified: MAC → "iPad" / "Mac" / "iPhone" / user-given name. */
    val hostNames: Map<String, String> = emptyMap(),
    val takeoverOnPlay: Boolean = true,
    val takeoverOnCall: Boolean = true,
)

/** Settings for switching AirPods between this phone and your other devices. */
class SwitchSettings private constructor(context: Context) {
    private val sp = context.getSharedPreferences("switching", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(read())
    val config: StateFlow<SwitchConfig> = _config
    val value get() = _config.value

    fun update(block: (SwitchConfig) -> SwitchConfig) {
        val c = block(_config.value)
        val names = JSONObject().apply { c.hostNames.forEach { (k, v) -> put(k, v) } }
        sp.edit()
            .putString("selfMac", c.selfMac)
            .putString("hostNames", names.toString())
            .putBoolean("onPlay", c.takeoverOnPlay)
            .putBoolean("onCall", c.takeoverOnCall)
            .apply()
        _config.value = c
    }

    private fun read(): SwitchConfig {
        val names = try {
            val o = JSONObject(sp.getString("hostNames", null) ?: "{}")
            o.keys().asSequence().associateWith { o.getString(it) }
        } catch (_: Exception) { emptyMap() }
        return SwitchConfig(
            selfMac = sp.getString("selfMac", null),
            hostNames = names,
            takeoverOnPlay = sp.getBoolean("onPlay", true),
            takeoverOnCall = sp.getBoolean("onCall", true),
        )
    }

    companion object {
        @Volatile private var instance: SwitchSettings? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: SwitchSettings(context.applicationContext).also { instance = it }
        }
    }
}
